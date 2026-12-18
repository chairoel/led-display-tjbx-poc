package com.tije.led.poc.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.DisplayTarget
import com.mascill.bx.model.PingResult
import com.mascill.bx.model.TextColor
import com.tije.led.poc.App
import com.tije.led.poc.domain.adapter.Bx5AdapterBridge
import com.tije.led.poc.domain.adapter.LEDAdapter
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.SamplePreset
import com.tije.led.poc.domain.model.TjbxScreens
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
        // Disconnect when a session is already open
        if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
            disconnect()
        }
        // Set the baud rate to the default for the selected adapter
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

        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.CONNECTING,
                bx5SessionAddress = null,
            )
        }

        viewModelScope.launch {
            // Create adapter berdasarkan type menggunakan App.createAdapter()
            val adapter = app.createAdapter(state.adapterType)
            currentAdapter = adapter

            val result = if (state.adapterType == AdapterType.BX_5) {
                _uiState.update { it.copy(isPinging = true) }
                (adapter as Bx5AdapterBridge).delegate.connectScreens(
                    portName = state.selectedPort,
                    baudRate = state.baudRate,
                    screens = state.bx5Screens,
                    onScreenProbed = { index, screen -> updateBx5Screen(index, screen) },
                )
            } else {
                adapter.connect(
                    portName = state.selectedPort,
                    baudRate = state.baudRate,
                )
            }

            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            connectionError = "",
                            isPinging = false,
                            bx5SessionAddress = (currentAdapter as? Bx5AdapterBridge)?.delegate?.sessionAddress(),
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.ERROR,
                            connectionError = e.message ?: "Connection failed",
                            isPinging = false,
                            bx5SessionAddress = null,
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
                    bx5SessionAddress = null,
                )
            }
        }
    }

    // ========== Send Text ==========

    fun sendText() {
        val state = _uiState.value
        val adapter = currentAdapter

        // ── DEBUG: log the full state before send ──
        Log.i(TAG, "┌─────────────────────────────────────────────────")
        Log.i(TAG, "│ VM.sendText() CALLED")
        Log.i(TAG, "│ adapter=${adapter?.adapterName ?: "NULL"}")
        Log.i(TAG, "│ adapterType=${state.adapterType}  port=${state.selectedPort}  baud=${state.baudRate}")
        Log.i(TAG, "│ connectionStatus=${state.connectionStatus}")
        Log.i(TAG, "│ screens: ${state.bx5Screens.joinToString { s ->
            "addr=${s.controllerAddress} ${s.btid} ${s.width}x${s.height} online=${s.online}"
        }}")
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
                            bx5SessionAddress = (adapter as? Bx5AdapterBridge)?.delegate?.sessionAddress(),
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
                            bx5SessionAddress = (adapter as? Bx5AdapterBridge)?.delegate?.sessionAddress(),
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
     * Load a sample preset into every field.
     * Fills indoor, side, and front static and dynamic text and color from the preset.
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
        val state = _uiState.value
        val index = state.bx5Screens.indexOfFirst { it.controllerAddress == config.controllerAddress }
            .takeIf { it >= 0 } ?: 0
        updateBx5Screen(index, config)
    }

    fun updateBx5Screen(index: Int, config: Bx5ScreenConfig) {
        _uiState.update { state ->
            if (index !in state.bx5Screens.indices) return@update state
            val screens = state.bx5Screens.toMutableList()
            screens[index] = config
            state.copy(
                bx5Screens = screens,
                bx5Config = screens.firstOrNull { it.online } ?: screens.first(),
            )
        }
        (currentAdapter as? Bx5AdapterBridge)?.delegate?.let { adapter ->
            adapter.updateOnlineBtid(config.controllerAddress, config.btid)
            adapter.updateOnlineFontStyle(config.controllerAddress, config.fontStyle)
        }
    }

    fun addBx5Screen() {
        _uiState.update { state ->
            val nextAddress = (state.bx5Screens.maxOf { it.controllerAddress } + 1)
                .coerceAtMost(Bx5ScreenConfig.CONTROLLER_ADDRESS.last)
            state.copy(
                bx5Screens = state.bx5Screens + Bx5ScreenConfig(
                    controllerAddress = nextAddress,
                    btid = DisplayTarget.SIDE.prefix,
                ),
            )
        }
    }

    fun removeBx5Screen(index: Int) {
        _uiState.update { state ->
            if (state.bx5Screens.size <= TjbxScreens.MIN_SCREENS) return@update state
            if (index !in state.bx5Screens.indices) return@update state
            val screens = state.bx5Screens.filterIndexed { i, _ -> i != index }
            state.copy(
                bx5Screens = screens,
                bx5Config = screens.firstOrNull { it.online } ?: screens.first(),
            )
        }
    }

    fun resetBx5Screens() {
        val screens = TjbxScreens.screens()
        _uiState.update {
            it.copy(bx5Screens = screens, bx5Config = screens.first())
        }
    }

    /**
     * Ping each screen, one at a time, on the port that is already open.
     * A valid width, height, and color type are written into that screen's config.
     */
    fun pingAllScreens() {
        val adapter = (currentAdapter as? Bx5AdapterBridge)?.delegate ?: return
        if (_uiState.value.connectionStatus != ConnectionStatus.CONNECTED) return

        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            adapter.probeScreens(_uiState.value.bx5Screens) { index, screen ->
                updateBx5Screen(index, screen)
            }
            _uiState.update {
                it.copy(
                    isPinging = false,
                    bx5SessionAddress = adapter.sessionAddress(),
                )
            }
        }
    }

    fun setBx5Width(width: Int) = patchActive { it.copy(width = width) }

    fun setBx5Height(height: Int) = patchActive { it.copy(height = height) }

    fun setBx5FontSize(fontSize: Int) = patchActive { it.copy(fontSize = fontSize) }

    fun setBx5ColorType(colorType: Int) = patchActive { it.copy(colorType = colorType) }

    fun setBx5ControllerAddress(address: Int) = patchActive { it.copy(controllerAddress = address) }

    fun setBx5ScrollSpeed(speed: Int) = patchActive { it.copy(scrollSpeed = speed) }

    private fun patchActive(change: (Bx5ScreenConfig) -> Bx5ScreenConfig) {
        val state = _uiState.value
        val index = state.bx5Screens.indexOfFirst {
            it.controllerAddress == state.bx5Config.controllerAddress
        }.takeIf { it >= 0 } ?: 0
        updateBx5Screen(index, change(state.bx5Screens[index]))
    }

    // ========== Quick Actions ==========

    /**
     * Run diagnostic ping: tries all frame formats and addresses.
     */
    fun diagnosticPing() {
        val adapter = (currentAdapter as? Bx5AdapterBridge)?.delegate ?: return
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
     * Run baud rate sweep diagnostic: tries 9600, 19200, 38400, 57600, 115200.
     * Does NOT require existing connection - will connect/disconnect as needed.
     */
    fun diagnosticBaudRateSweep() {
        val state = _uiState.value
        if (state.selectedPort.isBlank()) {
            app.serialPortManager.emitError("Select a port first")
            return
        }

        // Create a temporary adapter for the sweep
        val adapter = (app.createAdapter(AdapterType.BX_5) as Bx5AdapterBridge).delegate

        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }

            // Disconnect current adapter if connected
            currentAdapter?.disconnect()
            currentAdapter = null
            _uiState.update { it.copy(connectionStatus = ConnectionStatus.DISCONNECTED) }

            val (workingBaudRate, report) = adapter.diagnosticBaudRateSweep(
                portName = state.selectedPort,
                onProgress = { msg -> app.serialPortManager.emitStatus(msg) },
            )

            Log.i(TAG, "Baud rate sweep report:\n$report")

            if (workingBaudRate != null) {
                // Auto-set baud rate to the working one
                _uiState.update {
                    it.copy(
                        isPinging = false,
                        baudRate = workingBaudRate,
                        lastSendResult = SendResult(
                            success = true,
                            message = "Found! Controller responds at $workingBaudRate baud. Baud rate updated.",
                        ),
                    )
                }
                app.serialPortManager.emitStatus("✅ Baud rate set to $workingBaudRate — now click CONNECT")
            } else {
                _uiState.update {
                    it.copy(
                        isPinging = false,
                        lastSendResult = SendResult(
                            success = false,
                            message = "No response at any baud rate. Check Log tab.",
                        ),
                    )
                }
            }
        }
    }

    /**
     * Ping the LED controller.
     * Updates lastPingResult in UI state.
     */
    fun ping() {
        val adapter = currentAdapter ?: return
        val address = (adapter as? Bx5AdapterBridge)?.delegate?.sessionAddress() ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            val result = adapter.ping()
            result.fold(
                onSuccess = { pingResult ->
                    _uiState.update { state ->
                        val screens = state.bx5Screens.map { screen ->
                            if (screen.controllerAddress == pingResult.controllerAddress) {
                                screen.copy(responseAddress = pingResult.responseAddress)
                            } else {
                                screen
                            }
                        }
                        state.copy(
                            isPinging = false,
                            lastPingResult = pingResult,
                            bx5Screens = screens,
                            bx5Config = screens.firstOrNull { it.online }
                                ?: screens.firstOrNull()
                                ?: state.bx5Config,
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { state ->
                        val screens = if (address > 0) {
                            state.bx5Screens.map { screen ->
                                if (screen.controllerAddress == address) {
                                    screen.copy(responseAddress = null)
                                } else {
                                    screen
                                }
                            }
                        } else {
                            state.bx5Screens
                        }
                        state.copy(
                            isPinging = false,
                            lastPingResult = PingResult(
                                isConnected = false,
                                controllerType = "Error: ${e.message}",
                                controllerAddress = address,
                            ),
                            bx5Screens = screens,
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
        val adapter = (currentAdapter as? Bx5AdapterBridge)?.delegate ?: return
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
        val adapter = (currentAdapter as? Bx5AdapterBridge)?.delegate ?: return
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
            app.serialPortManager.logFlow.collect { appendLog(it) }
        }
    }

    private fun appendLog(entry: LogEntry) {
        _uiState.update { state ->
            state.copy(logEntries = (state.logEntries + entry).takeLast(500))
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
