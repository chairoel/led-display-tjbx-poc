package com.tije.led.poc.domain.adapter

import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.PingResult
import com.mascill.bx.model.RunningTextPayload
import com.tije.led.poc.protocol.simpletext.SimpleTextFrameBuilder
import com.tije.led.poc.serial.SerialPortManager

/**
 * LED adapter for the Simple Text Protocol.
 * Frame format: $<BTID><color><text>%
 *
 * Fire-and-forget: the LED controller sends no response.
 * Used by Mikrotrans OBUs at baud rate 2400.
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
        // Simple Text does not use a screen config
        return serialPortManager.connect(portName, baudRate)
    }

    override suspend fun ping(): Result<PingResult> {
        // Simple Text is one-way: only check that the port is open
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
}
