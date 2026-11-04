package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/**
 * Unit tests for Bx5ByteUtils (escape/unescape and byte utilities).
 */
class Bx5ByteUtilsTest {

    // ========== Escape/Unescape Tests ==========

    /**
     * Escape should convert 0xA5 to 0xA6 0x02.
     */
    @Test
    fun `escape should convert 0xA5 to 0xA6 0x02`() {
        val input = byteArrayOf(0xA5.toByte())
        val expected = byteArrayOf(0xA6.toByte(), 0x02)

        val result = Bx5ByteUtils.escape(input)

        assertArrayEquals(expected, result)
    }

    /**
     * Escape should convert 0xA6 to 0xA6 0x01.
     */
    @Test
    fun `escape should convert 0xA6 to 0xA6 0x01`() {
        val input = byteArrayOf(0xA6.toByte())
        val expected = byteArrayOf(0xA6.toByte(), 0x01)

        val result = Bx5ByteUtils.escape(input)

        assertArrayEquals(expected, result)
    }

    /**
     * Escape should leave other bytes unchanged.
     */
    @Test
    fun `escape should not modify other bytes`() {
        val input = byteArrayOf(0x00, 0x01, 0xFF.toByte(), 0x50)
        val expected = input.copyOf()

        val result = Bx5ByteUtils.escape(input)

        assertArrayEquals(expected, result)
    }

    /**
     * Unescape should convert 0xA6 0x02 back to 0xA5.
     */
    @Test
    fun `unescape should convert 0xA6 0x02 to 0xA5`() {
        val input = byteArrayOf(0xA6.toByte(), 0x02)
        val expected = byteArrayOf(0xA5.toByte())

        val result = Bx5ByteUtils.unescape(input)

        assertArrayEquals(expected, result)
    }

    /**
     * Unescape should convert 0xA6 0x01 back to 0xA6.
     */
    @Test
    fun `unescape should convert 0xA6 0x01 to 0xA6`() {
        val input = byteArrayOf(0xA6.toByte(), 0x01)
        val expected = byteArrayOf(0xA6.toByte())

        val result = Bx5ByteUtils.unescape(input)

        assertArrayEquals(expected, result)
    }

    /**
     * Round-trip: unescape(escape(data)) == data.
     */
    @Test
    fun `roundtrip unescape(escape(data)) should equal original data`() {
        val testCases = listOf(
            byteArrayOf(),
            byteArrayOf(0x00),
            byteArrayOf(0xA5.toByte()),
            byteArrayOf(0xA6.toByte()),
            byteArrayOf(0xA5.toByte(), 0xA6.toByte()),
            byteArrayOf(0x01, 0xA5.toByte(), 0x02, 0xA6.toByte(), 0x03),
            byteArrayOf(0xA6.toByte(), 0xA6.toByte(), 0xA5.toByte(), 0xA5.toByte()),
        )

        for (original in testCases) {
            val escaped = Bx5ByteUtils.escape(original)
            val roundTrip = Bx5ByteUtils.unescape(escaped)

            assertArrayEquals(
                "Round-trip failed for ${Bx5ByteUtils.toHexString(original)}",
                original,
                roundTrip,
            )
        }
    }

    /**
     * Round-trip with random data.
     */
    @Test
    fun `roundtrip should work with random data`() {
        val random = Random(12345)  // Fixed seed for reproducibility

        repeat(100) {
            val size = random.nextInt(256) + 1
            val original = ByteArray(size) { random.nextInt(256).toByte() }

            val escaped = Bx5ByteUtils.escape(original)
            val roundTrip = Bx5ByteUtils.unescape(escaped)

            assertArrayEquals("Round-trip failed for random data iteration $it", original, roundTrip)
        }
    }

    /**
     * Escape should increase size for data containing special bytes.
     */
    @Test
    fun `escape should increase size appropriately`() {
        // 2 special bytes → 4 bytes after escape
        val input = byteArrayOf(0xA5.toByte(), 0xA6.toByte())
        val result = Bx5ByteUtils.escape(input)

        assertEquals(4, result.size)
    }

    // ========== Hex String Tests ==========

    /**
     * toHexString should format bytes correctly.
     */
    @Test
    fun `toHexString should format bytes with spaces`() {
        val input = byteArrayOf(0x01, 0xFE.toByte(), 0x00, 0xFF.toByte())
        val expected = "01 FE 00 FF"

        val result = Bx5ByteUtils.toHexString(input)

        assertEquals(expected, result)
    }

    /**
     * fromHexString should parse hex string correctly.
     */
    @Test
    fun `fromHexString should parse hex string`() {
        val input = "01 FE 00 FF"
        val expected = byteArrayOf(0x01, 0xFE.toByte(), 0x00, 0xFF.toByte())

        val result = Bx5ByteUtils.fromHexString(input)

        assertArrayEquals(expected, result)
    }

    // ========== Little-Endian Conversion Tests ==========

    /**
     * toShortLE should convert to little-endian.
     */
    @Test
    fun `toShortLE should convert correctly`() {
        // 0x1234 → [0x34, 0x12]
        val result = Bx5ByteUtils.toShortLE(0x1234)

        assertEquals(2, result.size)
        assertEquals(0x34.toByte(), result[0])
        assertEquals(0x12.toByte(), result[1])
    }

    /**
     * toIntLE should convert to little-endian.
     */
    @Test
    fun `toIntLE should convert correctly`() {
        // 0x12345678 → [0x78, 0x56, 0x34, 0x12]
        val result = Bx5ByteUtils.toIntLE(0x12345678)

        assertEquals(4, result.size)
        assertEquals(0x78.toByte(), result[0])
        assertEquals(0x56.toByte(), result[1])
        assertEquals(0x34.toByte(), result[2])
        assertEquals(0x12.toByte(), result[3])
    }

    /**
     * readShortLE should read little-endian value.
     */
    @Test
    fun `readShortLE should read correctly`() {
        val data = byteArrayOf(0x34, 0x12)
        val expected = 0x1234

        val result = Bx5ByteUtils.readShortLE(data)

        assertEquals(expected, result)
    }

    /**
     * readIntLE should read little-endian value.
     */
    @Test
    fun `readIntLE should read correctly`() {
        val data = byteArrayOf(0x78, 0x56, 0x34, 0x12)
        val expected = 0x12345678

        val result = Bx5ByteUtils.readIntLE(data)

        assertEquals(expected, result)
    }

    // ========== Fixed Length String Tests ==========

    /**
     * fixedLengthString should pad short strings.
     */
    @Test
    fun `fixedLengthString should pad short strings with zeros`() {
        val result = Bx5ByteUtils.fixedLengthString("ABC", 8)

        assertEquals(8, result.size)
        assertEquals('A'.code.toByte(), result[0])
        assertEquals('B'.code.toByte(), result[1])
        assertEquals('C'.code.toByte(), result[2])
        assertEquals(0.toByte(), result[3])
        assertEquals(0.toByte(), result[7])
    }

    /**
     * fixedLengthString should truncate long strings.
     */
    @Test
    fun `fixedLengthString should truncate long strings`() {
        val result = Bx5ByteUtils.fixedLengthString("ABCDEFGHIJ", 5)

        assertEquals(5, result.size)
        assertEquals('A'.code.toByte(), result[0])
        assertEquals('E'.code.toByte(), result[4])
    }
}
