package com.mascill.bx.protocol.content

import android.graphics.Bitmap

/**
 * Color encoder for BX-5 LED display.
 *
 * Port dari: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs
 *   - EncodeColorR   (ColorType 1, monochrome)
 *   - EncodeColorRG  (ColorType 2, dual color)
 *   - EncodeColor565 (ColorType 3, RGB565)
 *
 * PENTING — bit logic INVERTED untuk ColorType 1 dan 2:
 *   - Mono : bit = 1 jika (R < 127 && G < 127)  → piksel gelap = bit 1
 *   - RG   : bit = 1 jika channel < 127          → piksel gelap = bit 1
 * Renderer menggambar teks berwarna di atas latar HITAM, jadi latar menjadi bit 1
 * dan piksel teks menjadi bit 0. Channel B diabaikan pada Mono.
 *
 * Semua fungsi inti bekerja pada array ARGB ([IntArray], row-major) supaya bisa
 * diuji di JVM tanpa Android; overload [Bitmap] hanya membungkusnya.
 *
 * `targetX` = posisi X area di layar. C# menggeser gambar sebesar `targetX % 8`
 * piksel ke kanan agar kolom area sejajar dengan batas byte di layar; kolom
 * padding (kiri dan kanan) bernilai piksel 0 (transparan) → bit 1 pada Mono/RG.
 */
@Suppress("MagicNumber")
internal object Bx5ColorEncoder {

    /** Color type values */
    const val COLOR_TYPE_MONO = 1
    const val COLOR_TYPE_RG = 2
    const val COLOR_TYPE_RGB565 = 3

    /** Ambang dari BxUtility.cs: `(R >= 127) | (G >= 127)` → ON. */
    private const val CHANNEL_THRESHOLD = 127

    /**
     * Encode bitmap to LED pixel data based on color type.
     *
     * @throws IllegalArgumentException jika [colorType] bukan 1, 2, atau 3
     */
    fun encode(bitmap: Bitmap, colorType: Int, targetX: Int = 0): ByteArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return encode(pixels, bitmap.width, bitmap.height, colorType, targetX)
    }

    /** Encode ARGB pixel array ([width] × [height], row-major). */
    fun encode(pixels: IntArray, width: Int, height: Int, colorType: Int, targetX: Int = 0): ByteArray =
        when (colorType) {
            COLOR_TYPE_MONO -> encodeColorR(pixels, width, height, targetX)
            COLOR_TYPE_RG -> encodeColorRG(pixels, width, height, targetX)
            COLOR_TYPE_RGB565 -> encodeColor565(pixels, width, height)
            else -> throw IllegalArgumentException("Unsupported colorType=$colorType")
        }

    fun encodeColorR(bitmap: Bitmap, targetX: Int = 0): ByteArray =
        encode(bitmap, COLOR_TYPE_MONO, targetX)

    fun encodeColorRG(bitmap: Bitmap, targetX: Int = 0): ByteArray =
        encode(bitmap, COLOR_TYPE_RG, targetX)

    fun encodeColor565(bitmap: Bitmap): ByteArray =
        encode(bitmap, COLOR_TYPE_RGB565)

    /**
     * Monochrome (ColorType=1). Port `BxUtility.EncodeColorR`.
     *
     * bit = 1 jika NOT (R >= 127 || G >= 127); MSB = piksel paling kiri.
     * Output = ceil((width + targetX % 8) / 8) * height byte.
     */
    fun encodeColorR(pixels: IntArray, width: Int, height: Int, targetX: Int = 0): ByteArray {
        val shift = targetX % 8
        val paddedWidth = alignTo8(width + shift)
        val bytesPerRow = paddedWidth / 8
        val result = ByteArray(bytesPerRow * height)
        var index = 0

        for (y in 0 until height) {
            var j = 0
            while (j < paddedWidth) {
                var b = 0
                for (k in 0 until 8) {
                    val argb = paddedPixel(pixels, width, height, shift, j + k, y)
                    val r = (argb shr 16) and 0xFF
                    val g = (argb shr 8) and 0xFF
                    val on = r >= CHANNEL_THRESHOLD || g >= CHANNEL_THRESHOLD
                    if (!on) b = b or (1 shl (7 - k))
                }
                result[index++] = b.toByte()
                j += 8
            }
        }
        return result
    }

    /**
     * Dual color (ColorType=2). Port `BxUtility.EncodeColorRG`.
     *
     * Per grup 8 piksel dihasilkan 2 byte BERURUTAN (bukan dua layer terpisah):
     * `[red byte][green byte]`. bit = 1 jika channel < 127 (inverted).
     * Output = 2 * ceil((width + targetX % 8) / 8) * height byte.
     */
    fun encodeColorRG(pixels: IntArray, width: Int, height: Int, targetX: Int = 0): ByteArray {
        val shift = targetX % 8
        val paddedWidth = alignTo8(width + shift)
        val bytesPerRow = paddedWidth / 8
        val result = ByteArray(2 * bytesPerRow * height)
        var index = 0

        for (y in 0 until height) {
            var j = 0
            while (j < paddedWidth) {
                var redByte = 0
                var greenByte = 0
                for (k in 0 until 8) {
                    val argb = paddedPixel(pixels, width, height, shift, j + k, y)
                    val r = (argb shr 16) and 0xFF
                    val g = (argb shr 8) and 0xFF
                    if (r < CHANNEL_THRESHOLD) redByte = redByte or (1 shl (7 - k))
                    if (g < CHANNEL_THRESHOLD) greenByte = greenByte or (1 shl (7 - k))
                }
                result[index++] = redByte.toByte()
                result[index++] = greenByte.toByte()
                j += 8
            }
        }
        return result
    }

    /**
     * RGB565 (ColorType=3). Port `BxUtility.EncodeColor565`.
     *
     * 2 byte per piksel, little-endian (low byte dulu). Tidak di-invert.
     */
    fun encodeColor565(pixels: IntArray, width: Int, height: Int): ByteArray {
        val result = ByteArray(width * 2 * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val argb = pixels[y * width + x]
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                val v = ((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or ((b and 0xF8) shr 3)
                val pos = y * 2 * width + x * 2
                result[pos] = (v and 0xFF).toByte()
                result[pos + 1] = ((v shr 8) and 0xFF).toByte()
            }
        }
        return result
    }

    /**
     * Calculate encoded size for given dimensions and color type (targetX % 8 == 0).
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
     */
    fun getBytesPerRow(width: Int, colorType: Int): Int {
        return when (colorType) {
            COLOR_TYPE_RGB565 -> width * 2
            else -> (width + 7) / 8  // Mono or RG use same row size
        }
    }

    private fun alignTo8(value: Int): Int = (value + 7) / 8 * 8

    /** Piksel pada kanvas ter-pad (orig digeser [shift] ke kanan); di luar orig = 0. */
    private fun paddedPixel(pixels: IntArray, width: Int, height: Int, shift: Int, x: Int, y: Int): Int {
        val ox = x - shift
        return if (ox in 0 until width && y in 0 until height) pixels[y * width + ox] else 0
    }
}
