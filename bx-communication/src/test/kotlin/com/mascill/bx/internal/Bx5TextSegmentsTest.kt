package com.mascill.bx.internal

import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.model.SectionPayload
import com.mascill.bx.model.TextColor
import com.mascill.bx.protocol.DISPLAY_MODE_SCROLL_LEFT
import com.mascill.bx.protocol.DISPLAY_MODE_STATIC
import org.junit.Assert.assertEquals
import org.junit.Test

class Bx5TextSegmentsTest {

    /** 6 px per karakter, cukup untuk menguji keputusan layout. */
    private val measure: (String, Int) -> Int = { t, _ -> t.length * 6 }

    private fun segments(section: SectionPayload) =
        Bx5TextSegments.fromPayload(
            section = section,
            screenWidth = 64,
            fontSize = 12,
            scrollSpeed = 4,
            measureTextWidth = measure,
        )

    @Test
    fun `static and dynamic become static area plus scrolling area`() {
        val r = segments(
            SectionPayload(
                staticText = "1K|", staticColor = TextColor.RED,
                dynamicText = "Cibubur - Blok M", dynamicColor = TextColor.GREEN,
            ),
        )
        assertEquals(2, r.size)
        assertEquals("1K|", r[0].text)
        assertEquals(DISPLAY_MODE_STATIC, r[0].displayMode)
        assertEquals(TextColor.RED.argb, r[0].textColor)
        assertEquals("Cibubur - Blok M", r[1].text)
        assertEquals(DISPLAY_MODE_SCROLL_LEFT, r[1].displayMode)
        assertEquals(TextColor.GREEN.argb, r[1].textColor)
        assertEquals(CaptionFontStyle.Regular, r[0].fontStyle)
    }

    @Test
    fun `font style is copied onto every area`() {
        val r = Bx5TextSegments.fromPayload(
            section = SectionPayload(
                staticText = "1K|",
                dynamicText = "Blok M",
            ),
            screenWidth = 64,
            fontSize = 14,
            scrollSpeed = 4,
            measureTextWidth = measure,
            fontStyle = CaptionFontStyle.Bold,
        )
        assertEquals(2, r.size)
        assertEquals(CaptionFontStyle.Bold, r[0].fontStyle)
        assertEquals(CaptionFontStyle.Bold, r[1].fontStyle)
    }

    @Test
    fun `only dynamic text is one scrolling area`() {
        val r = segments(SectionPayload(dynamicText = "Menuju Depo"))
        assertEquals(1, r.size)
        assertEquals(DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `only static text is one scrolling area like TJBX single segment`() {
        val r = segments(SectionPayload(staticText = "TEST"))
        assertEquals(1, r.size)
        assertEquals("TEST", r[0].text)
        assertEquals(DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `static text too wide falls back to one merged scrolling area`() {
        val r = segments(
            SectionPayload(staticText = "KORIDOR 1 LONG", dynamicText = "Blok M"), // 14*6 = 84 > 64
        )
        assertEquals(1, r.size)
        assertEquals("KORIDOR 1 LONG Blok M", r[0].text)
        assertEquals(DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `disabled section and blank text give no area`() {
        assertEquals(0, segments(SectionPayload(staticText = "x", dynamicText = "y", enabled = false)).size)
        assertEquals(0, segments(SectionPayload(staticText = " ")).size)
    }
}
