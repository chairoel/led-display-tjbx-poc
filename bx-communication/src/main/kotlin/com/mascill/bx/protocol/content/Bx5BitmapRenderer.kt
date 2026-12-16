package com.mascill.bx.protocol.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import com.mascill.bx.protocol.ARGB_OPAQUE_BLACK
import kotlin.math.ceil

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
 */
internal object Bx5BitmapRenderer {

    /**
     * Typeface name TJBX uses.
     *
     * Android does not ship Tahoma, so [android.graphics.Typeface.create] falls back
     * to the platform default.
     */
    const val DEFAULT_CAPTION_FONT = "Tahoma"

    /** Typeface used for ordinary text, outside caption pages. */
    private const val DEFAULT_TEXT_FONT = "sans-serif"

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
     *
     * @param y extra vertical offset added before centering
     * @param fontName typeface name. A missing font falls back to the platform default.
     * @return bitmaps of [width] by [height]. The caller must recycle them.
     */
    fun renderCaptionPages(
        text: String,
        y: Int,
        width: Int,
        height: Int,
        fontSize: Float,
        textColor: Int,
        fontName: String = DEFAULT_CAPTION_FONT,
    ): List<Bitmap> {
        val cleaned = text.replace("\n", "").replace("\r", "")
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = Typeface.create(fontName, Typeface.NORMAL)
            this.isAntiAlias = false
            this.color = textColor or ARGB_OPAQUE_BLACK
        }

        val textWidth = paint.measureText(cleaned).toInt()
        val pageCount = maxOf(1, ceil(textWidth.toDouble() / width).toInt())

        val full = Bitmap.createBitmap(width * pageCount, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        canvas.drawColor(Color.BLACK)

        val metrics = paint.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent).toInt()
        val top = y + (height - lineHeight) / 2
        canvas.drawText(cleaned, 0f, top - metrics.ascent, paint)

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
     * @param fontName typeface name. A missing font falls back to the platform default.
     */
    fun measureCaptionWidth(
        text: String,
        fontSize: Int,
        fontName: String = DEFAULT_CAPTION_FONT,
    ): Int {
        val cleaned = text.replace("\n", "").replace("\r", "")
        val paint = TextPaint().apply {
            this.textSize = fontSize.toFloat()
            this.typeface = Typeface.create(fontName, Typeface.NORMAL)
            this.isAntiAlias = false
        }
        return paint.measureText(cleaned).toInt()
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
