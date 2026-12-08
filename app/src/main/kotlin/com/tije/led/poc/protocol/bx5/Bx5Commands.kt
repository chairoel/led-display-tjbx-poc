package com.tije.led.poc.protocol.bx5

/**
 * BX-5 Protocol Commands.
 *
 * Each method builds the command body (without header).
 * The body is then wrapped by Bx5FrameBuilder.
 *
 * Command structure:
 * - RtnReq (1 byte): 0x00 = no return expected, 0x01 = return expected
 * - CmdGroup (1 byte): Command group
 * - Cmd (1 byte): Command ID within group
 * - DataLen (2 bytes LE): Length of following data
 * - Data (variable): Command-specific data
 *
 * Command Groups:
 * - 0x01: LED commands (Ping, ProgramLock, SwitchScreen)
 * - 0x02: OFS commands (File operations)
 */
@Suppress("MagicNumber")
object Bx5Commands {

    // -------------------------------------------------------------------------
    // Command Groups
    // -------------------------------------------------------------------------
    private const val CMD_GROUP_LED: Byte = 0x01
    private const val CMD_GROUP_OFS: Byte = 0x02

    // -------------------------------------------------------------------------
    // LED Commands (Group 0x01)
    // -------------------------------------------------------------------------
    private const val CMD_PING: Byte = 0x00
    private const val CMD_PROGRAM_LOCK: Byte = 0x01
    private const val CMD_SWITCH_SCREEN: Byte = 0x02

    // -------------------------------------------------------------------------
    // OFS Commands (Group 0x02)
    // -------------------------------------------------------------------------
    private const val CMD_GET_MEM_VOLUME: Byte = 0x00
    private const val CMD_START_READ_DIR: Byte = 0x01
    private const val CMD_READ_DIR_BLOCK: Byte = 0x02
    private const val CMD_FILE_DELETE: Byte = 0x03
    private const val CMD_START_FILE_TRANSF: Byte = 0x10
    private const val CMD_WRITE_FILE_BLOCK: Byte = 0x11
    private const val CMD_END_FILE_TRANSF: Byte = 0x12
    private const val CMD_START_WRITE_FILE: Byte = 0x13  // SWF — berdasarkan log TJBX.exe real

    // -------------------------------------------------------------------------
    // LED Commands Implementation
    // -------------------------------------------------------------------------

