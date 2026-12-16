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

    /** TJBX memakai Tahoma; Android tidak menyertakannya sehingga jatuh ke font default. */
    const val DEFAULT_CAPTION_FONT = "Tahoma"

    /** Font untuk render teks biasa (non-caption). */
    private const val DEFAULT_TEXT_FONT = "sans-serif"

    /** Margin kiri teks pada [renderText], dalam piksel. Bitmap diperlebar dua kali margin ini. */
    private const val TEXT_PADDING_PX = 2

    /**
     * Render teks untuk satu area, dipotong menjadi page selebar [width].
     *
     * Port dari konstruktor `BxTextCaptionArea` (TJBX):
     * - newline dibuang
     * - latar HITAM, teks berwarna [textColor] (encoder mengambil piksel gelap = bit 1)
     * - jumlah page = ceil(lebar teks / width), minimal 1
     * - teks digambar di x=0, vertikal rata tengah: `y + (height - lineHeight) / 2`
     *
     * @return daftar bitmap [width] × [height]; pemanggil bertanggung jawab me-recycle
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

        // Salin tiap potongan ke bitmap baru (createBitmap(src, ...) bisa mengembalikan src itu sendiri).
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
        val bitmapWidth = maxOf(textWidth + 2 * TEXT_PADDING_PX, width)  // padding kiri + kanan

        // Create bitmap with black background
        val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        // Calculate vertical position (center vertically)
        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)

        // Draw text
        canvas.drawText(text, TEXT_PADDING_PX.toFloat(), yPos, paint)  // padding kiri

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
     * Lebar teks (piksel) dengan font dan pengukuran yang sama dengan [renderCaptionPages].
     * Dipakai untuk menentukan lebar area statis pada layout dua teks.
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
