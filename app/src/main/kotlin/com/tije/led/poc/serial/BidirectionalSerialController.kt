package com.tije.led.poc.serial

import android.util.Log
import com.mascill.serialport.helper.SerialHelper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Serial controller yang mendukung bidirectional communication.
 * Extends SerialHelper dari serial-port module.
 *
 * Data yang diterima dari onDataReceived memiliki format:
 * [nPort byte][actual serial data...]
 * Byte pertama adalah port index dari ReadThread, data serial sebenarnya
 * mulai dari index 1.
 */
class BidirectionalSerialController(
    private val onPayload: (ByteArray) -> Unit = {},
) : SerialHelper() {

    private val _responseFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val responseFlow: SharedFlow<ByteArray> = _responseFlow.asSharedFlow()

    /**
     * Antrian chunk RX. Channel menyimpan byte yang datang sebelum ada yang menunggu,
     * jadi respons cepat tidak hilang seperti pada SharedFlow tanpa subscriber.
     */
    private val incoming = Channel<ByteArray>(capacity = Channel.UNLIMITED)

    override fun onDataReceived(comRecData: ByteArray) {
        // comRecData format: [nPort byte][actual serial data...]
        // Strip nPort byte — actual payload starts at index 1
        Log.d(TAG, "onDataReceived raw(${comRecData.size} B): " +
            comRecData.take(40).joinToString(" ") { "%02X".format(it) } +
            if (comRecData.size > 40) " …" else "")
        if (comRecData.size > 1) {
            val payload = comRecData.copyOfRange(1, comRecData.size)
            Log.d(TAG, "  payload(${payload.size} B): " +
                payload.take(40).joinToString(" ") { "%02X".format(it) } +
                if (payload.size > 40) " …" else "")
            onPayload(payload)
            incoming.trySend(payload)
            _responseFlow.tryEmit(payload)
        } else {
            Log.w(TAG, "  onDataReceived: data too short (${comRecData.size} B), skipping")
        }
    }

    /** Buang sisa respons perintah sebelumnya supaya tidak tertukar dengan perintah baru. */
    fun drainIncoming() {
        var drained = 0
        while (incoming.tryReceive().isSuccess) {
            drained++
        }
        if (drained > 0) {
            Log.d(TAG, "drainIncoming: discarded $drained stale chunk(s)")
        }
    }

    companion object {
        private const val TAG = "SerialCtrl"
    }

    suspend fun receiveChunk(): ByteArray = incoming.receive()
}
