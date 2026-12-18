package com.mascill.bx.protocol.content

import android.util.Log
import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.model.TextColor
import com.mascill.bx.protocol.ARGB_OPAQUE_BLACK
import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.CRC32_SIZE
import com.mascill.bx.protocol.DEFAULT_SCROLL_SPEED
import com.mascill.bx.protocol.DISPLAY_MODE_SCROLL_LEFT
import com.mascill.bx.protocol.DISPLAY_MODE_STATIC
import com.mascill.bx.protocol.FILE_NAME_SIZE
import com.mascill.bx.protocol.FIRST_PROGRAM_INDEX
import com.mascill.bx.protocol.HASH_PRIME
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT32
import com.mascill.bx.protocol.command.FileType
import com.mascill.bx.protocol.frame.Bx5Checksum
import com.mascill.bx.protocol.frame.FrameBuilder
import com.mascill.bx.protocol.programFileName

/**
 * BX-5 program file generator.
 *
 * Port of https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxProgramFile.cs
 * `GenerateBxProgramFile`.
 *
 * File layout (every integer is little-endian):
 * ```
 * Offset  Size  Content
 * 0       1     0x00
 * 1       4     File name, ASCII, zero-padded (for example "P000")
 * 5       1     0x00
 * 6       1     0x00
 * 7       1     0x01
 * 8       2     0x0000
 * 10      1     0xFF
 * 11      2     FF FF
 * 13      1     0x04
 * 14      1     0x03
 * 15      2     99 20
 * 17      1     0x12
 * 18      1     0x31
 * 19      1     0x00
 * 20      1     0x00
 * 21      1     0x00
 * 22      1     Area count
 * ─── 23-byte header ───
 * each area: 4-byte AreaLen + area bytes ([BxTextCaptionArea.data])
 * trailer:   4-byte CRC-32 over EVERY preceding byte
 * ```
 *
 * The header bytes are unnamed in the C# source and are kept byte for byte.
 */
internal object Bx5ProgramFile {

    /** Logcat tag for program-file generation. */
    private const val TAG = "Bx5ProgFile"

    /** Length of the program header, before the areas. */
    const val HEADER_SIZE = 23

    /** Most areas that fit in the 1-byte area-count field. */
    private const val MAX_AREA_COUNT = BYTE_MASK

    /** One text area, as wide as the screen. */
    private const val SINGLE_AREA = 1

    /** Two text areas: static on the left, scrolling on the right. */
    private const val DOUBLE_AREA = 2

    /** Rows per repeat of the test-pattern stripe. */
    private const val TEST_PATTERN_PERIOD = 4

    /** Lit rows at the start of each [TEST_PATTERN_PERIOD]. */
    private const val TEST_PATTERN_LIT_ROWS = 2

    /** Area speed in the test program. The area is static, so this has no effect. */
    private const val TEST_PATTERN_SPEED = 1

    /** Stripe color in the test program. */
    private val TEST_PATTERN_ON = TextColor.YELLOW.argb

    /**
     * Header bytes at offset 5..21, after the file name and before the area count.
     *
     * Unnamed in the C# source and kept byte for byte.
     */
    private val HEADER_AFTER_NAME = byteArrayOf(
        0x00, 0x00, 0x01, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
        0x04, 0x03, 0x99.toByte(), 0x20, 0x12, 0x31, 0x00, 0x00, 0x00,
    )

    /**
     * Build a program file from a list of areas.
     *
     * Appends a CRC-32 over every byte written before it.
     *
     * @param name program name, at most 4 ASCII characters (for example "P000")
     * @param areas area bytes from [BxTextCaptionArea.data]
     * @return the complete program file, including the trailing CRC-32
     */
    fun build(name: String, areas: List<ByteArray>): ByteArray {
        require(areas.size in 0..MAX_AREA_COUNT) { "Area count ${areas.size} out of range" }
        val fb = FrameBuilder()
        fb.appendInt(0, SIZE_BYTE)
        fb.appendString(name, FILE_NAME_SIZE)
        fb.appendBytes(HEADER_AFTER_NAME)
        fb.appendInt(areas.size, SIZE_BYTE)
        for (area in areas) {
            fb.appendInt(area.size, SIZE_INT32)
            fb.appendBytes(area)
        }
        fb.appendBytes(Bx5Checksum.crc32Bytes(fb.buffer))
        return fb.buffer
    }

