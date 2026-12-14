package com.tije.led.poc.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pemetaan screen → BTID dari TJBX.txt, tanpa atribut lebar/font/warna. */
class TjbxScreensTest {

    @Test
    fun `screens 1, 3 and 4 listen to dollar 100 and screen 2 to dollar 000`() {
        assertEquals("\$100", TjbxScreens.btidOf(1))
        assertEquals("\$000", TjbxScreens.btidOf(2))
        assertEquals("\$100", TjbxScreens.btidOf(3))
        assertEquals("\$100", TjbxScreens.btidOf(4))
        assertNull(TjbxScreens.btidOf(5))
    }
}
