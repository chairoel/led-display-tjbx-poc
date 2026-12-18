package com.tije.led.poc.domain.model

import com.mascill.bx.BtidSections
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.DisplayTarget
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.model.SectionPayload

/**
 * Transjakarta bus-display preset: screen id to BTID, and BTID to payload section.
 *
 * Screen 1 (width 128) uses `$200`. `docs/referensi/konfigurasi/TJBX.txt`
 * once wrote `$100` for that screen; the value in the file has been corrected.
 * Width, height, font, color, and speed are not used by [btidOf].
 *
 * The controller address equals the screen id (`Configuration.GetScreen` writes the id
 * as `ControllerAddress`). TJBX writes a program only to the screen whose BTID
 * matches the first 4 characters of the message
 * (https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs).
 *
 * Passed to the BX module through [BtidSections]. The protocol does not hardcode it.
 */
object TjbxScreens : BtidSections {

    const val MIN_SCREENS = 4

    /** Screen 3 (index 2): test panel, address 3. */
    const val DEFAULT_ACTIVE_INDEX = 2

    private val btidById = mapOf(
        1 to DisplayTarget.FRONT_REAR.prefix,  // $200, 128-wide screen
        2 to DisplayTarget.INDOOR.prefix,      // $000
        3 to DisplayTarget.SIDE.prefix,        // $100
        4 to DisplayTarget.SIDE.prefix,        // $100
    )

    /** BTID this screen listens for, or null when the id is absent from TJBX.txt. */
    fun btidOf(screenId: Int): String? = btidById[screenId]

    override fun section(payload: RunningTextPayload, btid: String): SectionPayload? = when (btid) {
        DisplayTarget.INDOOR.prefix -> payload.indoor
        DisplayTarget.SIDE.prefix -> payload.side
        DisplayTarget.FRONT_REAR.prefix -> payload.frontRear
        else -> null
    }

    /**
     * The four initial screens. The sizes of screens 1, 2, and 4 follow
     * `docs/referensi/konfigurasi/TJBX.txt` as the starting values.
     * Ping overwrites width, height, and color type when the panel answers.
     * Screen 3 stays the 64×16 monochrome test panel.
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
