package com.mascill.bx.protocol.command

import com.mascill.bx.protocol.BYTE_MASK

/**
 * File type on an ONBON controller.
 *
 * Each entry is the name of one protocol byte.
 *
 * @property value raw file-type byte
 */
@Suppress("MagicNumber")
internal enum class FileType(val value: Byte) {
    /** Program file written by the text flow. */
    PROGRAM(0x00),

    /** Controller configuration. */
    CONTROL_CONFIG(0x01),

    /** Scan configuration. */
    SCAN_CONFIG(0x02),

    /** Playlist. */
    PLAYING_LIST(0x03),

    /** Firmware image. */
    FIRMWARE(0x04),

    /** Font library. */
    FONT_LIBRARY(0x05),

    /** Controller log. */
    LOG_FILE(0x06),

    /** Information library. */
    INFO_LIBRARY(0x07),

    /** Vendor-specific custom file. */
    CUSTOMIZE(0x08),
    ;

    /** Type code as an unsigned int (0..255), ready to write into a FileType field. */
    val code: Int get() = value.toInt() and BYTE_MASK

    companion object {
        /** File type for a protocol byte, or null when the code is unknown. */
        fun fromCode(code: Int): FileType? = entries.find { it.code == code }
    }
}
