package com.mascill.bx.protocol.command

import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.CMD_END_FILE_TRANSF
import com.mascill.bx.protocol.CMD_FILE_DELETE
import com.mascill.bx.protocol.CMD_GET_MEM_VOLUME
import com.mascill.bx.protocol.CMD_GROUP_LED
import com.mascill.bx.protocol.CMD_GROUP_OFS
import com.mascill.bx.protocol.CMD_PING
import com.mascill.bx.protocol.CMD_PROGRAM_LOCK
import com.mascill.bx.protocol.CMD_READ_DIR_BLOCK
import com.mascill.bx.protocol.CMD_START_FILE_TRANSF
import com.mascill.bx.protocol.CMD_START_READ_DIR
import com.mascill.bx.protocol.CMD_START_WRITE_FILE
import com.mascill.bx.protocol.CMD_SWITCH_SCREEN
import com.mascill.bx.protocol.CMD_WRITE_FILE_BLOCK
import com.mascill.bx.protocol.DEFAULT_PROGRAM_NAME
import com.mascill.bx.protocol.FILE_NAME_SIZE
import com.mascill.bx.protocol.FLAG_CLEAR
import com.mascill.bx.protocol.FLAG_SET
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.SIZE_INT32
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
 *
 * Group and command ids live in `BxProtocolConstants.kt` because the response parser uses them too.
 */
internal object Bx5Commands {

    /** RtnReq value that asks the controller to reply. */
    private const val RTN_REQ = 0x01

    /** Index of CmdGroup in the body: RtnReq(1) + CmdGroup(1) + Cmd(1) + ... */
    private const val BODY_GROUP_INDEX = 1

    /** Index of Cmd in the body. */
    private const val BODY_CMD_INDEX = 2

    /** LockDuration of 0: the lock does not expire. */
    private const val LOCK_DURATION_PERMANENT = 0

    /** Directory entries requested by StartReadDir when the caller does not set a count. */
    const val DEFAULT_DIR_SIZE = 5

    /** Overwrite flag: replace a file that already exists. */
    const val OVERWRITE_EXISTING = FLAG_SET

    /** LastBlockFlag: this block is the end of the file. */
    const val LAST_BLOCK = FLAG_SET

    /** LastBlockFlag: more blocks follow. */
    const val MORE_BLOCKS = FLAG_CLEAR

    /**
     * Assemble a command body: RtnReq + CmdGroup + Cmd + DataLen(2, LE) + [data].
     *
     * DataLen is the size of [data].
     */
    private fun buildCommand(group: Int, cmd: Int, data: ByteArray = byteArrayOf()): ByteArray {
        val fb = FrameBuilder()
        fb.appendInt(RTN_REQ, SIZE_BYTE)    // RtnReq
        fb.appendInt(group, SIZE_BYTE)      // CmdGroup
        fb.appendInt(cmd, SIZE_BYTE)        // Cmd
        fb.appendInt(data.size, SIZE_INT16) // DataLen
        fb.appendBytes(data)                // Data
        return fb.buffer
    }

    // -------------------------------------------------------------------------
    // LED Commands Implementation
    // -------------------------------------------------------------------------

