package com.tije.led.poc.domain.model

import com.mascill.bx.access.BtidSections
import com.mascill.bx.access.Bx5ScreenConfig
import com.mascill.bx.access.DisplayTarget
import com.mascill.bx.access.RunningTextPayload
import com.mascill.bx.access.SectionPayload

/**
 * Preset layar bus Transjakarta: screen id → BTID, dan BTID → bagian payload.
 *
 * Screen 1 (lebar 128) memakai `$200`. `docs/referensi/konfigurasi/TJBX.txt`
 * sempat menulis `$100` untuk screen itu; nilai di file sudah dikoreksi.
 * Lebar, tinggi, font, warna, dan speed tidak dipakai di [btidOf].
 *
 * Alamat controller sama dengan id screen (`Configuration.GetScreen` menulis id
 * sebagai `ControllerAddress`). TJBX hanya menulis program ke screen yang BTIDnya
 * sama dengan 4 karakter pertama pesan
 * (https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs).
 *
 * Dikirim ke modul BX lewat [BtidSections], bukan dihardcode di protokol.
 */
object TjbxScreens : BtidSections {

    const val MIN_SCREENS = 4

    /** Screen 3 (indeks 2): panel uji, alamat 3. */
    const val DEFAULT_ACTIVE_INDEX = 2

    private val btidById = mapOf(
        1 to DisplayTarget.FRONT_REAR.prefix,  // $200, layar lebar 128
        2 to DisplayTarget.INDOOR.prefix,      // $000
        3 to DisplayTarget.SIDE.prefix,        // $100
        4 to DisplayTarget.SIDE.prefix,        // $100
    )

    /** BTID yang didengarkan screen ini, atau null jika id tidak ada di TJBX.txt. */
    fun btidOf(screenId: Int): String? = btidById[screenId]

    override fun section(payload: RunningTextPayload, btid: String): SectionPayload? = when (btid) {
        DisplayTarget.INDOOR.prefix -> payload.indoor
        DisplayTarget.SIDE.prefix -> payload.side
        DisplayTarget.FRONT_REAR.prefix -> payload.frontRear
        else -> null
    }

    /**
     * Empat screen awal. Ukuran screen 1, 2, dan 4 mengikuti
     * `docs/referensi/konfigurasi/TJBX.txt` sebagai nilai awal;
     * Ping menimpa width, height, dan color type bila panel menjawab.
     * Screen 3 tetap panel uji 64×16 mono.
     */
    fun screens(): List<Bx5ScreenConfig> = listOf(
        Bx5ScreenConfig(
            width = 128,
            height = 32,
            controllerAddress = 1,
            btid = requireBtid(1),
        ),
        Bx5ScreenConfig(
            width = 96,
            height = 16,
            controllerAddress = 2,
            btid = requireBtid(2),
        ),
        Bx5ScreenConfig(btid = requireBtid(3)),
        Bx5ScreenConfig(
            width = 96,
            height = 16,
            controllerAddress = 4,
            btid = requireBtid(4),
        ),
    )

    private fun requireBtid(screenId: Int): String =
        checkNotNull(btidOf(screenId)) { "Screen $screenId tidak ada di preset TJBX" }
}
