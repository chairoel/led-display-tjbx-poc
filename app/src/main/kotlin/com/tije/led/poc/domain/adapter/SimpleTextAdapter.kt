package com.tije.led.poc.domain.adapter

import com.mascill.bx.adapter.LEDAdapter
import com.mascill.bx.adapter.PingResult
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.LogEntry
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.serial.SerialPortManager
import com.tije.led.poc.protocol.simpletext.SimpleTextFrameBuilder
import kotlinx.coroutines.flow.SharedFlow

/**
 * LED adapter untuk Simple Text Protocol.
 * Format frame: $<BTID><color><text>%
 *
 * Fire-and-forget — tidak ada response dari LED controller.
 * Digunakan oleh OBU Mikrotrans dengan baud rate 2400.
 */
class SimpleTextAdapter(
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    override val adapterName: String = "Simple Text"

    override suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig?,
    ): Result<Unit> {
        // Simple Text tidak butuh screen config
        return serialPortManager.connect(portName, baudRate)
    }

    override suspend fun ping(): Result<PingResult> {
        // Simple Text = one-way, hanya cek apakah port terbuka
        return if (serialPortManager.isConnected) {
            Result.success(
                PingResult(
                    isConnected = true,
                    controllerType = "Simple Text (one-way)",
                )
            )
        } else {
            Result.success(PingResult(isConnected = false))
        }
    }

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        val frame = SimpleTextFrameBuilder.buildMultiFrame(payload)
        if (frame.isBlank()) {
            return Result.failure(IllegalArgumentException("No text to send"))
        }
        serialPortManager.emitStatus("TX SimpleText · ${frame.length} chars · $frame")
        return serialPortManager.send(frame.toByteArray(Charsets.UTF_8))
    }

    override suspend fun disconnect() {
        serialPortManager.disconnect()
    }

    override val logFlow: SharedFlow<LogEntry> = serialPortManager.logFlow
}
