package com.mascill.bx.protocol.content

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import android.util.Log
import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.protocol.ARGB_OPAQUE_BLACK
import kotlin.math.ceil
import kotlin.math.round

/**
 * Bitmap renderer for BX-5 LED display.
 *
 * Renders text to Bitmap using Android Canvas.
 * The bitmap can then be encoded to LED pixel data.
 *
 * Key settings for LED display:
 * - Anti-alias OFF (pixel-perfect rendering)
 * - Background BLACK (LED off)
 * - Text color from TextColor enum
 * - Caption glyphs use bundled PT Sans Regular or Bold, chosen per screen
 */
internal object Bx5BitmapRenderer {

    private const val TAG = "Bx5BitmapRenderer"

    /**
     * PT Sans Regular and Bold (ParaType, SIL Open Font License) in this module's assets.
     *
     * Loaded by [installCaptionFont]. The license text is `fonts/OFL.txt` beside the files.
     */
    private const val PT_SANS_REGULAR_ASSET = "fonts/PTSans-Regular.ttf"
    private const val PT_SANS_BOLD_ASSET = "fonts/PTSans-Bold.ttf"

    @Volatile
    private var regular: Typeface? = null

    @Volatile
    private var bold: Typeface? = null

    @Volatile
    private var reportedMissingFont = false

    /** Typeface used for ordinary text, outside caption pages. */
    private const val DEFAULT_TEXT_FONT = "sans-serif"

    /**
     * Load both PT Sans faces for caption measurement and drawing.
     *
     * [com.mascill.bx.CaptionFont.install] calls this once from application startup.
     * Measuring and drawing both use the face named by the screen card, so the static
     * area width matches the glyphs.
     */
    fun installCaptionFont(assets: AssetManager) {
        val regularFace = Typeface.createFromAsset(assets, PT_SANS_REGULAR_ASSET)
        val boldFace = Typeface.createFromAsset(assets, PT_SANS_BOLD_ASSET)
        regular = regularFace
        bold = boldFace
    }

    /**
     * Face used by [renderCaptionPages] and [measureCaptionWidth].
     *
     * Before [installCaptionFont], this is the platform sans-serif at the same weight.
     */
    private fun captionTypeface(style: CaptionFontStyle): Typeface {
        val loaded = when (style) {
            CaptionFontStyle.Regular -> regular
            CaptionFontStyle.Bold -> bold
        }
        if (loaded != null) return loaded
        if (!reportedMissingFont) {
            reportedMissingFont = true
            Log.w(
                TAG,
                "PT Sans is not loaded. Caption glyphs use the platform sans-serif until CaptionFont.install runs.",
            )
        }
        val weight = if (style == CaptionFontStyle.Bold) Typeface.BOLD else Typeface.NORMAL
        return Typeface.create(Typeface.SANS_SERIF, weight)
    }

    /**
     * Left margin of text in [renderText], in pixels.
     *
     * The bitmap is widened by twice this margin, once on each side.
     */
    private const val TEXT_PADDING_PX = 2

    /**
     * Render [text] for one area, split into pages of width [width].
     *
     * Port of the `BxTextCaptionArea` constructor in TJBX:
     * - newlines are removed
     * - the background is black and the glyphs use [textColor]. The encoder treats a dark pixel as bit 1
     * - the page count is `ceil(text width / width)`, and at least 1
     * - text is drawn at x = 0. Static and scrolling text share one baseline,
     *   taken from the font line rather than from each string's own ink. A short
     *   static label such as `1K|` would otherwise sit shorter than the running
     *   text, and a font-size change would appear to affect only the static area.
     * - each `|` leaves [PipeBar.GAP_WIDTH] column black (LED off) and then lights
     *   a [PipeBar.LIT_WIDTH]-column bar as tall as the `|` glyph at [fontSize].
     *   That off column is on the left of the symbol. The caption starts at column 0.
     * - one column is left dark between letter inks, in the static area and in
     *   the scrolling area. A word space keeps the font's own space width.
     *
     * @param y extra vertical offset added before centering
     * @param alignToByte share the static area's spare columns across three gaps:
     *   before the text, before the last `|`, and after that bar. The area width
     *   is a multiple of 8 so the scrolling area starts on a byte boundary.
     * @return bitmaps of [width] by [height]. The caller must recycle them.
     */
    fun renderCaptionPages(
        text: String,
        y: Int,
        width: Int,
        height: Int,
        fontSize: Float,
        textColor: Int,
        fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
        alignToByte: Boolean = false,
    ): List<Bitmap> {
        val cleaned = text.replace("\n", "").replace("\r", "")
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = captionTypeface(fontStyle)
            this.isAntiAlias = false
            this.color = textColor or ARGB_OPAQUE_BLACK
        }

