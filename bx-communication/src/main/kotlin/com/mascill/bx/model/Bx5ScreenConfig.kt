package com.mascill.bx.model

import com.mascill.bx.protocol.COLOR_TYPE_MONO
import com.mascill.bx.protocol.COLOR_TYPE_RG
import com.mascill.bx.protocol.COLOR_TYPE_RGB565
import com.mascill.bx.protocol.DEFAULT_CONTROLLER_ADDRESS
import com.mascill.bx.protocol.DEFAULT_SCROLL_SPEED

/**
 * Settings for one BX-5 screen.
 *
 * Width, height, font, color, speed, request address, and BTID come from the app.
 * [responseAddress], [online], and [pingNote] are filled from the latest Ping.
 *
 * @property width panel width in pixels
 * @property height panel height in pixels
 * @property fontSize caption font size in pixels
 * @property fontStyle PT Sans Regular or Bold. Ping does not change it.
 * @property colorType 1 = mono, 2 = RG, 3 = RGB565. The BX-5U1 test panel is mono.
 * @property controllerAddress address written in the Ping request. The BX-5U1 test panel answers at 3.
 * @property responseAddress address at offset 11 of the Ping reply. Null until a status block arrives.
 * @property scrollSpeed scroll speed, inside [Limits.SCROLL_SPEED]
 * @property btid set by the user. Only `$000`, `$100`, and `$200` select a text section.
 * @property pingNote note from the latest Ping. Empty means this screen has not been pinged.
 * @property online true when the latest Ping was answered. Connect and send use only these screens.
 */
data class Bx5ScreenConfig(
    val width: Int = DEFAULT_WIDTH,
    val height: Int = DEFAULT_HEIGHT,
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val fontStyle: CaptionFontStyle = CaptionFontStyle.Regular,
    val colorType: Int = COLOR_TYPE_MONO,
    val controllerAddress: Int = DEFAULT_CONTROLLER_ADDRESS,
    val responseAddress: Int? = null,
    val scrollSpeed: Int = DEFAULT_SCROLL_SPEED,
    val btid: String = DisplayTarget.SIDE.prefix,
    val pingNote: String = "",
    val online: Boolean = false,
) {
    /**
     * Apply width, height, color type, and the reported address from a Ping reply.
     *
     * Width, height, and color type are copied when they are in the UI lists.
     * Font size, font style, speed, request address, and BTID stay as the user set them.
     * [responseAddress] is the controller address at offset 11. A reply of all zeros
     * marks the screen online and records that no size was measured.
     */
    fun withPing(
        width: Int,
        height: Int,
        colorType: Int,
        responseAddress: Int? = null,
    ): Bx5ScreenConfig {
        if (width == 0 && height == 0 && colorType == 0) {
            return copy(
                online = true,
                pingNote = "menjawab, tanpa ukuran layar",
                responseAddress = responseAddress,
            )
        }
        val newWidth = width.takeIf { it in WIDTHS }
        val newHeight = height.takeIf { it in HEIGHTS }
        val newColor = colorType.takeIf { it in COLOR_TYPES }
        val kept = listOfNotNull(
            if (newWidth == null) "width $width" else null,
            if (newHeight == null) "height $height" else null,
            if (newColor == null) "color $colorType" else null,
        )
        val note = buildString {
            append("Ping ${width}×${height} color=$colorType")
            if (kept.isNotEmpty()) {
                append(" — di luar daftar, nilai lama dipakai (${kept.joinToString()})")
            }
        }
        return copy(
            width = newWidth ?: this.width,
            height = newHeight ?: this.height,
            colorType = newColor ?: this.colorType,
            responseAddress = responseAddress,
            pingNote = note,
            online = true,
        )
    }

    /**
     * Values accepted by the "BX-5 Screen Config" card.
     *
     * The UI rejects a value outside these limits.
     */
    companion object Limits {
        /** Panel size is always a multiple of 16 pixels. */
        private const val SIZE_STEP = 16

        /** Largest width offered in the UI, in pixels. */
        private const val MAX_WIDTH = 512

        /** Largest height offered in the UI, in pixels. */
        private const val MAX_HEIGHT = 64

        /** Width of the BX-5U1 test panel, in pixels. */
        private const val DEFAULT_WIDTH = 64

        /** Height of the BX-5U1 test panel, in pixels. */
        private const val DEFAULT_HEIGHT = 16

        /** Default caption font size, in pixels. */
        private const val DEFAULT_FONT_SIZE = 14

        /** Smallest caption font size offered in the UI, in pixels. */
        private const val MIN_FONT_SIZE = 8

        /** Largest caption font size offered in the UI, in pixels. */
        private const val MAX_FONT_SIZE = 32

        /** Smallest controller address the protocol addresses. */
        private const val MIN_CONTROLLER_ADDRESS = 1

        /** Largest controller address the UI accepts. */
        private const val MAX_CONTROLLER_ADDRESS = 65534

        /** Slowest scroll speed. */
        private const val MIN_SCROLL_SPEED = 1

        /** Fastest scroll speed. */
        private const val MAX_SCROLL_SPEED = 8

        /** Allowed widths, in steps of 16: 16, 32, …, 512. */
        val WIDTHS = (SIZE_STEP..MAX_WIDTH step SIZE_STEP).toList()

        /** Allowed heights, in steps of 16: 16, 32, 48, 64. */
        val HEIGHTS = (SIZE_STEP..MAX_HEIGHT step SIZE_STEP).toList()

        /** Allowed caption font sizes, in pixels. */
        val FONT_SIZE = MIN_FONT_SIZE..MAX_FONT_SIZE

        /** PT Sans weights offered on the screen card. */
        val FONT_STYLES = CaptionFontStyle.entries

        /** Allowed controller addresses. */
        val CONTROLLER_ADDRESS = MIN_CONTROLLER_ADDRESS..MAX_CONTROLLER_ADDRESS

        /** Allowed scroll speeds. */
        val SCROLL_SPEED = MIN_SCROLL_SPEED..MAX_SCROLL_SPEED

        /** Color types offered in the UI: mono, RG, and RGB565. */
        val COLOR_TYPES = listOf(COLOR_TYPE_MONO, COLOR_TYPE_RG, COLOR_TYPE_RGB565)

        /** Known BTIDs: `$000` indoor, `$100` side, `$200` front/rear. */
        val KNOWN_BTIDS = DisplayTarget.entries.map { it.prefix }

        /**
         * Integer parsed from a text field.
         *
         * Returns null when [text] is blank or not an integer.
         * When [range] is set, a number outside that range is also null.
         */
        fun parseInRange(text: String, range: IntRange? = null): Int? =
            text.trim().toIntOrNull()?.takeIf { range == null || it in range }
    }
}
