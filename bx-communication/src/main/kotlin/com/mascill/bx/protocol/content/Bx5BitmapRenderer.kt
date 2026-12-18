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
     * - text is drawn at x = 0 and centered vertically: `y + (height - lineHeight) / 2`
     * - each `|` is a [PipeBar.LIT_WIDTH]-column bar as tall as the `|` glyph at
     *   [fontSize], then [PipeBar.GAP_WIDTH] column left black (LED off). The
     *   caption starts at column 0.
     *
     * @param y extra vertical offset added before centering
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

        val metrics = paint.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent).toInt()
        val top = y + (height - lineHeight) / 2
        val baseline = top - metrics.ascent
        if (PipeBar.contains(cleaned)) {
            var cursor = 0
            val parts = PipeBar.pieces(cleaned)
            for (i in parts.indices) {
                val part = parts[i]
                if (part.isNotEmpty()) {
                    canvas.drawText(part, cursor.toFloat(), baseline, paint)
                    cursor += occupiedWidth(paint, part)
                }
                if (i < parts.lastIndex) {
                    val (barTop, barBottom) = pipeSpan(paint, baseline, full.height)
                    fillBar(full, cursor, barTop, barBottom, paint.color)
                    cursor += PipeBar.ADVANCE
                }
            }
        } else {
            canvas.drawText(cleaned, 0f, baseline, paint)
        }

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
     * A `|` is [PipeBar.ADVANCE] columns. Each slice uses [occupiedWidth], so the
     * bar starts after the last lit column of the preceding glyph.
     */
    private fun captionWidth(text: String, paint: TextPaint): Int =
        if (PipeBar.contains(text)) PipeBar.measure(text) { occupiedWidth(paint, it) }
        else occupiedWidth(paint, text)

    /** Glyph measured to size the `|` bar. Its ink follows the caption font size. */
    private const val PIPE_GLYPH = "|"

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
     * Paint [PipeBar.LIT_WIDTH] columns at [x], from [top] until [bottom].
     *
     * The following [PipeBar.GAP_WIDTH] column is left black, which the encoder
     * sends as an LED off.
     */
    private fun fillBar(bitmap: Bitmap, x: Int, top: Int, bottom: Int, color: Int) {
        val last = (x + PipeBar.LIT_WIDTH).coerceAtMost(bitmap.width)
        for (col in x until last) {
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
