package com.mascill.bx.protocol.content

import org.junit.Assert.assertEquals
import org.junit.Test

class Bx5CaptionBaselineTest {

    @Test
    fun `cap ink is centered on a 16 row panel`() {
        // Shared caption line, not the short static string. Capitals alone would
        // sit higher and look shorter than the running text.
        val baseline = Bx5BitmapRenderer.inkBaseline(inkTop = -8, inkBottom = 0, y = 0, height = 16)
        assertEquals(12f, baseline)
        val drawnTop = baseline + -8
        val drawnBottom = baseline + 0
        assertEquals(4f, drawnTop)
        assertEquals(12f, drawnBottom)
        assertEquals(drawnTop, 16f - drawnBottom)
    }

    @Test
    fun `byte spare columns are shared around the static text and the bar`() {
        // Letter run of 10 plus a trailing bar is 13. Rounding to 16 leaves 3
        // columns: one before the text, one before the bar, one after the bar.
        val placed = Bx5BitmapRenderer.placeStaticInk(intArrayOf(10, 0), 16)
        assertEquals(1, placed.partX[0])
        assertEquals(12, placed.barX[0])
        assertEquals(16, placed.partX[1])
    }

    @Test
    fun `seven spare columns favour the left gap first`() {
        // 13 packed columns rounded to 20. Slots are 3, 2, and 2.
        val placed = Bx5BitmapRenderer.placeStaticInk(intArrayOf(10, 0), 20)
        assertEquals(3, placed.partX[0])
        assertEquals(15, placed.barX[0])
        assertEquals(20, placed.partX[1])
    }

    @Test
    fun `exact static width adds nothing around the bar`() {
        val placed = Bx5BitmapRenderer.placeStaticInk(intArrayOf(10, 0), 13)
        assertEquals(0, placed.partX[0])
        assertEquals(10, placed.barX[0])
        assertEquals(13, placed.partX[1])
    }

    @Test
    fun `a label without a bar keeps the spare columns on the left`() {
        val placed = Bx5BitmapRenderer.placeStaticInk(intArrayOf(10), 16)
        assertEquals(6, placed.partX[0])
        assertEquals(0, placed.barX.size)
    }

    @Test
    fun `letters keep one empty column between their ink`() {
        val placed = Bx5BitmapRenderer.placeLetters(intArrayOf(6, 7, 4))
        assertEquals(0, placed.origins[0])
        assertEquals(7, placed.origins[1])
        assertEquals(15, placed.origins[2])
        assertEquals(19, placed.end)
        assertEquals(1, placed.origins[1] - (placed.origins[0] + 6))
    }

    @Test
    fun `a word space keeps its width and skips the letter gap`() {
        val placed = Bx5BitmapRenderer.placeLetters(
            intArrayOf(6, 4, 7),
            booleanArrayOf(false, true, false),
        )
        assertEquals(0, placed.origins[0])
        assertEquals(6, placed.origins[1])
        assertEquals(10, placed.origins[2])
        assertEquals(17, placed.end)
    }

    @Test
    fun `descenders share the spare rows with the top`() {
        val baseline = Bx5BitmapRenderer.inkBaseline(inkTop = -10, inkBottom = 3, y = 0, height = 16)
        assertEquals(11f, baseline)
        assertEquals(1f, baseline + -10)
        assertEquals(14f, baseline + 3)
    }
}
