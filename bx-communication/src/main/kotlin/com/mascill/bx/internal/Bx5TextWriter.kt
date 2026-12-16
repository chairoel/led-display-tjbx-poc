package com.mascill.bx.internal

import android.util.Log
import com.mascill.bx.BtidSections
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.content.Bx5BitmapRenderer
import com.mascill.bx.protocol.content.Bx5ProgramFile

private const val TAG = BX5_DEBUG_TAG

/** Jumlah byte awal program file yang ikut dicatat di log. */
private const val PROGRAM_FILE_PREVIEW_BYTES = 64

/** Payload tidak punya teks untuk BTID screen ini. Screen dilewati, bukan gagal. */
internal class NoMatchingText : Exception()

/** Mengubah payload teks jadi program file untuk satu screen, lalu menulisnya. */
internal class Bx5TextWriter(
    private val executor: Bx5CommandExecutor,
    private val fileTransfer: Bx5FileTransfer,
) {

    suspend fun write(
        builder: Bx5FrameBuilder,
        screenConfig: Bx5ScreenConfig,
        payload: RunningTextPayload,
        sections: BtidSections,
    ): Result<Unit> {
        return try {
            // ── DEBUG: Log payload detail ──
            Log.i(TAG, "┌─────────────────────────────────────────────────")
            Log.i(TAG, "│ SEND TEXT — START")
            Log.i(TAG, "│ Indoor  enabled=${payload.indoor.enabled}" +
                "  static=\"${payload.indoor.staticText}\"" +
                "  dynamic=\"${payload.indoor.dynamicText}\"" +
                "  color=${payload.indoor.staticColor}")
            Log.i(TAG, "│ Side    enabled=${payload.side.enabled}" +
                "  static=\"${payload.side.staticText}\"" +
                "  dynamic=\"${payload.side.dynamicText}\"" +
                "  color=${payload.side.staticColor}")
            Log.i(TAG, "│ Front   enabled=${payload.frontRear.enabled}" +
                "  static=\"${payload.frontRear.staticText}\"" +
                "  dynamic=\"${payload.frontRear.dynamicText}\"" +
                "  color=${payload.frontRear.staticColor}")
            Log.i(TAG, "│ Screen: ${screenConfig.width}x${screenConfig.height}" +
                "  colorType=${screenConfig.colorType}" +
                "  fontSize=${screenConfig.fontSize}" +
                "  addr=${screenConfig.controllerAddress}")
            Log.i(TAG, "└─────────────────────────────────────────────────")

            // BTID diisi per screen di kartu config. Bagian teks dipilih preset yang dikirim app.
            val screenId = screenConfig.controllerAddress
            val btid = screenConfig.btid.trim()
            val section = sections.section(payload, btid)
            if (section == null) {
                Log.w(TAG, "Screen $screenId BTID '$btid' tidak dikenal, dilewati")
                return Result.failure(NoMatchingText())
            }
            Log.i(TAG, "Screen $screenId listens to $btid; other prefixes are ignored")
            executor.emitStatus("Screen $screenId hanya menerima $btid")
            val areas = Bx5TextSegments.fromPayload(
                section = section,
                screenWidth = screenConfig.width,
                fontSize = screenConfig.fontSize,
                scrollSpeed = screenConfig.scrollSpeed,
                measureTextWidth = Bx5BitmapRenderer::measureCaptionWidth,
            )
            Log.i(TAG, "TextCaptionAreas generated: ${areas.size} area(s)")
            areas.forEachIndexed { i, area ->
                Log.d(TAG, "  Area[$i]: text=\"${area.text}\"" +
                    "  color=0x${"%08X".format(area.textColor)}" +
                    "  fontSize=${area.fontSize}" +
                    "  scrollSpeed=${area.scrollSpeed}" +
                    "  displayMode=${area.displayMode}")
            }
            if (areas.isEmpty()) {
                Log.w(TAG, "Screen $screenId ($btid) has no matching text; panel left unchanged")
                return Result.failure(NoMatchingText())
            }

            // 1 area (teks tunggal) atau 2 area (statis kiri + berjalan kanan), seperti TJBX
            Log.d(TAG, "Generating program file for ${areas.size} area(s)...")
            val programFile = Bx5ProgramFile.generateProgramFile(
                areas = areas,
                screenWidth = screenConfig.width,
                screenHeight = screenConfig.height,
                colorType = screenConfig.colorType,
                measureTextWidth = Bx5BitmapRenderer::measureCaptionWidth,
            )
            Log.i(TAG, "┌── PROGRAM FILE ──")
            Log.i(TAG, "│ fileName=${programFile.fileName}")
            Log.i(TAG, "│ dataSize=${programFile.data.size} bytes")
            Log.i(TAG, "│ bitmapSize=${programFile.bitmapWidth}x${programFile.bitmapHeight}")
            Log.i(TAG, "│ first $PROGRAM_FILE_PREVIEW_BYTES bytes: ${programFile.data.take(PROGRAM_FILE_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}")
            Log.i(TAG, "└──────────────────")
            executor.emitStatus("Program file: ${programFile.fileName} (${programFile.data.size} B)" +
                "  bitmap=${programFile.bitmapWidth}x${programFile.bitmapHeight}")

            // Execute WriteProgram flow (sesuai log TJBX.exe real)
            // Flow: SFT → RDB → GMV → SWF → WFB → EFT
            // ProgramLock(UNLOCK) dipanggil di sendText, sekali per screen yang online
            Log.i(TAG, "Starting transfer flow: SFT → RDB → GMV → SWF → WFB → EFT")
            fileTransfer.transferProgramFile(builder, programFile)
                .onFailure {
                    Log.e(TAG, "transferProgramFile FAILED: ${it.message}", it)
                    return Result.failure(it)
                }

            executor.emitStatus("Write program success! file=${programFile.fileName} ${programFile.data.size} B")
            Log.i(TAG, "✅ SEND TEXT — COMPLETE")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "SendText EXCEPTION: ${e.message}", e)
            executor.emitError("SendText failed: ${e.message}")
            Result.failure(e)
        }
    }
}
