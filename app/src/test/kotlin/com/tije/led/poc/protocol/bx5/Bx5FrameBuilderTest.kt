package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Bx5FrameBuilder.
 */
class Bx5FrameBuilderTest {

    @Test
    fun `buildFrame should produce valid frame structure`() {
        val builder = Bx5FrameBuilder.createDefault(controllerAddress = 1)

        // Build a simple ping command frame
        val pingBody = Bx5Commands.buildPing()
        val frame = builder.buildFrame(pingBody)

        // Frame should not be empty
        assertTrue("Frame should not be empty", frame.isNotEmpty())

        // Frame should be properly escaped (may contain 0xA6 sequences)
        // Unescape and verify structure
        val unescaped = Bx5ByteUtils.unescape(frame)

        // Unescaped frame should be: header (15 bytes) + body (5 bytes) + CRC (2 bytes)
        // Total = 22 bytes minimum
        assertTrue("Unescaped frame should be at least 22 bytes", unescaped.size >= 22)

        // Verify CRC is valid
        assertTrue("CRC should be valid", Bx5Checksum.verifyCrc(unescaped))
    }

    @Test
    fun `buildFrame should increment message sequence`() {
        val builder = Bx5FrameBuilder.createDefault()

        assertEquals(0, builder.currentSequence())

        // Build first frame
        builder.buildFrame(byteArrayOf(0x00))
        assertEquals(1, builder.currentSequence())

        // Build second frame
        builder.buildFrame(byteArrayOf(0x00))
        assertEquals(2, builder.currentSequence())
    }

    @Test
    fun `resetSequence should reset to zero`() {
        val builder = Bx5FrameBuilder.createDefault()

        builder.buildFrame(byteArrayOf(0x00))
        builder.buildFrame(byteArrayOf(0x00))
        assertEquals(2, builder.currentSequence())

        builder.resetSequence()
        assertEquals(0, builder.currentSequence())
    }

    @Test
    fun `buildFrame with different controller addresses`() {
        val builder1 = Bx5FrameBuilder.createDefault(controllerAddress = 1)
        val builder2 = Bx5FrameBuilder.createDefault(controllerAddress = 2)

        val frame1 = builder1.buildFrame(byteArrayOf(0x00))
        val frame2 = builder2.buildFrame(byteArrayOf(0x00))

        // Frames should be different (different destination address)
        val unescaped1 = Bx5ByteUtils.unescape(frame1)
        val unescaped2 = Bx5ByteUtils.unescape(frame2)

        // First byte is destination address
        assertEquals(0x01.toByte(), unescaped1[0])
        assertEquals(0x02.toByte(), unescaped2[0])
    }

    @Test
    fun `buildFrame should include command body`() {
        val builder = Bx5FrameBuilder.createDefault()

        // Create a frame with specific body
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val frame = builder.buildFrame(body)

        val unescaped = Bx5ByteUtils.unescape(frame)

        // Body should be at offset 15 (after header)
        val headerSize = Bx5MessageHeader.BASE_HEADER_SIZE
        for (i in body.indices) {
            assertEquals(
                "Body byte $i should match",
                body[i],
                unescaped[headerSize + i],
            )
        }
    }

    @Test
    fun `isCompleteFrame accepts a crc-valid frame and rejects a truncated one`() {
        val frame = Bx5FrameBuilder.createDefault().buildFrame(Bx5Commands.buildPing())

        assertTrue(Bx5ResponseParser.isCompleteFrame(frame))
        assertFalse(Bx5ResponseParser.isCompleteFrame(frame.copyOf(frame.size / 2)))
    }
}
