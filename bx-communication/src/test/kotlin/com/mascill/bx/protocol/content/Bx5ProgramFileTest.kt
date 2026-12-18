package com.mascill.bx.protocol.content

import com.mascill.bx.protocol.frame.Bx5Checksum
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Byte-exact tests for BxProgramFile, BxTextCaptionArea, and BxUtility.Encode*.
 * Ported from https://github.com/chairoel/rebuild-tjbx. Expected values were computed by hand from the C# source.
 */
class Bx5ProgramFileTest {

    private val on = 0xFFFFFF00.toInt()    // yellow: R,G >= 127 → LED ON
    private val off = 0xFF000000.toInt()   // black (background)

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    // ── EncodeColorR (inverted) ────────────────────────────────────────────

    @Test
    fun `mono - ON pixel is bit 0 and OFF pixel is bit 1`() {
        val px = intArrayOf(on, off, on, off, on, off, on, off)
        assertArrayEquals(bytes(0x55), Bx5ColorEncoder.encodeColorR(px, 8, 1))
    }

    @Test
    fun `mono - all black is 0xFF`() {
        assertArrayEquals(bytes(0xFF), Bx5ColorEncoder.encodeColorR(IntArray(8) { off }, 8, 1))
    }

    @Test
    fun `mono - threshold 127 on R and G, blue ignored`() {
        val px = intArrayOf(
            0xFF7E0000.toInt(), // R=126 → OFF → 1
            0xFF7F0000.toInt(), // R=127 → ON  → 0
            0xFF007E00.toInt(), // G=126 → OFF → 1
            0xFF007F00.toInt(), // G=127 → ON  → 0
            0xFF0000FF.toInt(), // B saja → OFF → 1
            off, off, off,
        )
        assertArrayEquals(bytes(0b10101111), Bx5ColorEncoder.encodeColorR(px, 8, 1))
    }

    @Test
    fun `mono - width not multiple of 8 pads with 1 bits`() {
        // 4 pixels ON → 0000 + padding 1111
        assertArrayEquals(bytes(0x0F), Bx5ColorEncoder.encodeColorR(IntArray(4) { on }, 4, 1))
    }

    @Test
    fun `mono - targetX shifts image by targetX mod 8`() {
        // shift 3: columns 0..2 padding (1), 3..10 ON (0), 11..15 padding (1)
        val enc = Bx5ColorEncoder.encodeColorR(IntArray(8) { on }, 8, 1, targetX = 3)
        assertArrayEquals(bytes(0xE0, 0x1F), enc)
    }

    @Test
    fun `mono - multiple rows are encoded row by row`() {
        val px = IntArray(16) { if (it < 8) on else off }
        assertArrayEquals(bytes(0x00, 0xFF), Bx5ColorEncoder.encodeColorR(px, 8, 2))
    }

    // ── EncodeColorRG ──────────────────────────────────────────────────────

    @Test
    fun `RG - red and green bytes are interleaved per 8 pixels and inverted`() {
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val px = intArrayOf(red, green, on, off, red, green, on, off)
        // R bits (1 when R<127): 0 1 0 1 0 1 0 1 = 0x55 ; G bits: 1 0 0 1 1 0 0 1 = 0x99
        assertArrayEquals(bytes(0x55, 0x99), Bx5ColorEncoder.encodeColorRG(px, 8, 1))
    }

    @Test
    fun `RG - two rows interleave per row`() {
        val px = IntArray(16) { if (it < 8) on else off }
        assertArrayEquals(bytes(0x00, 0x00, 0xFF, 0xFF), Bx5ColorEncoder.encodeColorRG(px, 8, 2))
    }

    // ── EncodeColor565 ─────────────────────────────────────────────────────

