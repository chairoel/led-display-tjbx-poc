package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.DisplayTarget
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload
import com.tije.led.poc.domain.model.TextColor
import com.tije.led.poc.protocol.bx5.Bx5ProgramFile
import org.junit.Assert.assertEquals
import org.junit.Test

class Bx5TextSegmentsTest {

    /** 6 px per karakter, cukup untuk menguji keputusan layout. */
    private val measure: (String, Int) -> Int = { t, _ -> t.length * 6 }

    private fun segments(payload: RunningTextPayload, btid: String = DisplayTarget.INDOOR.prefix) =
        Bx5TextSegments.fromPayload(
            payload,
            btid = btid,
            screenWidth = 64,
            fontSize = 12,
            scrollSpeed = 4,
            measureTextWidth = measure,
        )

    @Test
    fun `static and dynamic become static area plus scrolling area`() {
        val r = segments(
            RunningTextPayload(
                indoor = SectionPayload(
                    staticText = "1K|", staticColor = TextColor.RED,
                    dynamicText = "Cibubur - Blok M", dynamicColor = TextColor.GREEN,
                ),
                side = SectionPayload(enabled = false),
                frontRear = SectionPayload(enabled = false),
            ),
        )
        assertEquals(2, r.size)
        assertEquals("1K|", r[0].text)
        assertEquals(Bx5ProgramFile.DISPLAY_MODE_STATIC, r[0].displayMode)
        assertEquals(TextColor.RED.argb, r[0].textColor)
        assertEquals("Cibubur - Blok M", r[1].text)
        assertEquals(Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT, r[1].displayMode)
        assertEquals(TextColor.GREEN.argb, r[1].textColor)
    }

    @Test
    fun `only dynamic text is one scrolling area`() {
        val r = segments(RunningTextPayload(indoor = SectionPayload(dynamicText = "Menuju Depo"), side = off(), frontRear = off()))
        assertEquals(1, r.size)
        assertEquals(Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `only static text is one scrolling area like TJBX single segment`() {
        val r = segments(RunningTextPayload(indoor = SectionPayload(staticText = "TEST"), side = off(), frontRear = off()))
        assertEquals(1, r.size)
        assertEquals("TEST", r[0].text)
        assertEquals(Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `static text too wide falls back to one merged scrolling area`() {
        val r = segments(
            RunningTextPayload(
                indoor = SectionPayload(staticText = "KORIDOR 1 LONG", dynamicText = "Blok M"), // 14*6 = 84 > 64
                side = off(), frontRear = off(),
            ),
        )
        assertEquals(1, r.size)
        assertEquals("KORIDOR 1 LONG Blok M", r[0].text)
        assertEquals(Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT, r[0].displayMode)
    }

    @Test
    fun `screen 3 keeps only the dollar 100 section`() {
        val payload = RunningTextPayload(
            indoor = SectionPayload(staticText = "INDOOR", dynamicText = "A"),
            side = SectionPayload(staticText = "1K|", dynamicText = "Blok M"),
            frontRear = SectionPayload(staticText = "FRONT", dynamicText = "C"),
        )
        val r = segments(payload, btid = DisplayTarget.SIDE.prefix)
        assertEquals(2, r.size)
        assertEquals("1K|", r[0].text)
        assertEquals("Blok M", r[1].text)
    }

    @Test
    fun `screen 3 btid skips indoor and front when side is empty`() {
        val payload = RunningTextPayload(
            indoor = SectionPayload(staticText = "INDOOR"),
            frontRear = SectionPayload(staticText = "FRONT"),
            side = SectionPayload(enabled = false),
        )
        assertEquals(0, segments(payload, btid = DisplayTarget.SIDE.prefix).size)
        assertEquals("INDOOR", segments(payload, btid = DisplayTarget.INDOOR.prefix).single().text)
        assertEquals("FRONT", segments(payload, btid = DisplayTarget.FRONT_REAR.prefix).single().text)
    }

    @Test
    fun `disabled sections and blank text give no area`() {
        assertEquals(0, segments(RunningTextPayload(off(), off(), off())).size)
        assertEquals(0, segments(RunningTextPayload(SectionPayload(staticText = " "), off(), off())).size)
    }

    private fun off() = SectionPayload(staticText = "x", dynamicText = "y", enabled = false)
}
