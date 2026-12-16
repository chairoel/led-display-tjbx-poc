package com.mascill.bx.protocol.response

/**
 * Sealed class for parsed BX-5 responses.
 */
internal sealed class ParsedResponse {
    /** Simple ACK (success, no data) */
    data object Ack : ParsedResponse()

    /** ACK with additional data (unknown command response) */
    data class AckWithData(val data: ByteArray) : ParsedResponse() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AckWithData) return false
            return data.contentEquals(other.data)
        }

        override fun hashCode(): Int = data.contentHashCode()
    }

    /** NACK (error from controller) */
    data class Nack(val errorType: ErrorType) : ParsedResponse()

    /** CRC verification failed */
    data object CrcError : ParsedResponse()

    /** Ping response with controller status.
     *
     * Port from: ReturnPingStatus.cs
     * Fields match C# `Deserialize` layout after 36-byte skip. */
    data class PingStatus(
        val controllerType: Int,
        val firmwareVersion: String,
        val screenParaStatus: Int,
        val address: Int,
        val baudrate: Int,
        val screenWidth: Int,
        val screenHeight: Int,
        val colorType: Int,
        val brightness: Int,
        val isOn: Boolean,
    ) : ParsedResponse()

    /** Memory volume response.
     *
     * Port from: ReturnMemVolume.cs */
    data class MemVolume(
        val totalBytes: Int,
        val availableBytes: Int,
    ) : ParsedResponse()

    /** Directory size response (from StartReadDir).
     *
     * Port from: ReturnDirSize.cs */
    data class DirSize(
        val dirNum: Int,
    ) : ParsedResponse()

    /** Directory block response (from ReadDirBlock).
     *
     * Port from: ReturnDirBlock.cs */
    data class DirBlock(
        val lastBlock: Boolean,
        val dirOffset: Int,
        val files: List<DirFileInfo>,
    ) : ParsedResponse() {
        // Keep backward-compatible properties
        val fileNames: List<String> get() = files.map { it.fileName }
        val hasMore: Boolean get() = !lastBlock
    }

    /** Parse error */
    data class Error(
        val errorType: String,
        val message: String,
    ) : ParsedResponse()
}
