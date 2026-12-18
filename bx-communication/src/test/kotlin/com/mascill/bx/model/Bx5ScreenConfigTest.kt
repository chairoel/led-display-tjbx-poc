package com.mascill.bx.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Bx5ScreenConfigTest {

    @Test
    fun `default config is the test panel`() {
        val c = Bx5ScreenConfig()
        assertEquals(64, c.width)
        assertEquals(16, c.height)
        assertEquals(1, c.colorType)
        assertEquals(3, c.controllerAddress)
        assertEquals("\$100", c.btid)
        assertEquals(CaptionFontStyle.Regular, c.fontStyle)
    }

    @Test
    fun `withPing copies width height and color when they are in range`() {
        val updated = Bx5ScreenConfig(fontStyle = CaptionFontStyle.Bold)
            .withPing(width = 96, height = 32, colorType = 2)
        assertEquals(96, updated.width)
        assertEquals(32, updated.height)
        assertEquals(2, updated.colorType)
        assertEquals("\$100", updated.btid)
        assertTrue(updated.online)
        assertEquals(14, updated.fontSize)
        assertEquals(CaptionFontStyle.Bold, updated.fontStyle)
        assertEquals(3, updated.controllerAddress)
        assertNull(updated.responseAddress)
    }

    @Test
    fun `withPing stores the address from the reply and keeps the request address`() {
        val updated = Bx5ScreenConfig(controllerAddress = 4).withPing(
            width = 64,
            height = 16,
            colorType = 1,
            responseAddress = 3,
        )
        assertEquals(4, updated.controllerAddress)
        assertEquals(3, updated.responseAddress)
        assertTrue(updated.online)
    }

    @Test
    fun `withPing keeps the previous value when the ping value is not in the list`() {
        val updated = Bx5ScreenConfig().withPing(width = 24, height = 20, colorType = 9)
        assertEquals(64, updated.width)
        assertEquals(16, updated.height)
        assertEquals(1, updated.colorType)
        assertTrue(updated.online)
        assertTrue(updated.pingNote.contains("nilai lama"))
    }

    @Test
    fun `withPing without a size does not overwrite the screen`() {
        val updated = Bx5ScreenConfig(width = 128, height = 32).withPing(0, 0, 0)
        assertEquals(128, updated.width)
        assertEquals(32, updated.height)
        assertEquals("menjawab, tanpa ukuran layar", updated.pingNote)
        assertTrue(updated.online)
    }

    @Test
    fun `default config stays inside its own limits`() {
        val c = Bx5ScreenConfig()
        assertTrue(c.width in Bx5ScreenConfig.WIDTHS)
        assertTrue(c.height in Bx5ScreenConfig.HEIGHTS)
        assertTrue(c.fontSize in Bx5ScreenConfig.FONT_SIZE)
        assertTrue(c.controllerAddress in Bx5ScreenConfig.CONTROLLER_ADDRESS)
        assertTrue(c.scrollSpeed in Bx5ScreenConfig.SCROLL_SPEED)
        assertTrue(c.colorType in Bx5ScreenConfig.COLOR_TYPES)
    }

    @Test
    fun `width and height are multiples of 16`() {
        assertEquals(listOf(16, 32, 48, 64), Bx5ScreenConfig.HEIGHTS)
        assertEquals(16, Bx5ScreenConfig.WIDTHS.first())
        assertEquals(512, Bx5ScreenConfig.WIDTHS.last())
        assertTrue(Bx5ScreenConfig.WIDTHS.all { it % 16 == 0 })
        assertEquals(32, Bx5ScreenConfig.WIDTHS.size)
    }

    @Test
    fun `parseInRange accepts values inside the range`() {
        assertEquals(16, Bx5ScreenConfig.parseInRange("16", Bx5ScreenConfig.FONT_SIZE))
        assertEquals(8, Bx5ScreenConfig.parseInRange("8", Bx5ScreenConfig.FONT_SIZE))
        assertEquals(32, Bx5ScreenConfig.parseInRange(" 32 ", Bx5ScreenConfig.FONT_SIZE))
    }

    @Test
    fun `parseInRange rejects empty, non numeric, and out of range text`() {
        assertNull(Bx5ScreenConfig.parseInRange("", Bx5ScreenConfig.FONT_SIZE))
        assertNull(Bx5ScreenConfig.parseInRange("abc", Bx5ScreenConfig.FONT_SIZE))
        assertNull(Bx5ScreenConfig.parseInRange("7", Bx5ScreenConfig.FONT_SIZE))
        assertNull(Bx5ScreenConfig.parseInRange("33", Bx5ScreenConfig.FONT_SIZE))
        assertNull(Bx5ScreenConfig.parseInRange("0", Bx5ScreenConfig.CONTROLLER_ADDRESS))
        assertNull(Bx5ScreenConfig.parseInRange("65535", Bx5ScreenConfig.CONTROLLER_ADDRESS))
        assertEquals(0, Bx5ScreenConfig.parseInRange("0", null))
        assertEquals(65535, Bx5ScreenConfig.parseInRange("65535", null))
        assertNull(Bx5ScreenConfig.parseInRange("", null))
    }
}
