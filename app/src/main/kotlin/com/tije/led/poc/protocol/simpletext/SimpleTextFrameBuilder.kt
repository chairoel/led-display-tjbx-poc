package com.tije.led.poc.protocol.simpletext

import com.tije.led.poc.domain.model.DisplayTarget
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload

/**
 * Builder untuk frame Simple Text Protocol.
 * Format: $<BTID><color><static_text><color><dynamic_text>%
 *
 * Contoh output:
 * - Indoor only: "$000~Menuju Blok M%"
 * - Multi-frame: "$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%"
 */
object SimpleTextFrameBuilder {

    /**
     * Build single frame untuk satu display target.
     * @return Frame string, atau empty string jika section disabled/kosong
     */
    fun buildFrame(target: DisplayTarget, section: SectionPayload): String {
        if (!section.enabled) return ""
        if (section.staticText.isBlank() && section.dynamicText.isBlank()) return ""

        return buildString {
            append(target.prefix)
            if (section.staticText.isNotBlank()) {
                append(section.staticColor.escape)
                append(section.staticText)
            }
            if (section.dynamicText.isNotBlank()) {
                append(section.dynamicColor.escape)
                append(section.dynamicText)
            }
            append('%')
        }
    }

    /**
     * Build multi-frame untuk semua display targets.
     * Menggabungkan frame Indoor + Side + Front/Rear.
     */
    fun buildMultiFrame(payload: RunningTextPayload): String {
        return buildString {
            append(buildFrame(DisplayTarget.INDOOR, payload.indoor))
            append(buildFrame(DisplayTarget.SIDE, payload.side))
            append(buildFrame(DisplayTarget.FRONT_REAR, payload.frontRear))
        }
    }
}
