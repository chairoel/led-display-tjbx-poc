package com.tije.led.poc.protocol.bx5

import android.util.Log

/**
 * BX-5 Protocol Frame Builder.
 *
 * Builds complete frames ready for serial transmission:
 * 1. Serialize header + command body
 * 2. Calculate CRC-16/MODBUS
 * 3. Apply byte stuffing (escape 0xA5/0xA6)
 * 4. Prepend SOF (0xA5) + DataLen (2 bytes LE)
 *
 * Final frame structure (ONBON 5G protocol):
 * [0xA5][DataLen_Low][DataLen_High][Escaped(Header + CmdBody + CRC16)]
 *
 * - 0xA5 = Start of Frame marker
 * - DataLen = panjang escaped payload (2 bytes little-endian)
 * - Escaped payload = byte-stuffed(Header + Command + CRC16)
 */
class Bx5FrameBuilder(
    private val baseHeader: Bx5MessageHeader,
) {
    private var msgSeq = 0

    /**
     * Build a complete frame from command body.
     *
     * @param commandBody The command-specific data (from Bx5Commands)
     * @return Wrapped frame ready for serial TX
     */
    fun buildFrame(commandBody: ByteArray): ByteArray {
        // Increment sequence number for each frame
        val header = baseHeader.copy(msgSeq = msgSeq++)
        val headerBytes = header.serialize()

        // Combine header + body
        val raw = headerBytes + commandBody
        Log.d(TAG, "buildFrame seq=${msgSeq - 1}: header=${headerBytes.size}B + body=${commandBody.size}B = raw=${raw.size}B")

        // Calculate CRC-16 on raw (unescaped) data
        val crcBytes = Bx5Checksum.crc16Bytes(raw)
        Log.d(TAG, "  CRC-16: [${crcBytes.joinToString(" ") { "%02X".format(it) }}]")

        // Combine with CRC
        val withCrc = raw + crcBytes

        // Apply byte stuffing (0xA5 → A6 02, 0xA6 → A6 01)
        val escaped = Bx5ByteUtils.escape(withCrc)

        // Wrap: SOF(A5) + DataLen(2B LE) + escaped payload
        val dataLen = escaped.size
        val frame = byteArrayOf(
            SOF,
            (dataLen and 0xFF).toByte(),
            (dataLen shr 8 and 0xFF).toByte(),
        ) + escaped

        Log.d(TAG, "  withCrc=${withCrc.size}B → escaped=${escaped.size}B" +
            " (stuffed ${escaped.size - withCrc.size} extra bytes)" +
            " → wrapped frame=${frame.size}B [SOF + len=${dataLen}]")
        return frame
    }

    /**
     * Reset message sequence counter.
     * Call this when reconnecting.
     */
    fun resetSequence() {
        msgSeq = 0
    }

    /**
     * Get current sequence number (for debugging).
     */
    fun currentSequence(): Int = msgSeq

    companion object {
        private const val TAG = "Bx5Frame"

        /** Start of Frame marker */
        private const val SOF: Byte = 0xA5.toByte()

        /**
         * Create a FrameBuilder with default settings for BX-5 R5 controller.
         */
        fun createDefault(controllerAddress: Int = 1): Bx5FrameBuilder {
            return Bx5FrameBuilder(
                Bx5MessageHeader(
                    dstAddr = controllerAddress.toByte(),
                    deviceType = Bx5MessageHeader.DEVICE_TYPE_BX5_R5,
                ),
            )
        }
    }
}
