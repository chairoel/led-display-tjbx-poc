package com.mascill.bx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CaptionFontAssetTest {

    @Test
    fun `PT Sans Regular is bundled with its license`() {
        assertTrueType("src/main/assets/fonts/PTSans-Regular.ttf")
    }

    @Test
    fun `PT Sans Bold is bundled`() {
        val font = assertTrueType("src/main/assets/fonts/PTSans-Bold.ttf")
        val bytes = font.readBytes()
        assertTrue(bytes.toString(Charsets.ISO_8859_1).contains("PT Sans Bold"))
    }

    private fun assertTrueType(path: String): File {
        val font = File(path)
        val license = File("src/main/assets/fonts/OFL.txt")
        assertTrue(font.isFile)
        assertTrue(license.isFile)
        val header = font.inputStream().use { it.readNBytes(4) }
        assertEquals(0x00, header[0].toInt() and 0xFF)
        assertEquals(0x01, header[1].toInt() and 0xFF)
        assertEquals(0x00, header[2].toInt() and 0xFF)
        assertEquals(0x00, header[3].toInt() and 0xFF)
        return font
    }
}