    /**
     * Build Ping command (Cmd = 0x00).
     * Response: ReturnPingStatus with controller info.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Led/Ping.cs
     */
    fun buildPing(): ByteArray = buildCommand(CMD_GROUP_LED, CMD_PING)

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
        programName: String = DEFAULT_PROGRAM_NAME,
    ): ByteArray {
        val data = FrameBuilder()
        data.appendInt(FLAG_SET, SIZE_BYTE)                         // Nonvolatile = save to flash
        data.appendInt(if (locked) FLAG_SET else FLAG_CLEAR, SIZE_BYTE) // Locked
        data.appendString(programName, FILE_NAME_SIZE)              // ProgramName (4 byte)
        data.appendInt(LOCK_DURATION_PERMANENT, SIZE_INT32)         // LockDuration (4 byte LE)
        return buildCommand(CMD_GROUP_LED, CMD_PROGRAM_LOCK, data.buffer)
    }

    /**
     * Build SwitchOnOffScreen command (Cmd = 0x05).
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Led/SwitchOnOffScreen.cs
     *
     * @param turnOn true to turn on display, false to turn off
     */
    fun buildSwitchScreen(turnOn: Boolean): ByteArray {
        val data = FrameBuilder()
        data.appendInt(if (turnOn) FLAG_SET else FLAG_CLEAR, SIZE_BYTE) // ScreenStatus
        return buildCommand(CMD_GROUP_LED, CMD_SWITCH_SCREEN, data.buffer)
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
    fun buildGetMemVolume(): ByteArray = buildCommand(CMD_GROUP_OFS, CMD_GET_MEM_VOLUME)

    /**
     * Build StartFileTransf command (Cmd = 0x08).
     * Initiates file transfer session. No data payload.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartFileTransf.cs
     */
    fun buildStartFileTransf(): ByteArray = buildCommand(CMD_GROUP_OFS, CMD_START_FILE_TRANSF)

    /**
     * Build EndFileTransf command (Cmd = 0x09).
     * Signals end of file transfer session.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/EndFileTransf.cs
     */
    fun buildEndFileTransf(): ByteArray = buildCommand(CMD_GROUP_OFS, CMD_END_FILE_TRANSF)

    /**
     * Build StartReadDir command (Cmd = 0x06).
     * Initiates directory listing.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartReadDir.cs
     *
     * @param fileType Type of files to list
     * @param dirSize Max directory entries to return
     */
    fun buildStartReadDir(
        fileType: FileType = FileType.PROGRAM,
        dirSize: Int = DEFAULT_DIR_SIZE,
    ): ByteArray {
        val data = FrameBuilder()
        data.appendInt(fileType.code, SIZE_BYTE) // FileType
        data.appendInt(dirSize, SIZE_BYTE)       // DirSize
        return buildCommand(CMD_GROUP_OFS, CMD_START_READ_DIR, data.buffer)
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
        val data = FrameBuilder()
        data.appendInt(dirOffset, SIZE_INT16) // DirOffset (2 byte LE)
        return buildCommand(CMD_GROUP_OFS, CMD_READ_DIR_BLOCK, data.buffer)
    }

    /**
     * Build StartWriteFile command (Cmd = 0x02).
     * Called after StartFileTransf and directory/memory checks.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/StartWriteFile.cs
     *
     * @param fileName File name, truncated/padded to 4 bytes (e.g. "P000")
     * @param fileType File type
     * @param fileLen Total file length in bytes
     * @param overwrite 1 = overwrite existing file
     * @param crc CRC-32 of the program file data (4 bytes LE)
     */
    fun buildStartWriteFile(
        fileName: String,
        fileType: FileType = FileType.PROGRAM,
        fileLen: Int,
        overwrite: Int = OVERWRITE_EXISTING,
        crc: ByteArray,
    ): ByteArray {
        val data = FrameBuilder()
        data.appendString(fileName, FILE_NAME_SIZE) // FileName (4 byte)
        data.appendInt(fileType.code, SIZE_BYTE)         // FileType
        data.appendInt(fileLen, SIZE_INT32)         // FileLen (4 byte LE)
        data.appendInt(overwrite, SIZE_BYTE)        // Overwrite
        data.appendBytes(crc)                       // CRC (4 byte)
        return buildCommand(CMD_GROUP_OFS, CMD_START_WRITE_FILE, data.buffer)
    }

    /**
     * Build WriteFileBlock command (Cmd = 0x03).
     * Sends a chunk of file data.
     *
     * Ref: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Commands/Ofs/WriteFileBlock.cs
     *
     * @param fileName File name, truncated/padded to 4 bytes (e.g. "P000")
     * @param lastBlockFlag [MORE_BLOCKS] = more blocks coming, [LAST_BLOCK] = last block
     * @param fileOffset Offset within the file (4 byte LE)
     * @param data Block data to write
     */
    fun buildWriteFileBlock(
        fileName: String,
        lastBlockFlag: Int,
        fileOffset: Int,
        data: ByteArray,
    ): ByteArray {
        val payload = FrameBuilder()
        payload.appendString(fileName, FILE_NAME_SIZE) // FileName (4 byte)
        payload.appendInt(lastBlockFlag, SIZE_BYTE)    // LastBlockFlag
        payload.appendInt(fileOffset, SIZE_INT32)      // FileOffset (4 byte LE)
        payload.appendBytes(data)                      // Block data
        return buildCommand(CMD_GROUP_OFS, CMD_WRITE_FILE_BLOCK, payload.buffer)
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
        val data = FrameBuilder()
        data.appendInt(fileNames.size, SIZE_INT16) // FileNum (2 byte LE)
        for (name in fileNames) {
            data.appendString(name, FILE_NAME_SIZE) // FileName (4 byte each)
        }
        return buildCommand(CMD_GROUP_OFS, CMD_FILE_DELETE, data.buffer)
    }

    // -------------------------------------------------------------------------
    // Helper Methods
    // -------------------------------------------------------------------------

    /**
     * Short command name taken from [body], for logs.
     *
     * Body layout: RtnReq(1) + CmdGroup(1) + Cmd(1) + DataLen(2) + Data(N).
     * Returns `Unknown` when the body is too short to hold a command id.
     */
    fun commandName(body: ByteArray): String {
        if (body.size <= BODY_CMD_INDEX) return "Unknown"
        val group = body[BODY_GROUP_INDEX].toInt() and BYTE_MASK
        val cmd = body[BODY_CMD_INDEX].toInt() and BYTE_MASK
        return when (group to cmd) {
            CMD_GROUP_LED to CMD_PING -> "Ping"
            CMD_GROUP_LED to CMD_PROGRAM_LOCK -> "ProgramLock"
            CMD_GROUP_LED to CMD_SWITCH_SCREEN -> "SwitchScreen"
            CMD_GROUP_OFS to CMD_FILE_DELETE -> "FileDelete"
            CMD_GROUP_OFS to CMD_START_WRITE_FILE -> "SWF"
            CMD_GROUP_OFS to CMD_WRITE_FILE_BLOCK -> "WFB"
            CMD_GROUP_OFS to CMD_START_READ_DIR -> "SRD"
            CMD_GROUP_OFS to CMD_READ_DIR_BLOCK -> "RDB"
            CMD_GROUP_OFS to CMD_START_FILE_TRANSF -> "SFT"
            CMD_GROUP_OFS to CMD_END_FILE_TRANSF -> "EFT"
            CMD_GROUP_OFS to CMD_GET_MEM_VOLUME -> "GMV"
            else -> "cmd %02X/%02X".format(group, cmd)
        }
    }
}
