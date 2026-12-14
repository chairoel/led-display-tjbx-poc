package com.tije.led.poc.domain.model

data class Bx5ScreenConfig(
    val width: Int = 64,
    val height: Int = 16,
    val fontSize: Int = 14,
    val colorType: Int = 1,           // 1=Mono, 2=RG, 3=RGB565. Panel uji BX-5U1 = mono
    val controllerAddress: Int = 3,   // Panel uji BX-5U1 menjawab di screen 3
    val scrollSpeed: Int = 4,         // 1-8
)
