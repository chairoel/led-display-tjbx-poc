package com.tije.led.poc.domain.model

data class Bx5ScreenConfig(
    val width: Int = 64,
    val height: Int = 16,
    val fontSize: Int = 14,
    val colorType: Int = 1,           // 1=Mono, 2=RG, 3=RGB565. Panel uji BX-5U1 = mono
    val controllerAddress: Int = 3,   // Panel uji BX-5U1 menjawab di screen 3
    val scrollSpeed: Int = 4,         // 1-8
) {
    /** Batas nilai yang diterima kartu "BX-5 Screen Config". Di luar ini nilai ditolak di UI. */
    companion object Limits {
        /** Kelipatan 16: 16, 32, …, 512. */
        val WIDTHS = (16..512 step 16).toList()

        /** Kelipatan 16: 16, 32, 48, 64. */
        val HEIGHTS = (16..64 step 16).toList()
        val FONT_SIZE = 8..32
        val CONTROLLER_ADDRESS = 1..65534
        val SCROLL_SPEED = 1..8
        val COLOR_TYPES = listOf(1, 2, 3)

        /** Angka dari teks isian, atau null bila kosong, bukan angka, atau di luar [range]. */
        fun parseInRange(text: String, range: IntRange): Int? =
            text.trim().toIntOrNull()?.takeIf { it in range }
    }
}