    /**
     * Generate a program file from one text area, as `Program.cs` does for one text.
     *
     * The area covers the whole screen.
     *
     * @param areaConfig text configuration
     * @param screenWidth physical screen width in pixels
     * @param screenHeight physical screen height in pixels
     * @param colorType 1 = mono, 2 = RG, 3 = RGB565
     * @param programIndex program index, encoded as `P000`, `P001`, and so on
     */
    fun generateProgramFile(
        areaConfig: TextCaptionArea,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
        programIndex: Int = FIRST_PROGRAM_INDEX,
    ): ProgramFileData {
        Log.d(TAG, "┌── generateProgramFile ──")
        Log.d(TAG, "│ text=\"${areaConfig.text}\"")
        Log.d(TAG, "│ screen=${screenWidth}x$screenHeight colorType=$colorType")
        Log.d(TAG, "│ fontSize=${areaConfig.fontSize} fontStyle=${areaConfig.fontStyle}" +
            " textColor=0x${"%08X".format(areaConfig.textColor)}")
        Log.d(TAG, "│ displayMode=${areaConfig.displayMode} scrollSpeed=${areaConfig.scrollSpeed}")

        val area = BxTextCaptionArea.create(
            x = 0,
            y = 0,
            width = screenWidth,
            height = screenHeight,
            colorType = colorType,
            fontColor = areaConfig.textColor,
            fontSize = areaConfig.fontSize.toFloat(),
            text = areaConfig.text,
            displayMode = areaConfig.displayMode,
            speed = areaConfig.scrollSpeed,
            fontStyle = areaConfig.fontStyle,
        )

        val fileName = programName(programIndex)
        val fileData = build(fileName, listOf(area.data))
        Log.d(TAG, "│ pages=${area.pageCount} areaData=${area.data.size} B fileData=${fileData.size} B")
        Log.d(TAG, "│ fileName=$fileName crc32=${fileData.takeLast(CRC32_SIZE).joinToString("") { "%02X".format(it) }}")
        Log.d(TAG, "└──────────────────────────")

        return ProgramFileData(
            fileName = fileName,
            data = fileData,
            bitmapWidth = screenWidth * area.pageCount,
            bitmapHeight = screenHeight,
        )
    }

    /**
     * Horizontal position and width of one area on the screen.
     *
     * @property x left edge in pixels
     * @property width area width in pixels
     */
    data class AreaLayout(val x: Int, val width: Int)

    /**
     * Lay out areas. Port of
     * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs.
     *
     * - 1 text: one area as wide as the screen.
     * - 2 texts: the left (static) area is `8 * ceil(firstTextWidth / 8)` wide, and the
     *   right (scrolling) area fills the rest of the screen.
     *
     * The static width stays a multiple of 8 even when the text ends with `|`.
     * The panel stores pixels in bytes of 8 columns. A scrolling area that starts
     * mid-byte writes that shared byte and clears the last columns of the static
     * text, so the final letter loses its right edge. The spare columns are
     * shared by the gap before the static text, the gap before the last `|`,
     * and the gap after that bar. Static and scrolling letters both keep one dark
     * column between inks.
     *
     * @param textWidths text width of each area in pixels. Only index 0 is used for two areas.
     * @param screenWidth physical screen width in pixels
     * @throws IllegalArgumentException when the text count is not 1 or 2, or the static area does not fit
     */
    fun layoutAreas(
        textWidths: List<Int>,
        screenWidth: Int,
    ): List<AreaLayout> {
        return when (textWidths.size) {
            SINGLE_AREA -> listOf(AreaLayout(0, screenWidth))
            DOUBLE_AREA -> {
                val measured = textWidths[0]
                val staticWidth = BITS_PER_BYTE * Math.ceil(measured.toDouble() / BITS_PER_BYTE).toInt()
                require(staticWidth in 1 until screenWidth) {
                    "Static area width $staticWidth does not fit screen width $screenWidth"
                }
                listOf(AreaLayout(0, staticWidth), AreaLayout(staticWidth, screenWidth - staticWidth))
            }
            else -> throw IllegalArgumentException("Expected 1 or 2 text areas, got ${textWidths.size}")
        }
    }

