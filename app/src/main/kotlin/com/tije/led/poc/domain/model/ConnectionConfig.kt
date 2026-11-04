package com.tije.led.poc.domain.model

data class ConnectionConfig(
    val portName: String = "",
    val baudRate: Int = 9600,
    val adapterType: AdapterType = AdapterType.SIMPLE_TEXT,
    val bx5Config: Bx5ScreenConfig = Bx5ScreenConfig(),
)
