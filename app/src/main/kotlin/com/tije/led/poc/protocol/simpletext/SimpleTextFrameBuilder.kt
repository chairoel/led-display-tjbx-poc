package com.tije.led.poc.protocol.simpletext

import com.mascill.bx.model.DisplayTarget
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.model.SectionPayload

/**
 * Builder for Simple Text Protocol frames.
 * Format: $<BTID><color><static_text><color><dynamic_text>%
 *
 * Example output:
 * - Indoor only: "$000~Menuju Blok M%"
 * - Multi-frame: "$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%"
 */
object SimpleTextFrameBuilder {

    /**
     * Build one frame for a single display target.
     * @return the frame string, or an empty string when the section is disabled or blank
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
     * Build one frame that covers every display target.
     * Concatenates the Indoor, Side, and Front/Rear frames.
     */
    fun buildMultiFrame(payload: RunningTextPayload): String {
        return buildString {
            append(buildFrame(DisplayTarget.INDOOR, payload.indoor))
            append(buildFrame(DisplayTarget.SIDE, payload.side))
            append(buildFrame(DisplayTarget.FRONT_REAR, payload.frontRear))
        }
    }
}
