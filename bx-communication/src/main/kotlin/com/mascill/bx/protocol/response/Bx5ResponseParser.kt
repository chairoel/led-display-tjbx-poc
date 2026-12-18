package com.mascill.bx.protocol.response

import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.CMD_GET_MEM_VOLUME
import com.mascill.bx.protocol.CMD_GROUP_LED
import com.mascill.bx.protocol.CMD_GROUP_OFS
import com.mascill.bx.protocol.CMD_PING
import com.mascill.bx.protocol.CMD_READ_DIR_BLOCK
import com.mascill.bx.protocol.CMD_START_READ_DIR
import com.mascill.bx.protocol.CRC32_SIZE
import com.mascill.bx.protocol.FILE_NAME_SIZE
import com.mascill.bx.protocol.FLAG_SET
import com.mascill.bx.protocol.PREAMBLE_BYTE
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.SIZE_INT32
import com.mascill.bx.protocol.TRAILER_BYTE
import com.mascill.bx.protocol.TRAILER_LENGTH
import com.mascill.bx.protocol.frame.Bx5ByteUtils
import com.mascill.bx.protocol.frame.Bx5Checksum
import com.mascill.bx.protocol.frame.Bx5MessageHeader
import com.mascill.bx.protocol.command.FileType
import com.mascill.bx.protocol.frame.BxMessage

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
internal object Bx5ResponseParser {

    /** Logcat tag for response parsing. */
    private const val TAG = "Bx5RxParse"

    /** Size of [Bx5MessageHeader] inside the envelope, in bytes. */
    private const val MSG_HEADER_SIZE = Bx5MessageHeader.HEADER_SIZE

    /** Size of the full envelope header: message header plus length, CRC, and XOR. */
    private const val FULL_HEADER_SIZE = BxMessage.FULL_HEADER_SIZE // 27

    /** Offset of BodyLen in the envelope. The body CRC-16 follows at [CRC_OFFSET]. */
    private const val BODY_LEN_OFFSET = MSG_HEADER_SIZE

    /** Offset of the body CRC-16 in the envelope. */
    private const val CRC_OFFSET = BODY_LEN_OFFSET + BxMessage.BODY_LENGTH_SIZE

    /** Shortest message this parser accepts: the 27-byte header plus at least one body byte. */
    private const val MIN_RESPONSE_SIZE = FULL_HEADER_SIZE + 1 // 28

    /** Offset of the return-request flag in the body prefix. */
    private const val BP_RTN_REQ = 0

    /** Offset of CmdGroup in the body prefix. */
    private const val BP_CMD_GROUP = 1

    /** Offset of Cmd in the body prefix. */
    private const val BP_CMD = 2

    /**
     * Offset of Status in the body prefix.
     *
     * C# `Response.IsNack` tests bit 0. Bit 1 set means the controller is online (`0x02`).
     */
    private const val BP_STATUS = 3

    /**
     * Offset of the error code in the body prefix.
     *
     * Hardware WFB NACK (14 Dec 2026): `00 A0 01 03 00 08 00 00 00` is error `0x0008`
     * FILE_DOWNLOAD.
     */
    private const val BP_ERROR = 5

    /** Body prefix length: Flag(1) + CmdGroup(1) + Cmd(1) + Status(2) + Error(2) + DataLen(2). */
    private const val BODY_PREFIX_SIZE = BP_ERROR + SIZE_INT16 + SIZE_INT16

    /** Byte offset where command data starts. C# `Deserialize` skips these 36 bytes: 27 header + 9 body prefix. */
    private const val DATA_OFFSET = FULL_HEADER_SIZE + BODY_PREFIX_SIZE // 36

    /** A body shorter than this has no complete prefix and is treated as a simple ACK. */
    private const val MIN_BODY_WITH_STATUS = BP_STATUS + 1

    /** Bit 0 of Status. Set means NACK. */
    private const val STATUS_NACK_BIT = 0x01

    /** The controller echoes the request Cmd with bit 7 set (0x00 becomes 0x80). */
    private const val CMD_ECHO_MASK = 0x7F

    // ── Ping response ──
    /** Length of the ASCII firmware-version field in a Ping reply. */
    private const val FIRMWARE_VERSION_SIZE = 8

    /** Directory-block header: LastBlockFlag(1) + DirOffset(2) + FileNum(2). */
    private const val DIR_BLOCK_HEADER_SIZE = SIZE_BYTE + SIZE_INT16 + SIZE_INT16

    /** One directory entry: FileName(4) + FileType(1) + FileLen(4) + CRC(4). */
    private const val DIR_FILE_INFO_SIZE = FILE_NAME_SIZE + SIZE_BYTE + SIZE_INT32 + CRC32_SIZE

    /** GetMemVolume payload: Total(4) + Available(4). */
    private const val MEM_VOLUME_SIZE = SIZE_INT32 + SIZE_INT32

