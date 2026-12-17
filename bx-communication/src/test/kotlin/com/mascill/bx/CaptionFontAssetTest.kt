package com.mascill.bx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CaptionFontAssetTest {

    @Test
    fun `PT Sans Regular is bundled with its license`() {
        val font = File("src/main/assets/fonts/PTSans-Regular.ttf")
        val license = File("src/main/assets/fonts/OFL.txt")
        assertTrue(font.isFile)
        assertTrue(license.isFile)
        val header = font.inputStream().use { it.readNBytes(4) }
        assertEquals(0x00, header[0].toInt() and 0xFF)
        assertEquals(0x01, header[1].toInt() and 0xFF)
        assertEquals(0x00, header[2].toInt() and 0xFF)
        assertEquals(0x00, header[3].toInt() and 0xFF)
    }
}
