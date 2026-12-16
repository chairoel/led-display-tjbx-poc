package com.mascill.bx.protocol.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for Bx5ColorEncoder.
 *
 * Note: Bitmap-dependent tests require Robolectric or Android instrumentation.
 * These tests cover the logic/calculation aspects.
 */
class Bx5ColorEncoderTest {

    /**
     * Test calculateEncodedSize for monochrome.
     */
    @Test
    fun `calculateEncodedSize for mono should be bytesPerRow times height`() {
        // 96 pixels wide = 12 bytes per row (96 / 8)
        // 16 pixels high
        val size = Bx5ColorEncoder.calculateEncodedSize(
            width = 96,
            height = 16,
            colorType = Bx5ColorEncoder.COLOR_TYPE_MONO,
        )

        assertEquals(12 * 16, size)
    }

    /**
     * Test calculateEncodedSize for RG dual-color.
     */
    @Test
    fun `calculateEncodedSize for RG should be twice mono size`() {
        // RG has two layers (Red + Green)
        val size = Bx5ColorEncoder.calculateEncodedSize(
            width = 96,
            height = 16,
            colorType = Bx5ColorEncoder.COLOR_TYPE_RG,
        )

        assertEquals(2 * 12 * 16, size)
    }

    /**
     * Test calculateEncodedSize for RGB565.
     */
    @Test
    fun `calculateEncodedSize for RGB565 should be width times height times 2`() {
        // RGB565 = 2 bytes per pixel
        val size = Bx5ColorEncoder.calculateEncodedSize(
            width = 96,
            height = 16,
            colorType = Bx5ColorEncoder.COLOR_TYPE_RGB565,
        )

        assertEquals(96 * 16 * 2, size)
    }

    /**
     * Test bytesPerRow calculation.
     */
    @Test
    fun `getBytesPerRow should calculate correctly`() {
        // Mono/RG: ceil(width / 8)
        assertEquals(12, Bx5ColorEncoder.getBytesPerRow(96, Bx5ColorEncoder.COLOR_TYPE_MONO))
        assertEquals(12, Bx5ColorEncoder.getBytesPerRow(96, Bx5ColorEncoder.COLOR_TYPE_RG))

        // RGB565: width * 2
        assertEquals(192, Bx5ColorEncoder.getBytesPerRow(96, Bx5ColorEncoder.COLOR_TYPE_RGB565))
    }

    /**
     * Test bytesPerRow with non-byte-aligned width.
     */
    @Test
    fun `getBytesPerRow should round up for non-aligned width`() {
        // 100 pixels = 13 bytes (ceil(100/8) = 13)
        assertEquals(13, Bx5ColorEncoder.getBytesPerRow(100, Bx5ColorEncoder.COLOR_TYPE_MONO))

        // 1 pixel = 1 byte
        assertEquals(1, Bx5ColorEncoder.getBytesPerRow(1, Bx5ColorEncoder.COLOR_TYPE_MONO))

        // 8 pixels = 1 byte
        assertEquals(1, Bx5ColorEncoder.getBytesPerRow(8, Bx5ColorEncoder.COLOR_TYPE_MONO))

        // 9 pixels = 2 bytes
        assertEquals(2, Bx5ColorEncoder.getBytesPerRow(9, Bx5ColorEncoder.COLOR_TYPE_MONO))
    }

    /**
     * Test default color type handling.
     */
    @Test
    fun `unknown colorType should default to RG behavior`() {
        val sizeUnknown = Bx5ColorEncoder.calculateEncodedSize(96, 16, colorType = 99)
        val sizeRG = Bx5ColorEncoder.calculateEncodedSize(96, 16, Bx5ColorEncoder.COLOR_TYPE_RG)

        assertEquals(sizeRG, sizeUnknown)
    }
}
