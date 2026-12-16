package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.PREAMBLE_BYTE
import com.mascill.bx.protocol.PREAMBLE_LENGTH
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.TRAILER_BYTE
import com.mascill.bx.protocol.TRAILER_LENGTH

/**
 * BX-5 Protocol Message envelope.
 *
 * Wraps a message header and command body with length, CRC, and XOR checksum.
 * Port from: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessage.cs
 *
 * Envelope layout (27-byte header + N-byte body):
 * ```
 * ┌── Header (27 byte) ───────────────────────────────┐
 * │  BxMessageHeader.Serialize()       22 byte         │
 * │  BodyLength (LE)                    2 byte         │
 * │  CRC-16/ARC(body) (LE)             2 byte         │
 * │  XOR(bytes 0..25)                   1 byte         │
 * └────────────────────────────────────────────────────┘
 * ┌── Body (N byte) ──────────────────────────────────┐
 * │  RtnReq(1) CmdGroup(1) Cmd(1) DataLen(2) Data(M)  │
 * └────────────────────────────────────────────────────┘
 * ```
 *
 * Wire format after escape + wrap:
 * ```
 * [A5×8] [escaped(Header27 + Body)] [5A 5A]
 * ```
 */
internal class BxMessage(
    /** 22-byte header wrapped by this envelope. */
    private val msgHeader: Bx5MessageHeader,
    /** Command body. Not escaped and not wrapped. */
    val body: ByteArray,
) {
    /**
     * Build full header (27 bytes):
     * BxMessageHeader(22) + BodyLen(2) + CRC16(body)(2) + XOR(1)
     */
    val header: ByteArray
        get() {
            val fb = FrameBuilder()
            fb.appendBytes(msgHeader.serialize())              // 22 bytes
            fb.appendInt(body.size, BODY_LENGTH_SIZE)          // BodyLength, 2 bytes LE
            fb.appendBytes(Bx5Checksum.crc16Bytes(body))       // CRC-16/ARC of the body only
            fb.appendByte(Bx5Checksum.xorChecksum(fb.buffer))  // XOR of the previous 26 bytes
            return fb.buffer                                   // 27 bytes total
        }

    /**
     * Serialize the message as Header(27) + Body(N).
     *
     * The result is not escaped and not wrapped. [escape] does that.
     */
    fun serialize(): ByteArray {
        val fb = FrameBuilder()
        fb.appendBytes(header)
        fb.appendBytes(body)
        return fb.buffer
    }

    companion object {
        /** Size of the BodyLength field in the envelope, in bytes. */
        const val BODY_LENGTH_SIZE = SIZE_INT16

        /** Size of the body CRC-16 field in the envelope, in bytes. */
        const val CRC16_SIZE = SIZE_INT16

        /** Size of the XOR field in the envelope, in bytes. */
        const val XOR_SIZE = SIZE_BYTE

        /** Envelope overhead: BodyLen(2) + CRC(2) + XOR(1) = 5 bytes */
        const val ENVELOPE_OVERHEAD = BODY_LENGTH_SIZE + CRC16_SIZE + XOR_SIZE

        /** Full header size: MessageHeader(22) + Envelope(5) = 27 bytes */
        const val FULL_HEADER_SIZE = Bx5MessageHeader.HEADER_SIZE + ENVELOPE_OVERHEAD

        /** 8×A5 preamble */
        private val PREAMBLE = ByteArray(PREAMBLE_LENGTH) { PREAMBLE_BYTE }

        /** 5A5A trailer */
        private val TRAILER = ByteArray(TRAILER_LENGTH) { TRAILER_BYTE }

        /**
         * Preamble(8) + trailer(2) = 10 bytes of frame overhead.
         * Used by [unescape] to strip wire wrapping.
         */
        private const val FRAME_OVERHEAD = PREAMBLE_LENGTH + TRAILER_LENGTH

        /**
         * Escape and wrap a message for the serial port.
         *
         * Input: a serialized message (header + body), not yet escaped.
         * Output: `[A5×8] + escaped(payload) + [5A 5A]`.
         *
         * Port of `BxMessage.cs` `Escape()`.
         */
        fun escape(bytes: ByteArray): ByteArray {
            val escaped = Bx5ByteUtils.escape(bytes)
            val fb = FrameBuilder()
            fb.appendBytes(PREAMBLE)
            fb.appendBytes(escaped)
            fb.appendBytes(TRAILER)
            return fb.buffer
        }

        /**
         * Unescape a response from the panel.
         *
         * Input: raw serial bytes, including the preamble and trailer.
         * Output: the unescaped message (header + body).
         *
         * Port of `BxMessage.cs` `Unescape()`:
         * ```csharp
         * var result = BxEscape.Unescape(bytes);
         * int preambleCount = /* count leading 0xA5 */;
         * return result.SubArray(preambleCount, result.Length - 10);
         * ```
         *
         * C# `SubArray(offset, length)` — second param is **length**.
         * The constant 10 = 8 (preamble) + 2 (trailer) = frame overhead.
         * So `length = totalSize - 10 = messageSize` (the actual payload).
         *
         * **Known limitation** (same as C# source): if the unescaped payload
         * starts with 0xA5, that byte merges with the preamble and is lost.
         * In practice this never happens because serialized messages start
         * with dstAddr (never 0xA5).
         */
        fun unescape(bytes: ByteArray): ByteArray {
            val result = Bx5ByteUtils.unescape(bytes)

            var preambleCount = 0
            for (b in result) {
                if (b == PREAMBLE_BYTE) preambleCount++ else break
            }

            val length = result.size - FRAME_OVERHEAD
            if (length <= 0 || preambleCount + length > result.size) return byteArrayOf()
            return result.copyOfRange(preambleCount, preambleCount + length)
        }
    }
}
