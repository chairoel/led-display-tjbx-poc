package com.tije.led.poc.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tije.led.poc.App
import com.tije.led.poc.domain.adapter.Bx5Adapter
import com.tije.led.poc.domain.adapter.LEDAdapter
import com.tije.led.poc.domain.adapter.PingResult
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.SamplePreset
import com.tije.led.poc.domain.model.TextColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(private val app: App) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var currentAdapter: LEDAdapter? = null

    init {
        refreshPorts()
        collectLogs()
    }

    // ========== Connection ==========

    fun refreshPorts() {
        val ports = app.serialPortManager.listPorts()
        _uiState.update { it.copy(availablePorts = ports) }
    }

    fun setSelectedPort(port: String) {
        _uiState.update { it.copy(selectedPort = port) }
    }

    fun setBaudRate(baudRate: Int) {
        _uiState.update { it.copy(baudRate = baudRate) }
    }

    fun setAdapterType(type: AdapterType) {
        // Disconnect jika sedang connected
        if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
            disconnect()
        }
        // Auto-set baud rate ke default untuk adapter yang dipilih
        _uiState.update {
            it.copy(
                adapterType = type,
                baudRate = type.defaultBaudRate,
            )
        }
    }

    fun connect() {
        val state = _uiState.value
        if (state.selectedPort.isBlank()) {
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.ERROR,
                    connectionError = "Please select a port",
                )
            }
            return
        }

        _uiState.update { it.copy(connectionStatus = ConnectionStatus.CONNECTING) }

        viewModelScope.launch {
            // Create adapter berdasarkan type menggunakan App.createAdapter()
            val adapter = app.createAdapter(state.adapterType)
            currentAdapter = adapter

            val result = adapter.connect(
                portName = state.selectedPort,
                baudRate = state.baudRate,
                screenConfig = if (state.adapterType == AdapterType.BX_5) state.bx5Config else null,
            )

            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            connectionError = "",
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.ERROR,
                            connectionError = e.message ?: "Connection failed",
                        )
                    }
                },
            )
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            currentAdapter?.disconnect()
            currentAdapter = null
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    connectionError = "",
                )
            }
        }
    }

    // ========== Send Text ==========

    fun sendText() {
        val state = _uiState.value
        val adapter = currentAdapter

        // ── DEBUG: Log full state sebelum kirim ──
        Log.i(TAG, "┌─────────────────────────────────────────────────")
        Log.i(TAG, "│ VM.sendText() CALLED")
        Log.i(TAG, "│ adapter=${adapter?.adapterName ?: "NULL"}")
        Log.i(TAG, "│ adapterType=${state.adapterType}  port=${state.selectedPort}  baud=${state.baudRate}")
        Log.i(TAG, "│ connectionStatus=${state.connectionStatus}")
        Log.i(TAG, "│ bx5Config: ${state.bx5Config.width}x${state.bx5Config.height}" +
            "  color=${state.bx5Config.colorType}" +
            "  fontSize=${state.bx5Config.fontSize}" +
            "  addr=${state.bx5Config.controllerAddress}" +
            "  speed=${state.bx5Config.scrollSpeed}")
        Log.i(TAG, "│ Indoor:  en=${state.indoorEnabled} static=\"${state.indoorStatic}\" dynamic=\"${state.indoorDynamic}\" color=${state.indoorStaticColor}")
        Log.i(TAG, "│ Side:    en=${state.sideEnabled} static=\"${state.sideStatic}\" dynamic=\"${state.sideDynamic}\" color=${state.sideStaticColor}")
        Log.i(TAG, "│ Front:   en=${state.frontEnabled} static=\"${state.frontStatic}\" dynamic=\"${state.frontDynamic}\" color=${state.frontStaticColor}")
        Log.i(TAG, "└─────────────────────────────────────────────────")

        if (adapter == null) {
            Log.e(TAG, "sendText ABORTED: adapter is null (not connected)")
            app.serialPortManager.emitError("Kirim dibatalkan: belum terkoneksi")
            _uiState.update {
                it.copy(lastSendResult = SendResult(success = false, message = "Belum terkoneksi"))
            }
            return
        }
        val payload = state.buildPayload()
        Log.d(TAG, "Payload built: indoor.en=${payload.indoor.enabled} side.en=${payload.side.enabled} front.en=${payload.frontRear.enabled}")
        app.serialPortManager.emitStatus(
            "Mulai kirim · ${state.adapterType.label} · ${state.selectedPort} @ ${state.baudRate}",
        )

        _uiState.update { it.copy(isSending = true) }

        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val result = adapter.sendText(payload)
            val elapsedMs = System.currentTimeMillis() - startMs
            result.fold(
                onSuccess = {
                    Log.i(TAG, "✅ sendText SUCCESS in ${elapsedMs}ms")
                    app.serialPortManager.emitStatus("Kirim selesai (${elapsedMs}ms)")
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            lastSendResult = SendResult(
                                success = true,
                                message = "Sent successfully (${elapsedMs}ms)",
                            ),
                        )
                    }
                },
                onFailure = { e ->
                    Log.e(TAG, "❌ sendText FAILED in ${elapsedMs}ms: ${e.message}", e)
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            lastSendResult = SendResult(
                                success = false,
                                message = e.message ?: "Send failed",
                            ),
                        )
                    }
                },
            )
        }
    }

    companion object {
        private const val TAG = "MainVM"
    }

    // ========== Indoor Section ==========

    fun setIndoorStatic(text: String) {
        _uiState.update { it.copy(indoorStatic = text) }
    }

    fun setIndoorDynamic(text: String) {
        _uiState.update { it.copy(indoorDynamic = text) }
    }

    fun setIndoorStaticColor(color: TextColor) {
        _uiState.update { it.copy(indoorStaticColor = color) }
    }

    fun setIndoorDynamicColor(color: TextColor) {
        _uiState.update { it.copy(indoorDynamicColor = color) }
    }

    fun setIndoorEnabled(enabled: Boolean) {
        _uiState.update { it.copy(indoorEnabled = enabled) }
    }

    // ========== Side Section ==========

    fun setSideStatic(text: String) {
        _uiState.update { it.copy(sideStatic = text) }
    }

    fun setSideDynamic(text: String) {
        _uiState.update { it.copy(sideDynamic = text) }
    }

    fun setSideStaticColor(color: TextColor) {
        _uiState.update { it.copy(sideStaticColor = color) }
    }

    fun setSideDynamicColor(color: TextColor) {
        _uiState.update { it.copy(sideDynamicColor = color) }
    }

    fun setSideEnabled(enabled: Boolean) {
        _uiState.update { it.copy(sideEnabled = enabled) }
    }

    // ========== Front/Rear Section ==========

    fun setFrontStatic(text: String) {
        _uiState.update { it.copy(frontStatic = text) }
    }

    fun setFrontDynamic(text: String) {
        _uiState.update { it.copy(frontDynamic = text) }
    }

    fun setFrontStaticColor(color: TextColor) {
        _uiState.update { it.copy(frontStaticColor = color) }
    }

    fun setFrontDynamicColor(color: TextColor) {
        _uiState.update { it.copy(frontDynamicColor = color) }
    }

    fun setFrontEnabled(enabled: Boolean) {
        _uiState.update { it.copy(frontEnabled = enabled) }
    }

    // ========== Sample Data Presets ==========

    /**
     * Load sample preset ke semua field.
     * Mengisi indoor/side/front static/dynamic text dan color sesuai preset.
     */
    fun loadSamplePreset(preset: SamplePreset) {
        _uiState.update {
            it.copy(
                // Indoor
                indoorStatic = preset.indoorStatic,
                indoorDynamic = preset.indoorDynamic,
                indoorStaticColor = preset.indoorStaticColor,
                indoorDynamicColor = preset.indoorDynamicColor,
                // Side
                sideStatic = preset.sideStatic,
                sideDynamic = preset.sideDynamic,
                sideStaticColor = preset.sideStaticColor,
                sideDynamicColor = preset.sideDynamicColor,
                // Front/Rear
                frontStatic = preset.frontStatic,
                frontDynamic = preset.frontDynamic,
                frontStaticColor = preset.frontStaticColor,
                frontDynamicColor = preset.frontDynamicColor,
                indoorEnabled = preset.indoorStatic.isNotBlank() || preset.indoorDynamic.isNotBlank(),
                sideEnabled = preset.sideStatic.isNotBlank() || preset.sideDynamic.isNotBlank(),
                frontEnabled = preset.frontStatic.isNotBlank() || preset.frontDynamic.isNotBlank(),
            )
        }
    }

    // ========== BX-5 Config ==========

    fun setBx5Config(config: Bx5ScreenConfig) {
        _uiState.update { it.copy(bx5Config = config) }
    }

    fun setBx5Width(width: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(width = width)) }
    }

    fun setBx5Height(height: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(height = height)) }
    }

    fun setBx5FontSize(fontSize: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(fontSize = fontSize)) }
    }

    fun setBx5ColorType(colorType: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(colorType = colorType)) }
    }

    fun setBx5ControllerAddress(address: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(controllerAddress = address)) }
    }

    fun setBx5ScrollSpeed(speed: Int) {
        _uiState.update { it.copy(bx5Config = it.bx5Config.copy(scrollSpeed = speed)) }
    }

    // ========== Quick Actions ==========

    /**
     * Run diagnostic ping: tries all frame formats and addresses.
     */
    fun diagnosticPing() {
        val adapter = currentAdapter as? Bx5Adapter ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            val report = adapter.diagnosticPing()
            Log.i(TAG, "Diagnostic report:\n$report")
            _uiState.update {
                it.copy(
                    isPinging = false,
                    lastSendResult = SendResult(
                        success = false,
                        message = "Diagnostic done — check Log tab",
                    ),
                )
            }
        }
    }

    /**
     * Ping the LED controller.
     * Updates lastPingResult in UI state.
     */
    fun ping() {
        val adapter = currentAdapter ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            val result = adapter.ping()
            result.fold(
                onSuccess = { pingResult ->
                    _uiState.update {
                        it.copy(
                            isPinging = false,
                            lastPingResult = pingResult,
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isPinging = false,
                            lastPingResult = PingResult(
                                isConnected = false,
                                controllerType = "Error: ${e.message}",
                            ),
                        )
                    }
                },
            )
        }
    }

    /**
     * Turn screen ON (BX-5 only).
     */
    fun screenOn() {
        val adapter = currentAdapter as? Bx5Adapter ?: return
        viewModelScope.launch {
            adapter.turnOn().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            lastSendResult = SendResult(
                                success = true,
                                message = "Screen turned ON",
                            ),
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            lastSendResult = SendResult(
                                success = false,
                                message = "Screen ON failed: ${e.message}",
                            ),
                        )
                    }
                },
            )
        }
    }

    /**
     * Turn screen OFF (BX-5 only).
     */
    fun screenOff() {
        val adapter = currentAdapter as? Bx5Adapter ?: return
        viewModelScope.launch {
            adapter.turnOff().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            lastSendResult = SendResult(
                                success = true,
                                message = "Screen turned OFF",
                            ),
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            lastSendResult = SendResult(
                                success = false,
                                message = "Screen OFF failed: ${e.message}",
                            ),
                        )
                    }
                },
            )
        }
    }

    // ========== Log ==========

    private fun collectLogs() {
        viewModelScope.launch {
            app.serialPortManager.logFlow.collect { entry ->
                _uiState.update { state ->
                    // Keep max 500 entries
                    val newLogs = (state.logEntries + entry).takeLast(500)
                    state.copy(logEntries = newLogs)
                }
            }
        }
    }

    fun setLogFilter(filter: LogEntry.LogDirection?) {
        _uiState.update { it.copy(logFilter = filter) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logEntries = emptyList()) }
    }

    // ========== Cleanup ==========

    override fun onCleared() {
        super.onCleared()
        currentAdapter?.let {
            // Fire and forget disconnect
            viewModelScope.launch {
                it.disconnect()
            }
        }
    }
}
