package com.tije.led.poc.domain.model

data class Bx5ScreenConfig(
    val width: Int = 96,
    val height: Int = 16,
    val fontSize: Int = 12,
    val colorType: Int = 2,           // 1=Mono, 2=RG, 3=RGB565
    val controllerAddress: Int = 1,   // 0-255
    val scrollSpeed: Int = 4,         // 1-8
)
