package com.mascill.bx

import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.model.SectionPayload

/**
 * Memilih bagian [RunningTextPayload] untuk satu BTID.
 * Modul protokol tidak mengenal layout bus. Pemanggil mengirim preset-nya,
 * misalnya layar Transjakarta, lewat parameter ini.
 */
fun interface BtidSections {
    /** Bagian payload yang awalan BTIDnya cocok, atau null jika BTID tidak dikenal. */
    fun section(payload: RunningTextPayload, btid: String): SectionPayload?
}