    // ── Frame wrapper ──
    /** At least this many consecutive `A5` bytes count as a frame start in the new format. */
    private const val MIN_PREAMBLE_COUNT = 2

    /** Legacy format header: SOF(1) + DataLen(2) before the payload. */
    private const val LEGACY_HEADER_SIZE = 3

    /** Radix used when an error message prints a command id in hexadecimal. */
    private const val HEX_RADIX = 16

    // ── Log ──
    /** Leading body bytes included in the parse log. */
    private const val LOG_BODY_PREVIEW_BYTES = 20

    /** Leading response-data bytes included in the parse log. */
    private const val LOG_DATA_PREVIEW_BYTES = 30

    /**
     * True when [data] already contains a frame start: at least two consecutive `A5` bytes.
     *
     * Junk bytes before the preamble do not count as a start by themselves.
     */
    fun hasFrameStart(data: ByteArray): Boolean {
        for (i in 0 until data.size - 1) {
            if (data[i] == PREAMBLE_BYTE && data[i + 1] == PREAMBLE_BYTE) return true
        }
        return false
    }

    /**
     * True when [data] already holds one complete frame.
     *
     * [data] is still wrapped and escaped, as read from the serial port. Completeness
     * is decided from BodyLen in the unescaped envelope.
     */
    fun isCompleteFrame(data: ByteArray): Boolean {
        if (data.isEmpty()) return false
        val payload = stripWrapper(data)
        val unescaped = Bx5ByteUtils.unescape(payload)
        if (unescaped.size < MIN_RESPONSE_SIZE) return false

        val bodyLen = readInt16LE(unescaped, BODY_LEN_OFFSET)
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
                body.take(LOG_BODY_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) } +
                if (body.size > LOG_BODY_PREVIEW_BYTES) " …" else "",
        )

        if (body.size < MIN_BODY_WITH_STATUS) {
            android.util.Log.d(TAG, "  → body too short for prefix, treating as simple ACK")
            return ParsedResponse.Ack
        }

        // ── Parse body prefix ──
        // Hardware Ping (14 Des 2026): 00 A2 80 02 00 00 00 1F 00, then ReturnPingStatus.
        // Cmd is echoed with bit 7 set (0x00 → 0x80). Status 0x02 means online, not NO_CMD.
        val cmdGroup = body[BP_CMD_GROUP].toInt() and BYTE_MASK
        val rawCmd = body[BP_CMD].toInt() and BYTE_MASK
        val cmd = rawCmd and CMD_ECHO_MASK
        val status = body[BP_STATUS].toInt() and BYTE_MASK

        android.util.Log.d(
            TAG, "  prefix: flag=0x%02X cmdGroup=0x%02X cmd=0x%02X (raw=0x%02X) status=0x%02X".format(
                body[BP_RTN_REQ].toInt() and BYTE_MASK, cmdGroup, cmd, rawCmd, status,
            ),
        )

        // ── NACK detection: only bit 0, matching C# Response.IsNack() ──
        if ((status and STATUS_NACK_BIT) != 0) {
            val errorCode = if (body.size >= BP_ERROR + SIZE_INT16) readInt16LE(body, BP_ERROR) else 0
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
                data.take(LOG_DATA_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) } +
                if (data.size > LOG_DATA_PREVIEW_BYTES) " …" else "",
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
                message = "Failed to parse response (group=0x${cmdGroup.toString(HEX_RADIX)}" +
                    " cmd=0x${cmd.toString(HEX_RADIX)}): ${e.message}",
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

        val controllerType = readSafe16LE(data, offset).also { offset += SIZE_INT16 }

        val firmwareVersion = if (offset + FIRMWARE_VERSION_SIZE <= data.size) {
            String(data, offset, FIRMWARE_VERSION_SIZE, Charsets.US_ASCII).trim('\u0000', ' ')
                .also { offset += FIRMWARE_VERSION_SIZE }
        } else {
            ""
        }

        val screenParaStatus = readSafeByte(data, offset).also { offset += SIZE_BYTE }
        val address = readSafe16LE(data, offset).also { offset += SIZE_INT16 }
        val baudrate = readSafeByte(data, offset).also { offset += SIZE_BYTE }
        val screenWidth = readSafe16LE(data, offset).also { offset += SIZE_INT16 }
        val screenHeight = readSafe16LE(data, offset).also { offset += SIZE_INT16 }
        val color = readSafeByte(data, offset).also { offset += SIZE_BYTE }
        val brightness = readSafeByte(data, offset).also { offset += SIZE_BYTE }
        val onOffStatus = readSafeByte(data, offset).also { offset += SIZE_BYTE }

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
            isOn = onOffStatus == FLAG_SET,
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
        if (data.size < MEM_VOLUME_SIZE) {
            android.util.Log.w(TAG, "  MemVolume data too short: ${data.size}B < $MEM_VOLUME_SIZE")
            return ParsedResponse.Error("MEM_VOLUME_PARSE", "MemVolume data too short: ${data.size}")
        }

        val totalBytes = readInt32LE(data, 0)
        val availableBytes = readInt32LE(data, SIZE_INT32)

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
        val dirNum = if (data.size >= SIZE_INT16) readInt16LE(data, 0) else 0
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
        if (data.size < DIR_BLOCK_HEADER_SIZE) {
            return ParsedResponse.DirBlock(
                lastBlock = true,
                dirOffset = 0,
                files = emptyList(),
            )
        }

        var offset = 0
        val lastBlockFlag = data[offset].toInt() and BYTE_MASK
        offset += SIZE_BYTE
        val dirOffset = readInt16LE(data, offset)
        offset += SIZE_INT16
        offset += SIZE_INT16 // skip 2 bytes (FileNum field in C#)

        val files = mutableListOf<DirFileInfo>()
        while (offset + DIR_FILE_INFO_SIZE <= data.size) {
            val fileName = String(data, offset, FILE_NAME_SIZE, Charsets.US_ASCII).trim('\u0000')
            offset += FILE_NAME_SIZE
            val fileType = FileType.fromCode(data[offset].toInt() and BYTE_MASK)
            offset += SIZE_BYTE
            val fileLen = readInt32LE(data, offset)
            offset += SIZE_INT32
            val crc = data.copyOfRange(offset, offset + CRC32_SIZE)
            offset += CRC32_SIZE
            files.add(DirFileInfo(fileName, fileType, fileLen, crc))
        }

        android.util.Log.i(TAG, "  DirBlock: last=${lastBlockFlag == FLAG_SET} dirOff=$dirOffset files=${files.size}")

        return ParsedResponse.DirBlock(
            lastBlock = lastBlockFlag == FLAG_SET,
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
        val bodyLen = readInt16LE(message, BODY_LEN_OFFSET)
        val body = if (message.size >= FULL_HEADER_SIZE + bodyLen) {
            message.copyOfRange(FULL_HEADER_SIZE, FULL_HEADER_SIZE + bodyLen)
        } else {
            message.copyOfRange(FULL_HEADER_SIZE, message.size)
        }
        val crcComputed = Bx5Checksum.crc16(body)
        val crcExpected = readInt16LE(message, CRC_OFFSET)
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
     * Strip the frame wrapper (preamble and trailer) from a response.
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

        val start = data.indexOf(PREAMBLE_BYTE)
        if (start < 0) return data
        if (start > 0) {
            android.util.Log.d(
                TAG, "stripWrapper: skip $start leading byte(s) " +
                    data.take(start).joinToString(" ") { "%02X".format(it) },
            )
            return stripWrapper(data.copyOfRange(start, data.size))
        }

        var preambleLen = 0
        while (preambleLen < data.size && data[preambleLen] == PREAMBLE_BYTE) {
            preambleLen++
        }

        return if (preambleLen >= MIN_PREAMBLE_COUNT) {
            var end = data.size
            if (end - preambleLen >= TRAILER_LENGTH &&
                data[end - 1] == TRAILER_BYTE &&
                data[end - 2] == TRAILER_BYTE
            ) {
                end -= TRAILER_LENGTH
            }
            android.util.Log.d(
                TAG, "stripWrapper: new format, preamble=${preambleLen}×A5" +
                    " trailer=${if (end < data.size) "5A5A" else "none"}" +
                    " payload=${end - preambleLen}B",
            )
            if (preambleLen < end) data.copyOfRange(preambleLen, end) else byteArrayOf()
        } else {
            android.util.Log.d(TAG, "stripWrapper: legacy format (SOF+DataLen)")
            if (data.size > LEGACY_HEADER_SIZE) data.copyOfRange(LEGACY_HEADER_SIZE, data.size) else byteArrayOf()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // LE read helpers (safe, bounds-checked)
    // ─────────────────────────────────────────────────────────────────────────

    /** Read an unsigned 16-bit little-endian integer at [offset]. */
    internal fun readInt16LE(bytes: ByteArray, offset: Int): Int = Bx5ByteUtils.readShortLE(bytes, offset)

    /** Read a 32-bit little-endian integer at [offset]. */
    internal fun readInt32LE(bytes: ByteArray, offset: Int): Int = Bx5ByteUtils.readIntLE(bytes, offset)

    /** Read one unsigned byte, or 0 when [offset] is past the end of [data]. */
    private fun readSafeByte(data: ByteArray, offset: Int): Int {
        return if (offset < data.size) data[offset].toInt() and BYTE_MASK else 0
    }

    /** Read an unsigned 16-bit little-endian integer, or 0 when the field does not fit. */
    private fun readSafe16LE(data: ByteArray, offset: Int): Int {
        return if (offset + SIZE_INT16 <= data.size) readInt16LE(data, offset) else 0
    }
}
