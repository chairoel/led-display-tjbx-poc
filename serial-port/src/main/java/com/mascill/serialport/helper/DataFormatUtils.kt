package com.mascill.serialport.helper

/**
 * DataFormatUtils
 *
 *  Hex and byte conversion helpers.
 *
 * @author
 * <p>
 * <li><a>1. benjaminwan</a></li>
 * <li><a href ="https://github.com/chairoel">2. Chairul Amri (Translator)</a> 2015-09-01</li>
 */
object DataFormatUtils {

    // -------------------------------------------------------
    /** Odd/even check with a bitwise AND. Returns 1 when odd, 0 when even. */
    @JvmStatic
    fun isOdd(num: Int): Int = num and 0x1

    // -------------------------------------------------------
    /** Hex string -> Int */
    @JvmStatic
    fun hexToInt(inHex: String): Int = inHex.toInt(16)

    // -------------------------------------------------------
    /** 2-digit Hex string -> Byte */
    @JvmStatic
    fun hexToByte(inHex: String): Byte = inHex.toInt(16).toByte()

    // -------------------------------------------------------
    /** 1 byte -> 2-digit HEX uppercase ("0A") */
    @JvmStatic
    fun byte2Hex(inByte: Byte): String = "%02X".format(inByte)

    // -------------------------------------------------------
    /** ByteArray to a HEX string with a space between bytes ("0A FF 12 "). */
    @JvmStatic
    fun byteArrToHex(inBytArr: ByteArray): String {
        val sb = StringBuilder(inBytArr.size * 3)
        for (b in inBytArr) {
            sb.append(byte2Hex(b)).append(' ')
        }
        return sb.toString()
    }

    // -------------------------------------------------------
    /** ByteArray subset to a HEX string with no space between bytes ("0AFF12"). */
    @JvmStatic
    fun byteArrToHex(inBytArr: ByteArray, offset: Int, byteCount: Int): String {
        val end = (offset + byteCount).coerceAtMost(inBytArr.size)
        val sb = StringBuilder((end - offset) * 2)
        for (i in offset until end) {
            sb.append(byte2Hex(inBytArr[i]))
        }
        return sb.toString()
    }

    // -------------------------------------------------------
    /** Hex string, spaces allowed, to a ByteArray. */
    @JvmStatic
    fun hexToByteArr(inHexRaw: String): ByteArray {
        var inHex = inHexRaw.replace("\\s".toRegex(), "")
        var hexLen = inHex.length

        // Odd length: prepend '0'
        if (isOdd(hexLen) == 1) {
            inHex = "0$inHex"
            hexLen++
        }

        val result = ByteArray(hexLen / 2)
        var j = 0
        var i = 0
        while (i < hexLen) {
            result[j] = hexToByte(inHex.substring(i, i + 2))
            j++
            i += 2
        }
        return result
    }

    // -------------------------------------------------------
    /** CharArray -> ByteArray (UTF-8) */
    @JvmStatic
    fun getBytes(chars: CharArray): ByteArray {
        // Real UTF-8: one character may take more than one byte
        return String(chars).toByteArray(Charsets.UTF_8)
    }
}
