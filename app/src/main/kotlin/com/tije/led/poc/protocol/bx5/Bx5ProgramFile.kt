package com.tije.led.poc.protocol.bx5

import android.graphics.Bitmap
import android.util.Log

/**
 * BX-5 Program File Generator.
 *
 * Generates program file data for ONBON BX-5 controller.
 * A program file contains display areas with text/graphics.
 *
 * File structure (simplified):
 * [File Header][Area Descriptors][Pixel Data]
 *
 * Note: Exact file format may need adjustment based on actual controller behavior.
 * This implementation is based on reverse-engineering from TJBX.exe.
 */
@Suppress("MagicNumber")
object Bx5ProgramFile {

    /** Default file name prefix */
    private const val PROGRAM_PREFIX = "P"

    /** Display modes */
    const val DISPLAY_MODE_STATIC = 0x00
    const val DISPLAY_MODE_SCROLL_LEFT = 0x01
    const val DISPLAY_MODE_SCROLL_RIGHT = 0x02
    const val DISPLAY_MODE_SCROLL_UP = 0x03
    const val DISPLAY_MODE_SCROLL_DOWN = 0x04

    /**
     * Generate a program file from text caption area.
     *
     * @param areaConfig Configuration for the display area
     * @param screenWidth Physical screen width
     * @param screenHeight Physical screen height
     * @param colorType Color encoding type (1=Mono, 2=RG, 3=RGB565)
     * @param programIndex Program index (0-based, used for file name)
     * @return Program file data ready for transfer
     */
    fun generateProgramFile(
        areaConfig: TextCaptionArea,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
        programIndex: Int = 0,
    ): ProgramFileData {
        Log.d(TAG, "┌── generateProgramFile ──")
        Log.d(TAG, "│ text=\"${areaConfig.text}\"")
        Log.d(TAG, "│ screen=${screenWidth}x${screenHeight} colorType=$colorType")
        Log.d(TAG, "│ fontSize=${areaConfig.fontSize} textColor=0x${"%08X".format(areaConfig.textColor)}")
        Log.d(TAG, "│ displayMode=${areaConfig.displayMode} scrollSpeed=${areaConfig.scrollSpeed}")

        // Render text to bitmap
        val bitmap = Bx5BitmapRenderer.renderText(
            text = areaConfig.text,
            width = screenWidth,
            height = screenHeight,
            fontSize = areaConfig.fontSize.toFloat(),
            textColor = areaConfig.textColor,
        )
        Log.d(TAG, "│ bitmap rendered: ${bitmap.width}x${bitmap.height} config=${bitmap.config}")

        // Encode bitmap to pixel data
        val pixelData = Bx5ColorEncoder.encode(bitmap, colorType)
        Log.d(TAG, "│ pixelData: ${pixelData.size} bytes (colorType=$colorType)")
        Log.d(TAG, "│ pixelData first 32B: ${pixelData.take(32).joinToString(" ") { "%02X".format(it) }}")

        // Generate file name
        val fileName = "$PROGRAM_PREFIX${programIndex.toString().padStart(3, '0')}.PRG"

        // Build file data
        val fileData = buildProgramFileData(
            bitmap = bitmap,
            pixelData = pixelData,
            areaConfig = areaConfig,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            colorType = colorType,
        )
        Log.d(TAG, "│ fileData total: ${fileData.size} bytes")
        Log.d(TAG, "│   header≈20B + areaDesc≈20B + pixelData=${pixelData.size}B")
        Log.d(TAG, "│ fileName=$fileName")
        Log.d(TAG, "└──────────────────────────")

        return ProgramFileData(
            fileName = fileName,
            data = fileData,
            bitmapWidth = bitmap.width,
            bitmapHeight = bitmap.height,
        )
    }

    private const val TAG = "Bx5ProgFile"

    /**
     * Generate multiple program files from a list of areas.
     */
    fun generateProgramFiles(
        areas: List<TextCaptionArea>,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): List<ProgramFileData> {
        return areas.mapIndexed { index, area ->
            generateProgramFile(area, screenWidth, screenHeight, colorType, index)
        }
    }

    /**
     * Build the complete program file data structure.
     */
    private fun buildProgramFileData(
        bitmap: Bitmap,
        pixelData: ByteArray,
        areaConfig: TextCaptionArea,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): ByteArray {
        val buffer = mutableListOf<Byte>()

        // File header
        buffer.addAll(buildFileHeader(areaConfig, screenWidth, screenHeight, colorType))

        // Area descriptor
        buffer.addAll(
            buildAreaDescriptor(
                bitmap.width,
                bitmap.height,
                pixelData.size,
                areaConfig.displayMode,
                areaConfig.scrollSpeed,
            ),
        )

        // Pixel data
        buffer.addAll(pixelData.toList())

        // Calculate and append CRC (optional, some controllers may require)
        // val crc = Bx5Checksum.crc16(buffer.toByteArray())
        // buffer.addAll(Bx5ByteUtils.toShortLE(crc).toList())

        return buffer.toByteArray()
    }

