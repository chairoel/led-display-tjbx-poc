package com.mascill.bx.protocol.bx5

/**
 * BX-5 Protocol Response Parser.
 *
 * Parses responses received from LED controller (after stripWrapper + unescape).
 *
 * Response wire format: `[A5×8][Escaped(envelope)][5A 5A]`
 *
 * After unescape the message layout is:
 * ```
 * ┌── Envelope Header (27 bytes) ──────────────────────────────┐
 * │  MsgHeader.Serialize()         22 bytes                    │
 * │  BodyLen (LE)                   2 bytes                    │
 * │  CRC-16/ARC(body) (LE)         2 bytes                    │
 * │  XOR(bytes 0..25)              1 byte                     │
 * ├── Body Prefix (9 bytes) ──────────────────────────────────┤
 * │  Flag                1 byte                               │
 * │  CmdGroup            1 byte                               │
 * │  Cmd                 1 byte    (request cmd, often | 0x80)│
 * │  Status              2 bytes   bit0 = NACK, bit1 = online │
 * │  Error               2 bytes   LE, Response.ErrorTypes    │
 * │  DataLen             2 bytes   LE                         │
 * ├── Response Data (N bytes) ────────────────────────────────┤
 * │  Command-specific fields                                  │
 * └────────────────────────────────────────────────────────────┘
 * ```
 *
 * C# reference: All `Deserialize()` methods skip **36 bytes** (27 header + 9 prefix)
 * then parse response-specific data. See rebuild-tjbx:
 * Commands/Led/ReturnPingStatus.cs, Commands/Ofs/ReturnMemVolume.cs,
 * Commands/Ofs/ReturnDirSize.cs, Commands/Ofs/ReturnDirBlock.cs.
 *
 * Port from: https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Commands
 */
@Suppress("MagicNumber")
internal object Bx5ResponseParser {

    private const val TAG = "Bx5RxParse"

    // ── Envelope sizes ──
    private const val MSG_HEADER_SIZE = 22
    private const val ENVELOPE_OVERHEAD = 5 // BodyLen(2) + CRC(2) + XOR(1)
    private const val FULL_HEADER_SIZE = MSG_HEADER_SIZE + ENVELOPE_OVERHEAD // 27

    // ── Body prefix ──
    private const val BODY_PREFIX_SIZE = 9

    /** C# `Deserialize` skips 36 bytes: 27 header + 9 body prefix. */
    private const val DATA_OFFSET = FULL_HEADER_SIZE + BODY_PREFIX_SIZE // 36

    /** Minimum message: header(27) + at least some body. */
    private const val MIN_RESPONSE_SIZE = FULL_HEADER_SIZE + 1 // 28

    // ── Body prefix field offsets (from body start = offset 27) ──
    private const val BP_RTN_REQ = 0
    private const val BP_CMD_GROUP = 1
    private const val BP_CMD = 2
    /** C# `Response.IsNack`: bit 0 set. Bit 1 set means the controller is online (`0x02`). */
    private const val BP_STATUS = 3
    /** Hardware WFB NACK (14 Des 2026): `00 A0 01 03 00 08 00 00 00` → error 0x0008 FILE_DOWNLOAD. */
    private const val BP_ERROR = 5

    // ── Command constants ──
    private const val CMD_GROUP_LED = 0xA2
    private const val CMD_GROUP_OFS = 0xA1
    private const val CMD_PING = 0x00
    private const val CMD_GET_MEM_VOLUME = 0x12
    private const val CMD_START_READ_DIR = 0x06
    private const val CMD_READ_DIR_BLOCK = 0x07

    /**
     * True bila buffer sudah berisi awal frame (minimal dua A5 berturut-turut).
     * Byte sampah sebelum preamble tidak dihitung.
     */
    fun hasFrameStart(data: ByteArray): Boolean {
        for (i in 0 until data.size - 1) {
            if (data[i] == 0xA5.toByte() && data[i + 1] == 0xA5.toByte()) return true
        }
        return false
    }

