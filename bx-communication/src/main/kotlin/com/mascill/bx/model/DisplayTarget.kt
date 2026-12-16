package com.mascill.bx.model

/**
 * Bus display selected by a BTID prefix.
 *
 * @property prefix BTID stored on a screen (`$000`, `$100`, or `$200`)
 * @property label short name of the display
 */
enum class DisplayTarget(val prefix: String, val label: String) {
    /** Indoor display. Prefix `$000`. */
    INDOOR("$000", "Indoor"),

    /** Side display. Prefix `$100`. */
    SIDE("$100", "Side"),

    /** Front and rear displays. Prefix `$200`. */
    FRONT_REAR("$200", "Front/Rear"),
}
