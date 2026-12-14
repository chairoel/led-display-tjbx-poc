package com.tije.led.poc.protocol.bx5

/**
 * BX-5 Protocol Response Parser.
 *
 * Parses responses received from LED controller.
 * Data should already be unescaped before parsing.
 *
 * Response envelope (same as sent frame):
 * [Header 22B][BodyLen 2B][CRC16(body) 2B][XOR 1B][Body NB]
 *
 * Wire format:
 * [A5×8][Escaped(envelope)][5A 5A]
 *
 * NOTE: Full response parser rewrite is planned for step 06.
 *       Current implementation handles the new frame format for
 *       stripWrapper/isCompleteFrame but response data parsing
 *       still uses legacy offsets (will be fixed in step 06).
 */
@Suppress("MagicNumber")
object Bx5ResponseParser {

    private const val TAG = "Bx5RxParse"

    /** Envelope minimum: header(22) + bodyLen(2) + crc(2) + xor(1) + min body(1) = 28 */
    private const val MIN_RESPONSE_SIZE = 28

    /** Response body starts after header(22) + envelope overhead(5) = offset 27 */
    private const val ENVELOPE_OVERHEAD = 5
    private const val RESPONSE_BODY_OFFSET = Bx5MessageHeader.HEADER_SIZE + ENVELOPE_OVERHEAD

    /**
     * True bila buffer (masih dalam bentuk wrapped+escaped, dari serial)
     * sudah berisi satu frame utuh berdasarkan BodyLen di envelope.
     */
    fun isCompleteFrame(data: ByteArray): Boolean {
        if (data.isEmpty()) return false
        val payload = stripWrapper(data)
        val unescaped = Bx5ByteUtils.unescape(payload)
        if (unescaped.size < MIN_RESPONSE_SIZE) return false

        // Read BodyLen at offset 22-23
        val bodyLen = (unescaped[22].toInt() and 0xFF) or
            ((unescaped[23].toInt() and 0xFF) shl 8)
        val expectedSize = Bx5MessageHeader.HEADER_SIZE + ENVELOPE_OVERHEAD + bodyLen
        val complete = unescaped.size >= expectedSize

        android.util.Log.d(TAG, "isCompleteFrame: raw=${data.size}B payload=${payload.size}B" +
            " unescaped=${unescaped.size}B bodyLen=$bodyLen expected=$expectedSize complete=$complete")
        return complete
    }