    @Test
    fun `565 - little endian, not inverted`() {
        val px = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt())
        assertArrayEquals(
            bytes(0x00, 0xF8, 0xE0, 0x07, 0x1F, 0x00),
            Bx5ColorEncoder.encodeColor565(px, 3, 1),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `unknown colorType is rejected`() {
        Bx5ColorEncoder.encode(IntArray(8), 8, 1, colorType = 9)
    }

    // ── BxTextCaptionArea ──────────────────────────────────────────────────

    @Test
    fun `area - single page mono byte exact`() {
        val area = BxTextCaptionArea.fromPages(
            x = 0, y = 0, width = 8, height = 2, colorType = 1,
            pages = listOf(IntArray(16) { off }),
            displayMode = 4, speed = 3,
        )
        val expected = bytes(
            0x00,                   // area[0]
            0x00, 0x00,             // X
            0x00, 0x00,             // Y
            0x08, 0x00,             // W
            0x02, 0x00,             // H
            0x00,
            0x01, 0x00,             // PageCount
            0x0F, 0x00, 0x00, 0x00, // PageLen = 13 + 2
            0x00, 0x04, 0x00, 0x03, // 0, mode, 0, speed
            0x00, 0x00, 0x01,       // 0x0000, 0x01
            0x02, 0x00,             // BitmapLen
            0x00, 0x00, 0x00, 0x00, // 4 zero byte
            0xFF, 0xFF,             // bitmap
        )
        assertArrayEquals(expected, area.data)
        assertEquals(1, area.pageCount)
    }

    @Test
    fun `area bitmap shifts by the area x so a mid-byte area stays aligned`() {
        // x=3, 8 pixels ON. Same as encode with targetX=3: 11100000 00011111
        val area = BxTextCaptionArea.fromPages(
            x = 3, y = 0, width = 8, height = 1, colorType = 1,
            pages = listOf(IntArray(8) { on }),
            displayMode = 4, speed = 1,
        )
        val bitmap = area.data.copyOfRange(12 + 4 + 13, area.data.size)
        assertArrayEquals(bytes(0xE0, 0x1F), bitmap)
    }

    @Test
    fun `area - each page is aligned to its own targetX`() {
        // width 4 → page 1 sits at x=4 → shifted 4 pixels
        val area = BxTextCaptionArea.fromPages(
            x = 0, y = 0, width = 4, height = 1, colorType = 1,
            pages = listOf(IntArray(4) { on }, IntArray(4) { on }),
            displayMode = 1, speed = 1,
        )
        assertEquals(2, area.pageCount)
        val header = 12
        val pageSize = 4 + 13 + 1
        assertEquals(header + 2 * pageSize, area.data.size)
        assertEquals(0x0F.toByte(), area.data[header + 4 + 13])
        assertEquals(0xF0.toByte(), area.data[header + pageSize + 4 + 13])
    }

    // ── BxProgramFile ──────────────────────────────────────────────────────

    @Test
    fun `program file - header, area and trailing CRC-32`() {
        val area = BxTextCaptionArea.fromPages(
            x = 0, y = 0, width = 8, height = 2, colorType = 1,
            pages = listOf(IntArray(16) { off }),
            displayMode = 4, speed = 3,
        ).data

        val file = Bx5ProgramFile.build("P000", listOf(area))

        val header = bytes(
            0x00,
            0x50, 0x30, 0x30, 0x30,   // "P000"
            0x00, 0x00, 0x01,
            0x00, 0x00,
            0xFF,
            0xFF, 0xFF,
            0x04,
            0x03,
            0x99, 0x20,
            0x12,
            0x31,
            0x00, 0x00, 0x00,
            0x01,                     // jumlah area
        )
        assertEquals(Bx5ProgramFile.HEADER_SIZE, header.size)
        assertArrayEquals(header, file.copyOfRange(0, header.size))
        assertArrayEquals(bytes(area.size, 0, 0, 0), file.copyOfRange(23, 27))
        assertArrayEquals(area, file.copyOfRange(27, 27 + area.size))

        assertEquals(23 + 4 + area.size + 4, file.size)
        val body = file.copyOfRange(0, file.size - 4)
        assertArrayEquals(Bx5Checksum.crc32Bytes(body), file.copyOfRange(file.size - 4, file.size))
    }

    @Test
    fun `program file - name is zero padded to 4 bytes`() {
        val file = Bx5ProgramFile.build("P1", emptyList())
        assertArrayEquals(bytes(0x50, 0x31, 0x00, 0x00), file.copyOfRange(1, 5))
        assertEquals(0, file[22].toInt())  // area count
        assertEquals(23 + 4, file.size)
    }

    @Test
    fun `program file - multiple areas are length prefixed in order`() {
        val a = bytes(1, 2, 3)
        val b = bytes(9, 8)
        val file = Bx5ProgramFile.build("P000", listOf(a, b))
        assertEquals(2, file[22].toInt())
        assertArrayEquals(bytes(3, 0, 0, 0, 1, 2, 3, 2, 0, 0, 0, 9, 8), file.copyOfRange(23, 36))
    }

    @Test
    fun `test pattern uses P000 name and valid CRC`() {
        val result = Bx5ProgramFile.generateTestPattern(64, 16, 1)
        assertEquals("P000", result.fileName)
        val d = result.data
        assertArrayEquals(
            Bx5Checksum.crc32Bytes(d.copyOfRange(0, d.size - 4)),
            d.copyOfRange(d.size - 4, d.size),
        )
        // 23 header + 4 len + 12 area hdr + 4 page len + 13 page hdr + 8*16 bitmap + 4 crc
        assertEquals(23 + 4 + 12 + 4 + 13 + 128 + 4, d.size)
    }
}
