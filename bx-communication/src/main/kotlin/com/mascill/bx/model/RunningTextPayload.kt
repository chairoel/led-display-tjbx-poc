package com.mascill.bx.model

/**
 * Running text for every bus display.
 *
 * [com.mascill.bx.BtidSections] picks one section from the screen BTID. A disabled
 * section, or a section whose text is blank, produces no areas.
 */
data class RunningTextPayload(
    /** Indoor section. BTID `$000`. */
    val indoor: SectionPayload = SectionPayload(),

    /** Side section. BTID `$100`. */
    val side: SectionPayload = SectionPayload(),

    /** Front and rear section. BTID `$200`. */
    val frontRear: SectionPayload = SectionPayload(),
)

/**
 * Static label and scrolling line for one display.
 *
 * @property staticText left-hand label; blank means there is no static text
 * @property staticColor color of [staticText]
 * @property dynamicText scrolling line; blank means there is no dynamic text
 * @property dynamicColor color of [dynamicText]
 * @property enabled `false` skips this section
 */
data class SectionPayload(
    val staticText: String = "",
    val staticColor: TextColor = TextColor.YELLOW,
    val dynamicText: String = "",
    val dynamicColor: TextColor = TextColor.YELLOW,
    val enabled: Boolean = true,
)
