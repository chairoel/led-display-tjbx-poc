package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.BITS_PER_BYTE
import com.mascill.bx.protocol.BYTE_MASK

/**
 * Buffer builder utility for constructing binary protocol messages.
 *
 * Port from: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/FrameBuilder.cs
 *
 * Provides a simple API for appending bytes, integers (little-endian),
 * and fixed-length strings to a growing byte buffer.
 */
internal class FrameBuilder {
    /** Bytes appended so far, in write order. */
    private val _buffer = mutableListOf<Byte>()

    /** Current buffer as ByteArray. */
    val buffer: ByteArray get() = _buffer.toByteArray()

    /** Current buffer size in bytes. */
    val size: Int get() = _buffer.size

    /** Append a single byte. */
    fun appendByte(b: Byte) {
        _buffer.add(b)
    }

    /** Append a byte array. */
    fun appendBytes(bytes: ByteArray) {
        _buffer.addAll(bytes.toList())
    }

    /**
     * Append integer as little-endian bytes.
     * @param value Integer value
     * @param size Number of bytes (1, 2, or 4)
     */
    fun appendInt(value: Int, size: Int) {
        for (i in 0 until size) {
            _buffer.add((value shr (i * BITS_PER_BYTE) and BYTE_MASK).toByte())
        }
    }

    /**
     * Append string as fixed-length byte array, padded with zeros.
     * @param str String value
     * @param length Fixed length in bytes
     */
    fun appendString(str: String, length: Int) {
        val bytes = str.toByteArray(Charsets.US_ASCII)
        for (i in 0 until length) {
            _buffer.add(if (i < bytes.size) bytes[i] else 0)
        }
    }
}
