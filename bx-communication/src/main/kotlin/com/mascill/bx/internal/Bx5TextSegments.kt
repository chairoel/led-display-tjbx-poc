package com.mascill.bx.internal

import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.model.SectionPayload
import com.mascill.bx.protocol.DISPLAY_MODE_SCROLL_LEFT
import com.mascill.bx.protocol.DISPLAY_MODE_STATIC
import com.mascill.bx.protocol.content.Bx5ProgramFile
import com.mascill.bx.protocol.content.TextCaptionArea

/**
 * Turns one text section (static plus dynamic) into BX-5 text areas.
 *
 * Follows `Program.cs`:
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs
 *
 * - both static and dynamic text are present → 2 areas: static (still,
 *   `DISPLAY_MODE_STATIC`) on the left, dynamic (scrolling, `DISPLAY_MODE_SCROLL_LEFT`)
 *   on the right.
 * - only one of them is present → 1 scrolling area as wide as the screen, matching
 *   TJBX for a single segment.
 * - the static text is too wide for a still area → both texts are joined into one
 *   scrolling area.
 *
 * TJBX sniff (14 Dec 2026): `1K|` static (mode 1, x=0, width 32) and
 * `Cibubur - Blok M` scrolling (mode 4, x=32, width 32) on a 64×16 panel.
 *
 * A `|` in the static text leaves one off column, then a bar 2 columns wide and as
 * tall as the font glyph. The off column is on the left of the symbol. The scrolling
 * area starts at the next multiple of 8, so it does
 * not share a byte with the end of the static text. Columns added by that rounding
 * are shared by the gap before the static text, the gap before the last `|`, and
 * the gap after that bar. Static and scrolling text both keep one dark column
 * between letter inks. A word space keeps the font's own width.
 *
 * The app preset ([com.mascill.bx.BtidSections]) already chose which section this is.
 * This object only lays out areas from the section it is given.
 */
internal object Bx5TextSegments {

    /**
     * Build caption areas for [section].
     *
     * Returns an empty list when the section is disabled or both texts are blank.
     *
     * @param screenWidth physical screen width, used to check that the static area fits
     * @param fontSize caption font size in pixels
     * @param fontStyle PT Sans weight copied onto each area. [measureTextWidth] must use this face.
     * @param scrollSpeed scroll speed copied onto each area
     * @param measureTextWidth text width in pixels; used only to check the static area
     */
    fun fromPayload(
        section: SectionPayload,
        screenWidth: Int,
        fontSize: Int,
        scrollSpeed: Int,
        measureTextWidth: (text: String, fontSize: Int) -> Int,
        fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
    ): List<TextCaptionArea> {
        if (!section.enabled) return emptyList()

        val staticText = section.staticText.takeIf { it.isNotBlank() }
        val dynamicText = section.dynamicText.takeIf { it.isNotBlank() }
        val staticColor = staticText?.let { section.staticColor.argb }
        val dynamicColor = dynamicText?.let { section.dynamicColor.argb }

        /** One scrolling area. The screen width is applied later, when the program file is built. */
        fun scrolling(text: String, color: Int) = TextCaptionArea(
            text = text,
            textColor = color,
            fontSize = fontSize,
            fontStyle = fontStyle,
            scrollSpeed = scrollSpeed,
            displayMode = DISPLAY_MODE_SCROLL_LEFT,
        )

        return when {
            staticText != null && dynamicText != null -> {
                val staticArea = TextCaptionArea(
                    text = staticText,
                    textColor = staticColor!!,
                    fontSize = fontSize,
                    fontStyle = fontStyle,
                    scrollSpeed = scrollSpeed,
                    displayMode = DISPLAY_MODE_STATIC,
                )
                val dynamicArea = scrolling(dynamicText, dynamicColor!!)
                val fits = runCatching {
                    Bx5ProgramFile.layoutAreas(
                        listOf(measureTextWidth(staticText, fontSize), measureTextWidth(dynamicText, fontSize)),
                        screenWidth,
                    )
                }.isSuccess
                if (fits) {
                    listOf(staticArea, dynamicArea)
                } else {
                    // The static text is too wide for a still area: join both texts and scroll them.
                    listOf(scrolling("$staticText $dynamicText", staticColor))
                }
            }
            staticText != null -> listOf(scrolling(staticText, staticColor!!))
            dynamicText != null -> listOf(scrolling(dynamicText, dynamicColor!!))
            else -> emptyList()
        }
    }
}
