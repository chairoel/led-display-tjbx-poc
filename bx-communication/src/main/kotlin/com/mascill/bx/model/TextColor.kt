package com.mascill.bx.model

/**
 * Text color for a running-text section.
 *
 * [escape] is the marker character used by the simple-text frame. [argb] is the
 * opaque color drawn before the BX-5 color encoder.
 *
 * @property escape single-character color marker
 * @property label human-readable color name
 * @property argb opaque ARGB value
 */
enum class TextColor(val escape: String, val label: String, val argb: Int) {
    /** Yellow. Marker `~`. */
    YELLOW("~", "Yellow", 0xFFFFFF00.toInt()),

    /** Red. Marker `{`. */
    RED("{", "Red", 0xFFFF0000.toInt()),

    /** Green. Marker `}`. */
    GREEN("}", "Green", 0xFF00FF00.toInt()),
}
