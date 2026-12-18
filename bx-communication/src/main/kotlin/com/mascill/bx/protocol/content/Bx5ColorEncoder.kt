package com.mascill.bx.protocol.content

import android.graphics.Bitmap
import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.COLOR_TYPE_MONO
import com.mascill.bx.protocol.COLOR_TYPE_RG
import com.mascill.bx.protocol.COLOR_TYPE_RGB565

/**
 * Color encoder for a BX-5 LED panel.
 *
 * Port of https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs:
 * - `EncodeColorR` for color type 1, monochrome
 * - `EncodeColorRG` for color type 2, dual color
 * - `EncodeColor565` for color type 3, RGB565
 *
 * Bit polarity is inverted for color types 1 and 2:
 * - Mono: bit = 1 when red < 127 and green < 127, so a dark pixel is bit 1
 * - RG: bit = 1 when that channel < 127, so a dark channel is bit 1
 *
 * The renderer draws colored text on a black background, so the background becomes
 * bit 1 and text pixels become bit 0. Mono ignores the blue channel.
 *
 * The core functions take an ARGB [IntArray] in row-major order, so they can be
 * tested on the JVM without Android. The [android.graphics.Bitmap] overloads only
 * unwrap the bitmap into that array.
 *
 * `targetX` is the area's X position on the screen. C# shifts the image right by
 * `targetX % 8` pixels so area columns line up with byte boundaries. Padding
 * columns, on the left and on the right, are pixel 0 (transparent), which is bit 1
 * for mono and RG.
 *
 * The color-type constants [COLOR_TYPE_MONO], [COLOR_TYPE_RG], and [COLOR_TYPE_RGB565]
 * live in `BxProtocolConstants.kt` because screen configuration uses them too.
 */
internal object Bx5ColorEncoder {

    /** Channel threshold from `BxUtility.cs`. `(R >= 127) or (G >= 127)` means the pixel is on. */
    private const val CHANNEL_THRESHOLD = 127

    /** Bit shift of the red channel in an ARGB int. */
    private const val RED_SHIFT = 16

    /** Bit shift of the green channel in an ARGB int. */
    private const val GREEN_SHIFT = 8

    /** Bytes written for each group of 8 pixels in RG: one red byte and one green byte. */
    private const val RG_PLANES = 2

    /** Bytes per pixel in RGB565. */
    private const val RGB565_BYTES_PER_PIXEL = 2

    /** Mask for the 5-bit red channel. The low 3 bits of the 8-bit channel are dropped. */
    private const val RGB565_RED_MASK = 0xF8

    /** Mask for the 6-bit green channel. The low 2 bits of the 8-bit channel are dropped. */
    private const val RGB565_GREEN_MASK = 0xFC

    /** Mask for the 5-bit blue channel. The low 3 bits of the 8-bit channel are dropped. */
    private const val RGB565_BLUE_MASK = 0xF8

    /** Left shift that places red in the high byte of an RGB565 value. */
    private const val RGB565_RED_SHIFT_LEFT = 8

    /** Left shift that places green in an RGB565 value. */
    private const val RGB565_GREEN_SHIFT_LEFT = 3

    /** Right shift that places blue in the low bits of an RGB565 value. */
    private const val RGB565_BLUE_SHIFT_RIGHT = 3

