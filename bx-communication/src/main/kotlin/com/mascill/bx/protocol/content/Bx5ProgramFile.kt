package com.mascill.bx.protocol.content

import android.util.Log
import com.mascill.bx.protocol.frame.Bx5Checksum
import com.mascill.bx.protocol.frame.FrameBuilder

/**
 * BX-5 Program File generator.
 *
 * Port dari: https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxProgramFile.cs → `GenerateBxProgramFile`
 *
 * Layout file (semua integer little-endian):
 * ```
 * Offset  Size  Isi
 * 0       1     0x00
 * 1       4     Nama file, ASCII, zero-padded (mis. "P000")
 * 5       1     0x00
 * 6       1     0x00
 * 7       1     0x01
 * 8       2     0x0000
 * 10      1     0xFF
 * 11      2     FF FF
 * 13      1     0x04
 * 14      1     0x03
 * 15      2     99 20
 * 17      1     0x12
 * 18      1     0x31
 * 19      1     0x00
 * 20      1     0x00
 * 21      1     0x00
 * 22      1     Jumlah area
 * ─── 23 byte header ───
 * per area:  4 byte AreaLen + area data ([BxTextCaptionArea.data])
 * akhir:     4 byte CRC-32 atas SEMUA byte sebelumnya
 * ```
 *
 * Catatan: isi byte header tidak diberi nama di sumber C#; dipertahankan persis.
 */
@Suppress("MagicNumber")
internal object Bx5ProgramFile {

    private const val TAG = "Bx5ProgFile"

    /** Nama program yang dipakai TJBX (`P000`). */
    private const val PROGRAM_PREFIX = "P"

    /** Panjang header program (sebelum area). */
    const val HEADER_SIZE = 23

    /** Panjang CRC-32 di akhir file. */
    const val CRC_SIZE = 4

    /**
     * Display mode seperti yang dikirim TJBX ke `BxTextCaptionArea`:
     * `4` untuk teks tunggal / area yang bergerak, `1` untuk label kiri pada layout dua teks.
     * Arti byte-nya belum terverifikasi di firmware; nilai diambil apa adanya dari `Program.cs`.
     */
    const val DISPLAY_MODE_STATIC = 1
    const val DISPLAY_MODE_SCROLL_LEFT = 4

    /**
     * Bangun program file dari daftar area.
     *
     * @param name Nama program, maksimal 4 karakter ASCII (mis. "P000")
     * @param areas Data area dari [BxTextCaptionArea.data]
     */
    fun build(name: String, areas: List<ByteArray>): ByteArray {
        require(areas.size in 0..0xFF) { "Area count ${areas.size} out of range" }
        val fb = FrameBuilder()
        fb.appendInt(0, 1)
        fb.appendString(name, 4)
        fb.appendInt(0, 1)
        fb.appendInt(0, 1)
        fb.appendInt(1, 1)
        fb.appendInt(0, 2)
        fb.appendByte(0xFF.toByte())
        fb.appendBytes(byteArrayOf(0xFF.toByte(), 0xFF.toByte()))
        fb.appendBytes(byteArrayOf(0x04))
        fb.appendBytes(byteArrayOf(0x03))
        fb.appendBytes(byteArrayOf(0x99.toByte(), 0x20))
        fb.appendBytes(byteArrayOf(0x12))
        fb.appendBytes(byteArrayOf(0x31))
        fb.appendInt(0, 1)
        fb.appendByte(0)
        fb.appendInt(0, 1)
        fb.appendInt(areas.size, 1)
        for (area in areas) {
            fb.appendInt(area.size, 4)
            fb.appendBytes(area)
        }
        fb.appendBytes(Bx5Checksum.crc32Bytes(fb.buffer))
        return fb.buffer
    }

    /**
     * Generate program file dari satu area teks (seperti `Program.cs` dengan 1 teks).
     *
     * @param areaConfig Konfigurasi teks
     * @param screenWidth Lebar layar fisik
     * @param screenHeight Tinggi layar fisik
     * @param colorType 1=Mono, 2=RG, 3=RGB565
     * @param programIndex Indeks program, menjadi nama `P000`, `P001`, ...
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
        Log.d(TAG, "│ screen=${screenWidth}x$screenHeight colorType=$colorType")
        Log.d(TAG, "│ fontSize=${areaConfig.fontSize} textColor=0x${"%08X".format(areaConfig.textColor)}")
        Log.d(TAG, "│ displayMode=${areaConfig.displayMode} scrollSpeed=${areaConfig.scrollSpeed}")

        val area = BxTextCaptionArea.create(
            x = 0,
            y = 0,
            width = screenWidth,
            height = screenHeight,
            colorType = colorType,
            fontColor = areaConfig.textColor,
            fontSize = areaConfig.fontSize.toFloat(),
            text = areaConfig.text,
            displayMode = areaConfig.displayMode,
            speed = areaConfig.scrollSpeed,
        )

        val fileName = programName(programIndex)
        val fileData = build(fileName, listOf(area.data))
        Log.d(TAG, "│ pages=${area.pageCount} areaData=${area.data.size} B fileData=${fileData.size} B")
        Log.d(TAG, "│ fileName=$fileName crc32=${fileData.takeLast(CRC_SIZE).joinToString("") { "%02X".format(it) }}")
        Log.d(TAG, "└──────────────────────────")

        return ProgramFileData(
            fileName = fileName,
            data = fileData,
            bitmapWidth = screenWidth * area.pageCount,
            bitmapHeight = screenHeight,
        )
    }

    /** Posisi horizontal dan lebar satu area pada layar. */
    data class AreaLayout(val x: Int, val width: Int)

