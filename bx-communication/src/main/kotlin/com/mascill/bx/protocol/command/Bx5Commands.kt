package com.mascill.bx.protocol.command

import com.mascill.bx.protocol.frame.FrameBuilder

/**
 * BX-5 Protocol Commands.
 *
 * Each method builds the command body (without header).
 * The body is then wrapped by Bx5FrameBuilder.
 *
 * Command structure:
 * - RtnReq (1 byte): 0x01 = return expected
 * - CmdGroup (1 byte): 0xA2 (LED) or 0xA1 (OFS)
 * - Cmd (1 byte): Command ID within group
 * - DataLen (2 bytes LE): Length of following data
 * - Data (variable): Command-specific data
 *
 * Port from: https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Commands
 *
 * Command Groups:
 * - 0xA2 (162): LED commands — Ping, ProgramLock, SwitchOnOffScreen
 * - 0xA1 (161): OFS commands — File operations
 */
@Suppress("MagicNumber")
internal object Bx5Commands {

    // -------------------------------------------------------------------------
    // Command Groups — ported from AbstractLedReq.cs / AbstractOfsReq.cs
    // -------------------------------------------------------------------------
    private const val CMD_GROUP_LED: Byte = 0xA2.toByte()   // was 0x01
    private const val CMD_GROUP_OFS: Byte = 0xA1.toByte()   // was 0x02

    // -------------------------------------------------------------------------
    // LED Commands (Group 0xA2)
    // -------------------------------------------------------------------------
    private const val CMD_PING: Byte = 0x00
    private const val CMD_PROGRAM_LOCK: Byte = 0x0E         // was 0x01
    private const val CMD_SWITCH_SCREEN: Byte = 0x05        // was 0x02

    // -------------------------------------------------------------------------
    // OFS Commands (Group 0xA1)
    // -------------------------------------------------------------------------
    private const val CMD_FILE_DELETE: Byte = 0x01           // was 0x03
    private const val CMD_START_WRITE_FILE: Byte = 0x02      // was 0x13
    private const val CMD_WRITE_FILE_BLOCK: Byte = 0x03      // was 0x11
    private const val CMD_START_READ_DIR: Byte = 0x06        // was 0x01
    private const val CMD_READ_DIR_BLOCK: Byte = 0x07        // was 0x02
    private const val CMD_START_FILE_TRANSF: Byte = 0x08     // was 0x10
    private const val CMD_END_FILE_TRANSF: Byte = 0x09       // was 0x12
    private const val CMD_GET_MEM_VOLUME: Byte = 0x12        // was 0x00

    // -------------------------------------------------------------------------
    // LED Commands Implementation
    // -------------------------------------------------------------------------

    /**
     * Build Ping command (Cmd = 0x00).
     * Response: ReturnPingStatus with controller info.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Led/Ping.cs
     */
    fun buildPing(): ByteArray {
        return byteArrayOf(
            0x01,               // RtnReq
            CMD_GROUP_LED,      // CmdGroup = 0xA2
            CMD_PING,           // Cmd = 0x00
            0x00, 0x00,         // DataLen = 0
        )
    }

