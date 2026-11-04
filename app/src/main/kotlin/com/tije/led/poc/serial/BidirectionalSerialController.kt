package com.tije.led.poc.serial

import com.mascill.serialport.helper.SerialHelper
import kotlinx.coroutines.channels.BufferOverflow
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
class BidirectionalSerialController : SerialHelper() {

    private val _responseFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val responseFlow: SharedFlow<ByteArray> = _responseFlow.asSharedFlow()

    override fun onDataReceived(comRecData: ByteArray) {
        // comRecData format: [nPort byte][actual serial data...]
        // Strip nPort byte — actual payload starts at index 1
        if (comRecData.size > 1) {
            val payload = comRecData.copyOfRange(1, comRecData.size)
            _responseFlow.tryEmit(payload)
        }
    }
}
