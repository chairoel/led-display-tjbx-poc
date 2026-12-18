package com.mascill.bx.protocol.content

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Two-area program (static plus scrolling), matching the TJBX sniff of 14 Dec 2026
 * for the text "1K| Cibubur - Blok M" on a 64×16 monochrome panel:
 *
 * - area 0: X=0,  W=32, 1 page,  mode 1 (static),    speed 2 → 93 B
 * - area 1: X=32, W=32, 4 pages, mode 4 (scrolling), speed 2 → 336 B
 * - file `P000` totals 464 B
 */
class Bx5TwoAreaProgramTest {

    private fun hex(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private val blank = 0xFF000000.toInt()

    private fun area(x: Int, pages: Int, mode: Int) = BxTextCaptionArea.fromPages(
        x = x, y = 0, width = 32, height = 16, colorType = 1,
        pages = List(pages) { IntArray(32 * 16) { blank } },
        displayMode = mode, speed = 2,
    )

    @Test
    fun `area header and page header match TJBX sniff`() {
        val staticArea = area(0, 1, 1).data
        assertEquals(93, staticArea.size)
        assertArrayEquals(hex(0, 0, 0, 0, 0, 0x20, 0, 0x10, 0, 0, 1, 0), staticArea.copyOfRange(0, 12))
        // PageLen 4D 00 00 00, then page header 00 01 00 02 00 00 01 40 00 00 00 00 00
        assertArrayEquals(
            hex(0x4D, 0, 0, 0, 0, 0x01, 0, 0x02, 0, 0, 0x01, 0x40, 0, 0, 0, 0, 0),
            staticArea.copyOfRange(12, 29),
        )

        val dynamicArea = area(32, 4, 4).data
        assertEquals(336, dynamicArea.size)
        assertArrayEquals(hex(0, 0x20, 0, 0, 0, 0x20, 0, 0x10, 0, 0, 4, 0), dynamicArea.copyOfRange(0, 12))
        assertArrayEquals(
            hex(0x4D, 0, 0, 0, 0, 0x04, 0, 0x02, 0, 0, 0x01, 0x40, 0, 0, 0, 0, 0),
            dynamicArea.copyOfRange(12, 29),
        )
    }

    @Test
    fun `two area program file is 464 bytes like TJBX`() {
        val file = Bx5ProgramFile.build("P000", listOf(area(0, 1, 1).data, area(32, 4, 4).data))
        assertEquals(464, file.size)
        // First area's AreaLen (4-byte LE) sits immediately after the 23-byte header
        assertArrayEquals(hex(93, 0, 0, 0), file.copyOfRange(23, 27))
        assertArrayEquals(hex(0x50, 1, 0, 0), file.copyOfRange(23 + 4 + 93, 23 + 4 + 93 + 4)) // 336 = 0x150
    }

    // ── layoutAreas ────────────────────────────────────────────────────────

    @Test
    fun `layout single text is full width`() {
        assertEquals(listOf(Bx5ProgramFile.AreaLayout(0, 64)), Bx5ProgramFile.layoutAreas(listOf(200), 64))
    }

    @Test
    fun `pipe caption rounds static width up to a byte boundary`() {
        val l = Bx5ProgramFile.layoutAreas(listOf(19, 100), 64)
        assertEquals(listOf(Bx5ProgramFile.AreaLayout(0, 24), Bx5ProgramFile.AreaLayout(24, 40)), l)
    }

    @Test
    fun `layout two texts rounds static width up to multiple of 8`() {
        // "1K|" ≈ 22 px → 24
        val l = Bx5ProgramFile.layoutAreas(listOf(22, 100), 64)
        assertEquals(listOf(Bx5ProgramFile.AreaLayout(0, 24), Bx5ProgramFile.AreaLayout(24, 40)), l)
    }

    @Test
    fun `layout exact multiple of 8 is not padded`() {
        val l = Bx5ProgramFile.layoutAreas(listOf(32, 100), 64)
        assertEquals(32, l[0].width)
        assertEquals(32, l[1].x)
    }

    @Test
    fun `layout rejects static area that fills the screen`() {
        assertThrows(IllegalArgumentException::class.java) {
            Bx5ProgramFile.layoutAreas(listOf(64, 10), 64)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Bx5ProgramFile.layoutAreas(listOf(0, 10), 64)
        }
    }

    @Test
    fun `layout rejects more than two areas`() {
        assertThrows(IllegalArgumentException::class.java) {
            Bx5ProgramFile.layoutAreas(listOf(8, 8, 8), 64)
        }
    }
}
