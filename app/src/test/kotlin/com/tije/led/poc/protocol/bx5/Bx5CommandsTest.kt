package com.tije.led.poc.protocol.bx5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Bx5Commands.
 */
class Bx5CommandsTest {

    /**
     * Ping command structure:
     * - RtnReq (1): 0x01 (return expected)
     * - CmdGroup (1): 0x01 (LED)
     * - Cmd (1): 0x00 (Ping)
     * - DataLen (2): 0x0000
     * Total: 5 bytes
     */
    @Test
    fun `buildPing should produce correct structure`() {
        val ping = Bx5Commands.buildPing()

        assertEquals(5, ping.size)
        assertEquals(0x01.toByte(), ping[0])  // RtnReq
        assertEquals(0x01.toByte(), ping[1])  // CmdGroup LED
        assertEquals(0x00.toByte(), ping[2])  // Cmd Ping
        assertEquals(0x00.toByte(), ping[3])  // DataLen low
        assertEquals(0x00.toByte(), ping[4])  // DataLen high
    }

    /**
     * ProgramLock UNLOCK command structure.
     */
    @Test
    fun `buildProgramLock UNLOCK should have correct structure`() {
        val unlock = Bx5Commands.buildProgramLock(ProgramLockType.UNLOCK)

        assertTrue(unlock.size >= 5)
        assertEquals(0x01.toByte(), unlock[0])  // RtnReq
        assertEquals(0x01.toByte(), unlock[1])  // CmdGroup LED
        assertEquals(0x01.toByte(), unlock[2])  // Cmd ProgramLock

        // Data should contain:
        // - Nonvolatile (1): 0x00
        // - Locked (1): 0x00 (unlock)
        // - ProgramName (16): zeros
        // - LockDuration (4): zeros
        // DataLen = 22 bytes
    }

    /**
     * ProgramLock SAVE_NO_POWER command structure.
     */
    @Test
    fun `buildProgramLock SAVE_NO_POWER should set nonvolatile flag`() {
        val save = Bx5Commands.buildProgramLock(ProgramLockType.SAVE_NO_POWER)

        // After header (RtnReq, CmdGroup, Cmd, DataLen)
        // Data[0] = Nonvolatile should be 0x01
        // Data[1] = Locked should be 0x01
        val dataOffset = 5  // After command header
        assertEquals(0x01.toByte(), save[dataOffset])      // Nonvolatile = true
        assertEquals(0x01.toByte(), save[dataOffset + 1])  // Locked = true
    }

    /**
     * SwitchScreen command structure.
     */
    @Test
    fun `buildSwitchScreen should have correct structure`() {
        val turnOn = Bx5Commands.buildSwitchScreen(turnOn = true)
        val turnOff = Bx5Commands.buildSwitchScreen(turnOn = false)

        // Basic structure check
        assertEquals(0x01.toByte(), turnOn[1])   // CmdGroup LED
        assertEquals(0x02.toByte(), turnOn[2])   // Cmd SwitchScreen

        // Data should be 1 byte: 0x01 for on, 0x00 for off
        val dataLen = (turnOn[3].toInt() and 0xFF) or ((turnOn[4].toInt() and 0xFF) shl 8)
        assertEquals(1, dataLen)

        assertEquals(0x01.toByte(), turnOn[5])   // TurnOn = true
        assertEquals(0x00.toByte(), turnOff[5])  // TurnOn = false
    }

    /**
     * GetMemVolume command structure.
     */
    @Test
    fun `buildGetMemVolume should have correct structure`() {
        val memVol = Bx5Commands.buildGetMemVolume()

        assertEquals(5, memVol.size)
        assertEquals(0x01.toByte(), memVol[0])  // RtnReq
        assertEquals(0x02.toByte(), memVol[1])  // CmdGroup OFS
        assertEquals(0x00.toByte(), memVol[2])  // Cmd GetMemVolume
    }

