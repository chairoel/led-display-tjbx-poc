package com.tije.led.poc.domain.model

/**
 * Screen id → BTID.
 * Screen 1 (lebar 128) memakai `$200`. `docs/referensi/konfigurasi/TJBX.txt`
 * sempat menulis `$100` untuk screen itu;
 * nilai di file sudah dikoreksi. Lebar, tinggi, font, warna, dan speed tidak dipakai di sini.
 *
 * Alamat controller sama dengan id screen (`Configuration.GetScreen` menulis id
 * sebagai `ControllerAddress`). TJBX hanya menulis program ke screen yang BTIDnya
 * sama dengan 4 karakter pertama pesan
 * (https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs).
 */
object TjbxScreens {

    private val btidById = mapOf(
        1 to DisplayTarget.FRONT_REAR.prefix,  // $200, layar lebar 128
        2 to DisplayTarget.INDOOR.prefix,      // $000
        3 to DisplayTarget.SIDE.prefix,        // $100
        4 to DisplayTarget.SIDE.prefix,        // $100
    )

    /** BTID yang didengarkan screen ini, atau null jika id tidak ada di TJBX.txt. */
    fun btidOf(screenId: Int): String? = btidById[screenId]

    /** Bagian payload yang awalan BTIDnya cocok. */
    fun section(payload: RunningTextPayload, btid: String): SectionPayload? = when (btid) {
        DisplayTarget.INDOOR.prefix -> payload.indoor
        DisplayTarget.SIDE.prefix -> payload.side
        DisplayTarget.FRONT_REAR.prefix -> payload.frontRear
        else -> null
    }
}
