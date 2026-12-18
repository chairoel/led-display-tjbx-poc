package com.tije.led.poc.serial

import android.util.Log
import com.mascill.bx.BxTransport
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.model.LogEntry
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume

/**
 * Wrapper for serial-port operations.
 * High-level API for connect, send, receive, and disconnect.
 *
 * Notes:
 * - Use send(ByteArray) for binary data (BX-5 protocol).
 * - sendAndReceive() is the command-response pattern with a timeout.
 * - logFlow emits every TX and RX for debugging.
 * - Logcat tag: LedSend
 */
class SerialPortManager(
    private val serialModuleAccess: SerialModuleAccess,
) : BxTransport {
    private val _logFlow = MutableSharedFlow<LogEntry>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val logFlow: SharedFlow<LogEntry> = _logFlow.asSharedFlow()

    val controller = BidirectionalSerialController(
        onPayload = { payload -> logRx(payload) },
    )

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
    override suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
        return suspendCancellableCoroutine { cont ->
            serialModuleAccess.connect(controller, portName, baudRate) { ok, msg ->
                if (ok) {
                    val line = "Connected to $portName @ $baudRate"
                    _logFlow.tryEmit(LogEntry.status(line))
                    Log.i(TAG, line)
                    cont.resume(Result.success(Unit))
                } else {
                    val line = "Connect failed: $msg"
                    _logFlow.tryEmit(LogEntry.error(line))
                    Log.e(TAG, line)
                    cont.resume(Result.failure(Exception(msg)))
                }
            }
        }
    }

    /**
     * Send binary data to the serial port.
     * Calls SerialHelper.send(ByteArray) directly, which supports binary.
     * SerialModuleAccess.sendDataSerial(String) is text-only and is not used here.
     */
    fun send(data: ByteArray): Result<Unit> {
        return try {
            logTx(data)
            writeOrThrow(data)
            Result.success(Unit)
        } catch (e: Exception) {
            val line = "Kirim gagal: ${e.message}"
            _logFlow.tryEmit(LogEntry.error(line))
            Log.e(TAG, line, e)
            Result.failure(e)
        }
    }

    /**
     * Send data and wait for a response, with a timeout.
     * Used by the BX-5 protocol, which needs a command-response pattern.
     *
     * Each RX chunk is recorded as soon as it arrives. Bytes are collected until
     * [isComplete] is true, or until no new byte arrives for [RX_IDLE_MS].
     * The idle timeout starts only after [hasFrameStart] is true. Before that
     * (for example, when the buffer holds only noise) the wait runs until [timeoutMs].
     * If no byte arrives before the timeout, the result is a failure.
     */
    override suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long,
        isComplete: (ByteArray) -> Boolean,
        hasFrameStart: (ByteArray) -> Boolean,
    ): Result<ByteArray> {
        Log.d(TAG, "sendAndReceive() TX ${data.size} B, timeout=${timeoutMs}ms, isOpen=${controller.isOpen}")
        controller.drainIncoming()
        return try {
            logTx(data)
            writeOrThrow(data)
            // RS485 turnaround delay: give the converter time to switch from TX to RX.
            // Without this delay, the first response bytes can be lost on half-duplex RS485.
            Thread.sleep(RS485_TURNAROUND_MS)
            Log.d(TAG, "  TX written OK + ${RS485_TURNAROUND_MS}ms turnaround, waiting for response...")
            val startMs = System.currentTimeMillis()
            val bytes = collectResponse(timeoutMs, isComplete, hasFrameStart)
            val elapsedMs = System.currentTimeMillis() - startMs
            if (bytes.isEmpty()) {
                val line = "Tidak ada respons dalam ${timeoutMs}ms (waited ${elapsedMs}ms)"
                _logFlow.tryEmit(LogEntry.error(line))
                Log.w(TAG, line)
                Result.failure(TimeoutException(line))
            } else {
                val complete = isComplete(bytes)
                Log.d(TAG, "  RX collected ${bytes.size} B in ${elapsedMs}ms, frameComplete=$complete")
                if (!complete) {
                    val line = "RX belum frame utuh (${bytes.size} B), tetap di-parse"
                    _logFlow.tryEmit(LogEntry.status(line))
                    Log.w(TAG, "$line ${hexPreview(bytes)}")
                }
                Result.success(bytes)
            }
        } catch (e: Exception) {
            val line = "Kirim gagal: ${e.message}"
            _logFlow.tryEmit(LogEntry.error(line))
            Log.e(TAG, line, e)
            Result.failure(e)
        }
    }

    /**
     * Disconnect and release serial resources.
     */
    override fun disconnect() {
        if (controller.isOpen) {
            controller.destroySend()
            controller.close()
            val line = "Disconnected"
            _logFlow.tryEmit(LogEntry.status(line))
            Log.i(TAG, line)
        }
    }

    /**
     * Check if serial port is currently open/connected.
     */
    val isConnected: Boolean get() = controller.isOpen

    override fun drainIncoming() {
        controller.drainIncoming()
    }

    override suspend fun receiveChunk(): ByteArray = controller.receiveChunk()

    /**
     * Emit a status log entry.
     * Used by adapters to log protocol-level events.
     */
    override fun emitStatus(message: String) {
        _logFlow.tryEmit(LogEntry.status(message))
        Log.i(TAG, message)
    }

    /**
     * Emit an error log entry.
     * Used by adapters to log error events.
     */
    override fun emitError(message: String) {
        _logFlow.tryEmit(LogEntry.error(message))
        Log.e(TAG, message)
    }

    private fun writeOrThrow(data: ByteArray) {
        if (!controller.isOpen) {
            throw IllegalStateException("Port serial belum terbuka")
        }
        controller.send(data)
    }

    private suspend fun collectResponse(
        timeoutMs: Long,
        isComplete: (ByteArray) -> Boolean,
        hasFrameStart: (ByteArray) -> Boolean,
    ): ByteArray {
        val deadline = System.currentTimeMillis() + timeoutMs
        val buffer = ByteArrayOutputStream()
        var chunkCount = 0
        var frameStarted = false
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) {
                Log.d(TAG, "  collectResponse: deadline reached, buffer=${buffer.size()} B, chunks=$chunkCount")
                break
            }
            val wait = if (frameStarted) minOf(remaining, RX_IDLE_MS) else remaining
            val chunk = withTimeoutOrNull(wait) { controller.receiveChunk() }
            if (chunk == null) {
                Log.d(TAG, "  collectResponse: idle timeout (${wait}ms), buffer=${buffer.size()} B, chunks=$chunkCount")
                break
            }
            chunkCount++
            buffer.write(chunk)
            Log.d(TAG, "  collectResponse: chunk#$chunkCount +${chunk.size} B → total=${buffer.size()} B" +
                "  data=[${chunk.joinToString(" ") { "%02X".format(it) }}]")
            val snapshot = buffer.toByteArray()
            if (isComplete(snapshot)) {
                Log.d(TAG, "  collectResponse: frame complete! total=${buffer.size()} B")
                break
            }
            if (!frameStarted) {
                frameStarted = hasFrameStart(snapshot)
                if (!frameStarted) {
                    Log.d(TAG, "  collectResponse: no frame start yet, keep waiting (${remaining}ms left)")
                }
            }
        }
        return buffer.toByteArray()
    }

    private fun logTx(data: ByteArray) {
        val ascii = asciiPreview(data)
        val summary = if (ascii.isBlank()) "${data.size} B" else "${data.size} B \"$ascii\""
        _logFlow.tryEmit(LogEntry.tx(data, summary))
        Log.d(TAG, "TX $summary ${hexPreview(data)}")
    }

    private fun logRx(data: ByteArray) {
        val summary = "${data.size} B"
        _logFlow.tryEmit(LogEntry.rx(data, summary))
        Log.d(TAG, "RX $summary ${hexPreview(data, RX_LOG_MAX_BYTES)}")
    }

    private fun hexPreview(data: ByteArray, maxBytes: Int = 48): String {
        val shown = data.take(maxBytes).joinToString(" ") { "%02X".format(it) }
        return if (data.size > maxBytes) "$shown …" else shown
    }

    private fun asciiPreview(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val printable = data.count { (it.toInt() and 0xFF) in 32..126 }
        if (printable * 2 < data.size) return ""
        return data.map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else '.'
        }.joinToString("").take(120)
    }

    companion object {
        const val TAG = "LedSend"

        /** Pause after the last chunk before the frame is treated as complete. */
        private const val RX_IDLE_MS = 200L

        /** Logcat caps a line at about 4 KB; 1200 bytes of hex is about 3.6 KB. */
        private const val RX_LOG_MAX_BYTES = 1200

        /**
         * RS485 turnaround delay, in milliseconds.
         * Wait after TX finishes so a half-duplex RS485 converter
         * can switch from transmit mode to receive mode.
         */
        private const val RS485_TURNAROUND_MS = 20L
    }
}