    /**
     * Build file header.
     * Contains metadata about the program file.
     */
    private fun buildFileHeader(
        areaConfig: TextCaptionArea,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): List<Byte> {
        val header = mutableListOf<Byte>()

        // Magic bytes / signature (4 bytes)
        header.add(0x42)  // 'B'
        header.add(0x58)  // 'X'
        header.add(0x35)  // '5'
        header.add(0x00)  // Version

        // File type (1 byte) - Program
        header.add(0x00)

        // Reserved (3 bytes)
        header.add(0x00)
        header.add(0x00)
        header.add(0x00)

        // Screen dimensions (4 bytes: W-LE, H-LE)
        header.addAll(Bx5ByteUtils.toShortLE(screenWidth).toList())
        header.addAll(Bx5ByteUtils.toShortLE(screenHeight).toList())

        // Color type (1 byte)
        header.add(colorType.toByte())

        // Number of areas (1 byte)
        header.add(0x01)

        // Display duration (2 bytes LE, in 100ms units)
        header.addAll(Bx5ByteUtils.toShortLE(areaConfig.displayDuration / 100).toList())

        // Reserved (4 bytes)
        header.add(0x00)
        header.add(0x00)
        header.add(0x00)
        header.add(0x00)

        return header
    }

    /**
     * Build area descriptor.
     * Describes a single display area within the program.
     */
    private fun buildAreaDescriptor(
        bitmapWidth: Int,
        bitmapHeight: Int,
        dataLength: Int,
        displayMode: Int,
        scrollSpeed: Int,
    ): List<Byte> {
        val descriptor = mutableListOf<Byte>()

        // Area type (1 byte) - Text/Graphics
        descriptor.add(0x00)

        // Area position (4 bytes: X-LE, Y-LE) - start at 0,0
        descriptor.addAll(Bx5ByteUtils.toShortLE(0).toList())
        descriptor.addAll(Bx5ByteUtils.toShortLE(0).toList())

        // Bitmap dimensions (4 bytes: W-LE, H-LE)
        descriptor.addAll(Bx5ByteUtils.toShortLE(bitmapWidth).toList())
        descriptor.addAll(Bx5ByteUtils.toShortLE(bitmapHeight).toList())

        // Display mode (1 byte)
        descriptor.add(displayMode.toByte())

        // Scroll speed (1 byte, 1-8)
        descriptor.add(scrollSpeed.coerceIn(1, 8).toByte())

        // Data length (4 bytes LE)
        descriptor.addAll(Bx5ByteUtils.toIntLE(dataLength).toList())

        // Reserved (4 bytes)
        descriptor.add(0x00)
        descriptor.add(0x00)
        descriptor.add(0x00)
        descriptor.add(0x00)

        return descriptor
    }

    /**
     * Generate a simple test pattern program (for debugging).
     */
    fun generateTestPattern(
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): ProgramFileData {
        // Create a simple horizontal stripe pattern
        val bitmap = Bitmap.createBitmap(screenWidth, screenHeight, Bitmap.Config.ARGB_8888)
        for (y in 0 until screenHeight) {
            for (x in 0 until screenWidth) {
                val color = when {
                    y % 4 < 2 -> 0xFFFF0000.toInt()  // Red
                    else -> 0xFF00FF00.toInt()       // Green
                }
                bitmap.setPixel(x, y, color)
            }
        }

        val pixelData = Bx5ColorEncoder.encode(bitmap, colorType)

        val areaConfig = TextCaptionArea(
            text = "TEST",
            displayMode = DISPLAY_MODE_STATIC,
        )

        val fileData = buildProgramFileData(
            bitmap = bitmap,
            pixelData = pixelData,
            areaConfig = areaConfig,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            colorType = colorType,
        )

        return ProgramFileData(
            fileName = "P000.PRG",
            data = fileData,
            bitmapWidth = screenWidth,
            bitmapHeight = screenHeight,
        )
    }
}

/**
 * Configuration for a text caption area.
 */
data class TextCaptionArea(
    val text: String,
    val textColor: Int = 0xFFFFFF00.toInt(),  // Default yellow
    val fontSize: Int = 12,
    val displayMode: Int = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
    val scrollSpeed: Int = 4,
    val displayDuration: Int = 5000,  // milliseconds
)

/**
 * Generated program file data.
 */
data class ProgramFileData(
    val fileName: String,
    val data: ByteArray,
    val bitmapWidth: Int,
    val bitmapHeight: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProgramFileData) return false
        return fileName == other.fileName && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + data.contentHashCode()
        return result
    }
}
