package com.tije.led.poc.domain.model

/**
 * LED adapter protocol types with their default baud rates.
 *
 * Baud rate reference (from docs/referensi/decompile-result/07-config-reference.md):
 * - Simple Text: 2400 (AUTORUN → TJBX, VSP0 → COM5)
 * - BX-5 Binary: 57600 (TJBX → LED controller, BTPort/VSP1)
 */
enum class AdapterType(
    val label: String,
    val defaultBaudRate: Int,
) {
    SIMPLE_TEXT(
        label = "Simple Text Protocol (\$000~text%)",
        defaultBaudRate = 2400,
    ),
    BX_5(
        label = "ONBON BX-5 Protocol (binary)",
        defaultBaudRate = 57600,
    ),
}
