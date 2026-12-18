package com.tije.led.poc.domain.adapter

import com.mascill.bx.Bx5Adapter
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.PingResult
import com.mascill.bx.model.RunningTextPayload

/**
 * Connects [Bx5Adapter] to the app's [LEDAdapter].
 * There is no type mapping: the payload and the ping result are the BX module types.
 * BX-only features (per-screen ping, ON/OFF, diagnostic) are called through [delegate].
 */
class Bx5AdapterBridge(
    val delegate: Bx5Adapter,
) : LEDAdapter {
    override val adapterName: String = delegate.adapterName

    override suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig?,
    ): Result<Unit> = delegate.connect(portName, baudRate, screenConfig)

    override suspend fun ping(): Result<PingResult> = delegate.ping()

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> =
        delegate.sendText(payload)

    override suspend fun disconnect() {
        delegate.disconnect()
    }
}
