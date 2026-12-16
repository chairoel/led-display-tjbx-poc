package com.mascill.bx.model

import com.mascill.bx.protocol.COLOR_TYPE_MONO
import com.mascill.bx.protocol.COLOR_TYPE_RG
import com.mascill.bx.protocol.COLOR_TYPE_RGB565
import com.mascill.bx.protocol.DEFAULT_CONTROLLER_ADDRESS
import com.mascill.bx.protocol.DEFAULT_SCROLL_SPEED

data class Bx5ScreenConfig(
    val width: Int = DEFAULT_WIDTH,
    val height: Int = DEFAULT_HEIGHT,
    val fontSize: Int = DEFAULT_FONT_SIZE,
    /** 1=Mono, 2=RG, 3=RGB565. Panel uji BX-5U1 = mono. */
    val colorType: Int = COLOR_TYPE_MONO,
    /** Panel uji BX-5U1 menjawab di screen 3. */
    val controllerAddress: Int = DEFAULT_CONTROLLER_ADDRESS,
    /** Rentang [SCROLL_SPEED]. */
    val scrollSpeed: Int = DEFAULT_SCROLL_SPEED,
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
        /** Ukuran panel selalu kelipatan 16 piksel. */
        private const val SIZE_STEP = 16
        private const val MAX_WIDTH = 512
        private const val MAX_HEIGHT = 64

        /** Ukuran panel uji BX-5U1 (64×16). */
        private const val DEFAULT_WIDTH = 64
        private const val DEFAULT_HEIGHT = 16
        private const val DEFAULT_FONT_SIZE = 14

        private const val MIN_FONT_SIZE = 8
        private const val MAX_FONT_SIZE = 32
        private const val MIN_CONTROLLER_ADDRESS = 1
        private const val MAX_CONTROLLER_ADDRESS = 65534
        private const val MIN_SCROLL_SPEED = 1
        private const val MAX_SCROLL_SPEED = 8

        /** Kelipatan 16: 16, 32, …, 512. */
        val WIDTHS = (SIZE_STEP..MAX_WIDTH step SIZE_STEP).toList()

        /** Kelipatan 16: 16, 32, 48, 64. */
        val HEIGHTS = (SIZE_STEP..MAX_HEIGHT step SIZE_STEP).toList()
        val FONT_SIZE = MIN_FONT_SIZE..MAX_FONT_SIZE
        val CONTROLLER_ADDRESS = MIN_CONTROLLER_ADDRESS..MAX_CONTROLLER_ADDRESS
        val SCROLL_SPEED = MIN_SCROLL_SPEED..MAX_SCROLL_SPEED
        val COLOR_TYPES = listOf(COLOR_TYPE_MONO, COLOR_TYPE_RG, COLOR_TYPE_RGB565)

        /** `$000` indoor, `$100` side, `$200` front/rear. */
        val KNOWN_BTIDS = DisplayTarget.entries.map { it.prefix }

        /** Angka dari teks isian, atau null bila kosong, bukan angka, atau di luar [range]. */
        fun parseInRange(text: String, range: IntRange): Int? =
            text.trim().toIntOrNull()?.takeIf { it in range }
    }
}
