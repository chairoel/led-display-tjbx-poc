package com.tije.led.poc.serial

import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.model.LogEntry
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume

/**
 * Wrapper untuk serial port operations.
 * Menyediakan API high-level untuk connect, send, receive, dan disconnect.
 *
 * Catatan penting:
 * - Gunakan send(ByteArray) untuk kirim data binary (BX-5 protocol)
 * - sendAndReceive() untuk command-response pattern dengan timeout
 * - logFlow emit setiap TX/RX untuk debugging
 */
class SerialPortManager(
    private val serialModuleAccess: SerialModuleAccess,
) {
    val controller = BidirectionalSerialController()

    private val _logFlow = MutableSharedFlow<LogEntry>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val logFlow: SharedFlow<LogEntry> = _logFlow.asSharedFlow()

    /**
     * List available serial ports.
     * Filter out null and "unknown" entries.
     */
    fun listPorts(): List<String> {
        return serialModuleAccess.getListPort()
            .filterNotNull()
            .filter { it != "unknown" }
    }

    /**
     * Connect to serial port with specified baud rate.
     * Uses callback-based serialModuleAccess.connect() wrapped in suspend.
     */
    suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
        return suspendCancellableCoroutine { cont ->
            serialModuleAccess.connect(controller, portName, baudRate) { ok, msg ->
                if (ok) {
                    _logFlow.tryEmit(LogEntry.status("Connected to $portName @ $baudRate"))
                    cont.resume(Result.success(Unit))
                } else {
                    _logFlow.tryEmit(LogEntry.error("Connect failed: $msg"))
                    cont.resume(Result.failure(Exception(msg)))
                }
            }
        }
    }

    /**
     * Send binary data to serial port.
     * Gunakan SerialHelper.send(ByteArray) langsung — support binary.
     * BUKAN SerialModuleAccess.sendDataSerial(String) yang text-only.
     */
    fun send(data: ByteArray): Result<Unit> {
        return try {
            _logFlow.tryEmit(LogEntry.tx(data))
            controller.send(data)
            Result.success(Unit)
        } catch (e: Exception) {
            _logFlow.tryEmit(LogEntry.error("Send failed: ${e.message}"))
            Result.failure(e)
        }
    }

    /**
     * Send data and wait for response with timeout.
     * Untuk BX-5 protocol yang butuh command-response pattern.
     */
    suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long = 3000,
    ): Result<ByteArray> {
        _logFlow.tryEmit(LogEntry.tx(data))
        controller.send(data)
        return withTimeoutOrNull(timeoutMs) {
            controller.responseFlow.first().also { payload ->
                _logFlow.tryEmit(LogEntry.rx(payload))
            }
        }?.let { Result.success(it) }
            ?: Result.failure(TimeoutException("No response within ${timeoutMs}ms"))
    }

    /**
     * Disconnect and release serial resources.
     */
    fun disconnect() {
        if (controller.isOpen) {
            controller.destroySend()
            controller.close()
            _logFlow.tryEmit(LogEntry.status("Disconnected"))
        }
    }

    /**
     * Check if serial port is currently open/connected.
     */
    val isConnected: Boolean get() = controller.isOpen

    /**
     * Emit a status log entry.
     * Used by adapters to log protocol-level events.
     */
    fun emitStatus(message: String) {
        _logFlow.tryEmit(LogEntry.status(message))
    }

    /**
     * Emit an error log entry.
     * Used by adapters to log error events.
     */
    fun emitError(message: String) {
        _logFlow.tryEmit(LogEntry.error(message))
    }
}
