package com.mascill.bx.protocol.content

import android.graphics.Bitmap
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
            fb.appendInt(x, 2)
            fb.appendInt(y, 2)
            fb.appendInt(width, 2)
            fb.appendInt(height, 2)
            fb.appendByte(0)
            fb.appendInt(pages.size, 2)

            pages.forEachIndexed { i, pixels ->
                require(pixels.size == width * height) {
                    "Page $i has ${pixels.size} pixels, expected ${width * height}"
                }
                val bitmap = Bx5ColorEncoder.encode(pixels, width, height, colorType, targetX = i * width)

                val page = FrameBuilder()
                page.appendByte(0)
                page.appendInt(displayMode, 1)
                page.appendInt(0, 1)
                page.appendInt(speed, 1)
                page.appendInt(0, 2)
                page.appendInt(1, 1)
                page.appendInt(bitmap.size, 2)
                page.appendBytes(ByteArray(4))
                page.appendBytes(bitmap)

                fb.appendInt(page.size, 4)
                fb.appendBytes(page.buffer)
            }
            return BxTextCaptionArea(fb.buffer, pages.size)
        }
    }
}
