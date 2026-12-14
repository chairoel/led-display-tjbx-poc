package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for BxMessage (envelope construction, escape, unescape).
 *
 * Tests verify:
 * - Header construction: 27 bytes = MsgHeader(22) + BodyLen(2) + CRC16(2) + XOR(1)
 * - Serialize: Header(27) + Body(N)
 * - Escape: [A5×8] + escaped(payload) + [5A5A]
 * - Unescape: reverse of escape → original envelope
 * - Byte-exact equivalence with Bx5FrameBuilder output
 */
class BxMessageTest {

    private val testHeader = Bx5MessageHeader(
        dstAddr = byteArrayOf(0x01, 0x00),
        randomNumber = 42,
    )

    // =========================================================================
    // Header construction
    // =========================================================================

    @Test
    fun `header should be 27 bytes`() {
        val msg = BxMessage(testHeader, byteArrayOf(0x01, 0x02, 0x03))
        assertEquals(BxMessage.FULL_HEADER_SIZE, msg.header.size)
        assertEquals(27, msg.header.size)
    }

    @Test
    fun `header first 22 bytes should be BxMessageHeader serialize`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val msg = BxMessage(testHeader, body)
        val expectedHeaderBytes = testHeader.serialize()

        val actual = msg.header.copyOfRange(0, 22)
        assertArrayEquals(expectedHeaderBytes, actual)
    }

    @Test
    fun `header bytes 22-23 should be body length LE`() {
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val msg = BxMessage(testHeader, body)

        val bodyLen = (msg.header[22].toInt() and 0xFF) or
            ((msg.header[23].toInt() and 0xFF) shl 8)
        assertEquals("BodyLen should match body size", 5, bodyLen)
    }

    @Test
    fun `header bytes 24-25 should be CRC-16 ARC of body LE`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val msg = BxMessage(testHeader, body)

        val expectedCrc = Bx5Checksum.crc16Bytes(body)
        assertEquals("CRC low byte", expectedCrc[0], msg.header[24])
        assertEquals("CRC high byte", expectedCrc[1], msg.header[25])
    }

    @Test
    fun `header byte 26 should be XOR of bytes 0 to 25`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val msg = BxMessage(testHeader, body)

        val first26 = msg.header.copyOfRange(0, 26)
        val expectedXor = Bx5Checksum.xorChecksum(first26)
        assertEquals("XOR checksum", expectedXor, msg.header[26])
    }

    @Test
    fun `header CRC is over body only, not header`() {
        val body = byteArrayOf(0xAA.toByte(), 0xBB.toByte())
        val msg = BxMessage(testHeader, body)

        val crcFromHeader = (msg.header[24].toInt() and 0xFF) or
            ((msg.header[25].toInt() and 0xFF) shl 8)
        val crcOfBody = Bx5Checksum.crc16(body)
        assertEquals("CRC should be computed over body only", crcOfBody, crcFromHeader)
    }

    @Test
    fun `empty body produces valid header`() {
        val msg = BxMessage(testHeader, byteArrayOf())

        assertEquals(27, msg.header.size)
        // BodyLen = 0
        assertEquals(0x00.toByte(), msg.header[22])
        assertEquals(0x00.toByte(), msg.header[23])
        // CRC of empty = 0x0000
        val crcEmpty = Bx5Checksum.crc16(byteArrayOf())
        assertEquals(0, crcEmpty)
    }

    // =========================================================================
    // Serialize
    // =========================================================================

    @Test
    fun `serialize should be header 27 plus body N bytes`() {
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val msg = BxMessage(testHeader, body)
        val serialized = msg.serialize()

        assertEquals(27 + 5, serialized.size)
    }

    @Test
    fun `serialize should start with header bytes`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val msg = BxMessage(testHeader, body)
        val serialized = msg.serialize()

        assertArrayEquals(msg.header, serialized.copyOfRange(0, 27))
    }

    @Test
    fun `serialize body should match original body`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)
        val msg = BxMessage(testHeader, body)
        val serialized = msg.serialize()

        assertArrayEquals(body, serialized.copyOfRange(27, serialized.size))
    }

    // =========================================================================
    // Escape (send side)
    // =========================================================================

    @Test
    fun `escape should start with 8x A5 preamble`() {
        val payload = byteArrayOf(0x01, 0x02, 0x03)
        val frame = BxMessage.escape(payload)

        for (i in 0 until 8) {
            assertEquals("Preamble byte $i", 0xA5.toByte(), frame[i])
        }
    }

    @Test
    fun `escape should end with 5A 5A trailer`() {
        val payload = byteArrayOf(0x01, 0x02, 0x03)
        val frame = BxMessage.escape(payload)

        assertEquals(0x5A.toByte(), frame[frame.size - 2])
        assertEquals(0x5A.toByte(), frame[frame.size - 1])
    }

    @Test
    fun `escaped section should not contain raw A5 or 5A`() {
        val payload = byteArrayOf(
            0xA5.toByte(), 0x5A, 0xA6.toByte(), 0x5B,
            0xA5.toByte(), 0x5A, 0xFF.toByte(), 0x00,
        )
        val frame = BxMessage.escape(payload)

        val escapedSection = frame.copyOfRange(8, frame.size - 2)
        for (i in escapedSection.indices) {
            val b = escapedSection[i].toInt() and 0xFF
            assertTrue("Should not contain raw 0xA5 at index $i", b != 0xA5)
            assertTrue("Should not contain raw 0x5A at index $i", b != 0x5A)
        }
    }

    // =========================================================================
    // Unescape (receive side)
    // =========================================================================

    @Test
    fun `unescape should reverse escape for simple payload`() {
        val original = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val escaped = BxMessage.escape(original)
        val unescaped = BxMessage.unescape(escaped)

        assertArrayEquals("Roundtrip should recover original", original, unescaped)
    }

    @Test
    fun `unescape should handle payload with special bytes not starting with A5`() {
        // NOTE: Payloads starting with 0xA5 cannot round-trip correctly through
        // BxMessage.unescape because A5 merges with the preamble after unescaping.
        // This matches the C# BxMessage.Unescape behavior. In practice, serialized
        // messages always start with dstAddr (never 0xA5), so this is not an issue.
        val original = byteArrayOf(
            0x01, 0x5A, 0xA6.toByte(), 0x5B, 0xA5.toByte(), 0xFF.toByte(),
        )
        val escaped = BxMessage.escape(original)
        val unescaped = BxMessage.unescape(escaped)

        assertArrayEquals("Roundtrip should recover original with special bytes", original, unescaped)
    }

    @Test
    fun `unescape limitation - payload starting with A5 merges with preamble`() {
        // Document the known limitation: if original payload starts with A5,
        // the unescaped A5 merges with the preamble. The preamble count
        // becomes 9 instead of 8, shifting the extracted window.
        // This matches C# BxMessage.Unescape behavior.
        // In practice, serialized messages start with dstAddr (never A5).
        val original = byteArrayOf(0xA5.toByte(), 0x01, 0x02)
        val escaped = BxMessage.escape(original)
        val unescaped = BxMessage.unescape(escaped)

        // The extracted content does NOT match the original
        val doesNotMatch = !original.contentEquals(unescaped)
        assertTrue("Payload starting with A5 does NOT round-trip correctly", doesNotMatch)
    }

    @Test
    fun `unescape empty input returns empty`() {
        val result = BxMessage.unescape(byteArrayOf())
        assertEquals(0, result.size)
    }

    @Test
    fun `unescape too-short input returns empty`() {
        val result = BxMessage.unescape(byteArrayOf(0xA5.toByte(), 0x01, 0x02))
        assertEquals(0, result.size)
    }

    // =========================================================================
    // Full roundtrip: BxMessage → escape → unescape → verify
    // =========================================================================

    @Test
    fun `full roundtrip - message to frame to unescaped`() {
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
        val msg = BxMessage(testHeader, body)

        val serialized = msg.serialize()
        val frame = BxMessage.escape(serialized)
        val recovered = BxMessage.unescape(frame)

        assertArrayEquals("Full roundtrip should recover serialized message", serialized, recovered)

        // Verify body extraction from recovered
        val extractedBody = recovered.copyOfRange(BxMessage.FULL_HEADER_SIZE, recovered.size)
        assertArrayEquals("Body should be extractable from recovered", body, extractedBody)
    }

    @Test
    fun `full roundtrip - verify envelope fields in recovered message`() {
        val body = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
        val msg = BxMessage(testHeader, body)

        val serialized = msg.serialize()
        val frame = BxMessage.escape(serialized)
        val recovered = BxMessage.unescape(frame)

        // BodyLen at offset 22-23
        val bodyLen = (recovered[22].toInt() and 0xFF) or
            ((recovered[23].toInt() and 0xFF) shl 8)
        assertEquals("BodyLen", 3, bodyLen)

        // CRC at offset 24-25
        val expectedCrc = Bx5Checksum.crc16Bytes(body)
        assertEquals("CRC low", expectedCrc[0], recovered[24])
        assertEquals("CRC high", expectedCrc[1], recovered[25])

        // XOR at offset 26
        val first26 = recovered.copyOfRange(0, 26)
        assertEquals("XOR", Bx5Checksum.xorChecksum(first26), recovered[26])
    }

    // =========================================================================
    // Equivalence with Bx5FrameBuilder
    // =========================================================================

    @Test
    fun `BxMessage output should match Bx5FrameBuilder buildFrameWithoutLog`() {
        val body = byteArrayOf(0x01, 0x02, 0x03)

        // Build via BxMessage
        val msg = BxMessage(testHeader, body)
        val viaBxMessage = BxMessage.escape(msg.serialize())

        // Build via inline logic (same as Bx5FrameBuilder.buildFrame sans Log)
        val viaInline = buildFrameInline(testHeader, body)

        assertArrayEquals(
            "BxMessage frame should be byte-exact with inline build",
            viaInline,
            viaBxMessage,
        )
    }

    @Test
    fun `BxMessage output should match for body with special bytes`() {
        val body = byteArrayOf(
            0xA5.toByte(), 0x5A, 0x5B, 0xA6.toByte(), 0xFF.toByte(), 0x00,
        )

        val msg = BxMessage(testHeader, body)
        val viaBxMessage = BxMessage.escape(msg.serialize())
        val viaInline = buildFrameInline(testHeader, body)

        assertArrayEquals("Should match for special byte body", viaInline, viaBxMessage)
    }

    // =========================================================================
    // Constants
    // =========================================================================

    @Test
    fun `ENVELOPE_OVERHEAD should be 5`() {
        assertEquals(5, BxMessage.ENVELOPE_OVERHEAD)
    }

    @Test
    fun `FULL_HEADER_SIZE should be 27`() {
        assertEquals(27, BxMessage.FULL_HEADER_SIZE)
    }

    // =========================================================================
    // Helper: inline frame build (matches old Bx5FrameBuilder.buildFrame logic)
    // =========================================================================

    private fun buildFrameInline(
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
}
