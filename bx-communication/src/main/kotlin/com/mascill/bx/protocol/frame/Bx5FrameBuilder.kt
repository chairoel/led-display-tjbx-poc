package com.mascill.bx.protocol.frame

import android.util.Log
import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.DEFAULT_CONTROLLER_ADDRESS

/**
 * BX-5 Protocol Frame Builder.
 *
 * Builds complete frames ready for serial transmission.
 * Delegates to [BxMessage] for envelope construction and [BxMessage.escape] for wrapping.
 *
 * Ported from https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessage.cs
 *
 * Frame assembly (via BxMessage):
 * 1. BxMessage wraps header(22) + body → serialized envelope(27+N)
 * 2. BxMessage.escape() applies 4-pattern escape + [A5×8] preamble + [5A5A] trailer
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
internal class Bx5FrameBuilder(
    /** Header copied into every frame this builder sends. */
    private val baseHeader: Bx5MessageHeader,
) {
    /**
     * Build a complete frame from command body.
     *
     * @param commandBody The command-specific data (from Bx5Commands)
     * @return Wrapped frame ready for serial TX
     */
    fun buildFrame(commandBody: ByteArray): ByteArray {
        val message = BxMessage(baseHeader, commandBody)
        val serialized = message.serialize()

        Log.d(TAG, "buildFrame: header=${Bx5MessageHeader.HEADER_SIZE}B" +
            " + envelope=${BxMessage.ENVELOPE_OVERHEAD}B" +
            " + body=${commandBody.size}B = payload=${serialized.size}B")

        val frame = BxMessage.escape(serialized)

        Log.d(TAG, "  escaped → frame=${frame.size}B [8×A5 + esc + 5A5A]")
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

    /**
     * Controller address that the next frame is sent to.
     *
     * Read from the header destination field as a little-endian 16-bit value.
     */
    fun destinationAddress(): Int {
        val bytes = baseHeader.dstAddr
        val lo = bytes.getOrElse(0) { 0 }.toInt() and BYTE_MASK
        val hi = bytes.getOrElse(1) { 0 }.toInt() and BYTE_MASK
        return lo or (hi shl BITS_PER_BYTE)
    }

    companion object {
        /** Logcat tag for frame assembly. */
        private const val TAG = "Bx5Frame"

        /**
         * Create a FrameBuilder with default settings.
         * @param controllerAddress Controller address (1-65535)
         */
        fun createDefault(controllerAddress: Int = DEFAULT_CONTROLLER_ADDRESS): Bx5FrameBuilder {
            return Bx5FrameBuilder(
                Bx5MessageHeader.withAddress(controllerAddress),
            )
        }
    }
}
