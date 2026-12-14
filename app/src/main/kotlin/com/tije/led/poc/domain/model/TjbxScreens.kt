package com.tije.led.poc.domain.model

/**
 * Screen id → BTID, diambil dari `TJBX.txt`.
 * Lebar, tinggi, font, warna, dan speed di file itu tidak dipakai di sini.
 *
 * Alamat controller sama dengan id screen (`Configuration.GetScreen` menulis id
 * sebagai `ControllerAddress`). TJBX hanya menulis program ke screen yang BTIDnya
 * sama dengan 4 karakter pertama pesan (`Program.cs`).
 */
object TjbxScreens {

    private val btidById = mapOf(
        1 to DisplayTarget.SIDE.prefix,        // $100
        2 to DisplayTarget.INDOOR.prefix,      // $000
        3 to DisplayTarget.SIDE.prefix,        // $100
        4 to DisplayTarget.SIDE.prefix,        // $100
    )

    /** BTID yang didengarkan screen ini, atau null jika id tidak ada di TJBX.txt. */
    fun btidOf(screenId: Int): String? = btidById[screenId]

    /** Bagian payload yang awalan BTIDnya cocok. `$200` tidak terpasang di screen mana pun. */
    fun section(payload: RunningTextPayload, btid: String): SectionPayload? = when (btid) {
        DisplayTarget.INDOOR.prefix -> payload.indoor
        DisplayTarget.SIDE.prefix -> payload.side
        DisplayTarget.FRONT_REAR.prefix -> payload.frontRear
        else -> null
    }
}
