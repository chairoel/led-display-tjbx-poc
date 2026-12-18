package com.mascill.bx.protocol.response

import com.mascill.bx.protocol.command.FileType
import com.mascill.bx.protocol.frame.Bx5Checksum
import com.mascill.bx.protocol.frame.Bx5MessageHeader
import com.mascill.bx.protocol.frame.BxMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Bx5ResponseParser (step 06).
 *
 * Validates:
 * - 36-byte skip (27 header + 9 body prefix) matching C# Deserialize
 * - Ping response layout: ControllerType(2B) + Firmware(8B ASCII) + ...
 * - MemVolume response layout: TotalMem(4B) + AvailMem(4B)
 * - DirSize / DirBlock parsing
 * - NACK detection (status bit 0). Status 0x02 means online, not an error.
 * - Envelope CRC-16 and XOR verification
 * - Edge cases: short data, empty body, unknown command
 *
 * Test data is constructed to byte-exact match the BX-5 protocol as
 * implemented in https://github.com/chairoel/rebuild-tjbx.
 */
class Bx5ResponseParserTest {

    // =========================================================================
    // Helper: build an unescaped response message (what parseResponse receives)
    // =========================================================================

    /**
     * Build a complete unescaped response message for testing.
     *
     * Layout: [MsgHeader 22B][BodyLen 2B][CRC16(body) 2B][XOR 1B][Body NB]
     *
     * Body = [Prefix 9B][Data MB]
     * Prefix: RtnReq(1) + CmdGroup(1) + Cmd(1) + Status(2) + Error(2) + DataLen(2)
     */
    private fun buildTestMessage(
        cmdGroup: Int,
        cmd: Int,
        status: Int = 0,
        errorCode: Int = 0,
        data: ByteArray = byteArrayOf(),
    ): ByteArray {
        // Body = prefix(9) + data(N)
        val bodyPrefix = byteArrayOf(
            0x02,                               // RtnReq (response indicator)
            (cmdGroup and 0xFF).toByte(),        // CmdGroup echo
            (cmd and 0xFF).toByte(),             // Cmd echo
            (status and 0xFF).toByte(),          // Status LE (lo)
            0x00,                                // Status LE (hi)
            (errorCode and 0xFF).toByte(),       // Error LE (lo)
            (errorCode shr 8 and 0xFF).toByte(), // Error LE (hi)
            (data.size and 0xFF).toByte(),       // DataLen LE (lo)
            (data.size shr 8 and 0xFF).toByte(), // DataLen LE (hi)
        )
        val body = bodyPrefix + data

        // Build envelope header
        val msgHeader = Bx5MessageHeader(
            dstAddr = byteArrayOf(0x03, 0x00),
            randomNumber = 42,
        ).serialize() // 22 bytes

        val bodyLenBytes = byteArrayOf(
            (body.size and 0xFF).toByte(),
            (body.size shr 8 and 0xFF).toByte(),
        )
        val bodyCrc = Bx5Checksum.crc16Bytes(body)

        val envelopePrefix = msgHeader + bodyLenBytes + bodyCrc // 26 bytes
        val xor = Bx5Checksum.xorChecksum(envelopePrefix)

        return envelopePrefix + byteArrayOf(xor) + body
    }

    // =========================================================================
    // Ping data matching hardware response (BX-5U1 addr=3, 64x16 mono)
    // =========================================================================

    /** Ping response data (31 bytes) matching C# ReturnPingStatus layout. */
    private val pingData = byteArrayOf(
        // ControllerType (2B LE) — BX-5U1 = 0x0255
        0x55, 0x02,
        // FirmwareVersion (8B ASCII) — "16110305"
        0x31, 0x36, 0x31, 0x31, 0x30, 0x33, 0x30, 0x35,
        // ScreenParaStatus (1B)
        0x01,
        // Address (2B LE) — screen 3
        0x03, 0x00,
        // Baudrate (1B) — code 2 = 57600
        0x02,
        // ScreenWidth (2B LE) — 64 pixels
        0x40, 0x00,
        // ScreenHeight (2B LE) — 16 pixels
        0x10, 0x00,
        // Color (1B) — monochrome
        0x01,
        // Brightness (1B)
        0x08,
        // OnOffStatus (1B) — on
        0x01,
        // ScanConfNumber (2B LE)
        0x00, 0x00,
        // RowsPerChanel (1B)
        0x04,
        // GrayFlag (1B)
        0x00,
        // UnitWidth (2B LE)
        0x40, 0x00,
        // CascadeMode (1B)
        0x00,
        // HostFlag (1B)
        0x01,
        // PackageMode (1B)
        0x01,
        // Backup (1B)
        0x00,
    )