    /**
     * StartFileTransf command structure.
     */
    @Test
    fun `buildStartFileTransf should include filename and fileLen`() {
        val transf = Bx5Commands.buildStartFileTransf(
            fileName = "P000.PRG",
            fileLen = 1024,
            overwrite = true,
        )

        assertTrue(transf.size >= 5)
        assertEquals(0x02.toByte(), transf[1])  // CmdGroup OFS
        assertEquals(0x10.toByte(), transf[2])  // Cmd StartFileTransf

        // DataLen should be 21 (16 + 4 + 1)
        val dataLen = (transf[3].toInt() and 0xFF) or ((transf[4].toInt() and 0xFF) shl 8)
        assertEquals(21, dataLen)

        // Check filename starts at offset 5
        assertEquals('P'.code.toByte(), transf[5])

        // FileLen at offset 5+16 = 21, should be 1024 (0x400) in LE
        assertEquals(0x00.toByte(), transf[21])  // 1024 & 0xFF
        assertEquals(0x04.toByte(), transf[22])  // (1024 >> 8) & 0xFF

        // Overwrite at offset 5+16+4 = 25
        assertEquals(0x01.toByte(), transf[25])  // overwrite = true
    }

    /**
     * WriteFileBlock command structure.
     */
    @Test
    fun `buildWriteFileBlock should include offset and data`() {
        val blockData = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val block = Bx5Commands.buildWriteFileBlock(
            fileOffset = 256,  // 0x100
            blockData = blockData,
        )

        assertEquals(0x02.toByte(), block[1])   // CmdGroup OFS
        assertEquals(0x11.toByte(), block[2])   // Cmd WriteFileBlock

        // DataLen should be 4 (offset) + 4 (data) = 8
        val dataLen = (block[3].toInt() and 0xFF) or ((block[4].toInt() and 0xFF) shl 8)
        assertEquals(8, dataLen)

        // Offset at position 5, should be 256 (0x100) in LE
        assertEquals(0x00.toByte(), block[5])   // 256 & 0xFF
        assertEquals(0x01.toByte(), block[6])   // (256 >> 8) & 0xFF

        // Block data starts at offset 5+4 = 9
        assertEquals(0x01.toByte(), block[9])
        assertEquals(0x04.toByte(), block[12])
    }

    /**
     * EndFileTransf command structure.
     */
    @Test
    fun `buildEndFileTransf should have correct structure`() {
        val end = Bx5Commands.buildEndFileTransf()

        assertEquals(5, end.size)
        assertEquals(0x02.toByte(), end[1])    // CmdGroup OFS
        assertEquals(0x12.toByte(), end[2])    // Cmd EndFileTransf
        assertEquals(0x00.toByte(), end[3])    // DataLen = 0
    }

    /**
     * FileDelete command structure.
     */
    @Test
    fun `buildFileDelete should include filename`() {
        val delete = Bx5Commands.buildFileDelete("P000.PRG")

        assertEquals(0x02.toByte(), delete[1])  // CmdGroup OFS
        assertEquals(0x03.toByte(), delete[2])  // Cmd FileDelete

        // DataLen should be 16 (fixed filename length)
        val dataLen = (delete[3].toInt() and 0xFF) or ((delete[4].toInt() and 0xFF) shl 8)
        assertEquals(16, dataLen)

        // Filename at offset 5
        assertEquals('P'.code.toByte(), delete[5])
    }

    @Test
    fun `commandName maps known command ids`() {
        assertEquals("Ping", Bx5Commands.commandName(Bx5Commands.buildPing()))
        assertEquals("SFT", Bx5Commands.commandName(Bx5Commands.buildStartFileTransf("P000", 10)))
        assertEquals("WFB", Bx5Commands.commandName(Bx5Commands.buildWriteFileBlock(0, byteArrayOf(1))))
        assertEquals("EFT", Bx5Commands.commandName(Bx5Commands.buildEndFileTransf()))
        assertEquals("SWF", Bx5Commands.commandName(Bx5Commands.buildStartWriteFile("P000", 10)))
    }
}
