package com.tije.led.poc.domain.adapter

import com.mascill.bx.adapter.Bx5Adapter
import com.mascill.bx.adapter.PingResult
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.LogEntry as BxLogEntry
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharedFlow

/**
 * Membungkus [Bx5Adapter] supaya app tetap memakai [LEDAdapter] miliknya sendiri.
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
        delegate.sendText(payload.toBxPayload())

    override suspend fun disconnect() {
        delegate.disconnect()
    }

    override val logFlow: SharedFlow<LogEntry> = MappedLogFlow(delegate.logFlow)

    @OptIn(ExperimentalForInheritanceCoroutinesApi::class)
    private class MappedLogFlow(
        private val source: SharedFlow<BxLogEntry>,
    ) : SharedFlow<LogEntry> {
        override val replayCache: List<LogEntry>
            get() = source.replayCache.map { it.toAppLog() }

        override suspend fun collect(collector: FlowCollector<LogEntry>): Nothing {
            source.collect { collector.emit(it.toAppLog()) }
        }
    }
}
