package com.tije.led.poc.viewmodel

import com.mascill.bx.adapter.PingResult
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.LogEntry
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.model.SectionPayload
import com.mascill.bx.model.TextColor
import com.tije.led.poc.domain.model.*
import com.tije.led.poc.protocol.simpletext.SimpleTextFrameBuilder

enum class ConnectionStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class SendResult(
    val success: Boolean,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
)

data class MainUiState(
    // Connection
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val connectionError: String = "",
    val adapterType: AdapterType = AdapterType.SIMPLE_TEXT,
    val selectedPort: String = "",
    val baudRate: Int = 2400, // Default untuk Simple Text (OBU standard)
    val availablePorts: List<String> = emptyList(),

    // BX-5: minimal 4 screen, bisa ditambah. Yang menjawab Ping (online) dipakai CONNECT dan kirim.
    val bx5Screens: List<Bx5ScreenConfig> = Bx5ScreenConfig.defaultScreens(),
    val bx5Config: Bx5ScreenConfig = Bx5ScreenConfig(),
    // Alamat yang dituju PING Quick Actions. Bergeser ke screen terakhir setelah kirim.
    val bx5SessionAddress: Int? = null,

    // Send text — Indoor
    val indoorStatic: String = "",
    val indoorDynamic: String = "",
    val indoorStaticColor: TextColor = TextColor.YELLOW,
    val indoorDynamicColor: TextColor = TextColor.YELLOW,
    val indoorEnabled: Boolean = true,

    // Send text — Side
    val sideStatic: String = "",
    val sideDynamic: String = "",
    val sideStaticColor: TextColor = TextColor.YELLOW,
    val sideDynamicColor: TextColor = TextColor.YELLOW,
    val sideEnabled: Boolean = true,

    // Send text — Front/Rear
    val frontStatic: String = "",
    val frontDynamic: String = "",
    val frontStaticColor: TextColor = TextColor.YELLOW,
    val frontDynamicColor: TextColor = TextColor.YELLOW,
    val frontEnabled: Boolean = true,

    // Status
    val isSending: Boolean = false,
    val lastSendResult: SendResult? = null,
    val isPinging: Boolean = false,
    val lastPingResult: PingResult? = null,

    // Log
    val logEntries: List<LogEntry> = emptyList(),
    val logFilter: LogEntry.LogDirection? = null,
) {
    /**
     * Build RunningTextPayload dari current UI state.
     */
    fun buildPayload(): RunningTextPayload = RunningTextPayload(
        indoor = SectionPayload(
            staticText = indoorStatic,
            staticColor = indoorStaticColor,
            dynamicText = indoorDynamic,
            dynamicColor = indoorDynamicColor,
            enabled = indoorEnabled,
        ),
        side = SectionPayload(
            staticText = sideStatic,
            staticColor = sideStaticColor,
            dynamicText = sideDynamic,
            dynamicColor = sideDynamicColor,
            enabled = sideEnabled,
        ),
        frontRear = SectionPayload(
            staticText = frontStatic,
            staticColor = frontStaticColor,
            dynamicText = frontDynamic,
            dynamicColor = frontDynamicColor,
            enabled = frontEnabled,
        ),
    )

    /**
     * Build preview string untuk Simple Text mode.
     */
    fun buildPreview(): String {
        return SimpleTextFrameBuilder.buildMultiFrame(buildPayload())
    }

    /**
     * Filter log entries berdasarkan direction.
     */
    val filteredLogs: List<LogEntry>
        get() = if (logFilter == null) {
            logEntries
        } else {
            logEntries.filter { it.direction == logFilter }
        }

    /**
     * Check apakah bisa kirim (connected dan ada teks).
     */
    val canSend: Boolean
        get() = connectionStatus == ConnectionStatus.CONNECTED && buildPreview().isNotBlank()
}