    /**
     * Tata letak area, port dari
     * https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs.
     *
     * - 1 teks: satu area selebar layar.
     * - 2 teks: area kiri (statis) selebar `8 * ceil(lebarTeksPertama / 8)`, area kanan
     *   (bergerak) mengisi sisa layar.
     *
     * @param textWidths lebar teks tiap area dalam piksel (hanya [0] yang dipakai untuk 2 area)
     * @throws IllegalArgumentException jumlah teks bukan 1 atau 2, atau area statis tidak muat
     */
    fun layoutAreas(textWidths: List<Int>, screenWidth: Int): List<AreaLayout> {
        return when (textWidths.size) {
            1 -> listOf(AreaLayout(0, screenWidth))
            2 -> {
                val staticWidth = 8 * Math.ceil(textWidths[0] / 8.0).toInt()
                require(staticWidth in 1 until screenWidth) {
                    "Static area width $staticWidth does not fit screen width $screenWidth"
                }
                listOf(AreaLayout(0, staticWidth), AreaLayout(staticWidth, screenWidth - staticWidth))
            }
            else -> throw IllegalArgumentException("Expected 1 or 2 text areas, got ${textWidths.size}")
        }
    }

    /**
     * Generate satu program file berisi 1 atau 2 area teks, seperti `Program.cs`:
     * dua teks menjadi area statis di kiri dan area bergerak di kanan.
     *
     * @param measureTextWidth mengukur lebar teks (piksel) pada ukuran font tertentu;
     *        dipakai hanya untuk menentukan lebar area statis
     */
    fun generateProgramFile(
        areas: List<TextCaptionArea>,
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
        programIndex: Int = 0,
        measureTextWidth: (text: String, fontSize: Int) -> Int,
    ): ProgramFileData {
        val layouts = layoutAreas(
            areas.map { measureTextWidth(it.text, it.fontSize) },
            screenWidth,
        )
        Log.d(TAG, "generateProgramFile: ${areas.size} area(s) layout=$layouts")

        val built = areas.mapIndexed { i, a ->
            val layout = layouts[i]
            BxTextCaptionArea.create(
                x = layout.x,
                y = 0,
                width = layout.width,
                height = screenHeight,
                colorType = colorType,
                fontColor = a.textColor,
                fontSize = a.fontSize.toFloat(),
                text = a.text,
                displayMode = a.displayMode,
                speed = a.scrollSpeed,
            )
        }

        val fileName = programName(programIndex)
        val fileData = build(fileName, built.map { it.data })
        Log.d(TAG, "pages=${built.map { it.pageCount }} fileData=${fileData.size} B" +
            " crc32=${fileData.takeLast(CRC_SIZE).joinToString("") { "%02X".format(it) }}")

        return ProgramFileData(
            fileName = fileName,
            data = fileData,
            bitmapWidth = built.maxOf { it.pageCount } * screenWidth,
            bitmapHeight = screenHeight,
        )
    }

    /** Generate beberapa program file, satu per area. */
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
     * Program uji: garis horizontal (2 baris menyala, 2 baris mati), satu page.
     */
    fun generateTestPattern(
        screenWidth: Int,
        screenHeight: Int,
        colorType: Int,
    ): ProgramFileData {
        val pixels = IntArray(screenWidth * screenHeight) { i ->
            val y = i / screenWidth
            if (y % 4 < 2) 0xFFFFFF00.toInt() else 0xFF000000.toInt()
        }
        val area = BxTextCaptionArea.fromPages(
            x = 0,
            y = 0,
            width = screenWidth,
            height = screenHeight,
            colorType = colorType,
            pages = listOf(pixels),
            displayMode = DISPLAY_MODE_STATIC,
            speed = 1,
        )
        val fileName = programName(0)
        return ProgramFileData(
            fileName = fileName,
            data = build(fileName, listOf(area.data)),
            bitmapWidth = screenWidth,
            bitmapHeight = screenHeight,
        )
    }

    private fun programName(index: Int): String =
        "$PROGRAM_PREFIX${index.toString().padStart(3, '0')}"
}

/**
 * Configuration for a text caption area.
 */
internal data class TextCaptionArea(
    val text: String,
    val textColor: Int = 0xFFFFFF00.toInt(),  // Default yellow
    val fontSize: Int = 12,
    val displayMode: Int = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
    val scrollSpeed: Int = 4,
)

/**
 * Generated program file data.
 */
internal data class ProgramFileData(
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