    /**
     * Build ProgramLock command (Cmd = 0x0E).
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Led/ProgramLock.cs
     *
     * @param locked true = lock, false = unlock
     * @param programName Program name, truncated/padded to 4 bytes (default "P000")
     */
    fun buildProgramLock(
        locked: Boolean,
        programName: String = "P000",
    ): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_LED)                // CmdGroup = 0xA2
        fb.appendByte(CMD_PROGRAM_LOCK)             // Cmd = 0x0E
        fb.appendInt(10, 2)                         // DataLen = 10
        fb.appendByte(0x01)                         // Nonvolatile = save to flash
        fb.appendByte(if (locked) 0x01 else 0x00)   // Locked
        fb.appendString(programName, 4)             // ProgramName (4 byte)
        fb.appendInt(0, 4)                          // LockDuration = 0 (permanent)
        return fb.buffer
    }

    /**
     * Build SwitchOnOffScreen command (Cmd = 0x05).
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Led/SwitchOnOffScreen.cs
     *
     * @param turnOn true to turn on display, false to turn off
     */
    fun buildSwitchScreen(turnOn: Boolean): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_LED)                // CmdGroup = 0xA2
        fb.appendByte(CMD_SWITCH_SCREEN)            // Cmd = 0x05
        fb.appendInt(1, 2)                          // DataLen = 1
        fb.appendByte(if (turnOn) 0x01 else 0x00)   // ScreenStatus
        return fb.buffer
    }

    // -------------------------------------------------------------------------
    // OFS (Onbon File System) Commands Implementation
    // -------------------------------------------------------------------------

    /**
     * Build GetMemVolume command (Cmd = 0x12).
     * Response: ReturnMemVolume with total and available memory.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/GetMemVolume.cs
     */
    fun buildGetMemVolume(): ByteArray {
        return byteArrayOf(
            0x01,               // RtnReq
            CMD_GROUP_OFS,      // CmdGroup = 0xA1
            CMD_GET_MEM_VOLUME, // Cmd = 0x12
            0x00, 0x00,         // DataLen = 0
        )
    }

    /**
     * Build StartFileTransf command (Cmd = 0x08).
     * Initiates file transfer session. No data payload.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartFileTransf.cs
     */
    fun buildStartFileTransf(): ByteArray {
        return byteArrayOf(
            0x01,                   // RtnReq
            CMD_GROUP_OFS,          // CmdGroup = 0xA1
            CMD_START_FILE_TRANSF,  // Cmd = 0x08
            0x00, 0x00,             // DataLen = 0
        )
    }

    /**
     * Build EndFileTransf command (Cmd = 0x09).
     * Signals end of file transfer session.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/EndFileTransf.cs
     */
    fun buildEndFileTransf(): ByteArray {
        return byteArrayOf(
            0x01,               // RtnReq
            CMD_GROUP_OFS,      // CmdGroup = 0xA1
            CMD_END_FILE_TRANSF, // Cmd = 0x09
            0x00, 0x00,         // DataLen = 0
        )
    }

    /**
     * Build StartReadDir command (Cmd = 0x06).
     * Initiates directory listing.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartReadDir.cs
     *
     * @param fileType Type of files to list (0 = PROGRAM)
     * @param dirSize Max directory entries to return
     */
    fun buildStartReadDir(fileType: Int = 0, dirSize: Int = 5): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_OFS)                // CmdGroup = 0xA1
        fb.appendByte(CMD_START_READ_DIR)           // Cmd = 0x06
        fb.appendInt(2, 2)                          // DataLen = 2
        fb.appendByte(fileType.toByte())            // FileType
        fb.appendByte(dirSize.toByte())             // DirSize
        return fb.buffer
    }

    /**
     * Build ReadDirBlock command (Cmd = 0x07).
     * Reads a block of directory entries.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/ReadDirBlock.cs
     *
     * @param dirOffset Offset into directory (2 byte LE)
     */
    fun buildReadDirBlock(dirOffset: Int = 0): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_OFS)                // CmdGroup = 0xA1
        fb.appendByte(CMD_READ_DIR_BLOCK)           // Cmd = 0x07
        fb.appendInt(2, 2)                          // DataLen = 2
        fb.appendInt(dirOffset, 2)                  // DirOffset (2 byte LE)
        return fb.buffer
    }

    /**
     * Build StartWriteFile command (Cmd = 0x02).
     * Called after StartFileTransf and directory/memory checks.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartWriteFile.cs
     *
     * @param fileName File name, truncated/padded to 4 bytes (e.g. "P000")
     * @param fileType File type (0 = PROGRAM)
     * @param fileLen Total file length in bytes
     * @param overwrite 1 = overwrite existing file
     * @param crc CRC-32 of the program file data (4 bytes LE)
     */
    fun buildStartWriteFile(
        fileName: String,
        fileType: Int = 0,
        fileLen: Int,
        overwrite: Int = 1,
        crc: ByteArray,
    ): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_OFS)                // CmdGroup = 0xA1
        fb.appendByte(CMD_START_WRITE_FILE)         // Cmd = 0x02
        fb.appendInt(14, 2)                         // DataLen = 14
        fb.appendString(fileName, 4)                // FileName (4 byte)
        fb.appendByte(fileType.toByte())            // FileType
        fb.appendInt(fileLen, 4)                    // FileLen (4 byte LE)
        fb.appendByte(overwrite.toByte())           // Overwrite
        fb.appendBytes(crc)                         // CRC (4 byte)
        return fb.buffer
    }

    /**
     * Build WriteFileBlock command (Cmd = 0x03).
     * Sends a chunk of file data.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/WriteFileBlock.cs
     *
     * @param fileName File name, truncated/padded to 4 bytes (e.g. "P000")
     * @param lastBlockFlag 0 = more blocks coming, 1 = last block
     * @param fileOffset Offset within the file (4 byte LE)
     * @param data Block data to write
     */
    fun buildWriteFileBlock(
        fileName: String,
        lastBlockFlag: Int,
        fileOffset: Int,
        data: ByteArray,
    ): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_OFS)                // CmdGroup = 0xA1
        fb.appendByte(CMD_WRITE_FILE_BLOCK)         // Cmd = 0x03
        fb.appendInt(9 + data.size, 2)              // DataLen = 9 + data.size
        fb.appendString(fileName, 4)                // FileName (4 byte)
        fb.appendByte(lastBlockFlag.toByte())       // LastBlockFlag
        fb.appendInt(fileOffset, 4)                 // FileOffset (4 byte LE)
        fb.appendBytes(data)                        // Block data
        return fb.buffer
    }

    /**
     * Build FileDelete command (Cmd = 0x01).
     * Deletes one or more files from controller.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/FileDelete.cs
     *
     * @param fileNames List of file names to delete (each truncated/padded to 4 bytes)
     */
    fun buildFileDelete(fileNames: List<String>): ByteArray {
        val fb = FrameBuilder()
        fb.appendByte(0x01)                         // RtnReq
        fb.appendByte(CMD_GROUP_OFS)                // CmdGroup = 0xA1
        fb.appendByte(CMD_FILE_DELETE)              // Cmd = 0x01
        fb.appendInt(2 + fileNames.size * 4, 2)     // DataLen
        fb.appendInt(fileNames.size, 2)             // FileNum (2 byte LE)
        for (name in fileNames) {
            fb.appendString(name, 4)                // FileName (4 byte each)
        }
        return fb.buffer
    }

    // -------------------------------------------------------------------------
    // Helper Methods
    // -------------------------------------------------------------------------

    /**
     * Nama singkat perintah dari body, untuk log.
     * Layout body: RtnReq(1) + CmdGroup(1) + Cmd(1) + DataLen(2) + Data(N).
     */
    fun commandName(body: ByteArray): String {
        if (body.size < 3) return "Unknown"
        val group = body[1].toInt() and 0xFF
        val cmd = body[2].toInt() and 0xFF
        return when (group to cmd) {
            0xA2 to 0x00 -> "Ping"
            0xA2 to 0x0E -> "ProgramLock"
            0xA2 to 0x05 -> "SwitchScreen"
            0xA1 to 0x01 -> "FileDelete"
            0xA1 to 0x02 -> "SWF"
            0xA1 to 0x03 -> "WFB"
            0xA1 to 0x06 -> "SRD"
            0xA1 to 0x07 -> "RDB"
            0xA1 to 0x08 -> "SFT"
            0xA1 to 0x09 -> "EFT"
            0xA1 to 0x12 -> "GMV"
            else -> "cmd %02X/%02X".format(group, cmd)
        }
    }
}

/**
 * File types on ONBON controller.
 */
@Suppress("MagicNumber")
internal enum class FileType(val value: Byte) {
    PROGRAM(0x00),
    CONTROL_CONFIG(0x01),
    SCAN_CONFIG(0x02),
    PLAYING_LIST(0x03),
    FIRMWARE(0x04),
    FONT_LIBRARY(0x05),
    LOG_FILE(0x06),
    INFO_LIBRARY(0x07),
    CUSTOMIZE(0x08),
}
