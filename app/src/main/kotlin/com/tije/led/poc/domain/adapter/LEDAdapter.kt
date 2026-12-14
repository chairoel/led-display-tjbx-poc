package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import kotlinx.coroutines.flow.SharedFlow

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

/**
 * Pluggable adapter interface untuk berbagai LED controller protocol.
 * Implementations:
 * - SimpleTextAdapter: fire-and-forget $000~text% format
 * - Bx5Adapter: ONBON BX-5 binary protocol (Phase 3)
 */
interface LEDAdapter {
    /** Human-readable adapter name for UI display */
    val adapterName: String

    /**
     * Connect to LED controller via serial port.
     * @param portName Serial port path (e.g., "/dev/ttyS1")
     * @param baudRate Baud rate (e.g., 2400, 9600)
     * @param screenConfig BX-5 specific config, null for Simple Text
     */
    suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig? = null,
    ): Result<Unit>

    /**
     * Ping / check connection to LED controller.
     * Simple Text: just check if serial port is open
     * BX-5: send actual ping command and parse response
     */
    suspend fun ping(): Result<PingResult>

    /**
     * Send running text payload to LED display(s).
     * @param payload Text content for Indoor, Side, Front/Rear displays
     */
    suspend fun sendText(payload: RunningTextPayload): Result<Unit>

    /** Disconnect and release serial resources */
    suspend fun disconnect()

    /** Observe TX/RX log events for debugging */
    val logFlow: SharedFlow<LogEntry>
}
