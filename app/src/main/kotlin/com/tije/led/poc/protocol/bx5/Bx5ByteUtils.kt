package com.tije.led.poc.protocol.bx5

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Byte stuffing dan utility functions untuk BX-5 protocol.
 *
 * ONBON BX-5 menggunakan 0xA6 sebagai escape marker:
 * - 0xA5 → 0xA6 0x02
 * - 0xA6 → 0xA6 0x01
 *
 * Escape dilakukan SETELAH CRC dihitung.
 */
@Suppress("MagicNumber")
object Bx5ByteUtils {

    private const val ESCAPE_MARKER: Byte = 0xA6.toByte()
    private const val ESCAPED_A5: Byte = 0x02       // 0xA6 0x02 → 0xA5
    private const val ESCAPED_A6: Byte = 0x01       // 0xA6 0x01 → 0xA6
    private const val ORIGINAL_A5: Byte = 0xA5.toByte()

    /**
     * Escape special bytes in data.
     * Applied AFTER CRC calculation, before serial transmission.
     */
    fun escape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        for (b in data) {
            when (b) {
                ORIGINAL_A5 -> {
                    buffer.add(ESCAPE_MARKER)
                    buffer.add(ESCAPED_A5)
                }
                ESCAPE_MARKER -> {
                    buffer.add(ESCAPE_MARKER)
                    buffer.add(ESCAPED_A6)
                }
                else -> buffer.add(b)
            }
        }
        return buffer.toByteArray()
    }

    /**
     * Unescape data received from serial.
     * Applied BEFORE CRC verification and parsing.
     */
    fun unescape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        var i = 0
        while (i < data.size) {
            if (data[i] == ESCAPE_MARKER && i + 1 < data.size) {
                when (data[i + 1]) {
                    ESCAPED_A5 -> {
                        buffer.add(ORIGINAL_A5)
                        i += 2
                    }
                    ESCAPED_A6 -> {
                        buffer.add(ESCAPE_MARKER)
                        i += 2
                    }
                    else -> {
                        // Invalid escape sequence, keep original
                        buffer.add(data[i])
                        i++
                    }
                }
            } else {
                buffer.add(data[i])
                i++
            }
        }
        return buffer.toByteArray()
    }

    /**
     * Format byte array as hex string for logging.
     * Example: "A6 02 FF 00"
     */
    fun toHexString(data: ByteArray): String =
        data.joinToString(" ") { "%02X".format(it) }

    /**
     * Parse hex string back to byte array.
     * Example: "A6 02 FF 00" → byteArrayOf(0xA6, 0x02, 0xFF, 0x00)
     */
    fun fromHexString(hex: String): ByteArray {
        return hex.split(" ")
            .filter { it.isNotBlank() }
            .map { it.toInt(16).toByte() }
            .toByteArray()
    }

    // -------------------------------------------------------------------------
    // Little-endian byte conversion utilities
    // -------------------------------------------------------------------------

    /**
     * Convert Int to 2-byte little-endian array.
     */
    fun toShortLE(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte(),
        )
    }

    /**
     * Convert Int to 4-byte little-endian array.
     */
    fun toIntLE(value: Int): ByteArray {
        return ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value)
            .array()
    }

    /**
     * Read 2-byte little-endian as unsigned Int.
     */
    fun readShortLE(data: ByteArray, offset: Int = 0): Int {
        return (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    /**
     * Read 4-byte little-endian as Int.
     */
    fun readIntLE(data: ByteArray, offset: Int = 0): Int {
        return ByteBuffer.wrap(data, offset, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
    }

    /**
     * Pad or truncate string to fixed length, fill with zeros.
     */
    fun fixedLengthString(str: String, length: Int): ByteArray {
        val bytes = str.toByteArray(Charsets.US_ASCII)
        return if (bytes.size >= length) {
            bytes.copyOf(length)
        } else {
            bytes + ByteArray(length - bytes.size) { 0 }
        }
    }
}
