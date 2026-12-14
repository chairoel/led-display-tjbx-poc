package com.tije.led.poc.domain.model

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
    }
}
