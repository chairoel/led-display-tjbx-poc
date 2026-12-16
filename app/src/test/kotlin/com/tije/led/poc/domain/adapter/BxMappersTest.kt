package com.tije.led.poc.domain.adapter

import com.mascill.bx.model.LogEntry as BxLogEntry
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload
import com.tije.led.poc.domain.model.TextColor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BxMappersTest {

    @Test
    fun mapsPayloadByEnumName() {
        val payload = RunningTextPayload(
            indoor = SectionPayload(
                staticText = "A",
                staticColor = TextColor.RED,
                dynamicText = "B",
                dynamicColor = TextColor.GREEN,
            ),
            side = SectionPayload(
                staticText = "C",
                staticColor = TextColor.YELLOW,
                dynamicText = "D",
                dynamicColor = TextColor.RED,
                enabled = false,
            ),
            frontRear = SectionPayload(
                staticText = "E",
                staticColor = TextColor.GREEN,
                dynamicText = "F",
                dynamicColor = TextColor.YELLOW,
            ),
        )

        val bx = payload.toBxPayload()

        assertEquals("A", bx.indoor.staticText)
        assertEquals("RED", bx.indoor.staticColor.name)
        assertEquals(TextColor.RED.argb, bx.indoor.staticColor.argb)
        assertEquals("GREEN", bx.indoor.dynamicColor.name)
        assertEquals("C", bx.side.staticText)
        assertEquals(false, bx.side.enabled)
        assertEquals("YELLOW", bx.side.staticColor.name)
        assertEquals("RED", bx.side.dynamicColor.name)
        assertEquals("E", bx.frontRear.staticText)
        assertEquals("GREEN", bx.frontRear.staticColor.name)
        assertEquals("YELLOW", bx.frontRear.dynamicColor.name)
        assertEquals(true, bx.frontRear.enabled)
    }

    @Test
    fun mapsLogEntryFields() {
        val raw = byteArrayOf(0x5A, 0x00)
        val bx = BxLogEntry(
            timestamp = 1_700_000_000_000L,
            direction = BxLogEntry.LogDirection.RX,
            rawData = raw,
            message = "ack",
        )

        val app = bx.toAppLog()

        assertEquals(1_700_000_000_000L, app.timestamp)
        assertEquals(LogEntry.LogDirection.RX, app.direction)
        assertArrayEquals(raw, app.rawData)
        assertEquals("ack", app.message)
    }

    @Test
    fun mapsEveryLogDirection() {
        for (direction in BxLogEntry.LogDirection.entries) {
            val app = BxLogEntry(direction = direction, message = direction.name).toAppLog()
            assertEquals(direction.name, app.direction.name)
        }
    }
}