    /**
     * True bila buffer (masih dalam bentuk wrapped+escaped, dari serial)
     * sudah berisi satu frame utuh berdasarkan BodyLen di envelope.
     */
    fun isCompleteFrame(data: ByteArray): Boolean {
        if (data.isEmpty()) return false
        val payload = stripWrapper(data)
        val unescaped = Bx5ByteUtils.unescape(payload)
        if (unescaped.size < MIN_RESPONSE_SIZE) return false

        val bodyLen = readInt16LE(unescaped, MSG_HEADER_SIZE)
        val expectedSize = FULL_HEADER_SIZE + bodyLen
        val complete = unescaped.size >= expectedSize

        android.util.Log.d(
            TAG, "isCompleteFrame: raw=${data.size}B payload=${payload.size}B" +
                " unescaped=${unescaped.size}B bodyLen=$bodyLen expected=$expectedSize complete=$complete",
        )
        return complete
    }

    /**
     * Parse unescaped response message (output of stripWrapper + unescape).
     *
     * Layout: [MsgHeader 22B][Envelope 5B][Body NB]
     *
     * Body = [Prefix 9B][Data MB]
     * Prefix: RtnReq(1) + CmdGroup(1) + Cmd(1) + Status(2) + Error(2) + DataLen(2)
     * Data offset from message start = 36 (matches C# `SubArray(36, ...)`).
     *
     * @param rawData Full unescaped message (header + body)
     * @return Parsed response
     */
    fun parseResponse(rawData: ByteArray): ParsedResponse {
        android.util.Log.d(TAG, "parseResponse: ${rawData.size}B")

        if (rawData.size < MIN_RESPONSE_SIZE) {
            android.util.Log.w(TAG, "  too short: ${rawData.size} < $MIN_RESPONSE_SIZE")
            return ParsedResponse.Error(
                errorType = "INVALID_SIZE",
                message = "Response too short: ${rawData.size} bytes",
            )
        }

        // ── Verify envelope CRC-16 and XOR ──
        verifyEnvelope(rawData)

        // ── Extract body ──
        val body = rawData.copyOfRange(FULL_HEADER_SIZE, rawData.size)
        android.util.Log.d(
            TAG, "  body (${body.size}B): " +
                body.take(20).joinToString(" ") { "%02X".format(it) } +
                if (body.size > 20) " …" else "",
        )

        if (body.size < 4) {
            android.util.Log.d(TAG, "  → body too short for prefix, treating as simple ACK")
            return ParsedResponse.Ack
        }

        // ── Parse body prefix ──
        // Hardware Ping (14 Des 2026): 00 A2 80 02 00 00 00 1F 00, then ReturnPingStatus.
        // Cmd is echoed with bit 7 set (0x00 → 0x80). Status 0x02 means online, not NO_CMD.
        val cmdGroup = body[BP_CMD_GROUP].toInt() and 0xFF
        val rawCmd = body[BP_CMD].toInt() and 0xFF
        val cmd = rawCmd and 0x7F
        val status = body[BP_STATUS].toInt() and 0xFF

        android.util.Log.d(
            TAG, "  prefix: flag=0x%02X cmdGroup=0x%02X cmd=0x%02X (raw=0x%02X) status=0x%02X".format(
                body[BP_RTN_REQ].toInt() and 0xFF, cmdGroup, cmd, rawCmd, status,
            ),
        )

        // ── NACK detection: only bit 0, matching C# Response.IsNack() ──
        if ((status and 0x01) != 0) {
            val errorCode = if (body.size >= BP_ERROR + 2) readInt16LE(body, BP_ERROR) else 0
            val errorType = ErrorType.fromCode(errorCode)
            android.util.Log.w(
                TAG,
                "  → NACK: status=0x%02X error=%d ${errorType.name}".format(status, errorCode),
            )
            return ParsedResponse.Nack(errorType)
        }

        // ── Extract response data (after 9-byte prefix) ──
        val data = if (body.size > BODY_PREFIX_SIZE) {
            body.copyOfRange(BODY_PREFIX_SIZE, body.size)
        } else {
            byteArrayOf()
        }

        android.util.Log.d(
            TAG, "  data (${data.size}B): " +
                data.take(30).joinToString(" ") { "%02X".format(it) } +
                if (data.size > 30) " …" else "",
        )

        // ── Dispatch based on CmdGroup + Cmd ──
        return try {
            when {
                cmdGroup == CMD_GROUP_LED && cmd == CMD_PING -> {
                    android.util.Log.d(TAG, "  → dispatch: PingStatus")
                    parsePingStatus(data)
                }
                cmdGroup == CMD_GROUP_OFS && cmd == CMD_GET_MEM_VOLUME -> {
                    android.util.Log.d(TAG, "  → dispatch: MemVolume")
                    parseMemVolume(data)
                }
                cmdGroup == CMD_GROUP_OFS && cmd == CMD_START_READ_DIR -> {
                    android.util.Log.d(TAG, "  → dispatch: DirSize")
                    parseDirSize(data)
                }
                cmdGroup == CMD_GROUP_OFS && cmd == CMD_READ_DIR_BLOCK -> {
                    android.util.Log.d(TAG, "  → dispatch: DirBlock")
                    parseDirBlock(data)
                }
                data.isEmpty() -> {
                    android.util.Log.d(TAG, "  → ACK (no data)")
                    ParsedResponse.Ack
                }
                else -> {
                    android.util.Log.d(TAG, "  → AckWithData (${data.size}B)")
                    ParsedResponse.AckWithData(data)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "  → parse exception: ${e.message}", e)
            ParsedResponse.Error(
                errorType = "PARSE_EXCEPTION",
                message = "Failed to parse response (group=0x${cmdGroup.toString(16)}" +
                    " cmd=0x${cmd.toString(16)}): ${e.message}",
            )
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Ping response — C# ReturnPingStatus.Deserialize
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse Ping response data (after 36-byte skip).
     *
     * C# layout (ReturnPingStatus.cs Deserialize, DataLen=31):
     * ```
     * ControllerType   2B  (LE)
     * FirmwareVersion  8B  (ASCII)
     * ScreenParaStatus 1B
     * Address          2B  (LE)
     * Baudrate         1B
     * ScreenWidth      2B  (LE)
     * ScreenHeight     2B  (LE)
     * Color            1B
     * Brightness       1B
     * OnOffStatus      1B
     * ScanConfNumber   2B  (LE)
     * RowsPerChanel    1B
     * GrayFlag         1B
     * UnitWidth        2B  (LE)
     * CascadeMode      1B
     * HostFlag         1B
     * PackageMode      1B
     * Backup           1B
     *                 ── 31 bytes total
     * ```
     */
    private fun parsePingStatus(data: ByteArray): ParsedResponse {
        if (data.isEmpty()) {
            return ParsedResponse.PingStatus(
                controllerType = 0,
                firmwareVersion = "",
                screenParaStatus = 0,
                address = 0,
                baudrate = 0,
                screenWidth = 0,
                screenHeight = 0,
                colorType = 0,
                brightness = 0,
                isOn = false,
            )
        }

        var offset = 0

        val controllerType = readSafe16LE(data, offset).also { offset += 2 }

        val firmwareVersion = if (offset + 8 <= data.size) {
            String(data, offset, 8, Charsets.US_ASCII).trim('\u0000', ' ')
                .also { offset += 8 }
        } else {
            ""
        }

        val screenParaStatus = readSafeByte(data, offset).also { offset += 1 }
        val address = readSafe16LE(data, offset).also { offset += 2 }
        val baudrate = readSafeByte(data, offset).also { offset += 1 }
        val screenWidth = readSafe16LE(data, offset).also { offset += 2 }
        val screenHeight = readSafe16LE(data, offset).also { offset += 2 }
        val color = readSafeByte(data, offset).also { offset += 1 }
        val brightness = readSafeByte(data, offset).also { offset += 1 }
        val onOffStatus = readSafeByte(data, offset).also { offset += 1 }

        android.util.Log.i(
            TAG,
            "  PingStatus: type=0x%04X fw='%s' addr=%d baud=%d %dx%d color=%d bright=%d on=%d".format(
                controllerType, firmwareVersion, address, baudrate,
                screenWidth, screenHeight, color, brightness, onOffStatus,
            ),
        )

        return ParsedResponse.PingStatus(
            controllerType = controllerType,
            firmwareVersion = firmwareVersion,
            screenParaStatus = screenParaStatus,
            address = address,
            baudrate = baudrate,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            colorType = color,
            brightness = brightness,
            isOn = onOffStatus == 0x01,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MemVolume response — C# ReturnMemVolume.Deserialize
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse GetMemVolume response data (after 36-byte skip).
     *
     * C# layout (ReturnMemVolume.cs, DataLen=8):
     * ```
     * TotalMemVolume     4B (LE, Int32)
     * AvailableMemVolume 4B (LE, Int32)
     * ```
     */
    private fun parseMemVolume(data: ByteArray): ParsedResponse {
        if (data.size < 8) {
            android.util.Log.w(TAG, "  MemVolume data too short: ${data.size}B < 8")
            return ParsedResponse.Error("MEM_VOLUME_PARSE", "MemVolume data too short: ${data.size}")
        }

        val totalBytes = readInt32LE(data, 0)
        val availableBytes = readInt32LE(data, 4)

        android.util.Log.i(TAG, "  MemVolume: total=$totalBytes avail=$availableBytes")

        return ParsedResponse.MemVolume(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DirSize response — C# ReturnDirSize.Deserialize
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse StartReadDir response data (after 36-byte skip).
     *
     * C# layout (ReturnDirSize.cs, DataLen=2):
     * ```
     * DirNum  2B (LE, Int16)
     * ```
     */
    private fun parseDirSize(data: ByteArray): ParsedResponse {
        val dirNum = if (data.size >= 2) readInt16LE(data, 0) else 0
        android.util.Log.i(TAG, "  DirSize: dirNum=$dirNum")
        return ParsedResponse.DirSize(dirNum = dirNum)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DirBlock response — C# ReturnDirBlock.Deserialize
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse ReadDirBlock response data (after 36-byte skip).
     *
     * C# layout (ReturnDirBlock.cs):
     * ```
     * LastBlockFlag  1B
     * DirOffset      2B (LE)
     * (skip 2B)
     * FileInfo[]     each 13B: FileName(4B ASCII) + FileType(1B) + FileLen(4B LE) + CRC(4B)
     * ```
     */
    private fun parseDirBlock(data: ByteArray): ParsedResponse {
        if (data.size < 5) {
            return ParsedResponse.DirBlock(
                lastBlock = true,
                dirOffset = 0,
                files = emptyList(),
            )
        }

        var offset = 0
        val lastBlockFlag = data[offset].toInt() and 0xFF
        offset += 1
        val dirOffset = readInt16LE(data, offset)
        offset += 2
        offset += 2 // skip 2 bytes (FileNum field in C#)

        val files = mutableListOf<DirFileInfo>()
        while (offset + 13 <= data.size) {
            val fileName = String(data, offset, 4, Charsets.US_ASCII).trim('\u0000')
            offset += 4
            val fileType = data[offset].toInt() and 0xFF
            offset += 1
            val fileLen = readInt32LE(data, offset)
            offset += 4
            val crc = data.copyOfRange(offset, offset + 4)
            offset += 4
            files.add(DirFileInfo(fileName, fileType, fileLen, crc))
        }

        android.util.Log.i(TAG, "  DirBlock: last=${lastBlockFlag == 1} dirOff=$dirOffset files=${files.size}")

        return ParsedResponse.DirBlock(
            lastBlock = lastBlockFlag == 1,
            dirOffset = dirOffset,
            files = files,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Envelope verification
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Verify CRC-16 and XOR in the envelope header.
     * Log-only: does NOT reject the response on failure.
     */
    private fun verifyEnvelope(message: ByteArray) {
        if (message.size < FULL_HEADER_SIZE) return

        // XOR check: XOR of bytes 0..25 should equal byte 26
        val xorComputed = Bx5Checksum.xorChecksum(message.copyOfRange(0, FULL_HEADER_SIZE - 1))
        val xorExpected = message[FULL_HEADER_SIZE - 1]
        val xorOk = xorComputed == xorExpected

        // CRC-16 check: CRC-16/ARC of body should match bytes 24-25
        val bodyLen = readInt16LE(message, MSG_HEADER_SIZE)
        val body = if (message.size >= FULL_HEADER_SIZE + bodyLen) {
            message.copyOfRange(FULL_HEADER_SIZE, FULL_HEADER_SIZE + bodyLen)
        } else {
            message.copyOfRange(FULL_HEADER_SIZE, message.size)
        }
        val crcComputed = Bx5Checksum.crc16(body)
        val crcExpected = readInt16LE(message, MSG_HEADER_SIZE + 2)
        val crcOk = crcComputed == crcExpected

        if (xorOk && crcOk) {
            android.util.Log.d(TAG, "  envelope OK: XOR=%02X CRC=%04X".format(xorComputed, crcComputed))
        } else {
            android.util.Log.w(
                TAG,
                "  envelope MISMATCH: XOR %s (computed=%02X expected=%02X)" +
                    " CRC %s (computed=%04X expected=%04X)".format(
                        if (xorOk) "OK" else "FAIL", xorComputed, xorExpected,
                        if (crcOk) "OK" else "FAIL", crcComputed, crcExpected,
                    ),
            )
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Strip wrapper (unchanged from step 01)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Strip frame wrapper (preamble + trailer) dari response.
     *
     * Handles both formats:
     * - New (correct): [A5×8] [escaped_payload] [5A 5A]
     * - Old (legacy):  [A5] [LenLo] [LenHi] [escaped_payload]
     *
     * Bytes before the first A5 are dropped: on RS485 a stray byte (e.g. `DF`)
     * can arrive while the bus switches direction, ahead of the real preamble.
     *
     * Returns the escaped payload only.
     */
    fun stripWrapper(data: ByteArray): ByteArray {
        if (data.isEmpty()) return data

        val start = data.indexOf(0xA5.toByte())
        if (start < 0) return data
        if (start > 0) {
            android.util.Log.d(
                TAG, "stripWrapper: skip $start leading byte(s) " +
                    data.take(start).joinToString(" ") { "%02X".format(it) },
            )
            return stripWrapper(data.copyOfRange(start, data.size))
        }

        var preambleLen = 0
        while (preambleLen < data.size && data[preambleLen] == 0xA5.toByte()) {
            preambleLen++
        }

        return if (preambleLen >= 2) {
            var end = data.size
            if (end - preambleLen >= 2 &&
                data[end - 1] == 0x5A.toByte() &&
                data[end - 2] == 0x5A.toByte()
            ) {
                end -= 2
            }
            android.util.Log.d(
                TAG, "stripWrapper: new format, preamble=${preambleLen}×A5" +
                    " trailer=${if (end < data.size) "5A5A" else "none"}" +
                    " payload=${end - preambleLen}B",
            )
            if (preambleLen < end) data.copyOfRange(preambleLen, end) else byteArrayOf()
        } else {
            android.util.Log.d(TAG, "stripWrapper: legacy format (SOF+DataLen)")
            if (data.size > 3) data.copyOfRange(3, data.size) else byteArrayOf()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // LE read helpers (safe, bounds-checked)
    // ─────────────────────────────────────────────────────────────────────────

    internal fun readInt16LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    internal fun readInt32LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readSafeByte(data: ByteArray, offset: Int): Int {
        return if (offset < data.size) data[offset].toInt() and 0xFF else 0
    }

    private fun readSafe16LE(data: ByteArray, offset: Int): Int {
        return if (offset + 2 <= data.size) readInt16LE(data, offset) else 0
    }
}

/**
 * File info entry from directory listing.
 */
internal data class DirFileInfo(
    val fileName: String,
    val fileType: Int,
    val fileLen: Int,
    val crc: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DirFileInfo) return false
        return fileName == other.fileName && fileType == other.fileType &&
            fileLen == other.fileLen && crc.contentEquals(other.crc)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + fileLen
        return result
    }

    override fun toString(): String = "$fileName (type=$fileType len=$fileLen)"
}

/**
 * Sealed class for parsed BX-5 responses.
 */
internal sealed class ParsedResponse {
    /** Simple ACK (success, no data) */
    data object Ack : ParsedResponse()

    /** ACK with additional data (unknown command response) */
    data class AckWithData(val data: ByteArray) : ParsedResponse() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AckWithData) return false
            return data.contentEquals(other.data)
        }

        override fun hashCode(): Int = data.contentHashCode()
    }

    /** NACK (error from controller) */
    data class Nack(val errorType: ErrorType) : ParsedResponse()

    /** CRC verification failed */
    data object CrcError : ParsedResponse()

    /** Ping response with controller status.
     *
     * Port from: ReturnPingStatus.cs
     * Fields match C# `Deserialize` layout after 36-byte skip. */
    data class PingStatus(
        val controllerType: Int,
        val firmwareVersion: String,
        val screenParaStatus: Int,
        val address: Int,
        val baudrate: Int,
        val screenWidth: Int,
        val screenHeight: Int,
        val colorType: Int,
        val brightness: Int,
        val isOn: Boolean,
    ) : ParsedResponse()

    /** Memory volume response.
     *
     * Port from: ReturnMemVolume.cs */
    data class MemVolume(
        val totalBytes: Int,
        val availableBytes: Int,
    ) : ParsedResponse()

    /** Directory size response (from StartReadDir).
     *
     * Port from: ReturnDirSize.cs */
    data class DirSize(
        val dirNum: Int,
    ) : ParsedResponse()

    /** Directory block response (from ReadDirBlock).
     *
     * Port from: ReturnDirBlock.cs */
    data class DirBlock(
        val lastBlock: Boolean,
        val dirOffset: Int,
        val files: List<DirFileInfo>,
    ) : ParsedResponse() {
        // Keep backward-compatible properties
        val fileNames: List<String> get() = files.map { it.fileName }
        val hasMore: Boolean get() = !lastBlock
    }

    /** Parse error */
    data class Error(
        val errorType: String,
        val message: String,
    ) : ParsedResponse()
}

/**
 * ONBON error types.
 *
 * Values aligned with C# `Response.ErrorTypes` enum.
 * Error code 0 = NO error (success), not in this enum.
 */
@Suppress("MagicNumber")
internal enum class ErrorType(val code: Int, val description: String) {
    OUT_OF_GROUP(1, "Command group out of range"),
    NO_CMD(2, "Unknown command"),
    BUSY(3, "Controller busy"),
    MEMORY_VOLUME(4, "Memory volume error"),
    CHECKSUM(5, "Checksum error"),
    FILE_NOT_EXIST(6, "File not found"),
    FLASH(7, "Flash memory error"),
    FILE_DOWNLOAD(8, "File download error"),
    FILE_NAME(9, "Invalid file name"),
    FILE_TYPE(10, "Invalid file type"),
    FILE_CRC16(11, "File CRC error"),
    FONT_NOT_EXIST(12, "Font not found"),
    FIRMWARE_TYPE(13, "Firmware type error"),
    DATE_TIME_FORMAT(14, "Date/time format error"),
    FILE_EXIST(15, "File already exists"),
    FILE_BLOCK_SUM(16, "File block sum error"),
    CONTROLLER_TYPE(17, "Controller type mismatch"),
    SCREEN_PARAM(18, "Screen parameter error"),
    CONTROLLER_ID(19, "Controller ID error"),
    USER_SECRET(20, "User secret error"),
    OLD_USER_SECRET(21, "Old user secret error"),
    PHY1_NO_SECRET(22, "Physical layer 1 no secret"),
    PHY1_USE_SECRET(23, "Physical layer 1 use secret"),
    RTC(24, "RTC error"),
    CMD_PARAM(25, "Command parameter error"),
    CASCADE_COMM(26, "Cascade communication error"),
    NO_BATTLE_AREA(27, "No battle area"),
    NO_TIME_AREA(28, "No time area"),
    TIMEOUT(-1, "Communication timeout"),
    CONN_BROKEN(-2, "Connection broken"),
    UNKNOWN(-99, "Unknown error"),
    ;

    companion object {
        /** Look up ErrorType by protocol error code (body prefix bytes 5..6, LE). */
        fun fromCode(code: Int): ErrorType {
            return entries.find { it.code == code } ?: UNKNOWN
        }

        /** Legacy: look up by raw byte value. */
        @Deprecated("Use fromCode(Int)", ReplaceWith("fromCode(value.toInt() and 0xFF)"))
        fun fromByte(value: Byte): ErrorType = fromCode(value.toInt() and 0xFF)
    }
}