    /**
     * Build Ping command.
     * Response: ReturnPingStatus with controller info.
     */
    fun buildPing(): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_LED,
            cmd = CMD_PING,
            data = byteArrayOf(),
        )
    }

    /**
     * Build ProgramLock command.
     *
     * @param lockType Lock operation type
     * @param programName Optional program name for locking specific program
     * @param lockDuration Lock duration in seconds (0 = permanent until unlock)
     */
    fun buildProgramLock(
        lockType: ProgramLockType,
        programName: String = "",
        lockDuration: Int = 0,
    ): ByteArray {
        val data = mutableListOf<Byte>()

        // Nonvolatile flag (save to flash)
        data.add(
            when (lockType) {
                ProgramLockType.SAVE_NO_POWER, ProgramLockType.UNSAVE_NO_POWER -> 0x01
                else -> 0x00
            },
        )

        // Locked flag
        data.add(
            when (lockType) {
                ProgramLockType.LOCK, ProgramLockType.SAVE_NO_POWER -> 0x01
                ProgramLockType.UNLOCK, ProgramLockType.UNSAVE_NO_POWER -> 0x00
            },
        )

        // Program name (null-terminated, max 16 bytes)
        val nameBytes = Bx5ByteUtils.fixedLengthString(programName, 16)
        data.addAll(nameBytes.toList())

        // Lock duration (4 bytes LE)
        data.addAll(Bx5ByteUtils.toIntLE(lockDuration).toList())

        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_LED,
            cmd = CMD_PROGRAM_LOCK,
            data = data.toByteArray(),
        )
    }

    /**
     * Build SwitchOnOffScreen command.
     *
     * @param turnOn true to turn on display, false to turn off
     */
    fun buildSwitchScreen(turnOn: Boolean): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_LED,
            cmd = CMD_SWITCH_SCREEN,
            data = byteArrayOf(if (turnOn) 0x01 else 0x00),
        )
    }

    // -------------------------------------------------------------------------
    // OFS (Onbon File System) Commands Implementation
    // -------------------------------------------------------------------------

    /**
     * Build GetMemVolume command.
     * Response: ReturnMemVolume with total and available memory.
     */
    fun buildGetMemVolume(): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_GET_MEM_VOLUME,
            data = byteArrayOf(),
        )
    }

    /**
     * Build StartFileTransf command.
     * Initiates file transfer to controller.
     *
     * @param fileName File name (max 16 chars, null-terminated)
     * @param fileLen Total file length in bytes
     * @param overwrite true to overwrite existing file
     */
    fun buildStartFileTransf(
        fileName: String,
        fileLen: Int,
        overwrite: Boolean = true,
    ): ByteArray {
        val data = mutableListOf<Byte>()

        // File name (16 bytes, null-padded)
        data.addAll(Bx5ByteUtils.fixedLengthString(fileName, 16).toList())

        // File length (4 bytes LE)
        data.addAll(Bx5ByteUtils.toIntLE(fileLen).toList())

        // Overwrite flag
        data.add(if (overwrite) 0x01 else 0x00)

        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_START_FILE_TRANSF,
            data = data.toByteArray(),
        )
    }

    /**
     * Build WriteFileBlock command.
     * Sends a chunk of file data.
     *
     * @param fileOffset Offset within the file
     * @param blockData Block data to write
     */
    fun buildWriteFileBlock(fileOffset: Int, blockData: ByteArray): ByteArray {
        val data = mutableListOf<Byte>()

        // File offset (4 bytes LE)
        data.addAll(Bx5ByteUtils.toIntLE(fileOffset).toList())

        // Block data
        data.addAll(blockData.toList())

        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_WRITE_FILE_BLOCK,
            data = data.toByteArray(),
        )
    }

    /**
     * Build EndFileTransf command.
     * Signals end of file transfer.
     */
    fun buildEndFileTransf(): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_END_FILE_TRANSF,
            data = byteArrayOf(),
        )
    }

    /**
     * Build StartWriteFile command (SWF).
     * Dipanggil setelah StartFileTransf dan sebelum WriteFileBlock.
     *
     * Berdasarkan log TJBX.exe: SFT → RDB → GMV → SWF → WFB → EFT
     * SWF menandai bahwa data siap ditulis ke flash
     * setelah directory dan memory sudah diverifikasi.
     *
     * CATATAN: Command ID 0x13 adalah best guess berdasarkan sequential numbering.
     * Jika controller reject (NACK), alternatif: 0x14, 0x20.
     *
     * @param fileName File name yang akan ditulis
     * @param fileLen Total file length in bytes
     */
    fun buildStartWriteFile(
        fileName: String,
        fileLen: Int,
    ): ByteArray {
        val data = mutableListOf<Byte>()

        // File name (16 bytes, null-padded)
        data.addAll(Bx5ByteUtils.fixedLengthString(fileName, 16).toList())

        // File length (4 bytes LE)
        data.addAll(Bx5ByteUtils.toIntLE(fileLen).toList())

        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_START_WRITE_FILE,
            data = data.toByteArray(),
        )
    }

    /**
     * Build FileDelete command.
     * Deletes a file from controller.
     *
     * @param fileName File name to delete
     */
    fun buildFileDelete(fileName: String): ByteArray {
        val data = Bx5ByteUtils.fixedLengthString(fileName, 16)
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_FILE_DELETE,
            data = data,
        )
    }

    /**
     * Build StartReadDir command.
     * Initiates directory listing.
     *
     * @param fileType Type of files to list
     */
    fun buildStartReadDir(fileType: FileType = FileType.PROGRAM): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_START_READ_DIR,
            data = byteArrayOf(fileType.value),
        )
    }

    /**
     * Build ReadDirBlock command.
     * Reads a block of directory entries.
     *
     * @param blockIndex Block index to read
     */
    fun buildReadDirBlock(blockIndex: Int = 0): ByteArray {
        return buildCommand(
            rtnReq = 0x01,
            cmdGroup = CMD_GROUP_OFS,
            cmd = CMD_READ_DIR_BLOCK,
            data = Bx5ByteUtils.toIntLE(blockIndex),
        )
    }

    // -------------------------------------------------------------------------
    // Helper Methods
    // -------------------------------------------------------------------------

    private fun buildCommand(
        rtnReq: Byte,
        cmdGroup: Byte,
        cmd: Byte,
        data: ByteArray,
    ): ByteArray {
        val buffer = mutableListOf<Byte>()

        buffer.add(rtnReq)
        buffer.add(cmdGroup)
        buffer.add(cmd)

        // DataLen: 2 bytes LE
        val dataLen = data.size
        buffer.add((dataLen and 0xFF).toByte())
        buffer.add((dataLen shr 8 and 0xFF).toByte())

        // Data
        buffer.addAll(data.toList())

        return buffer.toByteArray()
    }

    /**
     * Nama singkat perintah dari body (tanpa header), untuk log kirim.
     * Layout body: RtnReq, CmdGroup, Cmd, DataLen, Data.
     */
    fun commandName(body: ByteArray): String {
        if (body.size < 3) return "Unknown"
        val group = body[1].toInt() and 0xFF
        val cmd = body[2].toInt() and 0xFF
        return when (group to cmd) {
            0x01 to 0x00 -> "Ping"
            0x01 to 0x01 -> "ProgramLock"
            0x01 to 0x02 -> "SwitchScreen"
            0x02 to 0x00 -> "GMV"
            0x02 to 0x01 -> "RDB"
            0x02 to 0x02 -> "ReadDirBlock"
            0x02 to 0x03 -> "FileDelete"
            0x02 to 0x10 -> "SFT"
            0x02 to 0x11 -> "WFB"
            0x02 to 0x12 -> "EFT"
            0x02 to 0x13 -> "SWF"
            else -> "cmd %02X/%02X".format(group, cmd)
        }
    }
}

/**
 * Program lock operation types.
 */
enum class ProgramLockType {
    /** Lock program display */
    LOCK,
    /** Unlock program display */
    UNLOCK,
    /** Save current program to flash (non-volatile) */
    SAVE_NO_POWER,
    /** Unsave current program from flash */
    UNSAVE_NO_POWER,
}

/**
 * File types on ONBON controller.
 */
@Suppress("MagicNumber")
enum class FileType(val value: Byte) {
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
