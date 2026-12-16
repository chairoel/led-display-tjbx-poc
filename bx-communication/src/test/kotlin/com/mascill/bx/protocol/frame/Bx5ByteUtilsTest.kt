package com.mascill.bx.protocol.frame

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/**
 * Unit tests for Bx5ByteUtils (4-pattern escape/unescape and byte utilities).
 */
class Bx5ByteUtilsTest {

    // ========== Escape Tests (4 patterns) ==========

    @Test
    fun `escape should convert 0x5B to 5B 01`() {
        val input = byteArrayOf(0x5B)
        val expected = byteArrayOf(0x5B, 0x01)
        assertArrayEquals(expected, Bx5ByteUtils.escape(input))
    }

    @Test
    fun `escape should convert 0x5A to 5B 02`() {
        val input = byteArrayOf(0x5A)
        val expected = byteArrayOf(0x5B, 0x02)
        assertArrayEquals(expected, Bx5ByteUtils.escape(input))
    }

    @Test
    fun `escape should convert 0xA6 to A6 01`() {
        val input = byteArrayOf(0xA6.toByte())
        val expected = byteArrayOf(0xA6.toByte(), 0x01)
        assertArrayEquals(expected, Bx5ByteUtils.escape(input))
    }

    @Test
    fun `escape should convert 0xA5 to A6 02`() {
        val input = byteArrayOf(0xA5.toByte())
        val expected = byteArrayOf(0xA6.toByte(), 0x02)
        assertArrayEquals(expected, Bx5ByteUtils.escape(input))
    }

    @Test
    fun `escape should not modify non-special bytes`() {
        val input = byteArrayOf(0x00, 0x01, 0xFF.toByte(), 0x50, 0x99.toByte())
        assertArrayEquals(input.copyOf(), Bx5ByteUtils.escape(input))
    }

    @Test
    fun `escape order matters - 5B escaped before 5A`() {
        // Data: [5B 5A] → after escape 5B→5B01: [5B 01 5A] → after escape 5A→5B02: [5B 01 5B 02]
        val input = byteArrayOf(0x5B, 0x5A)
        val result = Bx5ByteUtils.escape(input)
        // 5B → 5B 01, then 5A → 5B 02
        // But wait: after 5B→5B01, the array is [5B 01 5A]
        // Then 5A→5B02 gives [5B 01 5B 02]
        // But the intermediate 5B in "5B 01" should NOT be re-escaped because
        // replaceBytes scans left-to-right without revisiting replaced output.
        // Actually: replaceBytes(result, [5A], [5B 02]) → scans [5B 01 5A]:
        //   pos 0: 5B ≠ 5A, skip
        //   pos 1: 01 ≠ 5A, skip
        //   pos 2: 5A == 5A → replace with 5B 02
        //   result = [5B 01 5B 02]
        assertArrayEquals(byteArrayOf(0x5B, 0x01, 0x5B, 0x02), result)
    }

    @Test
    fun `escape order matters - A6 escaped before A5`() {
        val input = byteArrayOf(0xA6.toByte(), 0xA5.toByte())
        val result = Bx5ByteUtils.escape(input)
        // A6 → A6 01, then A5 → A6 02
        // After A6→A601: [A6 01 A5]
        // Then A5→A602: [A6 01 A6 02]
        assertArrayEquals(
            byteArrayOf(0xA6.toByte(), 0x01, 0xA6.toByte(), 0x02),
            result,
        )
    }

    @Test
    fun `escape all four special bytes together`() {
        val input = byteArrayOf(0x5B, 0x5A, 0xA6.toByte(), 0xA5.toByte())
        val result = Bx5ByteUtils.escape(input)
        // After step 1 (5B→5B01): [5B 01 5A A6 A5]
        // After step 2 (5A→5B02): [5B 01 5B 02 A6 A5]
        // After step 3 (A6→A601): [5B 01 5B 02 A6 01 A5]
        // After step 4 (A5→A602): [5B 01 5B 02 A6 01 A6 02]
        val expected = byteArrayOf(
            0x5B, 0x01,            // was 0x5B
            0x5B, 0x02,            // was 0x5A
            0xA6.toByte(), 0x01,   // was 0xA6
            0xA6.toByte(), 0x02,   // was 0xA5
        )
        assertArrayEquals(expected, result)
    }

