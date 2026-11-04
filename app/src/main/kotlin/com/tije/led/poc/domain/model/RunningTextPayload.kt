package com.tije.led.poc.domain.model

data class RunningTextPayload(
    val indoor: SectionPayload = SectionPayload(),
    val side: SectionPayload = SectionPayload(),
    val frontRear: SectionPayload = SectionPayload(),
)

data class SectionPayload(
    val staticText: String = "",
    val staticColor: TextColor = TextColor.YELLOW,
    val dynamicText: String = "",
    val dynamicColor: TextColor = TextColor.YELLOW,
    val enabled: Boolean = true,
)
