package com.mascill.bx.protocol.frame

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for FrameBuilder buffer utility.
 */
class FrameBuilderTest {

    @Test
    fun `empty builder has zero size`() {
        val fb = FrameBuilder()
        assertEquals(0, fb.size)
        assertEquals(0, fb.buffer.size)
    }

    @Test
    fun `appendByte adds single byte`() {
        val fb = FrameBuilder()
        fb.appendByte(0x42)
        assertEquals(1, fb.size)
        assertEquals(0x42.toByte(), fb.buffer[0])
    }

    @Test
    fun `appendBytes adds byte array`() {
        val fb = FrameBuilder()
        fb.appendBytes(byteArrayOf(0x01, 0x02, 0x03))
        assertEquals(3, fb.size)
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0x03), fb.buffer)
    }

    @Test
    fun `appendInt 2 bytes little-endian`() {
        val fb = FrameBuilder()
        fb.appendInt(0x0305, 2) // 773 decimal
        assertEquals(2, fb.size)
        assertEquals(0x05.toByte(), fb.buffer[0]) // low byte first
        assertEquals(0x03.toByte(), fb.buffer[1]) // high byte second
    }

    @Test
    fun `appendInt 4 bytes little-endian`() {
        val fb = FrameBuilder()
        fb.appendInt(0x01020304, 4)
        assertEquals(4, fb.size)
        assertEquals(0x04.toByte(), fb.buffer[0])
        assertEquals(0x03.toByte(), fb.buffer[1])
        assertEquals(0x02.toByte(), fb.buffer[2])
        assertEquals(0x01.toByte(), fb.buffer[3])
    }

    @Test
    fun `appendInt 1 byte`() {
        val fb = FrameBuilder()
        fb.appendInt(0xFF, 1)
        assertEquals(1, fb.size)
        assertEquals(0xFF.toByte(), fb.buffer[0])
    }

    @Test
    fun `appendString exact length`() {
        val fb = FrameBuilder()
        fb.appendString("ABC", 3)
        assertEquals(3, fb.size)
        assertEquals('A'.code.toByte(), fb.buffer[0])
        assertEquals('B'.code.toByte(), fb.buffer[1])
        assertEquals('C'.code.toByte(), fb.buffer[2])
    }

    @Test
    fun `appendString pads with zeros when shorter`() {
        val fb = FrameBuilder()
        fb.appendString("AB", 5)
        assertEquals(5, fb.size)
        assertEquals('A'.code.toByte(), fb.buffer[0])
        assertEquals('B'.code.toByte(), fb.buffer[1])
        assertEquals(0x00.toByte(), fb.buffer[2])
        assertEquals(0x00.toByte(), fb.buffer[3])
        assertEquals(0x00.toByte(), fb.buffer[4])
    }

    @Test
    fun `appendString truncates when longer`() {
        val fb = FrameBuilder()
        fb.appendString("ABCDE", 3)
        assertEquals(3, fb.size)
        assertEquals('A'.code.toByte(), fb.buffer[0])
        assertEquals('B'.code.toByte(), fb.buffer[1])
        assertEquals('C'.code.toByte(), fb.buffer[2])
    }

    @Test
    fun `chained appends accumulate correctly`() {
        val fb = FrameBuilder()
        fb.appendByte(0xAA.toByte())
        fb.appendInt(0x1234, 2)
        fb.appendBytes(byteArrayOf(0xBB.toByte(), 0xCC.toByte()))
        fb.appendString("X", 2)

        assertEquals(7, fb.size)
        assertArrayEquals(
            byteArrayOf(
                0xAA.toByte(),
                0x34, 0x12,
                0xBB.toByte(), 0xCC.toByte(),
                'X'.code.toByte(), 0x00,
            ),
            fb.buffer,
        )
    }

    @Test
    fun `buffer returns new array each call`() {
        val fb = FrameBuilder()
        fb.appendByte(0x01)
        val buf1 = fb.buffer
        fb.appendByte(0x02)
        val buf2 = fb.buffer

        assertEquals(1, buf1.size)
        assertEquals(2, buf2.size)
    }
}
