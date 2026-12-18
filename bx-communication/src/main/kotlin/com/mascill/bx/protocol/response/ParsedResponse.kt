package com.mascill.bx.protocol.response

/**
 * One parsed BX-5 response.
 *
 * Produced by [Bx5ResponseParser] after the frame wrapper is removed and the
 * payload is unescaped.
 */
internal sealed class ParsedResponse {
    /** Success with no extra data. */
    data object Ack : ParsedResponse()

    /**
     * Success whose payload is not a known command response.
     *
     * @property data bytes after the 9-byte body prefix
     */
    data class AckWithData(val data: ByteArray) : ParsedResponse() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AckWithData) return false
            return data.contentEquals(other.data)
        }

        override fun hashCode(): Int = data.contentHashCode()
    }

    /**
     * Negative acknowledgement from the controller.
     *
     * @property errorType protocol error named in the body prefix
     */
    data class Nack(val errorType: ErrorType) : ParsedResponse()

    /** Envelope CRC check failed. */
    data object CrcError : ParsedResponse()

    /**
     * Ping reply with controller status.
     *
     * Port of `ReturnPingStatus.cs`. Fields match the C# `Deserialize` layout
     * after the 36-byte skip.
     *
     * @property controllerType controller type code
     * @property firmwareVersion firmware version string; empty when the field is missing
     * @property screenParaStatus screen-parameter status byte
     * @property address controller address reported in the reply
     * @property baudrate baud-rate code, not the numeric rate
     * @property screenWidth measured width in pixels
     * @property screenHeight measured height in pixels
     * @property colorType screen color type
     * @property brightness brightness byte
     * @property isOn true when the on/off status byte is set
     */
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

    /**
     * Free and total memory, from GetMemVolume.
     *
     * Port of `ReturnMemVolume.cs`.
     *
     * @property totalBytes total controller memory, in bytes
     * @property availableBytes free controller memory, in bytes
     */
    data class MemVolume(
        val totalBytes: Int,
        val availableBytes: Int,
    ) : ParsedResponse()

    /**
     * Directory size, from StartReadDir.
     *
     * Port of `ReturnDirSize.cs`.
     *
     * @property dirNum number of directory entries the controller reported
     */
    data class DirSize(
        val dirNum: Int,
    ) : ParsedResponse()

    /**
     * One directory block, from ReadDirBlock.
     *
     * Port of `ReturnDirBlock.cs`.
     *
     * @property lastBlock true when this is the last block
     * @property dirOffset offset to pass to the next ReadDirBlock
     * @property files file entries in this block
     */
    data class DirBlock(
        val lastBlock: Boolean,
        val dirOffset: Int,
        val files: List<DirFileInfo>,
    ) : ParsedResponse() {
        /** File names in [files], in directory order. */
        val fileNames: List<String> get() = files.map { it.fileName }

        /** True when another directory block follows this one. */
        val hasMore: Boolean get() = !lastBlock
    }

    /**
     * Local parse failure. This is not a controller NACK.
     *
     * @property errorType short id used in logs
     * @property message what the parser could not accept
     */
    data class Error(
        val errorType: String,
        val message: String,
    ) : ParsedResponse()
}