    /**
     * Encode [bitmap] to LED pixel data for [colorType].
     *
     * @param targetX area X on the screen. Mono and RG pad to a byte boundary from this column.
     * @throws IllegalArgumentException when [colorType] is not 1, 2, or 3
     */
    fun encode(bitmap: Bitmap, colorType: Int, targetX: Int = 0): ByteArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return encode(pixels, bitmap.width, bitmap.height, colorType, targetX)
    }

    /**
     * Encode an ARGB pixel array.
     *
     * [pixels] is [width] by [height], row-major. [targetX] is ignored for RGB565.
     *
     * @throws IllegalArgumentException when [colorType] is not 1, 2, or 3
     */
    fun encode(pixels: IntArray, width: Int, height: Int, colorType: Int, targetX: Int = 0): ByteArray =
        when (colorType) {
            COLOR_TYPE_MONO -> encodeColorR(pixels, width, height, targetX)
            COLOR_TYPE_RG -> encodeColorRG(pixels, width, height, targetX)
            COLOR_TYPE_RGB565 -> encodeColor565(pixels, width, height)
            else -> throw IllegalArgumentException("Unsupported colorType=$colorType")
        }

    /** Encode [bitmap] as monochrome, color type 1. */
    fun encodeColorR(bitmap: Bitmap, targetX: Int = 0): ByteArray =
        encode(bitmap, COLOR_TYPE_MONO, targetX)

    /** Encode [bitmap] as dual-color red/green, color type 2. */
    fun encodeColorRG(bitmap: Bitmap, targetX: Int = 0): ByteArray =
        encode(bitmap, COLOR_TYPE_RG, targetX)

    /** Encode [bitmap] as RGB565, color type 3. RGB565 does not shift by a target column. */
    fun encodeColor565(bitmap: Bitmap): ByteArray =
        encode(bitmap, COLOR_TYPE_RGB565)

    /**
     * Monochrome (ColorType=1). Port `BxUtility.EncodeColorR`.
     *
     * A bit is 1 when NOT (R >= 127 or G >= 127). The most significant bit is the leftmost pixel.
     * Output size is `ceil((width + targetX % 8) / 8) * height` bytes.
     */
    fun encodeColorR(pixels: IntArray, width: Int, height: Int, targetX: Int = 0): ByteArray {
        val shift = targetX % BITS_PER_BYTE
        val paddedWidth = alignToByte(width + shift)
        val bytesPerRow = paddedWidth / BITS_PER_BYTE
        val result = ByteArray(bytesPerRow * height)
        var index = 0

        for (y in 0 until height) {
            var j = 0
            while (j < paddedWidth) {
                var b = 0
                for (k in 0 until BITS_PER_BYTE) {
                    val argb = paddedPixel(pixels, width, height, shift, j + k, y)
                    val on = red(argb) >= CHANNEL_THRESHOLD || green(argb) >= CHANNEL_THRESHOLD
                    if (!on) b = b or pixelBit(k)
                }
                result[index++] = b.toByte()
                j += BITS_PER_BYTE
            }
        }
        return result
    }

    /**
     * Dual color (ColorType=2). Port `BxUtility.EncodeColorRG`.
     *
     * Each group of 8 pixels produces 2 consecutive bytes, not two separate planes:
     * `[red byte][green byte]`. A bit is 1 when that channel is below 127.
     * Output size is `2 * ceil((width + targetX % 8) / 8) * height` bytes.
     */
    fun encodeColorRG(pixels: IntArray, width: Int, height: Int, targetX: Int = 0): ByteArray {
        val shift = targetX % BITS_PER_BYTE
        val paddedWidth = alignToByte(width + shift)
        val bytesPerRow = paddedWidth / BITS_PER_BYTE
        val result = ByteArray(RG_PLANES * bytesPerRow * height)
        var index = 0

        for (y in 0 until height) {
            var j = 0
            while (j < paddedWidth) {
                var redByte = 0
                var greenByte = 0
                for (k in 0 until BITS_PER_BYTE) {
                    val argb = paddedPixel(pixels, width, height, shift, j + k, y)
                    if (red(argb) < CHANNEL_THRESHOLD) redByte = redByte or pixelBit(k)
                    if (green(argb) < CHANNEL_THRESHOLD) greenByte = greenByte or pixelBit(k)
                }
                result[index++] = redByte.toByte()
                result[index++] = greenByte.toByte()
                j += BITS_PER_BYTE
            }
        }
        return result
    }

    /**
     * RGB565 (ColorType=3). Port `BxUtility.EncodeColor565`.
     *
     * Two bytes per pixel, little-endian (low byte first). The bits are not inverted.
     */
    fun encodeColor565(pixels: IntArray, width: Int, height: Int): ByteArray {
        val result = ByteArray(width * RGB565_BYTES_PER_PIXEL * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val argb = pixels[y * width + x]
                val v = ((red(argb) and RGB565_RED_MASK) shl RGB565_RED_SHIFT_LEFT) or
                    ((green(argb) and RGB565_GREEN_MASK) shl RGB565_GREEN_SHIFT_LEFT) or
                    ((blue(argb) and RGB565_BLUE_MASK) shr RGB565_BLUE_SHIFT_RIGHT)
                val pos = y * RGB565_BYTES_PER_PIXEL * width + x * RGB565_BYTES_PER_PIXEL
                result[pos] = (v and BYTE_MASK).toByte()
                result[pos + 1] = ((v shr BITS_PER_BYTE) and BYTE_MASK).toByte()
            }
        }
        return result
    }

    /**
     * Calculate encoded size for given dimensions and color type (targetX % 8 == 0).
     */
    fun calculateEncodedSize(width: Int, height: Int, colorType: Int): Int {
        val bytesPerRow = bytesForBits(width)
        return when (colorType) {
            COLOR_TYPE_MONO -> bytesPerRow * height
            COLOR_TYPE_RG -> RG_PLANES * bytesPerRow * height
            COLOR_TYPE_RGB565 -> width * height * RGB565_BYTES_PER_PIXEL
            else -> RG_PLANES * bytesPerRow * height
        }
    }

    /**
     * Get bytes per row for given width and color type.
     */
    fun getBytesPerRow(width: Int, colorType: Int): Int {
        return when (colorType) {
            COLOR_TYPE_RGB565 -> width * RGB565_BYTES_PER_PIXEL
            else -> bytesForBits(width)  // Mono or RG use same row size
        }
    }

    /** Number of bytes needed for [bits] bits, rounded up. */
    private fun bytesForBits(bits: Int): Int = (bits + BITS_PER_BYTE - 1) / BITS_PER_BYTE

    /** Round [value] up to the next multiple of 8. */
    private fun alignToByte(value: Int): Int = bytesForBits(value) * BITS_PER_BYTE

    /** Bit for pixel [pixelInByte] inside one byte. The most significant bit is the leftmost pixel. */
    private fun pixelBit(pixelInByte: Int): Int = 1 shl (BITS_PER_BYTE - 1 - pixelInByte)

    /** Red channel of [argb], in the range 0..255. */
    private fun red(argb: Int): Int = (argb shr RED_SHIFT) and BYTE_MASK

    /** Green channel of [argb], in the range 0..255. */
    private fun green(argb: Int): Int = (argb shr GREEN_SHIFT) and BYTE_MASK

    /** Blue channel of [argb], in the range 0..255. */
    private fun blue(argb: Int): Int = argb and BYTE_MASK

    /**
     * Pixel on the padded canvas.
     *
     * The source image is shifted [shift] pixels to the right. A column outside the
     * source is pixel 0.
     */
    private fun paddedPixel(pixels: IntArray, width: Int, height: Int, shift: Int, x: Int, y: Int): Int {
        val ox = x - shift
        return if (ox in 0 until width && y in 0 until height) pixels[y * width + ox] else 0
    }
}
