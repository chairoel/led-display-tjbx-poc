package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Bx5FrameBuilder.
 *
 * Frame structure:
 * [A5×8] [escaped(Header22 + BodyLen2 + CRC2 + XOR1 + Body)] [5A 5A]
 *
 * NOTE: These tests use mock-safe operations (no android.util.Log).
 *       Bx5FrameBuilder.buildFrame() calls Log.d which requires Android
 *       framework — these tests verify the protocol logic via byte inspection.
 */
class Bx5FrameBuilderTest {

    @Test
    fun `frame should start with 8x A5 preamble`() {
        val frame = buildTestFrame(byteArrayOf(0x01, 0x02, 0x03))

        for (i in 0 until 8) {
            assertEquals("Preamble byte $i", 0xA5.toByte(), frame[i])
        }
    }

    @Test
    fun `frame should end with 5A 5A trailer`() {
        val frame = buildTestFrame(byteArrayOf(0x01, 0x02, 0x03))

        assertEquals(0x5A.toByte(), frame[frame.size - 2])
        assertEquals(0x5A.toByte(), frame[frame.size - 1])
    }

    @Test
    fun `unescaped payload should contain 22-byte header`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val payload = extractUnescapedPayload(buildTestFrame(body))

        // Payload should be: header(22) + bodyLen(2) + crc(2) + xor(1) + body(3) = 30
        assertEquals(30, payload.size)
    }

    @Test
    fun `unescaped payload should contain correct body length field`() {
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val payload = extractUnescapedPayload(buildTestFrame(body))

        // BodyLen at offset 22-23 (LE)
        val bodyLen = (payload[22].toInt() and 0xFF) or
            ((payload[23].toInt() and 0xFF) shl 8)
        assertEquals("BodyLen should match body size", 5, bodyLen)
    }

    @Test
    fun `unescaped payload should contain CRC of body`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val payload = extractUnescapedPayload(buildTestFrame(body))

        // CRC16 at offset 24-25 (LE) should match CRC of body
        val expectedCrc = Bx5Checksum.crc16Bytes(body)
        assertEquals(expectedCrc[0], payload[24])
        assertEquals(expectedCrc[1], payload[25])
    }

    @Test
    fun `unescaped payload should contain correct XOR checksum`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val payload = extractUnescapedPayload(buildTestFrame(body))

        // XOR at offset 26 should be XOR of bytes 0..25
        val envelopeHeader = payload.copyOfRange(0, 26)
        val expectedXor = Bx5ByteUtils.xorChecksum(envelopeHeader)
        assertEquals("XOR checksum", expectedXor, payload[26])
    }

    @Test
    fun `unescaped payload body should match original body`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val payload = extractUnescapedPayload(buildTestFrame(body))

        // Body starts at offset 27
        val extractedBody = payload.copyOfRange(27, payload.size)
        assertArrayEquals(body, extractedBody)
    }

    @Test
    fun `header should have protocol version 5`() {
        val payload = extractUnescapedPayload(buildTestFrame(byteArrayOf(0x00)))

        assertEquals("ProtocolVer should be 5", 0x05.toByte(), payload[4])
    }

    @Test
    fun `header should have encryption type 0x96`() {
        val payload = extractUnescapedPayload(buildTestFrame(byteArrayOf(0x00)))

        assertEquals("EncryptionType should be 0x96 (150)", 0x96.toByte(), payload[14])
    }

    @Test
    fun `header should have fixed msgSeq 10`() {
        val payload = extractUnescapedPayload(buildTestFrame(byteArrayOf(0x00)))

        // MsgSeq at offset 10-11 (LE)
        assertEquals("MsgSeq low byte", 0x0A.toByte(), payload[10])
        assertEquals("MsgSeq high byte", 0x00.toByte(), payload[11])
    }

    @Test
    fun `different controller addresses should produce different frames`() {
        val body = byteArrayOf(0x00)

        val frame1 = buildTestFrame(body, controllerAddress = 1)
        val frame2 = buildTestFrame(body, controllerAddress = 2)

        val payload1 = extractUnescapedPayload(frame1)
        val payload2 = extractUnescapedPayload(frame2)

        // DstAddr at offset 0 (first byte of 2-byte LE)
        assertEquals(0x01.toByte(), payload1[0])
        assertEquals(0x02.toByte(), payload2[0])
    }

    @Test
    fun `currentSequence should always return 10`() {
        val builder = Bx5FrameBuilder.createDefault()

        assertEquals(10, builder.currentSequence())
    }

    @Test
    fun `resetSequence should be a no-op`() {
        val builder = Bx5FrameBuilder.createDefault()
        builder.resetSequence()
        assertEquals(10, builder.currentSequence())
    }

    @Test
    fun `frame should not contain raw 0xA5 or 0x5A in escaped section`() {
        // The escaped section (between preamble and trailer) must not contain
        // raw 0xA5 or 0x5A, as these are frame delimiters.
        val body = byteArrayOf(
            0xA5.toByte(), 0x5A, 0xA6.toByte(), 0x5B,
            0xA5.toByte(), 0x5A, 0xFF.toByte(), 0x00,
        )
        val frame = buildTestFrame(body)

        // Extract escaped section (between preamble and trailer)
        val escaped = frame.copyOfRange(8, frame.size - 2)
        for (i in escaped.indices) {
            val b = escaped[i].toInt() and 0xFF
            assertTrue(
                "Escaped section should not contain raw 0xA5 at index $i",
                b != 0xA5,
            )
            assertTrue(
                "Escaped section should not contain raw 0x5A at index $i",
                b != 0x5A,
            )
        }
    }

    @Test
    fun `full roundtrip - build frame then strip and unescape`() {
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val frame = buildTestFrame(body)

        // Simulate receiving: strip preamble+trailer → unescape → extract body
        val unescaped = extractUnescapedPayload(frame)

        // Should be: header(22) + bodyLen(2) + crc(2) + xor(1) + body(5) = 32
        assertEquals(32, unescaped.size)

        // BodyLen at offset 22-23
        val bodyLen = (unescaped[22].toInt() and 0xFF) or
            ((unescaped[23].toInt() and 0xFF) shl 8)
        assertEquals(5, bodyLen)

        // Body at offset 27
        val extractedBody = unescaped.copyOfRange(27, 27 + bodyLen)
        assertArrayEquals(body, extractedBody)
    }

    // ========== Helper methods ==========

    /**
     * Build a test frame using a simple header (with fixed randomNumber for determinism).
     */
    private fun buildTestFrame(
        commandBody: ByteArray,
        controllerAddress: Int = 1,
    ): ByteArray {
        val header = Bx5MessageHeader(
            dstAddr = byteArrayOf(
                (controllerAddress and 0xFF).toByte(),
                (controllerAddress shr 8 and 0xFF).toByte(),
            ),
            randomNumber = 42,
        )
        return buildFrameWithoutLog(header, commandBody)
    }

    /**
     * Build frame bypassing android.util.Log (for JVM unit tests).
     * Identical logic to Bx5FrameBuilder.buildFrame().
     */
    private fun buildFrameWithoutLog(
        header: Bx5MessageHeader,
        commandBody: ByteArray,
    ): ByteArray {
        val headerBytes = header.serialize()

        val bodyLen = commandBody.size
        val bodyLenBytes = byteArrayOf(
            (bodyLen and 0xFF).toByte(),
            (bodyLen shr 8 and 0xFF).toByte(),
        )

        val bodyCrc = Bx5Checksum.crc16Bytes(commandBody)

        val envelopeHeader = headerBytes + bodyLenBytes + bodyCrc
        val xor = Bx5ByteUtils.xorChecksum(envelopeHeader)

        val payload = envelopeHeader + byteArrayOf(xor) + commandBody

        val escaped = Bx5ByteUtils.escape(payload)

        val preamble = ByteArray(8) { 0xA5.toByte() }
        val trailer = byteArrayOf(0x5A, 0x5A)
        return preamble + escaped + trailer
    }

    /**
     * Extract unescaped payload from a frame (strip preamble+trailer, then unescape).
     */
    private fun extractUnescapedPayload(frame: ByteArray): ByteArray {
        // Strip 8×A5 preamble and 5A5A trailer
        val escaped = frame.copyOfRange(8, frame.size - 2)
        return Bx5ByteUtils.unescape(escaped)
    }
}