        val textWidth = captionWidth(cleaned, paint)
        val pageCount = maxOf(1, ceil(textWidth.toDouble() / width).toInt())

        val full = Bitmap.createBitmap(width * pageCount, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        canvas.drawColor(Color.BLACK)

        val baseline = captionBaseline(paint, y, height)
        drawCaption(full, canvas, paint, cleaned, baseline, width, alignToByte)

        // Copy each slice into a new bitmap. createBitmap(src, ...) can return that same src.
        val pages = List(pageCount) { i ->
            val page = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(page).drawBitmap(full, Rect(width * i, 0, width * (i + 1), height), Rect(0, 0, width, height), null)
            page
        }
        full.recycle()
        return pages
    }

    /**
     * Render text to bitmap.
     *
     * @param text Text to render
     * @param width Screen width in pixels
     * @param height Screen height in pixels
     * @param fontSize Font size in pixels
     * @param textColor ARGB color value (from TextColor.argb)
     * @param fontName Font family name (default: sans-serif)
     * @return Bitmap with rendered text, may be wider than screen width for scrolling
     */
    fun renderText(
        text: String,
        width: Int,
        height: Int,
        fontSize: Float,
        textColor: Int,
        fontName: String = DEFAULT_TEXT_FONT,
    ): Bitmap {
        // Create paint for text rendering
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = Typeface.create(fontName, Typeface.BOLD)
            this.isAntiAlias = false  // LED = pixel-perfect, no anti-alias
            this.color = textColor
        }

        // Measure text width
        val textWidth = paint.measureText(text).toInt()

        // Bitmap width: at least screen width, or text width if longer (for scrolling)
        val bitmapWidth = maxOf(textWidth + 2 * TEXT_PADDING_PX, width)  // left + right padding

