package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Bx5Checksum (CRC-16/MODBUS).
 */
class Bx5ChecksumTest {

    /**
     * Standard CRC-16/MODBUS test vector.
     * Input: "123456789" (ASCII bytes)
     * Expected CRC: 0x4B37
     */
    @Test
    fun `crc16 should match standard test vector`() {
        val testData = "123456789".toByteArray()
        val expectedCrc = 0x4B37

        val actualCrc = Bx5Checksum.crc16(testData)

        assertEquals(
            "CRC-16/MODBUS test vector mismatch",
            expectedCrc,
            actualCrc,
        )
    }

    /**
     * Empty data should return initial CRC value (0xFFFF).
     */
    @Test
    fun `crc16 of empty array should return 0xFFFF`() {
        val emptyData = byteArrayOf()
        val expectedCrc = 0xFFFF

        val actualCrc = Bx5Checksum.crc16(emptyData)

        assertEquals(expectedCrc, actualCrc)
    }

    /**
     * Single byte test.
     */
    @Test
    fun `crc16 of single byte 0x00`() {
        val data = byteArrayOf(0x00)

        // CRC-16/MODBUS of 0x00 should be 0x40BF
        val actualCrc = Bx5Checksum.crc16(data)

        assertEquals(0x40BF, actualCrc)
    }

    /**
     * Test crc16Bytes returns correct little-endian format.
     */
    @Test
    fun `crc16Bytes should return little-endian bytes`() {
        val testData = "123456789".toByteArray()
        // CRC = 0x4B37 → little-endian = [0x37, 0x4B]

        val crcBytes = Bx5Checksum.crc16Bytes(testData)

        assertEquals(2, crcBytes.size)
        assertEquals(0x37.toByte(), crcBytes[0])
        assertEquals(0x4B.toByte(), crcBytes[1])
    }

    /**
     * Test CRC verification on valid data.
     */
    @Test
    fun `verifyCrc should return true for valid data with CRC`() {
        val testData = "123456789".toByteArray()
        val crcBytes = Bx5Checksum.crc16Bytes(testData)
        val dataWithCrc = testData + crcBytes

        assertTrue("CRC verification should pass", Bx5Checksum.verifyCrc(dataWithCrc))
    }

    /**
     * Test CRC verification on corrupted data.
     */
    @Test
    fun `verifyCrc should return false for corrupted data`() {
        val testData = "123456789".toByteArray()
        val crcBytes = Bx5Checksum.crc16Bytes(testData)
        val dataWithCrc = testData + crcBytes

        // Corrupt one byte
        val corruptedData = dataWithCrc.copyOf()
        corruptedData[0] = (corruptedData[0] + 1).toByte()

        assertFalse("CRC verification should fail for corrupted data", Bx5Checksum.verifyCrc(corruptedData))
    }

    /**
     * Test CRC verification with data too short.
     */
    @Test
    fun `verifyCrc should return false for data shorter than 2 bytes`() {
        assertFalse(Bx5Checksum.verifyCrc(byteArrayOf()))
        assertFalse(Bx5Checksum.verifyCrc(byteArrayOf(0x00)))
    }

    /**
     * Test with binary data containing special values.
     */
    @Test
    fun `crc16 should handle binary data with special bytes`() {
        // Data containing escape sequences 0xA5 and 0xA6
        val data = byteArrayOf(
            0x01, 0xFE.toByte(), 0x02, 0x00,
            0xA5.toByte(), 0xA6.toByte(), 0x00, 0x00,
        )

        // Just verify it doesn't throw and returns consistent value
        val crc1 = Bx5Checksum.crc16(data)
        val crc2 = Bx5Checksum.crc16(data)

        assertEquals("CRC should be deterministic", crc1, crc2)
    }
}
