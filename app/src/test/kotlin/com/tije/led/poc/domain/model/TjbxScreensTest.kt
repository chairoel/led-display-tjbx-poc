package com.tije.led.poc.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pemetaan screen → BTID. Screen 1 (lebar 128) memakai `$200`, bukan `$100`. */
class TjbxScreensTest {

    @Test
    fun `screen 1 listens to dollar 200 and screens 3 and 4 to dollar 100`() {
        assertEquals("\$200", TjbxScreens.btidOf(1))
        assertEquals("\$000", TjbxScreens.btidOf(2))
        assertEquals("\$100", TjbxScreens.btidOf(3))
        assertEquals("\$100", TjbxScreens.btidOf(4))
        assertNull(TjbxScreens.btidOf(5))
    }
}
