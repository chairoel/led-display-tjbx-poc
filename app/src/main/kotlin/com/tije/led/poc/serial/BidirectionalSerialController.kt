package com.tije.led.poc.serial

import android.util.Log
import com.mascill.serialport.helper.SerialHelper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Serial controller with bidirectional communication.
 * Extends SerialHelper from the serial-port module.
 *
 * Data received in onDataReceived has this layout:
 * [nPort byte][actual serial data...]
 * The first byte is the port index from ReadThread. The serial payload
 * starts at index 1.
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
     * Queue of RX chunks. The channel keeps bytes that arrive before a receiver is waiting,
     * so a fast response is not dropped the way it would be on a SharedFlow with no subscriber.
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

    /** Drop leftover bytes from the previous command so they are not mixed into the next one. */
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
