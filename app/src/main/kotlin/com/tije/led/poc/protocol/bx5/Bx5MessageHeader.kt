package com.tije.led.poc.protocol.bx5

/**
 * BX-5 Protocol Message Header.
 *
 * Header structure (17+ bytes):
 * - DstAddr (1): Destination address (controller)
 * - SrcAddr (1): Source address (host, usually 0xFE)
 * - ProtocolVer (1): Protocol version (0x02 for 5G)
 * - ProtocolType (1): Protocol type
 * - DeviceType (2): Device type bytes
 * - PhyType (1): Physical layer type (0x00 for RS232)
 * - Reserved1 (1): Reserved
 * - MsgSeq (2): Message sequence number (little-endian)
 * - Reserved2 (1): Reserved
 * - FrameLenMax (2): Max frame length (little-endian)
 * - EncryptionType (1): Encryption type
 * - RandomNumber (1): Random number for encryption
 * - Secret (variable): Encryption secret (usually empty for RS232)
 */
@Suppress("MagicNumber")
data class Bx5MessageHeader(
    val dstAddr: Byte = 0x01,                       // Controller address
    val srcAddr: Byte = 0xFE.toByte(),              // Host address (fixed)
    val protocolVer: Byte = PROTOCOL_5G,            // Protocol version
    val protocolType: Byte = 0x00,
    val deviceType: ByteArray = DEVICE_TYPE_BX5_R5, // BX-5 R5 series
    val phyType: Byte = PHY_RS232,                  // RS232
    val reserved1: Byte = 0x00,
    val msgSeq: Int = 0,                            // Will be incremented by FrameBuilder
    val reserved2: Byte = 0x00,
    val frameLenMax: Int = 1024,
    val encryptionType: Byte = ENCRYPTION_DEFAULT,
    val randomNumber: Byte = 0x00,
    val secret: ByteArray = byteArrayOf(),
) {
    /**
     * Serialize header to byte array.
     */
    fun serialize(): ByteArray {
        val buffer = mutableListOf<Byte>()

        buffer.add(dstAddr)
        buffer.add(srcAddr)
        buffer.add(protocolVer)
        buffer.add(protocolType)

        // DeviceType: 2 bytes
        buffer.add(deviceType.getOrElse(0) { 0 })
        buffer.add(deviceType.getOrElse(1) { 0 })

        buffer.add(phyType)
        buffer.add(reserved1)

        // MsgSeq: 2 bytes little-endian
        buffer.add((msgSeq and 0xFF).toByte())
        buffer.add((msgSeq shr 8 and 0xFF).toByte())

        buffer.add(reserved2)

        // FrameLenMax: 2 bytes little-endian
        buffer.add((frameLenMax and 0xFF).toByte())
        buffer.add((frameLenMax shr 8 and 0xFF).toByte())

        buffer.add(encryptionType)
        buffer.add(randomNumber)

        // Secret (variable length)
        secret.forEach { buffer.add(it) }

        return buffer.toByteArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Bx5MessageHeader) return false
        return dstAddr == other.dstAddr &&
            srcAddr == other.srcAddr &&
            protocolVer == other.protocolVer &&
            deviceType.contentEquals(other.deviceType) &&
            msgSeq == other.msgSeq
    }

    override fun hashCode(): Int {
        var result = dstAddr.hashCode()
        result = 31 * result + srcAddr.hashCode()
        result = 31 * result + msgSeq
        return result
    }

    companion object {
        // Protocol versions
        const val PROTOCOL_3G: Byte = 0x00
        const val PROTOCOL_4G: Byte = 0x01
        const val PROTOCOL_5G: Byte = 0x02

        // Physical layer types
        const val PHY_RS232: Byte = 0x00
        const val PHY_GPRS: Byte = 0x01

        // Encryption types
        const val ENCRYPTION_DEFAULT: Byte = 0x00
        const val ENCRYPTION_CUSTOM: Byte = 0x01

        // Device types (from config DeviceType Base64)
        // UgU= → 0x52, 0x05 → BX-5 R5 series
        // VQI= → 0x55, 0x02 → BX-U2 series
        val DEVICE_TYPE_BX5_R5 = byteArrayOf(0x52, 0x05)
        val DEVICE_TYPE_BX_U2 = byteArrayOf(0x55, 0x02)

        /**
         * Deserialize header from byte array.
         * @param data Raw header bytes (minimum 15 bytes without secret)
         */
        fun deserialize(data: ByteArray): Bx5MessageHeader {
            require(data.size >= 15) { "Header data too short: ${data.size} bytes" }

            return Bx5MessageHeader(
                dstAddr = data[0],
                srcAddr = data[1],
                protocolVer = data[2],
                protocolType = data[3],
                deviceType = byteArrayOf(data[4], data[5]),
                phyType = data[6],
                reserved1 = data[7],
                msgSeq = (data[8].toInt() and 0xFF) or
                    ((data[9].toInt() and 0xFF) shl 8),
                reserved2 = data[10],
                frameLenMax = (data[11].toInt() and 0xFF) or
                    ((data[12].toInt() and 0xFF) shl 8),
                encryptionType = data[13],
                randomNumber = data[14],
                secret = if (data.size > 15) data.copyOfRange(15, data.size) else byteArrayOf(),
            )
        }

        /** Header size without secret */
        const val BASE_HEADER_SIZE = 15
    }
}
