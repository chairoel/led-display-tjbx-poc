package com.mascill.bx.protocol.response

/**
 * File info entry from directory listing.
 */
internal data class DirFileInfo(
    val fileName: String,
    val fileType: Int,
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
        result = 31 * result + fileLen
        return result
    }

    override fun toString(): String = "$fileName (type=$fileType len=$fileLen)"
}
