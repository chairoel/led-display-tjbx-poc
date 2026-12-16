package com.mascill.bx.protocol.frame

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Byte stuffing dan utility functions untuk BX-5 protocol.
 *
 * ONBON BX-5 menggunakan 4 pola escape/unescape.
 * Ported dari
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessage.cs
 * Escape()/Unescape() dan
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs
 * ReplaceBytes().
 *
 * Escape (sebelum kirim, URUTAN PENTING!):
 *   1. 0x5B → 5B 01     ← escape 5B dulu!
 *   2. 0x5A → 5B 02     ← trailer byte
 *   3. 0xA6 → A6 01     ← escape A6 dulu!
 *   4. 0xA5 → A6 02     ← preamble byte
 *
 * Unescape (saat terima, URUTAN KEBALIKAN!):
 *   1. A6 02 → 0xA5
 *   2. A6 01 → 0xA6
 *   3. 5B 02 → 0x5A
 *   4. 5B 01 → 0x5B
 */
@Suppress("MagicNumber")
internal object Bx5ByteUtils {

    /**
     * Escape special bytes in payload before wrapping and sending.
     * Uses 4 patterns in strict order per BxMessage.cs Escape().
     */
    fun escape(data: ByteArray): ByteArray {
        var result = data
        result = replaceBytes(result, byteArrayOf(0x5B), byteArrayOf(0x5B, 0x01))
        result = replaceBytes(result, byteArrayOf(0x5A), byteArrayOf(0x5B, 0x02))
        result = replaceBytes(result, byteArrayOf(0xA6.toByte()), byteArrayOf(0xA6.toByte(), 0x01))
        result = replaceBytes(result, byteArrayOf(0xA5.toByte()), byteArrayOf(0xA6.toByte(), 0x02))
        return result
    }

    /**
     * Unescape data received from serial (reverse order).
     * Uses 4 patterns in reverse order per BxMessage.cs Unescape().
     */
    fun unescape(data: ByteArray): ByteArray {
        var result = data
        result = replaceBytes(result, byteArrayOf(0xA6.toByte(), 0x02), byteArrayOf(0xA5.toByte()))
        result = replaceBytes(result, byteArrayOf(0xA6.toByte(), 0x01), byteArrayOf(0xA6.toByte()))
        result = replaceBytes(result, byteArrayOf(0x5B, 0x02), byteArrayOf(0x5A))
        result = replaceBytes(result, byteArrayOf(0x5B, 0x01), byteArrayOf(0x5B))
        return result
    }

    /**
     * Replace all occurrences of [find] with [replacement] in [data].
     * Port dari BxUtility.ReplaceBytes + FindBytes di
     * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs.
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
    fun xorChecksum(data: ByteArray): Byte {
        var xor = 0
        for (b in data) {
            xor = xor xor (b.toInt() and 0xFF)
        }
        return (xor and 0xFF).toByte()
    }

    // -------------------------------------------------------------------------
    // Format / parse helpers
    // -------------------------------------------------------------------------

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
