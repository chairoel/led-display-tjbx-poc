package com.mascill.bx.internal

import android.util.Log
import com.mascill.bx.Bx5ProtocolException
import com.mascill.bx.protocol.CRC32_SIZE
import com.mascill.bx.protocol.command.Bx5Commands
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.content.ProgramFileData
import com.mascill.bx.protocol.response.ParsedResponse
import kotlinx.coroutines.delay

private const val TAG = BX5_DEBUG_TAG

/** Batas aman loop ReadDirBlock bila controller tidak pernah kirim LastBlockFlag. */
private const val MAX_DIR_BLOCKS = 32

/** Block size for file transfer (should be less than FrameLenMax) */
private const val FILE_BLOCK_SIZE = 512

/** Jumlah byte awal tiap blok WFB yang ikut dicatat di log. */
private const val LOG_BLOCK_PREVIEW_BYTES = 8

/** Menulis program file ke controller: SFT, SRD, RDB, GMV, SWF, WFB, EFT. */
internal class Bx5FileTransfer(
    private val executor: Bx5CommandExecutor,
) {

    private suspend fun getMemoryVolume(builder: Bx5FrameBuilder): Result<ParsedResponse.MemVolume> {
        return executor.sendCommand(builder, Bx5Commands.buildGetMemVolume()).mapCatching { parsed ->
            when (parsed) {
                is ParsedResponse.MemVolume -> parsed
                else -> throw Bx5ProtocolException("Unexpected response for GetMemVolume")
            }
        }
    }

    /**
     * Transfer program file ke controller.
     *
     * Flow sesuai log TJBX.exe real (4 Nov 2026):
     * SFT → RDB → GMV → SWF → WFB → EFT → write program success
     */
    suspend fun transferProgramFile(
        builder: Bx5FrameBuilder,
        programFile: ProgramFileData,
    ): Result<Unit> {
        val fileName = programFile.fileName
        val fileType = programFile.fileType
        val fileData = programFile.data
        val fileLen = fileData.size
        val transferStartMs = System.currentTimeMillis()

        Log.i(TAG, "╔═══════════════════════════════════════════════")
        Log.i(TAG, "║ TRANSFER PROGRAM FILE")
        Log.i(TAG, "║ file=$fileName  size=$fileLen B  blockSize=$FILE_BLOCK_SIZE")
        Log.i(TAG, "║ blocks needed: ${(fileLen + FILE_BLOCK_SIZE - 1) / FILE_BLOCK_SIZE}")
        Log.i(TAG, "╚═══════════════════════════════════════════════")

        // Step 1: SFT — StartFileTransf (no data, just initiates session)
        Log.i(TAG, "▶ Step 1/6: SFT (StartFileTransf)")
        executor.emitStatus("SFT: StartFileTransf")
        executor.sendCommand(
            builder,
            Bx5Commands.buildStartFileTransf(),
        ).onFailure {
            Log.e(TAG, "✗ SFT FAILED: ${it.message}")
            return Result.failure(it)
        }
        Log.i(TAG, "✓ SFT OK")
        delay(INTER_COMMAND_DELAY_MS)

        // Step 2: SRD — StartReadDir (check existing files)
        Log.i(TAG, "▶ Step 2/6: SRD (StartReadDir) fileType=${fileType.name} dirSize=${Bx5Commands.DEFAULT_DIR_SIZE}")
        executor.emitStatus("SRD: StartReadDir")
        val rdbResult = executor.sendCommand(builder, Bx5Commands.buildStartReadDir(fileType = fileType))
        rdbResult.fold(
            onSuccess = { Log.i(TAG, "✓ SRD OK: ${executor.describe(it)}") },
            onFailure = { Log.w(TAG, "⚠ SRD failed: ${it.message}") },
        )
        // C# BxScreen.WriteProgram: SRD tanpa balasan -> throw. NACK tetap hanya peringatan.
        rdbResult.exceptionOrNull()?.takeIf { it.isNoResponse() }?.let {
            Log.e(TAG, "✗ SRD no response — transfer dibatalkan")
            return Result.failure(it)
        }
        delay(INTER_COMMAND_DELAY_MS)

        // Step 2b: RDB — ReadDirBlock sampai LastBlockFlag = 1 (C# BxScreen.WriteProgram)
        var dirOffset = 0
        for (i in 0 until MAX_DIR_BLOCKS) {
            Log.i(TAG, "▶ Step 2b: RDB (ReadDirBlock) dirOffset=$dirOffset")
            executor.emitStatus("RDB: ReadDirBlock offset=$dirOffset")
            val block = executor.sendCommand(builder, Bx5Commands.buildReadDirBlock(dirOffset))
                .getOrElse {
                    // C#: Deserialize array kosong -> exception -> WriteProgram batal.
                    if (it.isNoResponse()) {
                        Log.e(TAG, "✗ RDB no response — transfer dibatalkan")
                        return Result.failure(it)
                    }
                    Log.w(TAG, "⚠ RDB failed (ignored): ${it.message}")
                    null
                }
            delay(INTER_COMMAND_DELAY_MS)
            if (block !is ParsedResponse.DirBlock) break
            Log.i(TAG, "✓ RDB OK: files=${block.files} last=${block.lastBlock}")
            if (block.lastBlock) break
            dirOffset = block.dirOffset
        }

        // Step 3: GMV — GetMemVolume
        Log.i(TAG, "▶ Step 3/6: GMV (GetMemVolume)")
        executor.emitStatus("GMV: GetMemVolume")
        val memResult = getMemoryVolume(builder)
        memResult.fold(
            onSuccess = { memVolume ->
                Log.i(TAG, "✓ GMV OK: total=${memVolume.totalBytes} B  available=${memVolume.availableBytes} B  needed=$fileLen B")
                executor.emitStatus("GMV: avail=${memVolume.availableBytes} B, need=$fileLen B")
                if (memVolume.availableBytes < fileLen) {
                    Log.e(TAG, "✗ MEMORY NOT ENOUGH! need=$fileLen avail=${memVolume.availableBytes}")
                    return Result.failure(
                        Bx5ProtocolException(
                            "MEM not enough: need $fileLen bytes, " +
                            "available ${memVolume.availableBytes}",
                        ),
                    )
                }
            },
            onFailure = {
                // C#: GMV tanpa balasan -> Deserialize gagal -> WriteProgram batal.
                if (it.isNoResponse()) {
                    Log.e(TAG, "✗ GMV no response — transfer dibatalkan")
                    executor.emitStatus("GMV: no response — aborting")
                    return Result.failure(it)
                }
                Log.w(TAG, "⚠ GMV failed (continuing): ${it.message}")
                executor.emitStatus("GMV: Warning — could not check memory, continuing...")
            },
        )
        delay(INTER_COMMAND_DELAY_MS)

        // Step 4: SWF — StartWriteFile (fileName 4B + fileType + fileLen + overwrite + CRC-32)
        // C# BxProgramFile.CRC = 4 byte terakhir file. CRC-32 ulang atas seluruh file
        // (termasuk CRC-nya sendiri) selalu 0 → controller NACK FILE_DOWNLOAD di blok terakhir.
        val fileCrc = fileData.copyOfRange(fileLen - CRC32_SIZE, fileLen)
        Log.i(TAG, "▶ Step 4/6: SWF (StartWriteFile) file=$fileName len=$fileLen crc=${fileCrc.joinToString("") { "%02X".format(it) }}")
        executor.emitStatus("SWF: StartWriteFile file=$fileName len=$fileLen")
        executor.sendCommand(
            builder,
            Bx5Commands.buildStartWriteFile(
                fileName = fileName,
                fileType = fileType,
                fileLen = fileLen,
                overwrite = Bx5Commands.OVERWRITE_EXISTING,
                crc = fileCrc,
            ),
        ).onFailure {
            Log.e(TAG, "✗ SWF FAILED: ${it.message}")
            return Result.failure(it)
        }
        Log.i(TAG, "✓ SWF OK")
        delay(INTER_COMMAND_DELAY_MS)

        // Step 5: WFB — WriteFileBlock (loop)
        Log.i(TAG, "▶ Step 5/6: WFB (WriteFileBlock) — sending $fileLen bytes in ${FILE_BLOCK_SIZE}B blocks")
        var offset = 0
        var blockNum = 0
        val totalBlocks = (fileLen + FILE_BLOCK_SIZE - 1) / FILE_BLOCK_SIZE
        while (offset < fileLen) {
            val remaining = fileLen - offset
            val blockSize = minOf(remaining, FILE_BLOCK_SIZE)
            val blockData = fileData.copyOfRange(offset, offset + blockSize)

            blockNum++
            Log.d(TAG, "  WFB block $blockNum/$totalBlocks: offset=$offset size=$blockSize" +
                "  first$LOG_BLOCK_PREVIEW_BYTES=[${blockData.take(LOG_BLOCK_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}]")
            if (blockNum == 1 || blockNum == totalBlocks) {
                executor.emitStatus("WFB: block $blockNum/$totalBlocks offset=$offset size=$blockSize")
            }

            val isLastBlock = (offset + blockSize >= fileLen)
            executor.sendCommand(
                builder,
                Bx5Commands.buildWriteFileBlock(
                    fileName = fileName,
                    lastBlockFlag = if (isLastBlock) Bx5Commands.LAST_BLOCK else Bx5Commands.MORE_BLOCKS,
                    fileOffset = offset,
                    data = blockData,
                ),
            ).onFailure {
                    Log.e(TAG, "✗ WFB block $blockNum FAILED at offset=$offset: ${it.message}")
                    return Result.failure(it)
                }

            offset += blockSize
            delay(INTER_COMMAND_DELAY_MS)
        }
        Log.i(TAG, "✓ WFB complete: $blockNum blocks written, $offset bytes total")

        // Step 6: EFT — EndFileTransf
        Log.i(TAG, "▶ Step 6/6: EFT (EndFileTransf)")
        executor.emitStatus("EFT: EndFileTransf")
        executor.sendCommand(builder, Bx5Commands.buildEndFileTransf())
            .onFailure {
                Log.e(TAG, "✗ EFT FAILED: ${it.message}")
                return Result.failure(it)
            }
        Log.i(TAG, "✓ EFT OK")

        val elapsedMs = System.currentTimeMillis() - transferStartMs
        Log.i(TAG, "═══ TRANSFER COMPLETE in ${elapsedMs}ms ═══")
        executor.emitStatus("Transfer complete: $fileName ($fileLen B) in ${elapsedMs}ms")
        return Result.success(Unit)
    }
}
