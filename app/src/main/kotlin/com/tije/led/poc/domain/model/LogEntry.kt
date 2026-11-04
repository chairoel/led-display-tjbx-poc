package com.tije.led.poc.domain.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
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
        fun tx(data: ByteArray) = LogEntry(direction = LogDirection.TX, rawData = data)
        fun rx(data: ByteArray) = LogEntry(direction = LogDirection.RX, rawData = data)
        fun status(msg: String) = LogEntry(direction = LogDirection.STATUS, message = msg)
        fun error(msg: String) = LogEntry(direction = LogDirection.ERROR, message = msg)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LogEntry) return false
        return timestamp == other.timestamp && direction == other.direction &&
            rawData.contentEquals(other.rawData) && message == other.message
    }

    override fun hashCode(): Int {
        var result = timestamp.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + (rawData?.contentHashCode() ?: 0)
        result = 31 * result + message.hashCode()
        return result
    }
}
