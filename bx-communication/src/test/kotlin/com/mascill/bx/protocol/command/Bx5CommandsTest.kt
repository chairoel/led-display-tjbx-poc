package com.mascill.bx.protocol.command

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for Bx5Commands.
 *
 * All byte values verified against https://github.com/chairoel/rebuild-tjbx.
 * CmdGroup: LED=0xA2, OFS=0xA1.
 */
class Bx5CommandsTest {

    // =====================================================================
    // LED Commands (Group 0xA2)
    // =====================================================================

    @Test
    fun `buildPing produces 5 bytes with CmdGroup 0xA2`() {
        val ping = Bx5Commands.buildPing()

        assertEquals(5, ping.size)
        assertEquals(0x01.toByte(), ping[0])            // RtnReq
        assertEquals(0xA2.toByte(), ping[1])            // CmdGroup LED
        assertEquals(0x00.toByte(), ping[2])            // Cmd Ping
        assertEquals(0x00.toByte(), ping[3])            // DataLen low
        assertEquals(0x00.toByte(), ping[4])            // DataLen high
    }

    @Test
    fun `buildPing byte-exact match`() {
        val expected = byteArrayOf(0x01, 0xA2.toByte(), 0x00, 0x00, 0x00)
        assertArrayEquals(expected, Bx5Commands.buildPing())
    }

    @Test
    fun `buildProgramLock UNLOCK has CmdGroup 0xA2 and Cmd 0x0E`() {
        val unlock = Bx5Commands.buildProgramLock(locked = false)

        assertEquals(15, unlock.size)                   // 5 header + 10 data
        assertEquals(0x01.toByte(), unlock[0])          // RtnReq
        assertEquals(0xA2.toByte(), unlock[1])          // CmdGroup LED
        assertEquals(0x0E.toByte(), unlock[2])          // Cmd ProgramLock
        assertEquals(0x0A.toByte(), unlock[3])          // DataLen low = 10
        assertEquals(0x00.toByte(), unlock[4])          // DataLen high

        assertEquals(0x01.toByte(), unlock[5])          // Nonvolatile = save
        assertEquals(0x00.toByte(), unlock[6])          // Locked = false
    }

    @Test
    fun `buildProgramLock LOCK has locked byte 0x01`() {
        val lock = Bx5Commands.buildProgramLock(locked = true)

        assertEquals(0xA2.toByte(), lock[1])            // CmdGroup
        assertEquals(0x0E.toByte(), lock[2])            // Cmd
        assertEquals(0x01.toByte(), lock[5])            // Nonvolatile
        assertEquals(0x01.toByte(), lock[6])            // Locked = true
    }

    @Test
    fun `buildProgramLock default programName is P000 in 4 bytes`() {
        val cmd = Bx5Commands.buildProgramLock(locked = true)

        assertEquals('P'.code.toByte(), cmd[7])
        assertEquals('0'.code.toByte(), cmd[8])
        assertEquals('0'.code.toByte(), cmd[9])
        assertEquals('0'.code.toByte(), cmd[10])
    }

    @Test
    fun `buildProgramLock custom programName truncated to 4 bytes`() {
        val cmd = Bx5Commands.buildProgramLock(locked = true, programName = "P001EXTRA")

        assertEquals('P'.code.toByte(), cmd[7])
        assertEquals('0'.code.toByte(), cmd[8])
        assertEquals('0'.code.toByte(), cmd[9])
        assertEquals('1'.code.toByte(), cmd[10])
    }

    @Test
    fun `buildProgramLock lockDuration always zero (4 bytes)`() {
        val cmd = Bx5Commands.buildProgramLock(locked = true)

        assertEquals(0x00.toByte(), cmd[11])
        assertEquals(0x00.toByte(), cmd[12])
        assertEquals(0x00.toByte(), cmd[13])
        assertEquals(0x00.toByte(), cmd[14])
    }

    @Test
    fun `buildSwitchScreen has CmdGroup 0xA2 and Cmd 0x05`() {
        val turnOn = Bx5Commands.buildSwitchScreen(turnOn = true)
        val turnOff = Bx5Commands.buildSwitchScreen(turnOn = false)

        assertEquals(6, turnOn.size)                    // 5 header + 1 data
        assertEquals(0xA2.toByte(), turnOn[1])          // CmdGroup LED
        assertEquals(0x05.toByte(), turnOn[2])          // Cmd SwitchOnOffScreen
        assertEquals(0x01.toByte(), turnOn[3])          // DataLen low = 1
        assertEquals(0x00.toByte(), turnOn[4])          // DataLen high
        assertEquals(0x01.toByte(), turnOn[5])          // ScreenStatus ON
        assertEquals(0x00.toByte(), turnOff[5])         // ScreenStatus OFF
    }

