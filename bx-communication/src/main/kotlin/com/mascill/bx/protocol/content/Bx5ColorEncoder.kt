package com.mascill.bx.protocol.content

import android.graphics.Bitmap
import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK
import com.mascill.bx.protocol.COLOR_TYPE_MONO
import com.mascill.bx.protocol.COLOR_TYPE_RG
import com.mascill.bx.protocol.COLOR_TYPE_RGB565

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
 *
 * Konstanta tipe warna ([COLOR_TYPE_MONO], [COLOR_TYPE_RG], [COLOR_TYPE_RGB565])
 * ada di BxProtocolConstants.kt karena konfigurasi screen memakainya juga.
 */
internal object Bx5ColorEncoder {

    /** Ambang dari BxUtility.cs: `(R >= 127) | (G >= 127)` → ON. */
    private const val CHANNEL_THRESHOLD = 127

    /** Geser bit channel pada ARGB. */
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8

    /** Jumlah byte per grup 8 piksel pada RG: satu byte merah + satu byte hijau. */
    private const val RG_PLANES = 2

    /** RGB565: 2 byte per piksel. */
    private const val RGB565_BYTES_PER_PIXEL = 2

    /** RGB565: topeng dan geser tiap channel (R5 G6 B5). */
    private const val RGB565_RED_MASK = 0xF8
    private const val RGB565_GREEN_MASK = 0xFC
    private const val RGB565_BLUE_MASK = 0xF8
    private const val RGB565_RED_SHIFT_LEFT = 8
    private const val RGB565_GREEN_SHIFT_LEFT = 3
    private const val RGB565_BLUE_SHIFT_RIGHT = 3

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
     * Per grup 8 piksel dihasilkan 2 byte BERURUTAN (bukan dua layer terpisah):
     * `[red byte][green byte]`. bit = 1 jika channel < 127 (inverted).
     * Output = 2 * ceil((width + targetX % 8) / 8) * height byte.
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
     * 2 byte per piksel, little-endian (low byte dulu). Tidak di-invert.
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

    /** Jumlah byte untuk [bits] bit, dibulatkan ke atas. */
    private fun bytesForBits(bits: Int): Int = (bits + BITS_PER_BYTE - 1) / BITS_PER_BYTE

    private fun alignToByte(value: Int): Int = bytesForBits(value) * BITS_PER_BYTE

    /** Bit ke-[pixelInByte] dalam byte, MSB = piksel paling kiri. */
    private fun pixelBit(pixelInByte: Int): Int = 1 shl (BITS_PER_BYTE - 1 - pixelInByte)

    private fun red(argb: Int): Int = (argb shr RED_SHIFT) and BYTE_MASK

    private fun green(argb: Int): Int = (argb shr GREEN_SHIFT) and BYTE_MASK

    private fun blue(argb: Int): Int = argb and BYTE_MASK

    /** Piksel pada kanvas ter-pad (orig digeser [shift] ke kanan); di luar orig = 0. */
    private fun paddedPixel(pixels: IntArray, width: Int, height: Int, shift: Int, x: Int, y: Int): Int {
        val ox = x - shift
        return if (ox in 0 until width && y in 0 until height) pixels[y * width + ox] else 0
    }
}
