package com.mascill.bx.protocol.frame

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for Bx5Checksum.
 *
 * CRC-16/ARC (init=0), CRC-32 (init=0), XOR.
 * Test vectors verified against https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/Checksum.cs.
 */
class Bx5ChecksumTest {

    // ========== CRC-16/ARC Tests ==========

    /**
     * Standard CRC-16/ARC test vector.
     * Input: "123456789" (ASCII bytes)
     * Expected CRC: 0xBB3D
     *
     * A result of 0x4B37 means CRC-16/MODBUS (initial value 0xFFFF) is still in use.
     */
    @Test
    fun `crc16 should match CRC-16 ARC test vector`() {
        val testData = "123456789".toByteArray(Charsets.US_ASCII)
        assertEquals(0xBB3D, Bx5Checksum.crc16(testData))
    }

    /**
     * Empty data → initial value = 0 (CRC-16/ARC).
     * MODBUS would return 0xFFFF.
     */
    @Test
    fun `crc16 of empty array should return 0`() {
        assertEquals(0x0000, Bx5Checksum.crc16(byteArrayOf()))
    }

    @Test
    fun `crc16 of single byte 0x00`() {
        // CRC-16/ARC: init=0, table[0]=0 → result=0
        assertEquals(0x0000, Bx5Checksum.crc16(byteArrayOf(0x00)))
    }

    @Test
    fun `crc16Bytes should return little-endian bytes`() {
        val testData = "123456789".toByteArray(Charsets.US_ASCII)
        // CRC = 0xBB3D → LE = [0x3D, 0xBB]
        val crcBytes = Bx5Checksum.crc16Bytes(testData)

        assertEquals(2, crcBytes.size)
        assertEquals(0x3D.toByte(), crcBytes[0])
        assertEquals(0xBB.toByte(), crcBytes[1])
    }

    /**
     * CRC-16 of Ping body: {0x01, 0xA2, 0x00, 0x00, 0x00}
     * Computed with C# Checksum.CRC16 — deterministic check.
     */
    @Test
    fun `crc16 of Ping body should be deterministic`() {
        val body = byteArrayOf(0x01, 0xA2.toByte(), 0x00, 0x00, 0x00)
        val crc = Bx5Checksum.crc16(body)
        // Verify range and consistency
        assert(crc in 0..0xFFFF) { "CRC should be 16-bit" }
        assertEquals("CRC should be deterministic", crc, Bx5Checksum.crc16(body))
    }

    @Test
    fun `crc16 should handle binary data with special bytes`() {
        val data = byteArrayOf(
            0x01, 0xFE.toByte(), 0x02, 0x00,
            0xA5.toByte(), 0xA6.toByte(), 0x00, 0x00,
        )
        val crc1 = Bx5Checksum.crc16(data)
        val crc2 = Bx5Checksum.crc16(data)
        assertEquals("CRC should be deterministic", crc1, crc2)
    }

    /**
     * Verify CRC-16 is NOT MODBUS anymore.
     * MODBUS("123456789") = 0x4B37
     */
    @Test
    fun `crc16 should NOT be MODBUS`() {
        val testData = "123456789".toByteArray(Charsets.US_ASCII)
        val crc = Bx5Checksum.crc16(testData)
        assert(crc != 0x4B37) { "CRC is still MODBUS (0x4B37)! Should be ARC (0xBB3D)" }
    }

    // ========== CRC-32 Tests ==========

    /**
     * Empty data → initial value = 0 (CRC-32 init=0).
     */
    @Test
    fun `crc32 of empty array should return 0`() {
        assertEquals(0, Bx5Checksum.crc32(byteArrayOf()))
    }

    @Test
    fun `crc32 should be deterministic`() {
        val data = "123456789".toByteArray(Charsets.US_ASCII)
        val crc1 = Bx5Checksum.crc32(data)
        val crc2 = Bx5Checksum.crc32(data)
        assertEquals(crc1, crc2)
    }

    @Test
    fun `crc32Bytes should return 4 byte little-endian`() {
        val data = byteArrayOf(0x01, 0x02, 0x03)
        val crcBytes = Bx5Checksum.crc32Bytes(data)
        assertEquals(4, crcBytes.size)

        // Reconstruct and verify consistency
        val crc = Bx5Checksum.crc32(data)
        assertEquals((crc and 0xFF).toByte(), crcBytes[0])
        assertEquals((crc shr 8 and 0xFF).toByte(), crcBytes[1])
        assertEquals((crc shr 16 and 0xFF).toByte(), crcBytes[2])
        assertEquals((crc shr 24 and 0xFF).toByte(), crcBytes[3])
    }

    @Test
    fun `crc32 of single byte 0x00`() {
        // CRC-32 init=0, table[0]=0 → result=0
        assertEquals(0, Bx5Checksum.crc32(byteArrayOf(0x00)))
    }

    @Test
    fun `crc32 of non-zero single byte`() {
        // CRC-32 of [0x01]: table[(0 xor 1) and 0xFF] = table[1] = 1996959894
        // (0 ushr 8) xor table[1] = 0 xor 1996959894 = 1996959894
        assertEquals(1996959894, Bx5Checksum.crc32(byteArrayOf(0x01)))
    }

    // ========== XOR Checksum Tests ==========

    @Test
    fun `xorChecksum of empty array should be 0`() {
        assertEquals(0x00.toByte(), Bx5Checksum.xorChecksum(byteArrayOf()))
    }

    @Test
    fun `xorChecksum of single byte`() {
        assertEquals(0x42.toByte(), Bx5Checksum.xorChecksum(byteArrayOf(0x42)))
    }

    @Test
    fun `xorChecksum of identical bytes should be 0`() {
        assertEquals(
            0x00.toByte(),
            Bx5Checksum.xorChecksum(byteArrayOf(0xAB.toByte(), 0xAB.toByte())),
        )
    }

    @Test
    fun `xorChecksum should XOR all bytes`() {
        // 0x03 XOR 0x00 XOR 0x05 XOR 0x96 = 0x90
        val data = byteArrayOf(0x03, 0x00, 0x05, 0x96.toByte())
        val expected = (0x03 xor 0x00 xor 0x05 xor 0x96).toByte()
        assertEquals(expected, Bx5Checksum.xorChecksum(data))
    }

    /**
     * XOR matches Bx5ByteUtils.xorChecksum — both should produce same result.
     */
    @Test
    fun `xorChecksum should match Bx5ByteUtils xorChecksum`() {
        val data = byteArrayOf(0x01, 0xFE.toByte(), 0x02, 0x00, 0xA5.toByte())
        assertEquals(
            Bx5ByteUtils.xorChecksum(data),
            Bx5Checksum.xorChecksum(data),
        )
    }
}
