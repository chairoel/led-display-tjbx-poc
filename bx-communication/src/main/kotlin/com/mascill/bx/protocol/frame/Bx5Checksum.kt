package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK

/**
 * Checksum implementations for ONBON BX-5 protocol.
 *
 * Ported from: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/Checksum.cs
 *
 * Three checksums are used:
 * - CRC-16/ARC (init = 0) for the envelope header, computed over the body
 * - CRC-32 (init = 0) for program file `P000` and for `StartWriteFile.CRC`
 * - XOR for the envelope-header integrity check
 *
 * CRC-16/ARC parameters:
 * - Polynomial: 0x8005
 * - Init: 0x0000
 * - RefIn: true, RefOut: true
 * - XorOut: 0x0000
 * - Check value for `"123456789"`: 0xBB3D
 *
 * Lookup tables are generated from the reflected polynomial. The bytes match
 * `TABLES` and `TABLES_CRC32` in `Checksum.cs`.
 */
internal object Bx5Checksum {

    /** Lookup-table length: one entry for each byte value. */
    private const val TABLE_SIZE = 256

    /** CRC-16/ARC polynomial `0x8005` in reflected form. */
    private const val CRC16_POLYNOMIAL_REFLECTED = 0xA001

    /** CRC-32 polynomial `0x04C11DB7` in reflected form. */
    private const val CRC32_POLYNOMIAL_REFLECTED = 0xEDB88320.toInt()

    /** Mask that keeps a CRC-16 result in 16 bits. */
    private const val CRC16_MASK = 0xFFFF

    /** CRC-16/ARC lookup table. */
    private val CRC16_TABLE = buildTable(CRC16_POLYNOMIAL_REFLECTED)

    /** CRC-32 lookup table. */
    private val CRC32_TABLE = buildTable(CRC32_POLYNOMIAL_REFLECTED)

    /**
     * Build a reflected CRC lookup table for [polynomial].
     *
     * Each entry is eight shift-and-XOR rounds over one byte value.
     */
    private fun buildTable(polynomial: Int): IntArray = IntArray(TABLE_SIZE) { value ->
        var crc = value
        repeat(BITS_PER_BYTE) {
            crc = if (crc and 1 != 0) (crc ushr 1) xor polynomial else crc ushr 1
        }
        crc
    }

    /**
     * CRC-16/ARC of [data], initial value 0.
     *
     * Port of `Checksum.cs` `CRC16()` and `crc_16()`.
     */
    fun crc16(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = (crc ushr BITS_PER_BYTE) xor CRC16_TABLE[(crc xor (b.toInt() and BYTE_MASK)) and BYTE_MASK]
        }
        return crc and CRC16_MASK
    }

    /**
     * CRC-16 as 2-byte little-endian array.
     */
    fun crc16Bytes(data: ByteArray): ByteArray = Bx5ByteUtils.toShortLE(crc16(data))

    /**
     * CRC-32 of [data], initial value 0.
     *
     * Port of `Checksum.cs` `CRC32()` and `crc_32()`. Used for program file `P000`
     * and for `StartWriteFile.CRC`.
     */
    fun crc32(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = (crc ushr BITS_PER_BYTE) xor CRC32_TABLE[(crc xor (b.toInt() and BYTE_MASK)) and BYTE_MASK]
        }
        return crc
    }

    /**
     * CRC-32 as 4-byte little-endian array.
     */
    fun crc32Bytes(data: ByteArray): ByteArray = Bx5ByteUtils.toIntLE(crc32(data))

    /**
     * XOR of every byte in [data].
     *
     * Port of `Checksum.cs` `XOR()`. In the envelope this is the XOR of
     * header(22) + bodyLen(2) + bodyCrc(2), 26 bytes.
     */
    fun xorChecksum(data: ByteArray): Byte {
        var result = 0
        for (b in data) {
            result = result xor (b.toInt() and BYTE_MASK)
        }
        return result.toByte()
    }
}
