package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.TjbxScreens
import com.tije.led.poc.protocol.bx5.Bx5ProgramFile
import com.tije.led.poc.protocol.bx5.TextCaptionArea

/**
 * Mengubah payload UI (teks statis + dinamis per section) menjadi area teks BX-5,
 * mengikuti Program.cs:
 * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs
 *
 * - teks statis **dan** dinamis ada → 2 area: statis (diam, `DISPLAY_MODE_STATIC`) di kiri,
 *   dinamis (berjalan, `DISPLAY_MODE_SCROLL_LEFT`) di kanan.
 * - hanya salah satu ada → 1 area berjalan selebar layar (sama dengan TJBX untuk satu segmen).
 *
 * Bukti sniff TJBX (14 Des 2026): `1K|` statis (mode 1, x=0, lebar 32) dan
 * `Cibubur - Blok M` berjalan (mode 4, x=32, lebar 32) pada panel 64×16.
 *
 * Hanya bagian yang BTIDnya sama dengan screen tujuan yang dipakai (`TjbxScreens`).
 * Screen 1 (lebar 128) memakai `$200`. Screen 3 dan 4 memakai `$100`;
 * `$000` dan `$200` tidak ditulis ke panel screen 3.
 */
object Bx5TextSegments {

    /**
     * @param measureTextWidth lebar teks dalam piksel; dipakai memeriksa apakah area statis muat
     */
    fun fromPayload(
        payload: RunningTextPayload,
        btid: String,
        screenWidth: Int,
        fontSize: Int,
        scrollSpeed: Int,
        measureTextWidth: (text: String, fontSize: Int) -> Int,
    ): List<TextCaptionArea> {
        val section = TjbxScreens.section(payload, btid)?.takeIf { it.enabled } ?: return emptyList()

        val staticText = section.staticText.takeIf { it.isNotBlank() }
        val dynamicText = section.dynamicText.takeIf { it.isNotBlank() }
        val staticColor = staticText?.let { section.staticColor.argb }
        val dynamicColor = dynamicText?.let { section.dynamicColor.argb }

        fun scrolling(text: String, color: Int) = TextCaptionArea(
            text = text,
            textColor = color,
            fontSize = fontSize,
            scrollSpeed = scrollSpeed,
            displayMode = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
        )

        return when {
            staticText != null && dynamicText != null -> {
                val staticArea = TextCaptionArea(
                    text = staticText,
                    textColor = staticColor!!,
                    fontSize = fontSize,
                    scrollSpeed = scrollSpeed,
                    displayMode = Bx5ProgramFile.DISPLAY_MODE_STATIC,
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
                    // Teks statis terlalu lebar untuk area diam: gabung dan jalankan semuanya.
                    listOf(scrolling("$staticText $dynamicText", staticColor))
                }
            }
            staticText != null -> listOf(scrolling(staticText, staticColor!!))
            dynamicText != null -> listOf(scrolling(dynamicText, dynamicColor!!))
            else -> emptyList()
        }
    }
}
