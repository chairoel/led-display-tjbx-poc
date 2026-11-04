package com.tije.led.poc.protocol.bx5

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Color encoder for BX-5 LED display.
 *
 * Converts Android Bitmap to LED pixel data format.
 *
 * Supported color types:
 * - ColorType 1: Monochrome (1 bit per pixel)
 * - ColorType 2: RG Dual-Color (2 layers: Red + Green)
 * - ColorType 3: RGB565 (16 bits per pixel)
 *
 * Pixel encoding order: left-to-right, top-to-bottom
 * 8 horizontal pixels = 1 byte, MSB = leftmost pixel
 */
@Suppress("MagicNumber")
object Bx5ColorEncoder {

    /** Color type values */
    const val COLOR_TYPE_MONO = 1
    const val COLOR_TYPE_RG = 2
    const val COLOR_TYPE_RGB565 = 3

    /** Threshold for determining if a color channel is "on" */
    private const val COLOR_THRESHOLD = 128

    /**
     * Encode bitmap to LED pixel data based on color type.
     *
     * @param bitmap Source bitmap
     * @param colorType Target color encoding (1, 2, or 3)
     * @return Encoded pixel data
     */
    fun encode(bitmap: Bitmap, colorType: Int): ByteArray {
        return when (colorType) {
            COLOR_TYPE_MONO -> encodeColorR(bitmap)
            COLOR_TYPE_RG -> encodeColorRG(bitmap)
            COLOR_TYPE_RGB565 -> encodeColor565(bitmap)
            else -> encodeColorRG(bitmap)  // Default to RG
        }
    }

    /**
     * Encode bitmap to monochrome (ColorType=1).
     *
     * Each pixel becomes 1 bit:
     * - Bit = 1: Pixel is ON (non-black)
     * - Bit = 0: Pixel is OFF (black)
     *
     * 8 pixels = 1 byte, MSB = leftmost pixel
     * Output size = ceil(width/8) * height bytes
     */
    fun encodeColorR(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8

        val result = ByteArray(bytesPerRow * height)
        var byteIndex = 0

        for (y in 0 until height) {
            for (byteX in 0 until bytesPerRow) {
                var byte = 0
                for (bit in 0 until 8) {
                    val x = byteX * 8 + bit
                    if (x < width) {
                        val pixel = bitmap.getPixel(x, y)
                        // Check if pixel is "on" (not black)
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)
                        val b = Color.blue(pixel)
                        if (r > COLOR_THRESHOLD || g > COLOR_THRESHOLD || b > COLOR_THRESHOLD) {
                            byte = byte or (0x80 shr bit)  // MSB = leftmost
                        }
                    }
                }
                result[byteIndex++] = byte.toByte()
            }
        }

        return result
    }

    /**
     * Encode bitmap to RG dual-color (ColorType=2).
     *
     * Two separate layers:
     * - Red layer: bit = 1 if pixel.R > threshold
     * - Green layer: bit = 1 if pixel.G > threshold
     *
     * Combined display colors:
     * - R=1, G=0 → Red
     * - R=0, G=1 → Green
     * - R=1, G=1 → Yellow (both on)
     * - R=0, G=0 → Off (black)
     *
     * Output: [Red layer bytes][Green layer bytes]
     * Output size = 2 * ceil(width/8) * height bytes
     */
    fun encodeColorRG(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8
        val layerSize = bytesPerRow * height

        val redLayer = ByteArray(layerSize)
        val greenLayer = ByteArray(layerSize)

        for (y in 0 until height) {
            for (byteX in 0 until bytesPerRow) {
                var redByte = 0
                var greenByte = 0

                for (bit in 0 until 8) {
                    val x = byteX * 8 + bit
                    if (x < width) {
                        val pixel = bitmap.getPixel(x, y)
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)

                        // Red layer
                        if (r > COLOR_THRESHOLD) {
                            redByte = redByte or (0x80 shr bit)
                        }
                        // Green layer
                        if (g > COLOR_THRESHOLD) {
                            greenByte = greenByte or (0x80 shr bit)
                        }
                    }
                }

                val byteIndex = y * bytesPerRow + byteX
                redLayer[byteIndex] = redByte.toByte()
                greenLayer[byteIndex] = greenByte.toByte()
            }
        }

        // Combine: Red layer first, then Green layer
        return redLayer + greenLayer
    }

    /**
     * Encode bitmap to RGB565 (ColorType=3).
     *
     * Each pixel = 2 bytes (16-bit color):
     * - Bits 15-11: Red (5 bits)
     * - Bits 10-5:  Green (6 bits)
     * - Bits 4-0:   Blue (5 bits)
     *
     * Formula: (R >> 3) << 11 | (G >> 2) << 5 | (B >> 3)
     * Output: Little-endian 2 bytes per pixel
     * Output size = width * height * 2 bytes
     */
    fun encodeColor565(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val result = ByteArray(width * height * 2)

        var byteIndex = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)

                // Convert to RGB565
                val rgb565 = ((r shr 3) shl 11) or
                    ((g shr 2) shl 5) or
                    (b shr 3)

                // Little-endian
                result[byteIndex++] = (rgb565 and 0xFF).toByte()
                result[byteIndex++] = (rgb565 shr 8 and 0xFF).toByte()
            }
        }

        return result
    }

    /**
     * Calculate encoded size for given dimensions and color type.
     */
    fun calculateEncodedSize(width: Int, height: Int, colorType: Int): Int {
        val bytesPerRow = (width + 7) / 8
        return when (colorType) {
            COLOR_TYPE_MONO -> bytesPerRow * height
            COLOR_TYPE_RG -> 2 * bytesPerRow * height
            COLOR_TYPE_RGB565 -> width * height * 2
            else -> 2 * bytesPerRow * height
        }
    }

    /**
     * Get bytes per row for given width and color type.
     * Useful for calculating program file layout.
     */
    fun getBytesPerRow(width: Int, colorType: Int): Int {
        return when (colorType) {
            COLOR_TYPE_RGB565 -> width * 2
            else -> (width + 7) / 8  // Mono or RG use same row size
        }
    }
}