    // =========================================================================
    // Ping response tests
    // =========================================================================

    @Test
    fun `parsePingResponse returns correct controllerType from 2-byte LE`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected PingStatus, got ${result::class.simpleName}", result is ParsedResponse.PingStatus)
        val ping = result as ParsedResponse.PingStatus
        assertEquals(0x0255, ping.controllerType) // BX-5U1
    }

    @Test
    fun `parsePingResponse returns correct firmware 8-char ASCII`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals("16110305", ping.firmwareVersion)
    }

    @Test
    fun `parsePingResponse returns correct screen address from 2-byte LE`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(3, ping.address)
    }

    @Test
    fun `parsePingResponse returns correct baudrate from 1-byte`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(2, ping.baudrate) // code 2 = 57600
    }

    @Test
    fun `parsePingResponse returns correct screen dimensions from 2-byte LE`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(64, ping.screenWidth)
        assertEquals(16, ping.screenHeight)
    }

    @Test
    fun `parsePingResponse returns correct color and brightness`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(1, ping.colorType) // monochrome
        assertEquals(8, ping.brightness)
        assertTrue(ping.isOn)
    }

    @Test
    fun `parsePingResponse screenParaStatus is 1`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(1, ping.screenParaStatus)
    }

    @Test
    fun `parsePingResponse data offset is exactly 36 bytes from message start`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)

        // Verify that byte at offset 36 is the first byte of pingData (ControllerType lo = 0x55)
        assertEquals(0x55.toByte(), message[36])
        assertEquals(0x02.toByte(), message[37])

        // Verify firmware ASCII starts at offset 38
        assertEquals('1'.code.toByte(), message[38]) // '1' = 0x31
        assertEquals('6'.code.toByte(), message[39]) // '6' = 0x36
    }

    @Test
    fun `parsePingResponse with empty data returns zeroed PingStatus`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = byteArrayOf())
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        assertEquals(0, ping.controllerType)
        assertEquals("", ping.firmwareVersion)
        assertEquals(0, ping.screenWidth)
        assertEquals(0, ping.screenHeight)
    }

    // =========================================================================
    // Anti-regression: firmware NOT parsed as width/height
    // =========================================================================

    @Test
    fun `anti-regression firmware NOT misread as screen dimensions`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val ping = Bx5ResponseParser.parseResponse(message) as ParsedResponse.PingStatus

        // Before fix: firmware "16110305" was read as width=12337 height=12339
        assertTrue("Width should be 64, not 12337", ping.screenWidth != 12337)
        assertTrue("Height should be 16, not 12339", ping.screenHeight != 12339)
        assertTrue("Firmware should be 16110305, not 0.0.0.31", ping.firmwareVersion != "0.0.0.31")

        assertEquals(64, ping.screenWidth)
        assertEquals(16, ping.screenHeight)
        assertEquals("16110305", ping.firmwareVersion)
    }

    // =========================================================================
    // MemVolume response tests
    // =========================================================================

    @Test
    fun `parseMemVolumeResponse returns correct total and available`() {
        // TotalMemVolume = 1048576 (1MB = 0x00100000), AvailableMemVolume = 524288 (512KB)
        val data = byteArrayOf(
            0x00, 0x00, 0x10, 0x00, // Total = 0x00100000 = 1048576
            0x00, 0x00, 0x08, 0x00, // Available = 0x00080000 = 524288
        )
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x12, data = data)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected MemVolume", result is ParsedResponse.MemVolume)
        val mem = result as ParsedResponse.MemVolume
        assertEquals(1048576, mem.totalBytes)
        assertEquals(524288, mem.availableBytes)
    }

    @Test
    fun `parseMemVolumeResponse with short data returns error`() {
        val data = byteArrayOf(0x00, 0x00, 0x10, 0x00) // Only 4 bytes, need 8
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x12, data = data)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected Error for short MemVolume", result is ParsedResponse.Error)
    }

    // =========================================================================
    // DirSize response tests
    // =========================================================================

    @Test
    fun `parseDirSizeResponse returns correct dirNum`() {
        val data = byteArrayOf(0x03, 0x00) // DirNum = 3
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x06, data = data)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected DirSize", result is ParsedResponse.DirSize)
        assertEquals(3, (result as ParsedResponse.DirSize).dirNum)
    }

    @Test
    fun `parseDirSizeResponse with zero files`() {
        val data = byteArrayOf(0x00, 0x00) // DirNum = 0
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x06, data = data)
        val result = Bx5ResponseParser.parseResponse(message) as ParsedResponse.DirSize

        assertEquals(0, result.dirNum)
    }

    // =========================================================================
    // DirBlock response tests
    // =========================================================================

    @Test
    fun `parseDirBlockResponse with one file`() {
        val data = byteArrayOf(
            0x01,       // LastBlockFlag = 1 (last block)
            0x00, 0x00, // DirOffset = 0
            0x01, 0x00, // (FileNum = 1, skipped)
            // FileInfo: fileName(4) + fileType(1) + fileLen(4) + crc(4) = 13 bytes
            0x50, 0x30, 0x30, 0x30, // "P000"
            0x00,                   // FileType = 0
            0x80.toByte(), 0x00, 0x00, 0x00, // FileLen = 128
            0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), // CRC
        )
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x07, data = data)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected DirBlock", result is ParsedResponse.DirBlock)
        val block = result as ParsedResponse.DirBlock
        assertTrue(block.lastBlock)
        assertEquals(0, block.dirOffset)
        assertEquals(1, block.files.size)
        assertEquals("P000", block.files[0].fileName)
        assertEquals(128, block.files[0].fileLen)
        assertEquals(FileType.PROGRAM, block.files[0].fileType)

        // Backward-compatible properties
        assertEquals(listOf("P000"), block.fileNames)
        assertFalse(block.hasMore)
    }

    @Test
    fun `parseDirBlockResponse with multiple files`() {
        val data = byteArrayOf(
            0x00,       // LastBlockFlag = 0 (more blocks)
            0x0D, 0x00, // DirOffset = 13
            0x02, 0x00, // (FileNum = 2, skipped)
            // File 1: "P000"
            0x50, 0x30, 0x30, 0x30, 0x00,
            0x00, 0x01, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
            // File 2: "P001"
            0x50, 0x30, 0x30, 0x31, 0x00,
            0x00, 0x02, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
        )
        val message = buildTestMessage(cmdGroup = 0xA1, cmd = 0x07, data = data)
        val block = Bx5ResponseParser.parseResponse(message) as ParsedResponse.DirBlock

        assertFalse(block.lastBlock)
        assertEquals(13, block.dirOffset)
        assertEquals(2, block.files.size)
        assertEquals("P000", block.files[0].fileName)
        assertEquals("P001", block.files[1].fileName)
        assertEquals(256, block.files[0].fileLen)  // 0x00000100
        assertEquals(512, block.files[1].fileLen)  // 0x00000200
        assertTrue(block.hasMore)
    }

    // =========================================================================
    // NACK / Error detection tests
    // =========================================================================

    @Test
    fun `hardware ping status 0x02 and cmd 0x80 is PingStatus not NO_CMD`() {
        // Captured 14 Des 2026: status 0x02 (bit1 = online), cmd echoed as 0x80.
        val message = buildTestMessage(
            cmdGroup = 0xA2,
            cmd = 0x80,
            status = 0x02,
            data = pingData,
        )
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected PingStatus, got ${result::class.simpleName}", result is ParsedResponse.PingStatus)
        val ping = result as ParsedResponse.PingStatus
        assertEquals("16110305", ping.firmwareVersion)
        assertEquals(64, ping.screenWidth)
        assertEquals(16, ping.screenHeight)
        assertEquals(3, ping.address)
        assertEquals(1, ping.colorType)
    }

    @Test
    fun `NACK detected when status bit 0 is set`() {
        val message = buildTestMessage(
            cmdGroup = 0xA2, cmd = 0x00,
            status = 0x01,
            errorCode = 1,
            data = byteArrayOf(),
        )
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected Nack", result is ParsedResponse.Nack)
        assertEquals(ErrorType.OUT_OF_GROUP, (result as ParsedResponse.Nack).errorType)
    }

    @Test
    fun `NACK with CHECKSUM error`() {
        val message = buildTestMessage(
            cmdGroup = 0xA1, cmd = 0x03,
            status = 0x03,
            errorCode = 5, // CHECKSUM in C#
        )
        val result = Bx5ResponseParser.parseResponse(message) as ParsedResponse.Nack

        assertEquals(ErrorType.CHECKSUM, result.errorType)
        assertEquals("Checksum error", result.errorType.description)
    }

    @Test
    fun `NACK error code comes from error field not status`() {
        // Status 0x03 = NACK + online; must not be read as BUSY(3).
        val message = buildTestMessage(
            cmdGroup = 0xA2, cmd = 0x00,
            status = 0x03,
            errorCode = 3, // BUSY in C#
        )
        val result = Bx5ResponseParser.parseResponse(message) as ParsedResponse.Nack

        assertEquals(ErrorType.BUSY, result.errorType)
    }

    @Test
    fun `hardware WFB NACK body maps to FILE_DOWNLOAD`() {
        // Captured 14 Des 2026 after WFB: body 00 A0 01 03 00 08 00 00 00
        val message = buildTestMessage(
            cmdGroup = 0xA0, cmd = 0x01,
            status = 0x03,
            errorCode = 8,
        )
        val result = Bx5ResponseParser.parseResponse(message) as ParsedResponse.Nack

        assertEquals(ErrorType.FILE_DOWNLOAD, result.errorType)
    }

    @Test
    fun `NACK with unknown error code`() {
        val message = buildTestMessage(
            cmdGroup = 0xA2, cmd = 0x00,
            status = 0x01,
            errorCode = 99, // Unknown
        )
        val result = Bx5ResponseParser.parseResponse(message) as ParsedResponse.Nack

        assertEquals(ErrorType.UNKNOWN, result.errorType)
    }

    @Test
    fun `errorCode 0 is NOT treated as NACK`() {
        val message = buildTestMessage(
            cmdGroup = 0xA2, cmd = 0x00,
            errorCode = 0,
            data = pingData,
        )
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("errorCode=0 should not be NACK", result !is ParsedResponse.Nack)
        assertTrue("Should be PingStatus", result is ParsedResponse.PingStatus)
    }

    // =========================================================================
    // Simple ACK / unknown command tests
    // =========================================================================

    @Test
    fun `unknown LED command returns AckWithData if data present`() {
        val data = byteArrayOf(0x01, 0x02, 0x03)
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0xFF, data = data)
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected AckWithData", result is ParsedResponse.AckWithData)
        assertArrayEquals(data, (result as ParsedResponse.AckWithData).data)
    }

    @Test
    fun `unknown command with no data returns Ack`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x0E, data = byteArrayOf())
        val result = Bx5ResponseParser.parseResponse(message)

        assertTrue("Expected Ack for no data", result is ParsedResponse.Ack)
    }

    // =========================================================================
    // Edge case tests
    // =========================================================================

    @Test
    fun `parseResponse too short returns Error`() {
        val shortData = ByteArray(10) // Less than 28 (MIN_RESPONSE_SIZE)
        val result = Bx5ResponseParser.parseResponse(shortData)

        assertTrue("Expected Error", result is ParsedResponse.Error)
    }

    @Test
    fun `parseResponse with only header and tiny body returns Ack`() {
        // 27 header + 2 body bytes (too short for prefix but > MIN)
        val header = Bx5MessageHeader(randomNumber = 42).serialize()
        val body = byteArrayOf(0x02, 0xA2.toByte()) // only 2 bytes
        val bodyLenBytes = byteArrayOf(body.size.toByte(), 0x00)
        val bodyCrc = Bx5Checksum.crc16Bytes(body)
        val envelopePrefix = header + bodyLenBytes + bodyCrc
        val xor = Bx5Checksum.xorChecksum(envelopePrefix)
        val message = envelopePrefix + byteArrayOf(xor) + body

        val result = Bx5ResponseParser.parseResponse(message)
        assertTrue("Should be Ack for tiny body", result is ParsedResponse.Ack)
    }

    // =========================================================================
    // Envelope verification tests
    // =========================================================================

    @Test
    fun `well-formed message passes envelope verification silently`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        // Verify CRC and XOR are correct in our test message
        val bodyLen = Bx5ResponseParser.readInt16LE(message, 22)
        val body = message.copyOfRange(27, 27 + bodyLen)
        val expectedCrc = Bx5Checksum.crc16(body)
        val actualCrc = Bx5ResponseParser.readInt16LE(message, 24)
        assertEquals("CRC should match", expectedCrc, actualCrc)

        val xorInput = message.copyOfRange(0, 26)
        val expectedXor = Bx5Checksum.xorChecksum(xorInput)
        assertEquals("XOR should match", expectedXor, message[26])
    }

    // =========================================================================
    // ErrorType enum tests
    // =========================================================================

    @Test
    fun `ErrorType codes match C# Response ErrorTypes`() {
        assertEquals(1, ErrorType.OUT_OF_GROUP.code)
        assertEquals(2, ErrorType.NO_CMD.code)
        assertEquals(3, ErrorType.BUSY.code)
        assertEquals(4, ErrorType.MEMORY_VOLUME.code)
        assertEquals(5, ErrorType.CHECKSUM.code)
        assertEquals(6, ErrorType.FILE_NOT_EXIST.code)
        assertEquals(7, ErrorType.FLASH.code)
        assertEquals(8, ErrorType.FILE_DOWNLOAD.code)
        assertEquals(9, ErrorType.FILE_NAME.code)
        assertEquals(10, ErrorType.FILE_TYPE.code)
        assertEquals(11, ErrorType.FILE_CRC16.code)
        assertEquals(12, ErrorType.FONT_NOT_EXIST.code)
        assertEquals(13, ErrorType.FIRMWARE_TYPE.code)
        assertEquals(14, ErrorType.DATE_TIME_FORMAT.code)
        assertEquals(15, ErrorType.FILE_EXIST.code)
        assertEquals(16, ErrorType.FILE_BLOCK_SUM.code)
        assertEquals(17, ErrorType.CONTROLLER_TYPE.code)
        assertEquals(18, ErrorType.SCREEN_PARAM.code)
        assertEquals(19, ErrorType.CONTROLLER_ID.code)
        assertEquals(20, ErrorType.USER_SECRET.code)
        assertEquals(21, ErrorType.OLD_USER_SECRET.code)
        assertEquals(22, ErrorType.PHY1_NO_SECRET.code)
        assertEquals(23, ErrorType.PHY1_USE_SECRET.code)
        assertEquals(24, ErrorType.RTC.code)
        assertEquals(25, ErrorType.CMD_PARAM.code)
        assertEquals(26, ErrorType.CASCADE_COMM.code)
        assertEquals(27, ErrorType.NO_BATTLE_AREA.code)
        assertEquals(28, ErrorType.NO_TIME_AREA.code)
    }

    @Test
    fun `ErrorType fromCode returns correct enum`() {
        assertEquals(ErrorType.FILE_NOT_EXIST, ErrorType.fromCode(6))
        assertEquals(ErrorType.BUSY, ErrorType.fromCode(3))
        assertEquals(ErrorType.UNKNOWN, ErrorType.fromCode(99))
        assertEquals(ErrorType.UNKNOWN, ErrorType.fromCode(0)) // 0 = NO error, not in enum
    }

    @Test
    fun `ErrorType fromByte backward compat`() {
        @Suppress("DEPRECATION")
        assertEquals(ErrorType.FILE_NOT_EXIST, ErrorType.fromByte(6.toByte()))
    }

    // =========================================================================
    // stripWrapper tests
    // =========================================================================

    @Test
    fun `stripWrapper removes 8xA5 preamble and 5A5A trailer`() {
        val preamble = ByteArray(8) { 0xA5.toByte() }
        val payload = byteArrayOf(0x03, 0x00, 0x05)
        val trailer = byteArrayOf(0x5A, 0x5A)
        val wrapped = preamble + payload + trailer

        assertArrayEquals(payload, Bx5ResponseParser.stripWrapper(wrapped))
    }

    @Test
    fun `stripWrapper handles 9xA5 preamble from hardware`() {
        val preamble = ByteArray(9) { 0xA5.toByte() }
        val payload = byteArrayOf(0x03, 0x00, 0x05)
        val trailer = byteArrayOf(0x5A, 0x5A)
        val wrapped = preamble + payload + trailer

        assertArrayEquals(payload, Bx5ResponseParser.stripWrapper(wrapped))
    }

    @Test
    fun `stripWrapper with no trailer still strips preamble`() {
        val preamble = ByteArray(8) { 0xA5.toByte() }
        val payload = byteArrayOf(0x03, 0x00, 0x05)
        val wrapped = preamble + payload

        assertArrayEquals(payload, Bx5ResponseParser.stripWrapper(wrapped))
    }

    @Test
    fun `stripWrapper skips stray byte before preamble`() {
        val payload = byteArrayOf(0x03, 0x00, 0x05)
        val wrapped = byteArrayOf(0xDF.toByte()) + ByteArray(9) { 0xA5.toByte() } +
            payload + byteArrayOf(0x5A, 0x5A)

        assertArrayEquals(payload, Bx5ResponseParser.stripWrapper(wrapped))
    }

    @Test
    fun `hasFrameStart ignores lone stray byte`() {
        assertFalse(Bx5ResponseParser.hasFrameStart(byteArrayOf(0xDF.toByte())))
        assertTrue(
            Bx5ResponseParser.hasFrameStart(
                byteArrayOf(0xDF.toByte(), 0xA5.toByte(), 0xA5.toByte()),
            ),
        )
    }

    @Test
    fun `stripWrapper empty returns empty`() {
        assertArrayEquals(byteArrayOf(), Bx5ResponseParser.stripWrapper(byteArrayOf()))
    }

    // =========================================================================
    // isCompleteFrame tests
    // =========================================================================

    @Test
    fun `isCompleteFrame returns false for empty`() {
        assertFalse(Bx5ResponseParser.isCompleteFrame(byteArrayOf()))
    }

    @Test
    fun `isCompleteFrame returns true for well-formed wrapped message`() {
        val message = buildTestMessage(cmdGroup = 0xA2, cmd = 0x00, data = pingData)
        val wrapped = BxMessage.escape(message) // Wrap with preamble + trailer
        assertTrue(Bx5ResponseParser.isCompleteFrame(wrapped))
    }

    // =========================================================================
    // readInt16LE / readInt32LE helper tests
    // =========================================================================

    @Test
    fun `readInt16LE reads little-endian correctly`() {
        val bytes = byteArrayOf(0x40, 0x00) // 64 LE
        assertEquals(64, Bx5ResponseParser.readInt16LE(bytes, 0))
    }

    @Test
    fun `readInt16LE with high byte`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0x7F) // 0x7FFF = 32767
        assertEquals(32767, Bx5ResponseParser.readInt16LE(bytes, 0))
    }

    @Test
    fun `readInt32LE reads little-endian correctly`() {
        val bytes = byteArrayOf(0x00, 0x00, 0x10, 0x00) // 0x00100000 = 1048576
        assertEquals(1048576, Bx5ResponseParser.readInt32LE(bytes, 0))
    }
}