    /**
     * Generate one program file with 1 or 2 text areas, as `Program.cs` does.
     *
     * Two texts become a static area on the left and a scrolling area on the right.
     *
     * @param areas text areas, left to right
     * @param screenWidth physical screen width in pixels
     * @param screenHeight physical screen height in pixels
     * @param colorType 1 = mono, 2 = RG, 3 = RGB565
     * @param programIndex program index, encoded as `P000`, `P001`, and so on
     * @param measureTextWidth text width in pixels at a font size. Used only to size the static area.
     */
    fun generateProgramFile(
        areas: List<TextCaptionArea>,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
        programIndex: Int = FIRST_PROGRAM_INDEX,
        measureTextWidth: (text: String, fontSize: Int) -> Int,
    ): ProgramFileData {
        val layouts = layoutAreas(
            areas.map { measureTextWidth(it.text, it.fontSize) },
            screenWidth,
        )
        Log.d(TAG, "generateProgramFile: ${areas.size} area(s) layout=$layouts")

        val built = areas.mapIndexed { i, a ->
            val layout = layouts[i]
            BxTextCaptionArea.create(
                x = layout.x,
                y = 0,
                width = layout.width,
                height = screenHeight,
                colorType = colorType,
                fontColor = a.textColor,
                fontSize = a.fontSize.toFloat(),
                text = a.text,
                displayMode = a.displayMode,
                speed = a.scrollSpeed,
                fontStyle = a.fontStyle,
                alignToByte = areas.size == DOUBLE_AREA && i == 0,
            )
        }

        val fileName = programName(programIndex)
        val fileData = build(fileName, built.map { it.data })
        Log.d(TAG, "pages=${built.map { it.pageCount }} fileData=${fileData.size} B" +
            " crc32=${fileData.takeLast(CRC32_SIZE).joinToString("") { "%02X".format(it) }}")

        return ProgramFileData(
            fileName = fileName,
            data = fileData,
            bitmapWidth = built.maxOf { it.pageCount } * screenWidth,
            bitmapHeight = screenHeight,
        )
    }

    /**
     * Generate one program file per area.
     *
     * Each file uses the whole screen and is named from the area index (`P000`, `P001`, ...).
     */
    fun generateProgramFiles(
        areas: List<TextCaptionArea>,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): List<ProgramFileData> {
        return areas.mapIndexed { index, area ->
            generateProgramFile(area, screenWidth, screenHeight, colorType, index)
        }
    }

    /**
     * Test program: horizontal stripes, 2 rows lit and 2 rows off, on a single page.
     *
     * The area is static and covers the whole screen. The file name is `P000`.
     */
    fun generateTestPattern(
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): ProgramFileData {
        val pixels = IntArray(screenWidth * screenHeight) { i ->
            val y = i / screenWidth
            if (y % TEST_PATTERN_PERIOD < TEST_PATTERN_LIT_ROWS) TEST_PATTERN_ON else ARGB_OPAQUE_BLACK
        }
        val area = BxTextCaptionArea.fromPages(
            x = 0,
            y = 0,
            width = screenWidth,
            height = screenHeight,
            colorType = colorType,
            pages = listOf(pixels),
            displayMode = DISPLAY_MODE_STATIC,
            speed = TEST_PATTERN_SPEED,
        )
        val fileName = programName(FIRST_PROGRAM_INDEX)
        return ProgramFileData(
            fileName = fileName,
            data = build(fileName, listOf(area.data)),
            bitmapWidth = screenWidth,
            bitmapHeight = screenHeight,
        )
    }

    /** `P` plus a 3-digit [index]. Delegates to [programFileName]. */
    private fun programName(index: Int): String = programFileName(index)
}

/**
 * Configuration for one text caption area.
 *
 * @property text caption text
 * @property textColor opaque ARGB color drawn before encoding
 * @property fontSize font size in pixels
 * @property fontStyle PT Sans weight used to measure and draw [text]
 * @property displayMode [com.mascill.bx.protocol.DISPLAY_MODE_STATIC] or
 *   [com.mascill.bx.protocol.DISPLAY_MODE_SCROLL_LEFT]
 * @property scrollSpeed scroll speed stored in the page header
 */
internal data class TextCaptionArea(
    val text: String,
    val textColor: Int = TextColor.YELLOW.argb,
    val fontSize: Int = DEFAULT_CAPTION_FONT_SIZE,
    val fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
    val displayMode: Int = DISPLAY_MODE_SCROLL_LEFT,
    val scrollSpeed: Int = DEFAULT_SCROLL_SPEED,
)

/** Default font size for a text area, in pixels. */
private const val DEFAULT_CAPTION_FONT_SIZE = 12

/**
 * A generated program file, ready to transfer.
 *
 * @property fileName controller file name, 4 ASCII characters
 * @property data complete program file, including the trailing CRC-32
 * @property bitmapWidth rendered bitmap width in pixels
 * @property bitmapHeight rendered bitmap height in pixels
 * @property fileType file type written to the controller. A program file is always
 *   [FileType.PROGRAM] (C# `BxProgramFile.Type`).
 */
internal data class ProgramFileData(
    val fileName: String,
    val data: ByteArray,
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val fileType: FileType = FileType.PROGRAM,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProgramFileData) return false
        return fileName == other.fileName && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = HASH_PRIME * result + data.contentHashCode()
        return result
    }
}