    /**
     * Parse raw response data (after stripWrapper + unescape).
     *
     * @param rawData Unescaped response data (full envelope)
     * @return Parsed response or error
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

        // Log raw header bytes for debugging
        android.util.Log.d(TAG, "  header bytes: " +
            rawData.take(Bx5MessageHeader.HEADER_SIZE).joinToString(" ") { "%02X".format(it) })

        // TODO(step-06): Verify envelope CRC16 and XOR instead of trailing CRC
        // For now skip envelope verification — will be properly implemented in step 06

        // Extract response body after envelope
        if (rawData.size <= RESPONSE_BODY_OFFSET) {
            android.util.Log.w(TAG, "  no response body after envelope")
            return ParsedResponse.Error(
                errorType = "NO_RESPONSE_DATA",
                message = "No response body after envelope",
            )
        }

        val responseData = rawData.copyOfRange(RESPONSE_BODY_OFFSET, rawData.size)
        android.util.Log.d(TAG, "  responseData (${responseData.size}B): " +
            responseData.take(30).joinToString(" ") { "%02X".format(it) })

        // Parse status (first byte of response body)
        val status = responseData[0]
        val errorByte = if (responseData.size > 1) responseData[1] else 0
        android.util.Log.d(TAG, "  status=0x%02X error=0x%02X".format(status, errorByte))

        // Check for NACK
        if (status == 0x01.toByte()) {
            val errorType = ErrorType.fromByte(errorByte)
            android.util.Log.w(TAG, "  → NACK: ${errorType.name} (${errorType.description})")
            return ParsedResponse.Nack(errorType)
        }

        // ACK — parse response payload (after status + error + reserved)
        val payloadOffset = 3
        if (responseData.size <= payloadOffset) {
            android.util.Log.d(TAG, "  → ACK (simple, no payload)")
            return ParsedResponse.Ack
        }

        val payload = responseData.copyOfRange(payloadOffset, responseData.size)
        android.util.Log.d(TAG, "  payload (${payload.size}B): " +
            payload.take(40).joinToString(" ") { "%02X".format(it) })

        return when {
            isPingStatusResponse(payload) -> {
                android.util.Log.d(TAG, "  → detected PingStatus")
                parsePingStatus(payload)
            }

            payload.size == 8 -> {
                android.util.Log.d(TAG, "  → detected MemVolume (8B)")
                parseMemVolume(payload)
            }

            else -> {
                android.util.Log.d(TAG, "  → AckWithData (${payload.size}B)")
                ParsedResponse.AckWithData(payload)
            }
        }
    }

    private fun isPingStatusResponse(payload: ByteArray): Boolean {
        return payload.size >= 16
    }

    private fun parsePingStatus(payload: ByteArray): ParsedResponse {
        return try {
            var offset = 0

            val controllerType = payload[offset++]

            val firmwareBytes = payload.copyOfRange(offset, offset + 4)
            val firmwareVersion = firmwareBytes.filter { it != 0.toByte() }
                .map { (it.toInt() and 0xFF).toChar() }
                .joinToString(".")
            offset += 4

            val screenParaStatus = payload[offset++]
            val address = payload[offset++]

            val baudrate = if (offset + 4 <= payload.size) {
                Bx5ByteUtils.readIntLE(payload, offset).also { offset += 4 }
            } else {
                0
            }

            val screenWidth = if (offset + 2 <= payload.size) {
                Bx5ByteUtils.readShortLE(payload, offset).also { offset += 2 }
            } else {
                0
            }

            val screenHeight = if (offset + 2 <= payload.size) {
                Bx5ByteUtils.readShortLE(payload, offset).also { offset += 2 }
            } else {
                0
            }

            val color = if (offset < payload.size) payload[offset++].toInt() and 0xFF else 0
            val brightness = if (offset < payload.size) payload[offset++].toInt() and 0xFF else 0
            val onOffStatus = if (offset < payload.size) payload[offset].toInt() and 0xFF else 0

            ParsedResponse.PingStatus(
                controllerType = controllerType.toInt() and 0xFF,
                firmwareVersion = firmwareVersion.ifBlank {
                    firmwareBytes.joinToString(".") { "${it.toInt() and 0xFF}" }
                },
                screenParaStatus = screenParaStatus.toInt() and 0xFF,
                address = address.toInt() and 0xFF,
                baudrate = baudrate,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                colorType = color,
                brightness = brightness,
                isOn = onOffStatus == 0x01,
            )
        } catch (e: Exception) {
            ParsedResponse.Error(
                errorType = "PING_PARSE",
                message = "Failed to parse PingStatus: ${e.message}",
            )
        }
    }

    private fun parseMemVolume(payload: ByteArray): ParsedResponse {
        return try {
            val total = Bx5ByteUtils.readIntLE(payload, 0)
            val available = Bx5ByteUtils.readIntLE(payload, 4)
            ParsedResponse.MemVolume(
                totalBytes = total,
                availableBytes = available,
            )
        } catch (e: Exception) {
            ParsedResponse.Error(
                errorType = "MEM_VOLUME_PARSE",
                message = "Failed to parse MemVolume: ${e.message}",
            )
        }
    }

    /**
     * Strip frame wrapper (preamble + trailer) dari response.
     *
     * Handles both formats:
     * - New (correct): [A5×8] [escaped_payload] [5A 5A]
     * - Old (legacy):  [A5] [LenLo] [LenHi] [escaped_payload]
     *
     * Returns the escaped payload only.
     */
    fun stripWrapper(data: ByteArray): ByteArray {
        if (data.isEmpty()) return data

        // Count leading A5 preamble bytes
        var preambleLen = 0
        while (preambleLen < data.size && data[preambleLen] == 0xA5.toByte()) {
            preambleLen++
        }

        if (preambleLen == 0) return data

        return if (preambleLen >= 2) {
            // New format: [A5×N] [escaped_payload] [5A 5A]
            var end = data.size
            if (end - preambleLen >= 2 &&
                data[end - 1] == 0x5A.toByte() &&
                data[end - 2] == 0x5A.toByte()
            ) {
                end -= 2
            }
            android.util.Log.d(TAG, "stripWrapper: new format, preamble=${preambleLen}×A5" +
                " trailer=${if (end < data.size) "5A5A" else "none"}" +
                " payload=${end - preambleLen}B")
            if (preambleLen < end) data.copyOfRange(preambleLen, end) else byteArrayOf()
        } else {
            // Old format: [A5] [LenLo] [LenHi] [escaped_payload]
            android.util.Log.d(TAG, "stripWrapper: legacy format (SOF+DataLen)")
            if (data.size > 3) data.copyOfRange(3, data.size) else byteArrayOf()
        }
    }
}

