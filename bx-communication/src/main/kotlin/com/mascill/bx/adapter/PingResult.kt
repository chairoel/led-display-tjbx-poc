package com.mascill.bx.adapter

/**
 * Result dari ping command ke LED controller.
 *
 * Untuk BX-5, response menyertakan info baud rate hardware dari ReturnPingStatus.Baudrate.
 * Ini bisa dipakai untuk verifikasi bahwa baud rate app sama dengan baud rate controller.
 */
data class PingResult(
    val isConnected: Boolean,
    val controllerType: String = "",
    val firmwareVersion: String = "",
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val colorType: Int = 0,
    val brightness: Int = 0,
    val isOn: Boolean = false,
    val baudRate: Int = 0, // Baud rate yang di-set di controller (dari ping response)
    val controllerAddress: Int = 0,
)
