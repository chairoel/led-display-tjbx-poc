package com.mascill.bx.model

/**
 * Result of a ping sent to an LED controller.
 *
 * On BX-5 the reply includes the hardware baud rate from `ReturnPingStatus.Baudrate`.
 * Callers can compare it with the baud rate the app opened.
 *
 * @property isConnected true when the controller answered
 * @property controllerType controller type text, including the raw type code when known
 * @property firmwareVersion firmware version from the ping reply; empty when the reply was only an ACK
 * @property screenWidth measured width in pixels; `0` when the reply has no size
 * @property screenHeight measured height in pixels; `0` when the reply has no size
 * @property colorType screen color type from the ping reply
 * @property brightness brightness reported by the controller
 * @property isOn true when the controller reports the screen as on
 * @property baudRate baud rate configured on the controller, decoded from the ping code
 * @property controllerAddress address written in the Ping request
 * @property responseAddress address at offset 11 of the Ping reply; null when the reply has no status block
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
    val baudRate: Int = 0,
    val controllerAddress: Int = 0,
    val responseAddress: Int? = null,
)
