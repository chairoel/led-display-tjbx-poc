package com.mascill.bx

/**
 * Jalur kirim-terima byte yang dibutuhkan protokol BX-5.
 *
 * Modul BX tidak tahu cara membuka port. Aplikasi (atau OBU) yang
 * mengimplementasikan interface ini di atas serial miliknya.
 *
 * Catatan untuk implementor:
 * - [sendAndReceive] harus menangani jeda balik RS-485 dan mengumpulkan
 *   byte sampai [isComplete] true atau jeda RX habis.
 * - Yang dikembalikan adalah payload serial saja, tanpa byte indeks port.
 * - Pencatatan TX/RX byte mentah dilakukan oleh implementor. BX hanya
 *   mengirim pesan tingkat protokol lewat [emitStatus] dan [emitError].
 */
interface BxTransport {
    suspend fun connect(portName: String, baudRate: Int): Result<Unit>

    fun disconnect()

    /**
     * Kirim [data], tunggu jawaban.
     *
     * @param timeoutMs batas tunggu total
     * @param isComplete true bila byte yang terkumpul sudah satu frame utuh
     * @param hasFrameStart true bila byte yang terkumpul sudah memuat awal frame
     */
    suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long = DEFAULT_SEND_TIMEOUT_MS,
        isComplete: (ByteArray) -> Boolean = { true },
        hasFrameStart: (ByteArray) -> Boolean = { it.isNotEmpty() },
    ): Result<ByteArray>

    /** Buang sisa RX yang belum dibaca supaya tidak tertukar dengan jawaban berikutnya. */
    fun drainIncoming()

    /** Tunggu satu potongan RX berikutnya. Dipakai diagnostik dengar-pasif. */
    suspend fun receiveChunk(): ByteArray

    /** Catatan tingkat protokol untuk tab Log. */
    fun emitStatus(message: String)

    fun emitError(message: String)

    companion object {
        /** Batas tunggu total [sendAndReceive] bila pemanggil tidak menyebutnya (ms). */
        const val DEFAULT_SEND_TIMEOUT_MS = 15_000L
    }
}
