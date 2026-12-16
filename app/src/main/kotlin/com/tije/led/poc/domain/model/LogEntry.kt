package com.tije.led.poc.domain.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class LogEntry(
    val id: Long = nextId(),
    val timestamp: Long = System.currentTimeMillis(),
    val direction: LogDirection,
    val rawData: ByteArray? = null,
    val message: String = "",
) {
    enum class LogDirection { TX, RX, STATUS, ERROR }

    fun formatTimestamp(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))

    fun formatHex(): String =
        rawData?.joinToString(" ") { "%02X".format(it) } ?: ""

    companion object {
        private val ids = AtomicLong()

        private fun nextId(): Long = ids.incrementAndGet()

        fun tx(data: ByteArray, message: String = "") =
            LogEntry(direction = LogDirection.TX, rawData = data, message = message)

        fun rx(data: ByteArray, message: String = "") =
            LogEntry(direction = LogDirection.RX, rawData = data, message = message)
        fun status(msg: String) = LogEntry(direction = LogDirection.STATUS, message = msg)
        fun error(msg: String) = LogEntry(direction = LogDirection.ERROR, message = msg)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LogEntry) return false
        return id == other.id && timestamp == other.timestamp && direction == other.direction &&
            rawData.contentEquals(other.rawData) && message == other.message
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + timestamp.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + (rawData?.contentHashCode() ?: 0)
        result = 31 * result + message.hashCode()
        return result
    }
}