    // =====================================================================
    // OFS Commands (Group 0xA1)
    // =====================================================================

    @Test
    fun `buildGetMemVolume has CmdGroup 0xA1 and Cmd 0x12`() {
        val gmv = Bx5Commands.buildGetMemVolume()

        assertEquals(5, gmv.size)
        assertEquals(0x01.toByte(), gmv[0])             // RtnReq
        assertEquals(0xA1.toByte(), gmv[1])             // CmdGroup OFS
        assertEquals(0x12.toByte(), gmv[2])             // Cmd GetMemVolume
        assertEquals(0x00.toByte(), gmv[3])             // DataLen = 0
        assertEquals(0x00.toByte(), gmv[4])
    }

    @Test
    fun `buildStartFileTransf has no data and Cmd 0x08`() {
        val sft = Bx5Commands.buildStartFileTransf()

        assertEquals(5, sft.size)
        assertEquals(0xA1.toByte(), sft[1])             // CmdGroup OFS
        assertEquals(0x08.toByte(), sft[2])             // Cmd StartFileTransf
        assertEquals(0x00.toByte(), sft[3])             // DataLen = 0
        assertEquals(0x00.toByte(), sft[4])
    }

    @Test
    fun `buildEndFileTransf has no data and Cmd 0x09`() {
        val eft = Bx5Commands.buildEndFileTransf()

        assertEquals(5, eft.size)
        assertEquals(0xA1.toByte(), eft[1])             // CmdGroup OFS
        assertEquals(0x09.toByte(), eft[2])             // Cmd EndFileTransf
        assertEquals(0x00.toByte(), eft[3])             // DataLen = 0
        assertEquals(0x00.toByte(), eft[4])
    }

    @Test
    fun `buildStartReadDir has Cmd 0x06 with fileType and dirSize`() {
        val srd = Bx5Commands.buildStartReadDir(fileType = FileType.PROGRAM, dirSize = 5)

        assertEquals(7, srd.size)                       // 5 header + 2 data
        assertEquals(0xA1.toByte(), srd[1])             // CmdGroup OFS
        assertEquals(0x06.toByte(), srd[2])             // Cmd StartReadDir
        assertEquals(0x02.toByte(), srd[3])             // DataLen low = 2
        assertEquals(0x00.toByte(), srd[4])             // DataLen high
        assertEquals(0x00.toByte(), srd[5])             // FileType = PROGRAM
        assertEquals(0x05.toByte(), srd[6])             // DirSize = 5
    }

    @Test
    fun `every FileType is encoded as its own byte in StartReadDir`() {
        for (type in FileType.entries) {
            val srd = Bx5Commands.buildStartReadDir(fileType = type)
            assertEquals(type.value, srd[5])
        }
    }

    @Test
    fun `FileType fromCode maps known codes and rejects unknown`() {
        assertEquals(FileType.PROGRAM, FileType.fromCode(0x00))
        assertEquals(FileType.CUSTOMIZE, FileType.fromCode(0x08))
        assertEquals(null, FileType.fromCode(0x09))
    }

    @Test
    fun `buildStartReadDir defaults are fileType 0 dirSize 5`() {
        val srd = Bx5Commands.buildStartReadDir()

        assertEquals(0x00.toByte(), srd[5])             // FileType = 0 default
        assertEquals(0x05.toByte(), srd[6])             // DirSize = 5 default
    }

    @Test
    fun `buildReadDirBlock has Cmd 0x07 with 2-byte LE offset`() {
        val rdb = Bx5Commands.buildReadDirBlock(dirOffset = 0)

        assertEquals(7, rdb.size)                       // 5 header + 2 data
        assertEquals(0xA1.toByte(), rdb[1])             // CmdGroup OFS
        assertEquals(0x07.toByte(), rdb[2])             // Cmd ReadDirBlock
        assertEquals(0x02.toByte(), rdb[3])             // DataLen = 2
        assertEquals(0x00.toByte(), rdb[5])             // DirOffset low
        assertEquals(0x00.toByte(), rdb[6])             // DirOffset high
    }

    @Test
    fun `buildReadDirBlock offset 300 is encoded LE`() {
        val rdb = Bx5Commands.buildReadDirBlock(dirOffset = 300) // 0x012C

        assertEquals(0x2C.toByte(), rdb[5])             // 300 & 0xFF
        assertEquals(0x01.toByte(), rdb[6])             // 300 >> 8
    }

