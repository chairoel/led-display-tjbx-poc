package com.mascill.bx.adapter

import com.mascill.bx.transport.BxTransport
import java.util.concurrent.TimeoutException

/**
 * [BxTransport] palsu untuk tes. Mencatat semua panggilan.
 * Controller dianggap tidak pernah menjawab, kecuali [respond] diisi.
 */
internal class FakeBxTransport(
    private val connectResult: Result<Unit> = Result.success(Unit),
    private val respond: (ByteArray) -> Result<ByteArray> = {
        Result.failure(TimeoutException("tidak ada controller"))
    },
) : BxTransport {
    val connects = mutableListOf<Pair<String, Int>>()
    val sent = mutableListOf<ByteArray>()
    val statuses = mutableListOf<String>()
    var disconnects = 0

    override suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
        connects += portName to baudRate
        return connectResult
    }

    override fun disconnect() {
        disconnects++
    }

    override suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long,
        isComplete: (ByteArray) -> Boolean,
        hasFrameStart: (ByteArray) -> Boolean,
    ): Result<ByteArray> {
        sent += data
        return respond(data)
    }

    override fun drainIncoming() = Unit

    override suspend fun receiveChunk(): ByteArray = ByteArray(0)

    override fun emitStatus(message: String) {
        statuses += message
    }

    override fun emitError(message: String) {
        statuses += message
    }
}
