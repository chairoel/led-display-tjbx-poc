package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.protocol.bx5.Bx5ProgramFile
import com.tije.led.poc.protocol.bx5.TextCaptionArea

/**
 * Mengubah payload UI (teks statis + dinamis per section) menjadi area teks BX-5,
 * mengikuti `Program.cs` di TJBX:
 *
 * - teks statis **dan** dinamis ada → 2 area: statis (diam, `DISPLAY_MODE_STATIC`) di kiri,
 *   dinamis (berjalan, `DISPLAY_MODE_SCROLL_LEFT`) di kanan.
 * - hanya salah satu ada → 1 area berjalan selebar layar (sama dengan TJBX untuk satu segmen).
 *
 * Bukti sniff TJBX (14 Des 2026): `1K|` statis (mode 1, x=0, lebar 32) dan
 * `Cibubur - Blok M` berjalan (mode 4, x=32, lebar 32) pada panel 64×16.
 *
 * Satu controller hanya punya satu layar, jadi teks dari semua section yang aktif digabung:
 * teks statis dipisah " | ", teks dinamis dipisah spasi. Warna diambil dari section pertama
 * yang punya teks jenis itu.
 */
object Bx5TextSegments {

    /**
     * @param measureTextWidth lebar teks dalam piksel; dipakai memeriksa apakah area statis muat
     */
    fun fromPayload(
        payload: RunningTextPayload,
        screenWidth: Int,
        fontSize: Int,
        scrollSpeed: Int,
        measureTextWidth: (text: String, fontSize: Int) -> Int,
    ): List<TextCaptionArea> {
        val sections = listOf(payload.indoor, payload.side, payload.frontRear).filter { it.enabled }

        val staticSections = sections.filter { it.staticText.isNotBlank() }
        val dynamicSections = sections.filter { it.dynamicText.isNotBlank() }

        val staticText = staticSections.joinToString(" | ") { it.staticText }
        val dynamicText = dynamicSections.joinToString(" ") { it.dynamicText }
        val staticColor = staticSections.firstOrNull()?.staticColor?.argb
        val dynamicColor = dynamicSections.firstOrNull()?.dynamicColor?.argb

        fun scrolling(text: String, color: Int) = TextCaptionArea(
            text = text,
            textColor = color,
            fontSize = fontSize,
            scrollSpeed = scrollSpeed,
            displayMode = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
        )

        return when {
            staticColor != null && dynamicColor != null -> {
                val staticArea = TextCaptionArea(
                    text = staticText,
                    textColor = staticColor,
                    fontSize = fontSize,
                    scrollSpeed = scrollSpeed,
                    displayMode = Bx5ProgramFile.DISPLAY_MODE_STATIC,
                )
                val dynamicArea = scrolling(dynamicText, dynamicColor)
                val fits = runCatching {
                    Bx5ProgramFile.layoutAreas(
                        listOf(measureTextWidth(staticText, fontSize), measureTextWidth(dynamicText, fontSize)),
                        screenWidth,
                    )
                }.isSuccess
                if (fits) {
                    listOf(staticArea, dynamicArea)
                } else {
                    // Teks statis terlalu lebar untuk area diam: gabung dan jalankan semuanya.
                    listOf(scrolling("$staticText $dynamicText", staticColor))
                }
            }
            staticColor != null -> listOf(scrolling(staticText, staticColor))
            dynamicColor != null -> listOf(scrolling(dynamicText, dynamicColor))
            else -> emptyList()
        }
    }
}