    @Test
    fun `buildStartWriteFile has Cmd 0x02 and 14-byte data`() {
        val crc = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val swf = Bx5Commands.buildStartWriteFile(
            fileName = "P000",
            fileType = FileType.PROGRAM,
            fileLen = 1024,
            overwrite = 1,
            crc = crc,
        )

        assertEquals(19, swf.size)                      // 5 header + 14 data
        assertEquals(0xA1.toByte(), swf[1])             // CmdGroup OFS
        assertEquals(0x02.toByte(), swf[2])             // Cmd StartWriteFile
        assertEquals(0x0E.toByte(), swf[3])             // DataLen low = 14
        assertEquals(0x00.toByte(), swf[4])             // DataLen high

        // FileName (4 bytes)
        assertEquals('P'.code.toByte(), swf[5])
        assertEquals('0'.code.toByte(), swf[6])
        assertEquals('0'.code.toByte(), swf[7])
        assertEquals('0'.code.toByte(), swf[8])

        // FileType
        assertEquals(0x00.toByte(), swf[9])

        // FileLen = 1024 (0x00000400 LE)
        assertEquals(0x00.toByte(), swf[10])
        assertEquals(0x04.toByte(), swf[11])
        assertEquals(0x00.toByte(), swf[12])
        assertEquals(0x00.toByte(), swf[13])

        // Overwrite
        assertEquals(0x01.toByte(), swf[14])

        // CRC (4 bytes)
        assertEquals(0x11.toByte(), swf[15])
        assertEquals(0x22.toByte(), swf[16])
        assertEquals(0x33.toByte(), swf[17])
        assertEquals(0x44.toByte(), swf[18])
    }

    @Test
    fun `buildWriteFileBlock has Cmd 0x03 with fileName, lastFlag, offset, data`() {
        val blockData = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
        val wfb = Bx5Commands.buildWriteFileBlock(
            fileName = "P000",
            lastBlockFlag = 0,
            fileOffset = 256,   // 0x00000100
            data = blockData,
        )

        assertEquals(5 + 9 + 3, wfb.size)              // header + 9 overhead + 3 data = 17
        assertEquals(0xA1.toByte(), wfb[1])             // CmdGroup OFS
        assertEquals(0x03.toByte(), wfb[2])             // Cmd WriteFileBlock

        // DataLen = 9 + 3 = 12 (0x000C LE)
        assertEquals(0x0C.toByte(), wfb[3])
        assertEquals(0x00.toByte(), wfb[4])

        // FileName (4 bytes)
        assertEquals('P'.code.toByte(), wfb[5])
        assertEquals('0'.code.toByte(), wfb[6])
        assertEquals('0'.code.toByte(), wfb[7])
        assertEquals('0'.code.toByte(), wfb[8])

        // LastBlockFlag
        assertEquals(0x00.toByte(), wfb[9])

        // FileOffset = 256 (0x00000100 LE)
        assertEquals(0x00.toByte(), wfb[10])
        assertEquals(0x01.toByte(), wfb[11])
        assertEquals(0x00.toByte(), wfb[12])
        assertEquals(0x00.toByte(), wfb[13])

        // Block data
        assertEquals(0xAA.toByte(), wfb[14])
        assertEquals(0xBB.toByte(), wfb[15])
        assertEquals(0xCC.toByte(), wfb[16])
    }

    @Test
    fun `buildWriteFileBlock lastBlockFlag 1 for last block`() {
        val wfb = Bx5Commands.buildWriteFileBlock(
            fileName = "P000",
            lastBlockFlag = 1,
            fileOffset = 0,
            data = byteArrayOf(0x01),
        )

        assertEquals(0x01.toByte(), wfb[9])             // LastBlockFlag = 1
    }

    @Test
    fun `buildFileDelete single file has Cmd 0x01 and FileNum 1`() {
        val del = Bx5Commands.buildFileDelete(listOf("P000"))

        assertEquals(11, del.size)                      // 5 header + 2 FileNum + 4 FileName
        assertEquals(0xA1.toByte(), del[1])             // CmdGroup OFS
        assertEquals(0x01.toByte(), del[2])             // Cmd FileDelete

        // DataLen = 2 + 1*4 = 6 (0x0006 LE)
        assertEquals(0x06.toByte(), del[3])
        assertEquals(0x00.toByte(), del[4])

        // FileNum = 1
        assertEquals(0x01.toByte(), del[5])
        assertEquals(0x00.toByte(), del[6])

        // FileName (4 bytes)
        assertEquals('P'.code.toByte(), del[7])
        assertEquals('0'.code.toByte(), del[8])
        assertEquals('0'.code.toByte(), del[9])
        assertEquals('0'.code.toByte(), del[10])
    }

