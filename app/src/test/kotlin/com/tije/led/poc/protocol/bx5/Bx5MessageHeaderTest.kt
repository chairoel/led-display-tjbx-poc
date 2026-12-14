package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for Bx5MessageHeader (22-byte format).
 */
class Bx5MessageHeaderTest {

    @Test
    fun `serialize should produce 22 bytes`() {
        val header = Bx5MessageHeader(
            dstAddr = byteArrayOf(0x03, 0x00),
            srcAddr = byteArrayOf(0x00, 0x00),
            protocolVer = 5,
            protocolType = 0,
            deviceType = byteArrayOf(0x55, 0x02),
            phyType = 0,
            msgSeq = 10,
            frameLenMax = 400,
            encryptionType = 150,
            randomNumber = 42,
            secret = ByteArray(6),
        )

        val bytes = header.serialize()

        assertEquals("Header must be 22 bytes", Bx5MessageHeader.HEADER_SIZE, bytes.size)
    }

    @Test
    fun `serialize should produce correct byte layout for address 3`() {
        val header = Bx5MessageHeader(
            dstAddr = byteArrayOf(0x03, 0x00),
            srcAddr = byteArrayOf(0x00, 0x00),
            protocolVer = 5,
            protocolType = 0,
            deviceType = byteArrayOf(0x55, 0x02),
            phyType = 0,
            msgSeq = 10,
            frameLenMax = 400,
            encryptionType = 150,
            randomNumber = 0x2A,
            secret = ByteArray(6),
        )

        val bytes = header.serialize()

        // DstAddr: 2 bytes LE
        assertEquals(0x03.toByte(), bytes[0])
        assertEquals(0x00.toByte(), bytes[1])
        // SrcAddr: 2 bytes LE
        assertEquals(0x00.toByte(), bytes[2])
        assertEquals(0x00.toByte(), bytes[3])
        // ProtocolVer
        assertEquals(0x05.toByte(), bytes[4])
        // ProtocolType
        assertEquals(0x00.toByte(), bytes[5])
        // DeviceType: 2 bytes LE
        assertEquals(0x55.toByte(), bytes[6])
        assertEquals(0x02.toByte(), bytes[7])
        // PhyType
        assertEquals(0x00.toByte(), bytes[8])
        // FrmRsved1
        assertEquals(0x00.toByte(), bytes[9])
        // MsgSeq: 2 bytes LE (10 = 0x0A 0x00)
        assertEquals(0x0A.toByte(), bytes[10])
        assertEquals(0x00.toByte(), bytes[11])
        // FrmRsved2
        assertEquals(0x00.toByte(), bytes[12])
        // FrameLenMax: 1 byte (400 & 0xFF = 0x90)
        assertEquals(0x90.toByte(), bytes[13])
        // EncryptionType: 1 byte (150 = 0x96)
        assertEquals(0x96.toByte(), bytes[14])
        // RandomNumber
        assertEquals(0x2A.toByte(), bytes[15])
        // Secret: 6 zero bytes
        for (i in 16..21) {
            assertEquals("Secret byte at $i", 0x00.toByte(), bytes[i])
        }
    }

    @Test
    fun `default header values should match protocol spec`() {
        val header = Bx5MessageHeader(randomNumber = 1)

        assertEquals(5, header.protocolVer)
        assertEquals(0, header.protocolType)
        assertEquals(Bx5MessageHeader.PHY_RS232, header.phyType)
        assertEquals(10, header.msgSeq)
        assertEquals(400, header.frameLenMax)
        assertEquals(150, header.encryptionType)
        assertEquals(6, header.secret.size)
        assertArrayEquals(byteArrayOf(0x00, 0x00), header.srcAddr)
    }

    @Test
    fun `withAddress factory should create correct 2-byte LE address`() {
        val header = Bx5MessageHeader.withAddress(controllerAddress = 3)

        assertArrayEquals(byteArrayOf(0x03, 0x00), header.dstAddr)
        assertArrayEquals(Bx5MessageHeader.DEVICE_TYPE_BX5_R5, header.deviceType)
    }

    @Test
    fun `withAddress with large address should use 2-byte LE`() {
        val header = Bx5MessageHeader.withAddress(controllerAddress = 0x1234)

        assertArrayEquals(byteArrayOf(0x34, 0x12), header.dstAddr)
    }

    @Test
    fun `withAddress with custom device type`() {
        val header = Bx5MessageHeader.withAddress(
            controllerAddress = 1,
            deviceType = Bx5MessageHeader.DEVICE_TYPE_BX_U2,
        )

        assertArrayEquals(byteArrayOf(0x01, 0x00), header.dstAddr)
        assertArrayEquals(Bx5MessageHeader.DEVICE_TYPE_BX_U2, header.deviceType)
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

    @Test
    fun `frameLenMax serialize should truncate to 1 byte`() {
        val header = Bx5MessageHeader(
            frameLenMax = 400, // 0x190 → & 0xFF = 0x90
            randomNumber = 1,
        )

        val bytes = header.serialize()

        // FrameLenMax at offset 13 should be 0x90 (400 & 0xFF)
        assertEquals(0x90.toByte(), bytes[13])
    }

    @Test
    fun `encryptionType 150 should serialize as 0x96`() {
        val header = Bx5MessageHeader(
            encryptionType = 150,
            randomNumber = 1,
        )

        val bytes = header.serialize()

        assertEquals(0x96.toByte(), bytes[14])
    }

    @Test
    fun `HEADER_SIZE constant should be 22`() {
        assertEquals(22, Bx5MessageHeader.HEADER_SIZE)
    }
}
