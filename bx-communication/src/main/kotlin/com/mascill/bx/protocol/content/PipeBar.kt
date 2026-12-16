package com.mascill.bx.protocol.content

/**
 * The `|` in a caption is a separator bar, not a font glyph.
 *
 * Each `|` lights [LIT_WIDTH] columns and then leaves [GAP_WIDTH] column off.
 * The bar is as tall as the `|` glyph at the caption font size, not the panel.
 */
internal object PipeBar {

    /** Lit columns drawn for one `|`. */
    const val LIT_WIDTH = 2

    /** Off columns kept after the bar, before the next glyph or the scrolling text. */
    const val GAP_WIDTH = 1

    /** Columns one `|` occupies: the lit bar plus the off gap. */
    const val ADVANCE = LIT_WIDTH + GAP_WIDTH

    /** True when [text] contains a separator bar. */
    fun contains(text: String): Boolean = text.contains(SEPARATOR)

    /**
     * Width of [text] in pixels.
     *
     * Text with no `|` is measured as one string. Each `|` adds [ADVANCE] and is
     * not passed to [measurePart].
     *
     * @param measurePart width of one slice that contains no `|`
     */
    fun measure(text: String, measurePart: (String) -> Int): Int {
        if (!contains(text)) return measurePart(text)
        val parts = pieces(text)
        var width = 0
        for (i in parts.indices) {
            if (parts[i].isNotEmpty()) width += measurePart(parts[i])
            if (i < parts.lastIndex) width += ADVANCE
        }
        return width
    }

    /**
     * Slices of [text] around each `|`.
     *
     * A trailing `|` is kept, so `"1K|"` is `["1K", ""]` and the bar is not dropped.
     */
    fun pieces(text: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == SEPARATOR) {
                parts.add(text.substring(start, i))
                start = i + 1
            }
        }
        parts.add(text.substring(start))
        return parts
    }

    private const val SEPARATOR = '|'
}
