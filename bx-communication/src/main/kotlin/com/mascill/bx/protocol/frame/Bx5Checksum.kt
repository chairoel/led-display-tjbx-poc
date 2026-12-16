package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK

/**
 * Checksum implementations for ONBON BX-5 protocol.
 *
 * Ported from: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/Checksum.cs
 *
 * Three checksums dipakai:
 * - CRC-16/ARC (init=0) → envelope header, CRC atas body
 * - CRC-32 (init=0) → program file P000, StartWriteFile.CRC
 * - XOR → envelope header integrity check
 *
 * CRC-16/ARC parameters:
 * - Polynomial: 0x8005
 * - Init: 0x0000
 * - RefIn: true, RefOut: true
 * - XorOut: 0x0000
 * - Check "123456789" → 0xBB3D
 *
 * Tabel lookup dibangkitkan dari polinomial refleksi, hasilnya identik dengan
 * tabel `TABLES` dan `TABLES_CRC32` di Checksum.cs.
 */
internal object Bx5Checksum {

    /** Jumlah entri tabel lookup: satu per nilai byte. */
    private const val TABLE_SIZE = 256

    /** Polinomial CRC-16/ARC 0x8005 dalam bentuk refleksi. */
    private const val CRC16_POLYNOMIAL_REFLECTED = 0xA001

    /** Polinomial CRC-32 0x04C11DB7 dalam bentuk refleksi. */
    private const val CRC32_POLYNOMIAL_REFLECTED = 0xEDB88320.toInt()

    /** Topeng hasil CRC-16 (16 bit). */
    private const val CRC16_MASK = 0xFFFF

    private val CRC16_TABLE = buildTable(CRC16_POLYNOMIAL_REFLECTED)
    private val CRC32_TABLE = buildTable(CRC32_POLYNOMIAL_REFLECTED)

    /** Tabel CRC refleksi: tiap entri adalah 8 putaran geser-dan-XOR atas nilai byte. */
    private fun buildTable(polynomial: Int): IntArray = IntArray(TABLE_SIZE) { value ->
        var crc = value
        repeat(BITS_PER_BYTE) {
            crc = if (crc and 1 != 0) (crc ushr 1) xor polynomial else crc ushr 1
        }
        crc
    }

    /**
     * CRC-16/ARC checksum (initial = 0).
     * Port dari Checksum.cs CRC16() + crc_16().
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
     * CRC-32 checksum (initial = 0).
     * Port dari Checksum.cs CRC32() + crc_32().
     * Dipakai untuk program file P000 dan StartWriteFile.CRC.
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
     * XOR checksum: XOR all bytes.
     * Port dari Checksum.cs XOR().
     * Dipakai di envelope: XOR atas header(22) + bodyLen(2) + bodyCrc(2) = 26 byte.
     */
    fun xorChecksum(data: ByteArray): Byte {
        var result = 0
        for (b in data) {
            result = result xor (b.toInt() and BYTE_MASK)
        }
        return result.toByte()
    }
}
