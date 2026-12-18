package com.mascill.bx.protocol.response

import com.mascill.bx.protocol.HASH_PRIME
import com.mascill.bx.protocol.command.FileType

/**
 * One file entry from a controller directory listing.
 *
 * @property fileName file name, up to 4 ASCII characters
 * @property fileType null when the type code from the controller is unknown
 * @property fileLen file length in bytes
 * @property crc CRC-32 stored with the directory entry
 */
internal data class DirFileInfo(
    val fileName: String,
    val fileType: FileType?,
    val fileLen: Int,
    val crc: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DirFileInfo) return false
        return fileName == other.fileName && fileType == other.fileType &&
            fileLen == other.fileLen && crc.contentEquals(other.crc)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = HASH_PRIME * result + fileLen
        return result
    }

    override fun toString(): String = "$fileName (type=${fileType ?: "?"} len=$fileLen)"
}
