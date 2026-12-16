package com.mascill.bx.protocol.response

import com.mascill.bx.protocol.BYTE_MASK

/**
 * ONBON controller error.
 *
 * Values match the C# `Response.ErrorTypes` enum. Each entry names one protocol
 * error code. Code 0 means success and is not in this enum.
 *
 * @property code protocol error code from the body prefix
 * @property description short English description of [code]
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
        @Deprecated("Use fromCode(Int)", ReplaceWith("fromCode(value.toInt() and BYTE_MASK)", "com.mascill.bx.protocol.BYTE_MASK"))
        fun fromByte(value: Byte): ErrorType = fromCode(value.toInt() and BYTE_MASK)
    }
}