    @Test
    fun `buildFileDelete multiple files`() {
        val del = Bx5Commands.buildFileDelete(listOf("P000", "P001"))

        assertEquals(15, del.size)                      // 5 + 2 + 2*4 = 15
        // DataLen = 2 + 2*4 = 10
        assertEquals(0x0A.toByte(), del[3])

        // FileNum = 2
        assertEquals(0x02.toByte(), del[5])
        assertEquals(0x00.toByte(), del[6])

        // First file name
        assertEquals('P'.code.toByte(), del[7])
        // Second file name starts at offset 11
        assertEquals('P'.code.toByte(), del[11])
        assertEquals('0'.code.toByte(), del[12])
        assertEquals('0'.code.toByte(), del[13])
        assertEquals('1'.code.toByte(), del[14])
    }

    // =====================================================================
    // commandName lookup
    // =====================================================================

    @Test
    fun `commandName maps all LED commands`() {
        assertEquals("Ping", Bx5Commands.commandName(Bx5Commands.buildPing()))
        assertEquals("ProgramLock", Bx5Commands.commandName(Bx5Commands.buildProgramLock(locked = true)))
        assertEquals("SwitchScreen", Bx5Commands.commandName(Bx5Commands.buildSwitchScreen(turnOn = true)))
    }

    @Test
    fun `commandName maps all OFS commands`() {
        assertEquals("GMV", Bx5Commands.commandName(Bx5Commands.buildGetMemVolume()))
        assertEquals("SFT", Bx5Commands.commandName(Bx5Commands.buildStartFileTransf()))
        assertEquals("EFT", Bx5Commands.commandName(Bx5Commands.buildEndFileTransf()))
        assertEquals("SRD", Bx5Commands.commandName(Bx5Commands.buildStartReadDir()))
        assertEquals("RDB", Bx5Commands.commandName(Bx5Commands.buildReadDirBlock()))
        assertEquals("SWF", Bx5Commands.commandName(
            Bx5Commands.buildStartWriteFile("P000", fileLen = 10, crc = ByteArray(4)),
        ))
        assertEquals("WFB", Bx5Commands.commandName(
            Bx5Commands.buildWriteFileBlock("P000", 0, 0, byteArrayOf(1)),
        ))
        assertEquals("FileDelete", Bx5Commands.commandName(
            Bx5Commands.buildFileDelete(listOf("P000")),
        ))
    }

    @Test
    fun `commandName returns formatted hex for unknown command`() {
        val unknown = byteArrayOf(0x01, 0xFF.toByte(), 0x99.toByte(), 0x00, 0x00)
        assertEquals("cmd FF/99", Bx5Commands.commandName(unknown))
    }

    @Test
    fun `commandName returns Unknown for body smaller than 3 bytes`() {
        assertEquals("Unknown", Bx5Commands.commandName(byteArrayOf(0x01)))
        assertEquals("Unknown", Bx5Commands.commandName(byteArrayOf(0x01, 0x02)))
    }

    // =====================================================================
    // Anti-regression: old CmdGroup values MUST NOT appear
    // =====================================================================

    @Test
    fun `all LED commands use CmdGroup 0xA2 not 0x01`() {
        val commands = listOf(
            Bx5Commands.buildPing(),
            Bx5Commands.buildProgramLock(locked = false),
            Bx5Commands.buildSwitchScreen(turnOn = true),
        )
        for (cmd in commands) {
            val group = cmd[1].toInt() and 0xFF
            assertEquals("LED CmdGroup must be 0xA2", 0xA2, group)
        }
    }

    @Test
    fun `all OFS commands use CmdGroup 0xA1 not 0x02`() {
        val commands = listOf(
            Bx5Commands.buildGetMemVolume(),
            Bx5Commands.buildStartFileTransf(),
            Bx5Commands.buildEndFileTransf(),
            Bx5Commands.buildStartReadDir(),
            Bx5Commands.buildReadDirBlock(),
            Bx5Commands.buildStartWriteFile("P000", fileLen = 10, crc = ByteArray(4)),
            Bx5Commands.buildWriteFileBlock("P000", 0, 0, byteArrayOf(1)),
            Bx5Commands.buildFileDelete(listOf("P000")),
        )
        for (cmd in commands) {
            val group = cmd[1].toInt() and 0xFF
            assertEquals("OFS CmdGroup must be 0xA1", 0xA1, group)
        }
    }
}
