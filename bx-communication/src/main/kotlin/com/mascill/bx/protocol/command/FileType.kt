package com.mascill.bx.protocol.command

import com.mascill.bx.protocol.BYTE_MASK

/**
 * File types on ONBON controller.
 * Tabel kode protokol: tiap entri adalah nama untuk satu nilai byte.
 */
@Suppress("MagicNumber")
internal enum class FileType(val value: Byte) {
    PROGRAM(0x00),
    CONTROL_CONFIG(0x01),
    SCAN_CONFIG(0x02),
    PLAYING_LIST(0x03),
    FIRMWARE(0x04),
    FONT_LIBRARY(0x05),
    LOG_FILE(0x06),
    INFO_LIBRARY(0x07),
    CUSTOMIZE(0x08),
    ;

    /** Kode tipe sebagai Int tak bertanda (0..255), siap ditulis ke field FileType. */
    val code: Int get() = value.toInt() and BYTE_MASK

    companion object {
        /** Tipe file untuk kode byte di protokol, atau null bila kode tidak dikenal. */
        fun fromCode(code: Int): FileType? = entries.find { it.code == code }
    }
}
