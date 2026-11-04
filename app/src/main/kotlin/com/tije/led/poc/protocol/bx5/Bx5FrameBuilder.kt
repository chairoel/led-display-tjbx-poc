package com.tije.led.poc.protocol.bx5

/**
 * BX-5 Protocol Frame Builder.
 *
 * Builds complete frames ready for serial transmission:
 * 1. Serialize header
 * 2. Append command body
 * 3. Calculate CRC-16/MODBUS
 * 4. Apply byte stuffing (escape)
 *
 * Frame structure before escape:
 * [Header bytes][Command body bytes][CRC-16 LE 2 bytes]
 */
class Bx5FrameBuilder(
    private val baseHeader: Bx5MessageHeader,
) {
    private var msgSeq = 0

    /**
     * Build a complete frame from command body.
     *
     * @param commandBody The command-specific data (from Bx5Commands)
     * @return Escaped frame ready for serial TX
     */
    fun buildFrame(commandBody: ByteArray): ByteArray {
        // Increment sequence number for each frame
        val header = baseHeader.copy(msgSeq = msgSeq++)
        val headerBytes = header.serialize()

        // Combine header + body
        val raw = headerBytes + commandBody

        // Calculate CRC-16 on raw data
        val crcBytes = Bx5Checksum.crc16Bytes(raw)

        // Combine with CRC
        val withCrc = raw + crcBytes

        // Apply byte stuffing
        return Bx5ByteUtils.escape(withCrc)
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