        // Create bitmap with black background
        val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        // Calculate vertical position (center vertically)
        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)

        // Draw text
        canvas.drawText(text, TEXT_PADDING_PX.toFloat(), yPos, paint)  // left padding

        return bitmap
    }

    /**
     * Render text centered on screen.
     * Text will NOT scroll if it fits the screen width.
     */
    fun renderTextCentered(
        text: String,
        width: Int,
        height: Int,
        fontSize: Float,
        textColor: Int,
        fontName: String = DEFAULT_TEXT_FONT,
    ): Bitmap {
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = Typeface.create(fontName, Typeface.BOLD)
            this.isAntiAlias = false
            this.color = textColor
        }

        val textWidth = paint.measureText(text).toInt()

        // Use exact screen width (no extension for scrolling)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        // Center horizontally
        val xPos = (width - textWidth) / 2f
        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)

        canvas.drawText(text, xPos.coerceAtLeast(0f), yPos, paint)

        return bitmap
    }

    /**
     * Create an empty (black) bitmap.
     */
    fun createEmptyBitmap(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.BLACK)
        return bitmap
    }

    /**
     * Width of [text] in pixels, measured with the same font as [renderCaptionPages].
     *
     * Used to size the static area in a two-text layout.
     *
     * @param fontSize font size in pixels
     * @param fontStyle PT Sans weight, the same value later passed to [renderCaptionPages]
     */
    fun measureCaptionWidth(
        text: String,
        fontSize: Int,
        fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
    ): Int {
        val cleaned = text.replace("\n", "").replace("\r", "")
        val paint = TextPaint().apply {
            this.textSize = fontSize.toFloat()
            this.typeface = captionTypeface(fontStyle)
            this.isAntiAlias = false
        }
        return captionWidth(cleaned, paint)
    }

    /**
     * Width of [text] using the same rules as [renderCaptionPages].
     *
     * A `|` is [PipeBar.ADVANCE] columns. Letter runs leave [LETTER_GAP] dark
     * column between inks, so the measured width matches the drawn width.
     */
    private fun captionWidth(text: String, paint: TextPaint): Int =
        if (PipeBar.contains(text)) PipeBar.measure(text) { letterRunWidth(paint, it) }
        else letterRunWidth(paint, text)

    /** Dark columns kept between the ink of two letters. */
    internal const val LETTER_GAP = 1

    /**
     * Where each glyph's ink starts, and the column where the run ends.
     *
     * [spaces] marks glyphs that are word spaces. A space keeps its own width and
     * does not also take [LETTER_GAP]. Two letters always have exactly [LETTER_GAP]
     * empty column between their ink.
     */
    internal fun placeLetters(
        glyphWidths: IntArray,
        spaces: BooleanArray = BooleanArray(glyphWidths.size),
    ): LetterRunPlacement {
        val origins = IntArray(glyphWidths.size)
        var cursor = 0
        var letterBefore = false
        for (i in glyphWidths.indices) {
            val space = spaces.getOrElse(i) { false }
            if (!space && letterBefore) cursor += LETTER_GAP
            origins[i] = cursor
            cursor += glyphWidths[i]
            letterBefore = !space
        }
        return LetterRunPlacement(origins, cursor)
    }

    /** Glyph measured to size the `|` bar. Its ink follows the caption font size. */
    private const val PIPE_GLYPH = "|"

    /**
     * Sample whose ink defines the caption line for every area.
     *
     * Cap, ascender, descender, and the pipe bar are all in this string, so a
     * short static label and a long running sentence share one baseline and one
     * height at a given font size.
     */
    private const val LINE_SAMPLE = "H|gy"

    /**
     * Where each letter run and each `|` starts inside a byte-aligned static area.
     *
     * [partWidths] follows [PipeBar.pieces]: one width per slice, including a
     * trailing 0 when the label ends with `|`. Spare columns, at most 7, are
     * shared by the gap before the text, the gap before the last bar, and the
     * gap after that bar. They are not inserted between letters. The first spare
     * column goes to the left, then before the bar, then after it. A label with
     * no bar keeps every spare column on the left.
     */
    internal fun placeStaticInk(partWidths: IntArray, areaWidth: Int): StaticInkPlacement {
        val barCount = (partWidths.size - 1).coerceAtLeast(0)
        val packed = partWidths.sum() + barCount * PipeBar.ADVANCE
        val spare = if (packed in 1..areaWidth) areaWidth - packed else 0
        val slots = if (barCount > 0) spreadColumns(SPARE_SLOT_COUNT, spare) else intArrayOf(spare)
        val beforeText = slots[0]
        val beforeBar = slots.getOrElse(1) { 0 }
        val afterBar = slots.getOrElse(2) { 0 }
        val partX = IntArray(partWidths.size)
        val barX = IntArray(barCount)
        var cursor = beforeText
        for (i in partWidths.indices) {
            partX[i] = cursor
            cursor += partWidths[i]
            if (i < barCount) {
                if (i == barCount - 1) cursor += beforeBar
                barX[i] = cursor
                cursor += PipeBar.ADVANCE
                if (i == barCount - 1) cursor += afterBar
            }
        }
        return StaticInkPlacement(partX, barX)
    }

    /**
     * Share [spareColumns] across [slotCount] gaps, one column at a time.
     *
     * Slot 0 receives the first column, then slot 1, and so on.
     */
    private fun spreadColumns(slotCount: Int, spareColumns: Int): IntArray {
        val slots = IntArray(slotCount)
        var remaining = spareColumns
        var index = 0
        while (remaining > 0 && slotCount > 0) {
            slots[index % slotCount]++
            remaining--
            index++
        }
        return slots
    }

    /** Gaps that can take spare columns: before the text, before `|`, after `|`. */
    private const val SPARE_SLOT_COUNT = 3

    /**
     * Draw [text], and when [alignToByte] is set end the ink at [areaWidth].
     *
     * Every letter run, static or scrolling, keeps [LETTER_GAP] dark column
     * between inks. Spare columns of a static area are shared by the left edge,
     * the gap before the last `|`, and the gap after that bar.
     */
    private fun drawCaption(
        bitmap: Bitmap,
        canvas: Canvas,
        paint: TextPaint,
        text: String,
        baseline: Float,
        areaWidth: Int,
        alignToByte: Boolean,
    ) {
        val parts = if (PipeBar.contains(text)) PipeBar.pieces(text) else listOf(text)
        val widths = IntArray(parts.size) { index ->
            val part = parts[index]
            if (part.isEmpty()) 0 else letterRunWidth(paint, part)
        }
        val aligned = if (alignToByte) placeStaticInk(widths, areaWidth) else null
        var cursor = 0
        for (i in parts.indices) {
            val part = parts[i]
            val x = aligned?.partX?.get(i) ?: cursor
            if (part.isNotEmpty()) drawLetterRun(canvas, paint, part, x, baseline)
            if (i < parts.lastIndex) {
                val barX = aligned?.barX?.get(i) ?: (x + widths[i])
                val (barTop, barBottom) = pipeSpan(paint, baseline, bitmap.height)
                fillBar(bitmap, barX, barTop, barBottom, paint.color)
            }
            if (aligned == null) {
                cursor += widths[i]
                if (i < parts.lastIndex) cursor += PipeBar.ADVANCE
            }
        }
    }

    /** Columns one letter run occupies when inks are separated by [LETTER_GAP]. */
    private fun letterRunWidth(paint: TextPaint, text: String): Int {
        if (text.isEmpty()) return 0
        val widths = IntArray(text.length) { index -> glyphInk(paint, text[index]).width }
        val spaces = BooleanArray(text.length) { index -> text[index] == ' ' }
        return placeLetters(widths, spaces).end
    }

    /** Draw [text] so each letter's ink starts [LETTER_GAP] after the previous ink. */
    private fun drawLetterRun(
        canvas: Canvas,
        paint: TextPaint,
        text: String,
        origin: Int,
        baseline: Float,
    ) {
        val widths = IntArray(text.length) { index -> glyphInk(paint, text[index]).width }
        val spaces = BooleanArray(text.length) { index -> text[index] == ' ' }
        val placed = placeLetters(widths, spaces)
        for (i in text.indices) {
            if (text[i] == ' ') continue
            val ink = glyphInk(paint, text[i])
            canvas.drawText(text[i].toString(), (origin + placed.origins[i] - ink.left).toFloat(), baseline, paint)
        }
    }

    /**
     * Ink of one glyph relative to a [Canvas.drawText] origin.
     *
     * [GlyphInk.left] is the first lit column. [GlyphInk.width] is the lit span.
     * An empty box falls back to the cursor advance so the glyph still takes space.
     */
    private fun glyphInk(paint: TextPaint, ch: Char): GlyphInk {
        if (ch == ' ') return GlyphInk(0, occupiedWidth(paint, " "))
        val bounds = Rect()
        val token = ch.toString()
        paint.getTextBounds(token, 0, 1, bounds)
        val width = bounds.width()
        if (width <= 0) return GlyphInk(0, occupiedWidth(paint, token))
        return GlyphInk(bounds.left, width)
    }

    /**
     * Baseline shared by the static area and the scrolling area.
     *
     * The line comes from [LINE_SAMPLE] at [TextPaint.textSize], not from the
     * string being drawn. Centering each string's own ink made a short static
     * label shorter than the running text, and the running text already filled
     * the panel, so changing the font size appeared to move only the static side.
     */
    private fun captionBaseline(paint: TextPaint, y: Int, height: Int): Float {
        val bounds = inkBounds(paint, LINE_SAMPLE)
        if (bounds.height() <= 0) {
            val metrics = paint.fontMetrics
            val lineHeight = metrics.descent - metrics.ascent
            val top = y + (height - lineHeight) / 2f
            return top - metrics.ascent
        }
        return inkBaseline(bounds.top, bounds.bottom, y, height)
    }

    /**
     * Tight vertical bounds of [text] relative to the baseline.
     *
     * `|` is not a drawn glyph. Its bar uses the bounds of [PIPE_GLYPH], unioned
     * with the letters, so the centered block includes the bar.
     */
    private fun inkBounds(paint: TextPaint, text: String): Rect {
        val bounds = Rect()
        val letters = text.replace("|", "")
        if (letters.isNotEmpty()) {
            paint.getTextBounds(letters, 0, letters.length, bounds)
        }
        if (!PipeBar.contains(text)) return bounds
        val pipe = Rect()
        paint.getTextBounds(PIPE_GLYPH, 0, PIPE_GLYPH.length, pipe)
        if (bounds.height() <= 0) return pipe
        bounds.top = minOf(bounds.top, pipe.top)
        bounds.bottom = maxOf(bounds.bottom, pipe.bottom)
        return bounds
    }

    /**
     * Baseline for ink that runs from [inkTop] to [inkBottom], relative to y = 0.
     *
     * [inkTop] is above the baseline and negative. The extra pixel, when the
     * panel height and the ink height differ by an odd number, stays below the
     * letters.
     */
    internal fun inkBaseline(inkTop: Int, inkBottom: Int, y: Int, height: Int): Float {
        val inkHeight = inkBottom - inkTop
        val top = y + (height - inkHeight) / 2
        return (top - inkTop).toFloat()
    }

    /**
     * Columns [text] occupies when drawn at x = 0.
     *
     * [TextPaint.measureText] is the cursor advance. Truncating it drops a
     * fraction of a pixel. The static area then rounds that integer up to a
     * multiple of 8, which adds no spare column when the integer is already a
     * multiple of 8. The right edge of the last glyph, such as a D at the end
     * of a word, falls outside the bitmap and is clipped.
     *
     * The width is the ceiling of the advance, or the right edge of the ink
     * when the outline sticks out past the cursor.
     */
    private fun occupiedWidth(paint: TextPaint, text: String): Int {
        if (text.isEmpty()) return 0
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val advance = ceil(paint.measureText(text).toDouble()).toInt()
        return maxOf(advance, bounds.right)
    }

    /**
     * Rows the `|` glyph would light at [baseline], in bitmap coordinates.
     *
     * The end is exclusive. An empty glyph box falls back to the font line box,
     * which still follows [TextPaint.textSize] and not the panel height.
     */
    private fun pipeSpan(paint: TextPaint, baseline: Float, areaHeight: Int): Pair<Int, Int> {
        val bounds = Rect()
        paint.getTextBounds(PIPE_GLYPH, 0, PIPE_GLYPH.length, bounds)
        val top: Int
        val bottom: Int
        if (bounds.height() > 0) {
            top = round(baseline + bounds.top).toInt()
            bottom = round(baseline + bounds.bottom).toInt()
        } else {
            val lineHeight = (paint.fontMetrics.descent - paint.fontMetrics.ascent).toInt().coerceAtLeast(1)
            top = round(baseline + paint.fontMetrics.ascent).toInt()
            bottom = top + lineHeight
        }
        val start = top.coerceIn(0, areaHeight)
        val end = bottom.coerceIn(start, areaHeight)
        return start to end
    }

    /**
     * Paint [PipeBar.LIT_WIDTH] columns, starting [PipeBar.GAP_WIDTH] after [x],
     * from [top] until [bottom].
     *
     * The column at [x] stays black, which the encoder sends as an LED off.
     * That gap is on the left of the symbol. The columns after the lit bar are
     * not reserved.
     */
    private fun fillBar(bitmap: Bitmap, x: Int, top: Int, bottom: Int, color: Int) {
        val litStart = x + PipeBar.GAP_WIDTH
        val last = (litStart + PipeBar.LIT_WIDTH).coerceAtMost(bitmap.width)
        for (col in litStart until last) {
            if (col < 0) continue
            for (row in top until bottom) {
                bitmap.setPixel(col, row, color)
            }
        }
    }

    /**
     * Get text width for given font settings.
     * Useful for calculating scroll area.
     */
    fun measureTextWidth(
        text: String,
        fontSize: Float,
        fontName: String = DEFAULT_TEXT_FONT,
    ): Int {
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = Typeface.create(fontName, Typeface.BOLD)
        }
        return paint.measureText(text).toInt()
    }
}

/**
 * Column where each letter run and each `|` starts.
 *
 * Produced by [Bx5BitmapRenderer.placeStaticInk].
 */
internal class StaticInkPlacement(
    val partX: IntArray,
    val barX: IntArray,
)

/**
 * Ink of one glyph relative to the draw origin.
 *
 * [left] is the first lit column. [width] is how many columns the ink occupies.
 */
internal class GlyphInk(
    val left: Int,
    val width: Int,
)

/**
 * Column where each glyph's ink starts, and the column after the run.
 *
 * Produced by [Bx5BitmapRenderer.placeLetters].
 */
internal class LetterRunPlacement(
    val origins: IntArray,
    val end: Int,
)