    // ========== Unescape Tests (4 patterns, reverse order) ==========

    @Test
    fun `unescape A6 02 to 0xA5`() {
        val input = byteArrayOf(0xA6.toByte(), 0x02)
        assertArrayEquals(byteArrayOf(0xA5.toByte()), Bx5ByteUtils.unescape(input))
    }

    @Test
    fun `unescape A6 01 to 0xA6`() {
        val input = byteArrayOf(0xA6.toByte(), 0x01)
        assertArrayEquals(byteArrayOf(0xA6.toByte()), Bx5ByteUtils.unescape(input))
    }

    @Test
    fun `unescape 5B 02 to 0x5A`() {
        val input = byteArrayOf(0x5B, 0x02)
        assertArrayEquals(byteArrayOf(0x5A), Bx5ByteUtils.unescape(input))
    }

    @Test
    fun `unescape 5B 01 to 0x5B`() {
        val input = byteArrayOf(0x5B, 0x01)
        assertArrayEquals(byteArrayOf(0x5B), Bx5ByteUtils.unescape(input))
    }

    // ========== Round-trip Tests ==========

    @Test
    fun `roundtrip unescape(escape(data)) should equal original data`() {
        val testCases = listOf(
            byteArrayOf(),
            byteArrayOf(0x00),
            byteArrayOf(0xA5.toByte()),
            byteArrayOf(0xA6.toByte()),
            byteArrayOf(0x5A),
            byteArrayOf(0x5B),
            byteArrayOf(0xA5.toByte(), 0xA6.toByte(), 0x5A, 0x5B),
            byteArrayOf(0x5B, 0x5A, 0xA6.toByte(), 0xA5.toByte()),
            byteArrayOf(0x01, 0xA5.toByte(), 0x02, 0xA6.toByte(), 0x5A, 0x5B, 0x03),
            byteArrayOf(0xA5.toByte(), 0xA5.toByte(), 0x5A, 0x5A, 0xA6.toByte(), 0x5B),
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

    @Test
    fun `roundtrip should work with random data`() {
        val random = Random(12345)

        repeat(100) {
            val size = random.nextInt(256) + 1
            val original = ByteArray(size) { random.nextInt(256).toByte() }

            val escaped = Bx5ByteUtils.escape(original)
            val roundTrip = Bx5ByteUtils.unescape(escaped)

            assertArrayEquals("Round-trip failed for iteration $it", original, roundTrip)
        }
    }

    @Test
    fun `escape should increase size for data with all four special bytes`() {
        // 4 special bytes → 8 bytes after escape
        val input = byteArrayOf(0x5B, 0x5A, 0xA5.toByte(), 0xA6.toByte())
        val result = Bx5ByteUtils.escape(input)
        assertEquals(8, result.size)
    }

    @Test
    fun `escaped data should not contain raw special bytes`() {
        // After escape, the payload should not contain raw 0xA5 or 0x5A
        // (these are preamble/trailer markers and would corrupt the frame)
        val random = Random(99999)
        repeat(50) {
            val original = ByteArray(64) { random.nextInt(256).toByte() }
            val escaped = Bx5ByteUtils.escape(original)

            for (i in escaped.indices) {
                val b = escaped[i].toInt() and 0xFF
                if (b == 0xA5) {
                    // A5 must only appear as part of escape sequence A6 02
                    // → it should not appear standalone
                    org.junit.Assert.fail("Raw 0xA5 found at index $i in escaped data")
                }
                if (b == 0x5A) {
                    org.junit.Assert.fail("Raw 0x5A found at index $i in escaped data")
                }
            }
        }
    }

    // ========== XOR Checksum Tests ==========

    @Test
    fun `xorChecksum of empty array should be 0`() {
        assertEquals(0x00.toByte(), Bx5ByteUtils.xorChecksum(byteArrayOf()))
    }

    @Test
    fun `xorChecksum of single byte should return that byte`() {
        assertEquals(0x42.toByte(), Bx5ByteUtils.xorChecksum(byteArrayOf(0x42)))
    }

    @Test
    fun `xorChecksum of identical bytes should be 0`() {
        assertEquals(0x00.toByte(), Bx5ByteUtils.xorChecksum(byteArrayOf(0xAB.toByte(), 0xAB.toByte())))
    }

    @Test
    fun `xorChecksum should XOR all bytes`() {
        val data = byteArrayOf(0x01, 0x02, 0x03)
        // 0x01 XOR 0x02 = 0x03, 0x03 XOR 0x03 = 0x00
        assertEquals(0x00.toByte(), Bx5ByteUtils.xorChecksum(data))
    }

    // ========== replaceBytes Tests ==========

    @Test
    fun `replaceBytes should replace single byte pattern`() {
        val data = byteArrayOf(0x01, 0xAA.toByte(), 0x02, 0xAA.toByte(), 0x03)
        val result = Bx5ByteUtils.replaceBytes(
            data,
            byteArrayOf(0xAA.toByte()),
            byteArrayOf(0xBB.toByte(), 0xCC.toByte()),
        )
        assertArrayEquals(
            byteArrayOf(0x01, 0xBB.toByte(), 0xCC.toByte(), 0x02, 0xBB.toByte(), 0xCC.toByte(), 0x03),
            result,
        )
    }

    @Test
    fun `replaceBytes should replace multi-byte pattern`() {
        val data = byteArrayOf(0xA6.toByte(), 0x02, 0x00, 0xA6.toByte(), 0x02)
        val result = Bx5ByteUtils.replaceBytes(
            data,
            byteArrayOf(0xA6.toByte(), 0x02),
            byteArrayOf(0xA5.toByte()),
        )
        assertArrayEquals(byteArrayOf(0xA5.toByte(), 0x00, 0xA5.toByte()), result)
    }

    @Test
    fun `replaceBytes with no match should return original`() {
        val data = byteArrayOf(0x01, 0x02, 0x03)
        val result = Bx5ByteUtils.replaceBytes(data, byteArrayOf(0xFF.toByte()), byteArrayOf(0x00))
        assertArrayEquals(data, result)
    }

    // ========== Hex String Tests ==========

    @Test
    fun `toHexString should format bytes with spaces`() {
        val input = byteArrayOf(0x01, 0xFE.toByte(), 0x00, 0xFF.toByte())
        assertEquals("01 FE 00 FF", Bx5ByteUtils.toHexString(input))
    }

    @Test
    fun `fromHexString should parse hex string`() {
        val expected = byteArrayOf(0x01, 0xFE.toByte(), 0x00, 0xFF.toByte())
        assertArrayEquals(expected, Bx5ByteUtils.fromHexString("01 FE 00 FF"))
    }

    // ========== Little-Endian Conversion Tests ==========

    @Test
    fun `toShortLE should convert correctly`() {
        val result = Bx5ByteUtils.toShortLE(0x1234)
        assertEquals(0x34.toByte(), result[0])
        assertEquals(0x12.toByte(), result[1])
    }

    @Test
    fun `toIntLE should convert correctly`() {
        val result = Bx5ByteUtils.toIntLE(0x12345678)
        assertEquals(0x78.toByte(), result[0])
        assertEquals(0x56.toByte(), result[1])
        assertEquals(0x34.toByte(), result[2])
        assertEquals(0x12.toByte(), result[3])
    }

    @Test
    fun `readShortLE should read correctly`() {
        assertEquals(0x1234, Bx5ByteUtils.readShortLE(byteArrayOf(0x34, 0x12)))
    }

    @Test
    fun `readIntLE should read correctly`() {
        assertEquals(0x12345678, Bx5ByteUtils.readIntLE(byteArrayOf(0x78, 0x56, 0x34, 0x12)))
    }

    // ========== Fixed Length String Tests ==========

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

    @Test
    fun `fixedLengthString should truncate long strings`() {
        val result = Bx5ByteUtils.fixedLengthString("ABCDEFGHIJ", 5)
        assertEquals(5, result.size)
        assertEquals('A'.code.toByte(), result[0])
        assertEquals('E'.code.toByte(), result[4])
    }
}
