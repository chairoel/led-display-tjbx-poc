package com.tije.led.poc.domain.adapter

import com.mascill.bx.access.Bx5Adapter
import com.mascill.bx.access.Bx5ScreenConfig
import com.mascill.bx.access.PingResult
import com.mascill.bx.access.RunningTextPayload

/**
 * Menyambungkan [Bx5Adapter] ke [LEDAdapter] milik app.
 * Tidak ada pemetaan tipe: payload dan hasil ping sama dengan tipe modul BX.
 * Fitur khusus BX (ping per screen, ON/OFF, diagnostic) dipanggil lewat [delegate].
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
