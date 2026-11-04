package com.tije.led.poc.domain.model

enum class DisplayTarget(val prefix: String, val label: String) {
    INDOOR("\$000", "Indoor"),
    SIDE("\$100", "Side"),
    FRONT_REAR("\$200", "Front/Rear"),
}
