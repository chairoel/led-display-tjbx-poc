package com.tije.led.poc.protocol.bx5

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextPaint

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
object Bx5BitmapRenderer {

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
        fontName: String = "sans-serif",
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
        val bitmapWidth = maxOf(textWidth + 4, width)  // +4 for padding

        // Create bitmap with black background
        val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        // Calculate vertical position (center vertically)
        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)

        // Draw text
        canvas.drawText(text, 2f, yPos, paint)  // 2px left padding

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
        fontName: String = "sans-serif",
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
     * Get text width for given font settings.
     * Useful for calculating scroll area.
     */
    fun measureTextWidth(
        text: String,
        fontSize: Float,
        fontName: String = "sans-serif",
    ): Int {
        val paint = TextPaint().apply {
            this.textSize = fontSize
            this.typeface = Typeface.create(fontName, Typeface.BOLD)
        }
        return paint.measureText(text).toInt()
    }
}
