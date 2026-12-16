package com.mascill.bx.protocol.content

import android.graphics.Bitmap
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.SIZE_INT32
import com.mascill.bx.protocol.frame.FrameBuilder

/**
 * Satu area teks di dalam program file BX-5.
 *
 * Port dari: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxTextCaptionArea.cs
 *
 * Layout [data]:
 * ```
 * Area header (12 byte)
 *   0      1  0x00
 *   1      2  X (LE)
 *   3      2  Y (LE)
 *   5      2  Width (LE)
 *   7      2  Height (LE)
 *   9      1  0x00
 *   10     2  PageCount (LE)
 * Per page (diulang PageCount kali)
 *   4  PageLen (LE) = panjang page header + bitmap
 *   Page header (13 byte)
 *     0   1  0x00
 *     1   1  DisplayMode
 *     2   1  0x00
 *     3   1  Speed
 *     4   2  0x0000
 *     6   1  0x01
 *     7   2  BitmapLen (LE)
 *     9   4  0x00000000
 *   BitmapLen byte bitmap (hasil Bx5ColorEncoder)
 * ```
 *
 * Teks lebih lebar dari area dipotong menjadi beberapa page selebar area.
 */
internal class BxTextCaptionArea private constructor(
    /** Byte area siap dimasukkan ke program file. */
    val data: ByteArray,
    /** Jumlah page hasil potongan teks. */
    val pageCount: Int,
) {

    companion object {
        /** Panjang header satu page (tanpa bitmap). */
        const val PAGE_HEADER_SIZE = 13

        /** Field yang selalu bernilai 0 di akhir page header (offset 9, 4 byte). */
        private const val PAGE_HEADER_RESERVED_SIZE = 4

        /** Byte tetap 0x01 di offset 6 page header. */
        private const val PAGE_HEADER_FIXED_FLAG = 1

        /**
         * Render [text] lalu bangun area (setara konstruktor C#).
         */
        fun create(
            x: Int,
            y: Int,
            width: Int,
            height: Int,
            colorType: Int,
            fontColor: Int,
            fontSize: Float,
            text: String,
            displayMode: Int,
            speed: Int,
        ): BxTextCaptionArea {
            val pages = Bx5BitmapRenderer.renderCaptionPages(
                text = text,
                y = y,
                width = width,
                height = height,
                fontSize = fontSize,
                textColor = fontColor,
            )
            val pagePixels = pages.map { page ->
                val px = IntArray(page.width * page.height)
                page.getPixels(px, 0, page.width, 0, 0, page.width, page.height)
                px
            }
            pages.forEach(Bitmap::recycle)
            return fromPages(x, y, width, height, colorType, pagePixels, displayMode, speed)
        }

        /**
         * Bangun area dari page yang sudah dirender (ARGB, [width] × [height], row-major).
         * Tanpa dependensi Android sehingga bisa diuji byte-per-byte di JVM.
         */
        fun fromPages(
            x: Int,
            y: Int,
            width: Int,
            height: Int,
            colorType: Int,
            pages: List<IntArray>,
            displayMode: Int,
            speed: Int,
        ): BxTextCaptionArea {
            val fb = FrameBuilder()
            fb.appendByte(0)
            fb.appendInt(x, SIZE_INT16)
            fb.appendInt(y, SIZE_INT16)
            fb.appendInt(width, SIZE_INT16)
            fb.appendInt(height, SIZE_INT16)
            fb.appendByte(0)
            fb.appendInt(pages.size, SIZE_INT16)

            pages.forEachIndexed { i, pixels ->
                require(pixels.size == width * height) {
                    "Page $i has ${pixels.size} pixels, expected ${width * height}"
                }
                val bitmap = Bx5ColorEncoder.encode(pixels, width, height, colorType, targetX = i * width)

                val page = FrameBuilder()
                page.appendByte(0)
                page.appendInt(displayMode, SIZE_BYTE)
                page.appendInt(0, SIZE_BYTE)
                page.appendInt(speed, SIZE_BYTE)
                page.appendInt(0, SIZE_INT16)
                page.appendInt(PAGE_HEADER_FIXED_FLAG, SIZE_BYTE)
                page.appendInt(bitmap.size, SIZE_INT16)
                page.appendBytes(ByteArray(PAGE_HEADER_RESERVED_SIZE))
                page.appendBytes(bitmap)

                fb.appendInt(page.size, SIZE_INT32)
                fb.appendBytes(page.buffer)
            }
            return BxTextCaptionArea(fb.buffer, pages.size)
        }
    }
}
