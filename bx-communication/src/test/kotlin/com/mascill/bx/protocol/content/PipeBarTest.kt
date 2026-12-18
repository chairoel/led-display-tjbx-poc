package com.mascill.bx.protocol.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipeBarTest {

    /** 6 px per character, enough to exercise the bar width. */
    private val measure: (String) -> Int = { it.length * 6 }

    @Test
    fun `text without a pipe uses the measurer`() {
        assertFalse(PipeBar.contains("1K"))
        assertEquals(12, PipeBar.measure("1K", measure))
    }

    @Test
    fun `a pipe is one off column then two lit columns`() {
        assertTrue(PipeBar.contains("1K|"))
        assertEquals(2, PipeBar.LIT_WIDTH)
        assertEquals(1, PipeBar.GAP_WIDTH)
        // "1K" = 12, then the left gap and the lit bar
        assertEquals(listOf("1K", ""), PipeBar.pieces("1K|"))
        assertEquals(12 + PipeBar.ADVANCE, PipeBar.measure("1K|", measure))
    }

    @Test
    fun `text after a pipe is measured after the bar slot`() {
        assertEquals(12 + PipeBar.ADVANCE + 12, PipeBar.measure("1K|AB", measure))
    }

    @Test
    fun `only a pipe is the bar and the gap`() {
        assertEquals(PipeBar.ADVANCE, PipeBar.measure("|", measure))
    }

    @Test
    fun `two pipes leave an off column before each bar`() {
        assertEquals(PipeBar.ADVANCE * 2, PipeBar.measure("||") { error(it) })
    }
}
