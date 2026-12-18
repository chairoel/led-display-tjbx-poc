package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.HASH_PRIME

/**
 * BX-5 Protocol Message Header (22 bytes).
 *
 * Ported from https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessageHeader.cs
 * Constructor at lines 198–210, `Serialize()` at lines 212–229.
 *
 * Layout:
 * Offset  Size  Field
 * ──────  ────  ──────────────
 * 0-1     2     DstAddr (LE)
 * 2-3     2     SrcAddr (LE)
 * 4       1     ProtocolVer
 * 5       1     ProtocolType
 * 6-7     2     DeviceType (LE)
 * 8       1     PhyType
 * 9       1     FrmRsved1
 * 10-11   2     MsgSeq (LE)
 * 12      1     FrmRsved2
 * 13      1     FrameLenMax (value & 0xFF → 1 byte)
 * 14      1     EncryptionType
 * 15      1     RandomNumber
 * 16-21   6     Secret
 *                              Total: 22 bytes
 *
 * @property dstAddr destination address, 2 bytes little-endian
 * @property srcAddr source address, 2 bytes little-endian
 * @property protocolVer protocol version. BX-5 is 5.
 * @property protocolType protocol type. BX-5 uses 0.
 * @property deviceType controller family, 2 bytes little-endian
 * @property phyType physical layer. [PHY_RS232] is 0.
 * @property frmRsved1 reserved frame byte
 * @property msgSeq message sequence. The specification fixes this at 10.
 * @property frmRsved2 reserved frame byte
 * @property frameLenMax maximum frame length. Only the low byte is written.
 * @property encryptionType encryption type. The default is `0x96`.
 * @property randomNumber per-message random byte, in the range 1..127
 * @property secret 6-byte secret. Zeros when unused.
 */
internal data class Bx5MessageHeader(
    val dstAddr: ByteArray = Bx5ByteUtils.toShortLE(DEFAULT_DST_ADDRESS),
    val srcAddr: ByteArray = Bx5ByteUtils.toShortLE(DEFAULT_SRC_ADDRESS),
    val protocolVer: Int = PROTOCOL_VERSION,
    val protocolType: Int = DEFAULT_PROTOCOL_TYPE,
    val deviceType: ByteArray = DEVICE_TYPE_BX_U2,
    val phyType: Int = PHY_RS232,
    val frmRsved1: Byte = 0x00,
    val msgSeq: Int = DEFAULT_MSG_SEQ,
    val frmRsved2: Byte = 0x00,
    val frameLenMax: Int = DEFAULT_FRAME_LEN_MAX,
    val encryptionType: Int = DEFAULT_ENCRYPTION_TYPE,
    val randomNumber: Int = ((System.currentTimeMillis() % RANDOM_NUMBER_MODULO) + 1).toInt(),
    val secret: ByteArray = ByteArray(SECRET_SIZE),
) {
    /**
     * Serialize header to 22-byte array.
     */
    fun serialize(): ByteArray {
        val buffer = mutableListOf<Byte>()

        buffer.add(dstAddr.getOrElse(0) { 0 })         // 0
        buffer.add(dstAddr.getOrElse(1) { 0 })         // 1

        buffer.add(srcAddr.getOrElse(0) { 0 })         // 2
        buffer.add(srcAddr.getOrElse(1) { 0 })         // 3

        buffer.add((protocolVer and BYTE_MASK).toByte())     // 4
        buffer.add((protocolType and BYTE_MASK).toByte())    // 5

        buffer.add(deviceType.getOrElse(0) { 0 })      // 6
        buffer.add(deviceType.getOrElse(1) { 0 })      // 7

        buffer.add((phyType and BYTE_MASK).toByte())         // 8
        buffer.add(frmRsved1)                           // 9

        buffer.add((msgSeq and BYTE_MASK).toByte())          // 10
        buffer.add((msgSeq shr BITS_PER_BYTE and BYTE_MASK).toByte())   // 11

        buffer.add(frmRsved2)                           // 12
        buffer.add((frameLenMax and BYTE_MASK).toByte())     // 13 (1 byte!)
        buffer.add((encryptionType and BYTE_MASK).toByte())  // 14 (150 → 0x96)
        buffer.add((randomNumber and BYTE_MASK).toByte())    // 15

        for (i in 0 until SECRET_SIZE) {                // 16-21
            buffer.add(secret.getOrElse(i) { 0 })
        }

        return buffer.toByteArray() // = 22 bytes
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Bx5MessageHeader) return false
        return dstAddr.contentEquals(other.dstAddr) &&
            srcAddr.contentEquals(other.srcAddr) &&
            protocolVer == other.protocolVer &&
            deviceType.contentEquals(other.deviceType) &&
            msgSeq == other.msgSeq
    }

    override fun hashCode(): Int {
        var result = dstAddr.contentHashCode()
        result = HASH_PRIME * result + srcAddr.contentHashCode()
        result = HASH_PRIME * result + msgSeq
        return result
    }

    companion object {
        /** Header size: 22 bytes (not including BxMessage envelope) */
        const val HEADER_SIZE = 22

        /** Physical layer: RS-232 or RS-485. Value `0x00`. */
        const val PHY_RS232 = 0x00

        /** Default destination address. Bytes `FE FF`, little-endian. From `BxMessageHeader.cs`. */
        private const val DEFAULT_DST_ADDRESS = 0xFFFE

        /** Default source address. */
        private const val DEFAULT_SRC_ADDRESS = 0x0000

        /** ProtocolVer in the header. BX-5 is version 5. */
        private const val PROTOCOL_VERSION = 5

        /** ProtocolType in the header. BX-5 uses 0. */
        private const val DEFAULT_PROTOCOL_TYPE = 0

        /** MsgSeq is fixed at 10 by the protocol specification. */
        private const val DEFAULT_MSG_SEQ = 10

        /** Default FrameLenMax. Only the low byte is written into the header. */
        private const val DEFAULT_FRAME_LEN_MAX = 400

        /** Default EncryptionType (`0x96`). */
        private const val DEFAULT_ENCRYPTION_TYPE = 150

        /** RandomNumber is `(currentTimeMillis % 127) + 1`, so the range is 1..127. */
        private const val RANDOM_NUMBER_MODULO = 127L

        /** Size of the Secret field, in bytes. */
        private const val SECRET_SIZE = 6

        /**
         * Device type `UgU=` decoded to `0x52 0x05`, the BX-5 R5 series.
         *
         * Taken from the config DeviceType Base64 value.
         */
        val DEVICE_TYPE_BX5_R5 = byteArrayOf(0x52, 0x05)

        /**
         * Device type `VQI=` decoded to `0x55 0x02`, the BX-5U1 (type 597).
         *
         * The test panel answers as this type.
         */
        val DEVICE_TYPE_BX_U2 = byteArrayOf(0x55, 0x02)

        /**
         * Create header with controller address as Int (convenience).
         * Address is stored as 2-byte little-endian.
         */
        fun withAddress(
            controllerAddress: Int,
            deviceType: ByteArray = DEVICE_TYPE_BX_U2,
        ): Bx5MessageHeader {
            return Bx5MessageHeader(
                dstAddr = Bx5ByteUtils.toShortLE(controllerAddress),
                deviceType = deviceType,
            )
        }
    }
}
