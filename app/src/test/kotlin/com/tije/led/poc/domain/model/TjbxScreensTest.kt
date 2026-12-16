package com.tije.led.poc.domain.model

import com.mascill.bx.access.Bx5ScreenConfig
import com.mascill.bx.access.RunningTextPayload
import com.mascill.bx.access.SectionPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Preset layar bus: screen → BTID, dan BTID → bagian payload. Screen 1 memakai `$200`. */
class TjbxScreensTest {

    @Test
    fun `screen 1 listens to dollar 200 and screens 3 and 4 to dollar 100`() {
        assertEquals("\$200", TjbxScreens.btidOf(1))
        assertEquals("\$000", TjbxScreens.btidOf(2))
        assertEquals("\$100", TjbxScreens.btidOf(3))
        assertEquals("\$100", TjbxScreens.btidOf(4))
        assertNull(TjbxScreens.btidOf(5))
    }

    @Test
    fun `btid selects the matching payload section`() {
        val payload = RunningTextPayload(
            indoor = SectionPayload(staticText = "INDOOR"),
            side = SectionPayload(staticText = "SIDE", enabled = false),
            frontRear = SectionPayload(staticText = "FRONT"),
        )
        assertEquals("INDOOR", TjbxScreens.section(payload, "\$000")?.staticText)
        assertEquals("SIDE", TjbxScreens.section(payload, "\$100")?.staticText)
        assertEquals(false, TjbxScreens.section(payload, "\$100")?.enabled)
        assertEquals("FRONT", TjbxScreens.section(payload, "\$200")?.staticText)
        assertNull(TjbxScreens.section(payload, "\$999"))
    }

    @Test
    fun `preset lists four bus screens and screen 3 is the test panel`() {
        val screens = TjbxScreens.screens()
        assertEquals(TjbxScreens.MIN_SCREENS, screens.size)
        assertEquals(listOf(1, 2, 3, 4), screens.map { it.controllerAddress })
        assertEquals(listOf("\$200", "\$000", "\$100", "\$100"), screens.map { it.btid })
        assertEquals(
            screens.map { it.btid },
            screens.map { TjbxScreens.btidOf(it.controllerAddress) },
        )
        assertEquals(Bx5ScreenConfig(), screens[TjbxScreens.DEFAULT_ACTIVE_INDEX])
    }
}
