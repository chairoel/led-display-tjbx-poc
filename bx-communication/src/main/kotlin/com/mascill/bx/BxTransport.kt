package com.mascill.bx

/**
 * Byte send and receive path required by the BX-5 protocol.
 *
 * The BX module does not open the port itself. The app, or the OBU, implements
 * this interface on top of its own serial port.
 *
 * Notes for implementors:
 * - [sendAndReceive] must handle the RS-485 turnaround gap and collect bytes until
 *   [isComplete] is true or the receive gap expires.
 * - The returned bytes are the serial payload only, without a port-index byte.
 * - Raw TX and RX byte logging belongs to the implementor. BX reports protocol-level
 *   messages only through [emitStatus] and [emitError].
 */
interface BxTransport {
    /**
     * Open [portName] at [baudRate].
     *
     * @return success when the port is open
     */
    suspend fun connect(portName: String, baudRate: Int): Result<Unit>

    /** Close the port and release it. */
    fun disconnect()

    /**
     * Send [data] and wait for a reply.
     *
     * @param timeoutMs total wait limit, in milliseconds
     * @param isComplete true when the bytes collected so far are one complete frame
     * @param hasFrameStart true when the bytes collected so far already contain a frame start
     * @return the serial payload, or a failure on timeout or I/O error
     */
    suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long = DEFAULT_SEND_TIMEOUT_MS,
        isComplete: (ByteArray) -> Boolean = { true },
        hasFrameStart: (ByteArray) -> Boolean = { it.isNotEmpty() },
    ): Result<ByteArray>

    /** Drop unread RX bytes so they are not mixed into the next reply. */
    fun drainIncoming()

    /** Wait for the next RX chunk. Used by passive-listen diagnostics. */
    suspend fun receiveChunk(): ByteArray

    /** Protocol-level note for the Log tab. */
    fun emitStatus(message: String)

    /** Protocol-level error for the Log tab. */
    fun emitError(message: String)

    companion object {
        /** Total wait for [sendAndReceive] when the caller does not set one, in milliseconds. */
        const val DEFAULT_SEND_TIMEOUT_MS = 15_000L
    }
}
