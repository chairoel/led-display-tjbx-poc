package com.tije.led.poc.protocol.bx5

import android.util.Log

/**
 * BX-5 Protocol Frame Builder.
 *
 * Builds complete frames ready for serial transmission.
 * Ported from rebuild-tjbx: TJBX/Protocol/BxMessage.cs
 *
 * Frame assembly:
 * 1. Serialize header (22 bytes)
 * 2. Build envelope: Header(22) + BodyLen(2) + CRC16(body)(2) + XOR(1) + Body
 * 3. Escape payload (4 patterns)
 * 4. Wrap: [A5×8] + escaped + [5A 5A]
 *
 * Envelope layout (before escape):
 *   Offset  Size  Content
 *   ──────  ────  ──────────────────────
 *   0-21    22    Header (Bx5MessageHeader)
 *   22-23   2     BodyLength (LE)
 *   24-25   2     CRC-16 of body only (LE)
 *   26      1     XOR of bytes 0..25
 *   27+     N     Body (command data)
 */
class Bx5FrameBuilder(
    private val baseHeader: Bx5MessageHeader,
) {
    /**
     * Build a complete frame from command body.
     *
     * @param commandBody The command-specific data (from Bx5Commands)
     * @return Wrapped frame ready for serial TX
     */
    fun buildFrame(commandBody: ByteArray): ByteArray {
        val headerBytes = baseHeader.serialize() // 22 bytes

        // BodyLen: 2 bytes LE
        val bodyLen = commandBody.size
        val bodyLenBytes = byteArrayOf(
            (bodyLen and 0xFF).toByte(),
            (bodyLen shr 8 and 0xFF).toByte(),
        )

        // CRC-16 of body only
        val bodyCrc = Bx5Checksum.crc16Bytes(commandBody)

        // XOR of header(22) + bodyLen(2) + bodyCrc(2) = 26 bytes
        val envelopeHeader = headerBytes + bodyLenBytes + bodyCrc
        val xor = Bx5ByteUtils.xorChecksum(envelopeHeader)

        // Complete payload: header(22) + bodyLen(2) + bodyCrc(2) + xor(1) + body
        val payload = envelopeHeader + byteArrayOf(xor) + commandBody

        Log.d(TAG, "buildFrame: header=${headerBytes.size}B + envelope=5B" +
            " + body=${commandBody.size}B = payload=${payload.size}B")

        // Escape (4 patterns)
        val escaped = Bx5ByteUtils.escape(payload)

        // Wrap: [A5×8] + escaped + [5A 5A]
        val frame = PREAMBLE + escaped + TRAILER

        Log.d(TAG, "  escaped=${escaped.size}B → frame=${frame.size}B [8×A5 + esc + 5A5A]")
        return frame
    }

    /**
     * No-op: msgSeq is fixed at 10 per protocol spec.
     * Kept for API compatibility with Bx5Adapter.
     */
    fun resetSequence() { /* no-op */ }

    /**
     * Returns the fixed msgSeq value (always 10).
     * Kept for API compatibility with Bx5Adapter.
     */
    fun currentSequence(): Int = baseHeader.msgSeq

    companion object {
        private const val TAG = "Bx5Frame"

        /** 8×A5 preamble */
        private val PREAMBLE = ByteArray(8) { 0xA5.toByte() }

        /** 5A5A trailer */
        private val TRAILER = byteArrayOf(0x5A, 0x5A)

        /**
         * Create a FrameBuilder with default settings.
         * @param controllerAddress Controller address (1-65535)
         */
        fun createDefault(controllerAddress: Int = 1): Bx5FrameBuilder {
            return Bx5FrameBuilder(
                Bx5MessageHeader.withAddress(controllerAddress),
            )
        }
    }
}
