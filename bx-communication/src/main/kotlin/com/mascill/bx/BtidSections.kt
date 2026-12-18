package com.mascill.bx

import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.model.SectionPayload

/**
 * Selects the [RunningTextPayload] section for one BTID.
 *
 * The protocol module does not know the bus layout. The caller passes its preset,
 * for example a Transjakarta screen, through this parameter.
 */
fun interface BtidSections {
    /** Payload section whose BTID prefix matches, or null when the BTID is unknown. */
    fun section(payload: RunningTextPayload, btid: String): SectionPayload?
}
