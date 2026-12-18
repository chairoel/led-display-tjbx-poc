package com.mascill.bx.protocol.content

import android.graphics.Bitmap
import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.protocol.SIZE_BYTE
import com.mascill.bx.protocol.SIZE_INT16
import com.mascill.bx.protocol.SIZE_INT32
import com.mascill.bx.protocol.frame.FrameBuilder

/**
 * One text area inside a BX-5 program file.
 *
 * Port of https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxTextCaptionArea.cs.
 *
 * Layout of [data]:
 * ```
 * Area header (12 bytes)
 *   0      1  0x00
 *   1      2  X (LE)
 *   3      2  Y (LE)
 *   5      2  Width (LE)
 *   7      2  Height (LE)
 *   9      1  0x00
 *   10     2  PageCount (LE)
 * Each page, repeated PageCount times
 *   4  PageLen (LE) = page-header length + bitmap length
 *   Page header (13 bytes)
 *     0   1  0x00
 *     1   1  DisplayMode
 *     2   1  0x00
 *     3   1  Speed
 *     4   2  0x0000
 *     6   1  0x01
 *     7   2  BitmapLen (LE)
 *     9   4  0x00000000
 *   BitmapLen bytes of bitmap (output of Bx5ColorEncoder)
 * ```
 *
 * Text wider than the area is split into pages, each as wide as the area.
 *
 * @property data area bytes ready to insert into a program file
 * @property pageCount number of pages the text was split into
 */
internal class BxTextCaptionArea private constructor(
    val data: ByteArray,
    val pageCount: Int,
) {

    companion object {
        /** Length of one page header, excluding the bitmap. */
        const val PAGE_HEADER_SIZE = 13

        /** Reserved field at the end of the page header. Offset 9, always four zero bytes. */
        private const val PAGE_HEADER_RESERVED_SIZE = 4

        /** Fixed byte `0x01` at offset 6 of the page header. */
        private const val PAGE_HEADER_FIXED_FLAG = 1

        /**
         * Render [text] and build the area. Equivalent to the C# constructor.
         *
         * @param x left edge of the area, in pixels
         * @param y top edge of the area, in pixels. Also passed through to vertical centering.
         * @param width area width in pixels. Text wider than this is split into pages.
         * @param height area height in pixels
         * @param colorType 1 = mono, 2 = RG, 3 = RGB565
         * @param fontColor opaque ARGB color
         * @param fontSize font size in pixels
         * @param fontStyle PT Sans weight used to rasterize [text]
         * @param displayMode page display mode
         * @param speed scroll speed stored in every page header
         * @param alignToByte share spare columns before the static text, before the last `|`, and after that bar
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
            fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
            alignToByte: Boolean = false,
        ): BxTextCaptionArea {
            val pages = Bx5BitmapRenderer.renderCaptionPages(
                text = text,
                y = y,
                width = width,
                height = height,
                fontSize = fontSize,
                textColor = fontColor,
                fontStyle = fontStyle,
                alignToByte = alignToByte,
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
         * Build an area from pages that are already rendered.
         *
         * Each page is ARGB, [width] by [height], row-major. This has no Android
         * dependency, so the bytes can be compared on the JVM.
         *
         * @param pages one pixel array per page
         * @param colorType 1 = mono, 2 = RG, 3 = RGB565
         * @param displayMode page display mode
         * @param speed scroll speed stored in every page header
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
                // Screen column of this page. The encoder shifts by that column mod 8
                // so the bits land on the panel's byte grid. An area that starts
                // mid-byte, such as one column after a `|` bar, stays readable.
                val bitmap = Bx5ColorEncoder.encode(pixels, width, height, colorType, targetX = x + i * width)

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
