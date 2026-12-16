package com.mascill.bx.access

data class Bx5ScreenConfig(
    val width: Int = 64,
    val height: Int = 16,
    val fontSize: Int = 14,
    val colorType: Int = 1,           // 1=Mono, 2=RG, 3=RGB565. Panel uji BX-5U1 = mono
    val controllerAddress: Int = 3,   // Panel uji BX-5U1 menjawab di screen 3
    val scrollSpeed: Int = 4,         // 1-8
    /** Diisi pengguna. Hanya `$000`, `$100`, dan `$200` yang memilih bagian teks. */
    val btid: String = DisplayTarget.SIDE.prefix,
    /** Hasil Ping terakhir untuk screen ini. Kosong berarti belum di-Ping. */
    val pingNote: String = "",
    /** True bila Ping terakhir dijawab. Screen inilah yang dipakai CONNECT dan kirim. */
    val online: Boolean = false,
) {
    /**
     * Width, height, dan color type dari balasan Ping, bila nilainya masuk daftar UI.
     * Font, speed, alamat, dan BTID tidak ada di balasan Ping, jadi tidak berubah.
     */
    fun withPing(width: Int, height: Int, colorType: Int): Bx5ScreenConfig {
        if (width == 0 && height == 0 && colorType == 0) {
            return copy(online = true, pingNote = "menjawab, tanpa ukuran layar")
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
            pingNote = note,
            online = true,
        )
    }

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

        /** `$000` indoor, `$100` side, `$200` front/rear. */
        val KNOWN_BTIDS = DisplayTarget.entries.map { it.prefix }

        /** Angka dari teks isian, atau null bila kosong, bukan angka, atau di luar [range]. */
        fun parseInRange(text: String, range: IntRange): Int? =
            text.trim().toIntOrNull()?.takeIf { it in range }
    }
}
