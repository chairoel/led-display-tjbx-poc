package com.tije.led.poc.protocol.bx5

/**
 * BX-5 Protocol Response Parser.
 *
 * Parses responses received from LED controller.
 * Data should already be unescaped before parsing.
 *
 * Response structure:
 * [Header][Status (1)][Error (1)][Reserved (1)][Response Data...]
 *
 * Status byte:
 * - 0x00: ACK (success)
 * - 0x01: NACK (error, check Error byte)
 *
 * Note: Response also includes CRC-16 at the end (already verified).
 */
@Suppress("MagicNumber")
object Bx5ResponseParser {

    /** Minimum response size: header (15) + status/error/reserved (3) + CRC (2) */
    private const val MIN_RESPONSE_SIZE = 20

    /** Response data starts after header (15 bytes) */
    private const val RESPONSE_DATA_OFFSET = 15

    /**
     * Parse raw response data.
     *
     * @param rawData Unescaped response data
     * @return Parsed response or error
     */
    fun parseResponse(rawData: ByteArray): ParsedResponse {
        // Check minimum size
        if (rawData.size < MIN_RESPONSE_SIZE) {
            return ParsedResponse.Error(
                errorType = "INVALID_SIZE",
                message = "Response too short: ${rawData.size} bytes",
            )
        }

        // Verify CRC
        if (!Bx5Checksum.verifyCrc(rawData)) {
            return ParsedResponse.CrcError
        }

        // Extract header
        val header = try {
            Bx5MessageHeader.deserialize(rawData)
        } catch (e: Exception) {
            return ParsedResponse.Error(
                errorType = "HEADER_PARSE",
                message = "Failed to parse header: ${e.message}",
            )
        }

        // Data without CRC (last 2 bytes)
        val dataWithoutCrc = rawData.copyOf(rawData.size - 2)

        // Response data starts after header
        if (dataWithoutCrc.size <= RESPONSE_DATA_OFFSET) {
            return ParsedResponse.Error(
                errorType = "NO_RESPONSE_DATA",
                message = "No response data after header",
            )
        }

        val responseData = dataWithoutCrc.copyOfRange(RESPONSE_DATA_OFFSET, dataWithoutCrc.size)

        // Parse status (first byte of response data)
        val status = responseData[0]
        val errorByte = if (responseData.size > 1) responseData[1] else 0
        // val reserved = if (responseData.size > 2) responseData[2] else 0

        // Check for NACK
        if (status == 0x01.toByte()) {
            val errorType = ErrorType.fromByte(errorByte)
            return ParsedResponse.Nack(errorType)
        }

        // ACK - parse specific response type based on data length
        // Response payload starts at offset 3 (after status, error, reserved)
        val payloadOffset = 3
        if (responseData.size <= payloadOffset) {
            // Simple ACK without payload
            return ParsedResponse.Ack
        }

        val payload = responseData.copyOfRange(payloadOffset, responseData.size)

        // Try to detect response type based on payload structure
        return when {
            // PingStatus: has specific fields
            isPingStatusResponse(payload) -> parsePingStatus(payload)

            // MemVolume: 8 bytes (2x 4-byte integers)
            payload.size == 8 -> parseMemVolume(payload)

            // Default: generic ACK with data
            else -> ParsedResponse.AckWithData(payload)
        }
    }

    /**
     * Check if payload looks like PingStatus response.
     * PingStatus has controller type, firmware version, screen params, etc.
     */
    private fun isPingStatusResponse(payload: ByteArray): Boolean {
        // PingStatus typically has 20+ bytes with specific structure
        // This is heuristic - may need adjustment based on actual response format
        return payload.size >= 16
    }

    /**
     * Parse PingStatus response payload.
     *
     * Structure (approximate):
     * - ControllerType (1)
     * - FirmwareVersion (4 bytes as string or bytes)
     * - ScreenParaStatus (1)
     * - Address (1)
     * - Baudrate (4 bytes LE)
     * - ScreenWidth (2 bytes LE)
     * - ScreenHeight (2 bytes LE)
     * - Color (1)
     * - CurrentBrightness (1)
     * - CurrentOnOffStatus (1)
     * - ...additional fields
     */
    private fun parsePingStatus(payload: ByteArray): ParsedResponse {
        return try {
            // Parse fields from payload
            var offset = 0

            val controllerType = payload[offset++]

            // Firmware version (assume 4 bytes)
            val firmwareBytes = payload.copyOfRange(offset, offset + 4)
            val firmwareVersion = firmwareBytes.filter { it != 0.toByte() }
                .map { (it.toInt() and 0xFF).toChar() }
                .joinToString(".")
            offset += 4

            val screenParaStatus = payload[offset++]
            val address = payload[offset++]

            // Baudrate (4 bytes LE)
            val baudrate = if (offset + 4 <= payload.size) {
                Bx5ByteUtils.readIntLE(payload, offset).also { offset += 4 }
            } else {
                0
            }

            // Screen dimensions (2 bytes each LE)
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

            // Color, brightness, on/off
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

    /**
     * Parse MemVolume response payload.
     * Structure: TotalMemVolume (4 bytes LE) + AvailableMemVolume (4 bytes LE)
     */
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
