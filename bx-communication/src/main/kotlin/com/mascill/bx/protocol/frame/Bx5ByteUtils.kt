package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.PREAMBLE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.SIZE_INT32
import com.mascill.bx.protocol.TRAILER_BYTE
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Byte stuffing and small binary helpers for the BX-5 protocol.
 *
 * ONBON BX-5 uses four escape and unescape patterns.
 * Ported from
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessage.cs
 * `Escape()` / `Unescape()` and
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs
 * `ReplaceBytes()`.
 *
 * Escape, before send. Order matters:
 *   1. 0x5B → 5B 01     escape 5B first
 *   2. 0x5A → 5B 02     trailer byte
 *   3. 0xA6 → A6 01     escape A6 first
 *   4. 0xA5 → A6 02     preamble byte
 *
 * Unescape, on receive. Reverse order:
 *   1. A6 02 → 0xA5
 *   2. A6 01 → 0xA6
 *   3. 5B 02 → 0x5A
 *   4. 5B 01 → 0x5B
 */
internal object Bx5ByteUtils {

    /** Escape prefix for [TRAILER_BYTE] and for this prefix byte itself. */
    private const val ESCAPE_TRAILER_PREFIX: Byte = 0x5B

    /** Escape prefix for [PREAMBLE_BYTE] and for this prefix byte itself. */
    private const val ESCAPE_PREAMBLE_PREFIX: Byte = 0xA6.toByte()

    /** Second byte of an escape pair: the prefix byte itself. */
    private const val ESCAPE_CODE_SELF: Byte = 0x01

    /** Second byte of an escape pair: the trailer byte or the preamble byte. */
    private const val ESCAPE_CODE_SPECIAL: Byte = 0x02

    /**
     * Escape special bytes in payload before wrapping and sending.
     * Uses 4 patterns in strict order per BxMessage.cs Escape().
     */
    fun escape(data: ByteArray): ByteArray {
        var result = data
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_TRAILER_PREFIX),
            byteArrayOf(ESCAPE_TRAILER_PREFIX, ESCAPE_CODE_SELF),
        )
        result = replaceBytes(
            result,
            byteArrayOf(TRAILER_BYTE),
            byteArrayOf(ESCAPE_TRAILER_PREFIX, ESCAPE_CODE_SPECIAL),
        )
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX),
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX, ESCAPE_CODE_SELF),
        )
        result = replaceBytes(
            result,
            byteArrayOf(PREAMBLE_BYTE),
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX, ESCAPE_CODE_SPECIAL),
        )
        return result
    }

    /**
     * Unescape data received from serial (reverse order).
     * Uses 4 patterns in reverse order per BxMessage.cs Unescape().
     */
    fun unescape(data: ByteArray): ByteArray {
        var result = data
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX, ESCAPE_CODE_SPECIAL),
            byteArrayOf(PREAMBLE_BYTE),
        )
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX, ESCAPE_CODE_SELF),
            byteArrayOf(ESCAPE_PREAMBLE_PREFIX),
        )
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_TRAILER_PREFIX, ESCAPE_CODE_SPECIAL),
            byteArrayOf(TRAILER_BYTE),
        )
        result = replaceBytes(
            result,
            byteArrayOf(ESCAPE_TRAILER_PREFIX, ESCAPE_CODE_SELF),
            byteArrayOf(ESCAPE_TRAILER_PREFIX),
        )
        return result
    }

    /**
     * Replace every occurrence of [find] with [replacement] in [data].
     *
     * Port of `BxUtility.ReplaceBytes` and `FindBytes` in
     * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs.
     * Returns [data] unchanged when [find] is empty or longer than [data].
     */
    internal fun replaceBytes(data: ByteArray, find: ByteArray, replacement: ByteArray): ByteArray {
        if (find.isEmpty() || data.size < find.size) return data

        val result = mutableListOf<Byte>()
        var i = 0
        while (i < data.size) {
            if (i + find.size <= data.size && matchesAt(data, i, find)) {
                result.addAll(replacement.toList())
                i += find.size
            } else {
                result.add(data[i])
                i++
            }
        }
        return result.toByteArray()
    }

    /** True when [pattern] matches [data] starting at [offset]. */
    private fun matchesAt(data: ByteArray, offset: Int, pattern: ByteArray): Boolean {
        for (j in pattern.indices) {
            if (data[offset + j] != pattern[j]) return false
        }
        return true
    }

    // -------------------------------------------------------------------------
    // Checksum utilities
    // -------------------------------------------------------------------------

    /**
     * XOR checksum: XOR all bytes in data.
     * Used in BxMessage envelope (XOR of header + bodyLen + bodyCrc).
     */
    fun xorChecksum(data: ByteArray): Byte = Bx5Checksum.xorChecksum(data)

    // -------------------------------------------------------------------------
    // Format / parse helpers
    // -------------------------------------------------------------------------

    /** Radix used by [fromHexString]. */
    private const val HEX_RADIX = 16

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
            .map { it.toInt(HEX_RADIX).toByte() }
            .toByteArray()
    }

    // -------------------------------------------------------------------------
    // Little-endian byte conversion utilities
    // -------------------------------------------------------------------------

    /**
     * Convert Int to 2-byte little-endian array.
     */
    fun toShortLE(value: Int): ByteArray {
        return ByteArray(SIZE_INT16) { i -> (value shr (i * BITS_PER_BYTE) and BYTE_MASK).toByte() }
    }

    /**
     * Convert Int to 4-byte little-endian array.
     */
    fun toIntLE(value: Int): ByteArray {
        return ByteBuffer.allocate(SIZE_INT32)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value)
            .array()
    }

    /**
     * Read 2-byte little-endian as unsigned Int.
     */
    fun readShortLE(data: ByteArray, offset: Int = 0): Int {
        return (data[offset].toInt() and BYTE_MASK) or
            ((data[offset + 1].toInt() and BYTE_MASK) shl BITS_PER_BYTE)
    }

    /**
     * Read 4-byte little-endian as Int.
     */
    fun readIntLE(data: ByteArray, offset: Int = 0): Int {
        return ByteBuffer.wrap(data, offset, SIZE_INT32)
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
