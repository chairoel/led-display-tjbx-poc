package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for Bx5MessageHeader.
 */
class Bx5MessageHeaderTest {

    @Test
    fun `serialize should produce correct byte sequence`() {
        val header = Bx5MessageHeader(
            dstAddr = 0x01,
            srcAddr = 0xFE.toByte(),
            protocolVer = 0x02,
            protocolType = 0x00,
            deviceType = byteArrayOf(0x52, 0x05),
            phyType = 0x00,
            msgSeq = 0x0001,
            frameLenMax = 1024,  // 0x0400
        )

        val bytes = header.serialize()

        // Verify minimum size
        assertEquals(Bx5MessageHeader.BASE_HEADER_SIZE, bytes.size)

        // Verify key fields
        assertEquals(0x01.toByte(), bytes[0])          // DstAddr
        assertEquals(0xFE.toByte(), bytes[1])          // SrcAddr
        assertEquals(0x02.toByte(), bytes[2])          // ProtocolVer
        assertEquals(0x00.toByte(), bytes[3])          // ProtocolType
        assertEquals(0x52.toByte(), bytes[4])          // DeviceType[0]
        assertEquals(0x05.toByte(), bytes[5])          // DeviceType[1]
        assertEquals(0x00.toByte(), bytes[6])          // PhyType

        // MsgSeq (little-endian) at offset 8-9
        assertEquals(0x01.toByte(), bytes[8])          // MsgSeq low
        assertEquals(0x00.toByte(), bytes[9])          // MsgSeq high

        // FrameLenMax (little-endian) at offset 11-12
        assertEquals(0x00.toByte(), bytes[11])         // FrameLenMax low (1024 & 0xFF = 0)
        assertEquals(0x04.toByte(), bytes[12])         // FrameLenMax high (1024 >> 8 = 4)
    }

    @Test
    fun `deserialize should reconstruct header from bytes`() {
        val original = Bx5MessageHeader(
            dstAddr = 0x01,
            srcAddr = 0xFE.toByte(),
            protocolVer = 0x02,
            deviceType = byteArrayOf(0x52, 0x05),
            msgSeq = 42,
            frameLenMax = 512,
        )

        val bytes = original.serialize()
        val reconstructed = Bx5MessageHeader.deserialize(bytes)

        assertEquals(original.dstAddr, reconstructed.dstAddr)
        assertEquals(original.srcAddr, reconstructed.srcAddr)
        assertEquals(original.protocolVer, reconstructed.protocolVer)
        assertArrayEquals(original.deviceType, reconstructed.deviceType)
        assertEquals(original.msgSeq, reconstructed.msgSeq)
        assertEquals(original.frameLenMax, reconstructed.frameLenMax)
    }

    @Test
    fun `default header values should be BX-5 compatible`() {
        val header = Bx5MessageHeader()

        assertEquals(0x01.toByte(), header.dstAddr)
        assertEquals(0xFE.toByte(), header.srcAddr)
        assertEquals(Bx5MessageHeader.PROTOCOL_5G, header.protocolVer)
        assertArrayEquals(Bx5MessageHeader.DEVICE_TYPE_BX5_R5, header.deviceType)
        assertEquals(Bx5MessageHeader.PHY_RS232, header.phyType)
    }

    @Test
    fun `device type constants should match expected values`() {
        // UgU= decoded = 0x52, 0x05
        assertEquals(0x52.toByte(), Bx5MessageHeader.DEVICE_TYPE_BX5_R5[0])
        assertEquals(0x05.toByte(), Bx5MessageHeader.DEVICE_TYPE_BX5_R5[1])

        // VQI= decoded = 0x55, 0x02
        assertEquals(0x55.toByte(), Bx5MessageHeader.DEVICE_TYPE_BX_U2[0])
        assertEquals(0x02.toByte(), Bx5MessageHeader.DEVICE_TYPE_BX_U2[1])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `deserialize should throw for data too short`() {
        val shortData = ByteArray(10)  // Less than minimum 15 bytes
        Bx5MessageHeader.deserialize(shortData)
    }
}
