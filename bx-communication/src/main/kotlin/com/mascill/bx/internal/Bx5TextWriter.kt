package com.mascill.bx.internal

import android.util.Log
import com.mascill.bx.BtidSections
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.content.Bx5BitmapRenderer
import com.mascill.bx.protocol.content.Bx5ProgramFile

/** Logcat tag for turning a payload into a program file. */
private const val TAG = BX5_DEBUG_TAG

/** Number of leading program-file bytes included in the log. */
private const val PROGRAM_FILE_PREVIEW_BYTES = 64

/**
 * The payload has no text for this screen's BTID.
 *
 * The screen is skipped. This is not a transfer failure.
 */
internal class NoMatchingText : Exception()

/**
 * Turns a text payload into a program file for one screen, then writes it.
 *
 * @param executor command sender used for status lines during the write
 * @param fileTransfer transfer started after the program file is built
 */
internal class Bx5TextWriter(
    private val executor: Bx5CommandExecutor,
    private val fileTransfer: Bx5FileTransfer,
) {

    /**
     * Build and transfer the program file for [screenConfig].
     *
     * [sections] chooses the payload section from the screen BTID. An unknown BTID,
     * or a section with no text, returns [NoMatchingText]. Any other failure is a
     * transfer error.
     *
     * @param builder frame builder. The caller sets the destination address first.
     */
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
                "  fontStyle=${screenConfig.fontStyle}" +
                "  addr=${screenConfig.controllerAddress}")
            Log.i(TAG, "└─────────────────────────────────────────────────")

            // Each screen card sets its own BTID. The app preset chooses which text section that BTID maps to.
            val screenId = screenConfig.controllerAddress
            val btid = screenConfig.btid.trim()
            val section = sections.section(payload, btid)
            if (section == null) {
                Log.w(TAG, "Screen $screenId BTID '$btid' tidak dikenal, dilewati")
                return Result.failure(NoMatchingText())
            }
            Log.i(TAG, "Screen $screenId listens to $btid; other prefixes are ignored")
            executor.emitStatus("Screen $screenId hanya menerima $btid")
            val measureTextWidth = { text: String, fontSize: Int ->
                Bx5BitmapRenderer.measureCaptionWidth(text, fontSize, screenConfig.fontStyle)
            }
            val areas = Bx5TextSegments.fromPayload(
                section = section,
                screenWidth = screenConfig.width,
                fontSize = screenConfig.fontSize,
                scrollSpeed = screenConfig.scrollSpeed,
                measureTextWidth = measureTextWidth,
                fontStyle = screenConfig.fontStyle,
            )
            Log.i(TAG, "TextCaptionAreas generated: ${areas.size} area(s)")
            areas.forEachIndexed { i, area ->
                Log.d(TAG, "  Area[$i]: text=\"${area.text}\"" +
                    "  color=0x${"%08X".format(area.textColor)}" +
                    "  fontSize=${area.fontSize}" +
                    "  fontStyle=${area.fontStyle}" +
                    "  scrollSpeed=${area.scrollSpeed}" +
                    "  displayMode=${area.displayMode}")
            }
            if (areas.isEmpty()) {
                Log.w(TAG, "Screen $screenId ($btid) has no matching text; panel left unchanged")
                return Result.failure(NoMatchingText())
            }

            // One area (a single text) or two areas (static on the left, scrolling on the right), as TJBX does.
            Log.d(TAG, "Generating program file for ${areas.size} area(s)...")
            val programFile = Bx5ProgramFile.generateProgramFile(
                areas = areas,
                screenWidth = screenConfig.width,
                screenHeight = screenConfig.height,
                colorType = screenConfig.colorType,
                measureTextWidth = measureTextWidth,
            )
            Log.i(TAG, "┌── PROGRAM FILE ──")
            Log.i(TAG, "│ fileName=${programFile.fileName}")
            Log.i(TAG, "│ dataSize=${programFile.data.size} bytes")
            Log.i(TAG, "│ bitmapSize=${programFile.bitmapWidth}x${programFile.bitmapHeight}")
            Log.i(TAG, "│ first $PROGRAM_FILE_PREVIEW_BYTES bytes: ${programFile.data.take(PROGRAM_FILE_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}")
            Log.i(TAG, "└──────────────────")
            executor.emitStatus("Program file: ${programFile.fileName} (${programFile.data.size} B)" +
                "  bitmap=${programFile.bitmapWidth}x${programFile.bitmapHeight}")

            // WriteProgram flow from a real TJBX.exe log:
            // SFT → RDB → GMV → SWF → WFB → EFT
            // sendText already called ProgramLock(UNLOCK) once for each online screen.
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