/**
 * Sealed class for parsed BX-5 responses.
 */
sealed class ParsedResponse {
    /** Simple ACK (success) */
    data object Ack : ParsedResponse()

    /** ACK with additional data */
    data class AckWithData(val data: ByteArray) : ParsedResponse() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AckWithData) return false
            return data.contentEquals(other.data)
        }

        override fun hashCode(): Int = data.contentHashCode()
    }

    /** NACK (error) */
    data class Nack(val errorType: ErrorType) : ParsedResponse()

    /** CRC verification failed */
    data object CrcError : ParsedResponse()

    /** Ping response with controller status */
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

    /** Memory volume response */
    data class MemVolume(
        val totalBytes: Int,
        val availableBytes: Int,
    ) : ParsedResponse()

    /** Directory listing response */
    data class DirBlock(
        val fileNames: List<String>,
        val hasMore: Boolean,
    ) : ParsedResponse()

    /** Parse error */
    data class Error(
        val errorType: String,
        val message: String,
    ) : ParsedResponse()
}

/**
 * ONBON error types.
 */
@Suppress("MagicNumber")
enum class ErrorType(val value: Byte, val description: String) {
    OUT_OF_GROUP(0x00, "Command group out of range"),
    NO_CMD(0x01, "Unknown command"),
    BUSY(0x02, "Controller busy"),
    MEMORY_VOLUME(0x03, "Memory volume error"),
    CHECKSUM(0x04, "Checksum error"),
    FILE_NOT_EXIST(0x05, "File not found"),
    FLASH(0x06, "Flash memory error"),
    FILE_DOWNLOAD(0x07, "File download error"),
    FILE_NAME(0x08, "Invalid file name"),
    FILE_TYPE(0x09, "Invalid file type"),
    FILE_CRC16(0x0A, "File CRC error"),
    FONT_NOT_EXIST(0x0B, "Font not found"),
    FIRMWARE_TYPE(0x0C, "Firmware type error"),
    DATE_TIME_FORMAT(0x0D, "Date/time format error"),
    FILE_EXIST(0x0E, "File already exists"),
    FILE_BLOCK_SUM(0x0F, "File block sum error"),
    CONTROLLER_TYPE(0x10, "Controller type mismatch"),
    SCREEN_PARAM(0x11, "Screen parameter error"),
    CONTROLLER_ID(0x12, "Controller ID error"),
    USER_SECRET(0x13, "User secret error"),
    OLD_USER_SECRET(0x14, "Old user secret error"),
    PHY1_NO_SECRET(0x15, "Physical layer 1 no secret"),
    PHY1_USE_SECRET(0x16, "Physical layer 1 use secret"),
    CMD_PARAM(0x17, "Command parameter error"),
    CASCADE_COMM(0x18, "Cascade communication error"),
    NO_BATTLE_AREA(0x19, "No battle area"),
    NO_TIME_AREA(0x1A, "No time area"),
    TIMEOUT(0xFE.toByte(), "Communication timeout"),
    CONN_BROKEN(0xFF.toByte(), "Connection broken"),
    UNKNOWN(0x7F, "Unknown error"),
    ;

    companion object {
        fun fromByte(value: Byte): ErrorType {
            return entries.find { it.value == value } ?: UNKNOWN
        }
    }
}
