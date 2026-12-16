# Phase 3: BX-5 Binary Protocol — AI Agent Execution Plan

> **Bukan rujukan byte di kabel.** Rencana November ini masih memakai CRC-16/MODBUS. Byte yang panel terima ada di [05-protokol-frame.md](../../05-protokol-frame.md).

> **Status**: ✅ **COMPLETED** (4 Nov 2026)
> **Commit**: `b1890ca`
> **Estimasi**: 3-4 hari → **Actual**: < 1 hari
> **Prasyarat**: Phase 2 selesai (Simple Text working, UI ready)
> **Output**: Full BX-5 protocol — Ping, WriteProgram, color encoding, response parsing

---

## Tujuan Phase Ini

Implementasi ONBON BX-5 binary protocol lengkap:
1. CRC-16/MODBUS checksum
2. Byte stuffing (escape/unescape)
3. Frame builder (header + body + CRC + escape)
4. Command set (Ping, ProgramLock, OFS file transfer)
5. Response parser (ACK, PingStatus, MemVolume)
6. Bitmap renderer (text → Android Canvas → pixel data)
7. Color encoder (Mono/RG/RGB565)
8. `Bx5Adapter` orchestrator — full WriteProgram flow

---

## Konteks Protocol — BX-5

### Frame Structure

```
[Header][Body] → CRC-16 → Byte Stuffing → Serial TX
```

- **Header**: DstAddr(1) + SrcAddr(1) + ProtocolVer(1) + ProtocolType(1) +
  DeviceType(1) + PhyType(1) + Reserved(1) + MsgSeq(2) + Reserved(1) +
  FrameLenMax(2) + EncryptionType(1) + RandomNumber(1) + Secret(variable)
- **CRC-16**: MODBUS polynomial, append 2 bytes (little-endian)
- **Byte stuffing**: `0xA5 → 0xA6 0x02`, `0xA6 → 0xA6 0x01`

### Header Default Values

| Field | Value | Keterangan |
|---|---|---|
| DstAddr | Dari config (default `0x01`) | Controller address |
| SrcAddr | `0xFE` | Host address (fixed) |
| ProtocolVer | `0x02` | PROTOCOL_5G |
| DeviceType | `[0x52, 0x05]` → Base64 `UgU=` | BX-5 R5 series |
| PhyType | `0x00` | RS232 |
| FrameLenMax | `1024` | Default max frame size |

### WriteProgram Flow

```
1. ProgramLock(UNLOCK)     → wait ACK
2. Ping                    → verify connected
3. GetMemVolume            → check space
4. DeletePrograms          → remove old
5. text → Bitmap → Encode  → generate BxProgramFile
6. StartFileTransf         → wait ACK
7. WriteFileBlock (loop)   → wait ACK each
8. EndFileTransf           → wait ACK
9. ProgramLock(SAVE)       → wait ACK
```

### Color Encoding (ColorType=2, RG Dual-Color)

Bitmap di-split menjadi 2 layer:
- **Red layer**: bit=1 jika pixel.R > 128
- **Green layer**: bit=1 jika pixel.G > 128
- Gabungan: R=1,G=0 → Merah | R=0,G=1 → Hijau | R=1,G=1 → Kuning | R=0,G=0 → Mati
- Output: `[Red layer bytes][Green layer bytes]`
- 8 horizontal pixels = 1 byte, left-to-right, top-to-bottom

### TextColor → Bitmap Color Mapping

| TextColor | Bitmap Color | RG Result |
|---|---|---|
| YELLOW | R=255, G=255, B=0 | R=1, G=1 → Yellow |
| RED | R=255, G=0, B=0 | R=1, G=0 → Red |
| GREEN | R=0, G=255, B=0 | R=0, G=1 → Green |

---

## Step 3.1 — CRC-16/MODBUS + Byte Stuffing

Semua file di `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/`.

### `Bx5Checksum.kt`

```kotlin
package com.tije.led.poc.protocol.bx5

object Bx5Checksum {
    // CRC-16/MODBUS lookup table (256 entries)
    // Polynomial: 0x8005, Init: 0xFFFF, XorOut: 0x0000
    // Reflect In: true, Reflect Out: true
    private val CRC16_TABLE = intArrayOf(
        0x0000, 0xC0C1, 0xC181, 0x0140, 0xC301, 0x03C0, 0x0280, 0xC241,
        0xC601, 0x06C0, 0x0780, 0xC741, 0x0500, 0xC5C1, 0xC481, 0x0440,
        // ... (全256 entries — use standard CRC-16/MODBUS table)
        // Agent: generate full 256-entry table using MODBUS polynomial
    )

    fun crc16(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = (crc ushr 8) xor CRC16_TABLE[(crc xor (b.toInt() and 0xFF)) and 0xFF]
        }
        return crc and 0xFFFF
    }
}
```

> **PENTING**: Gunakan standard CRC-16/MODBUS table. Bisa generate dari polynomial
> atau copy dari referensi. ONBON BX-5 menggunakan standar MODBUS.

### `Bx5ByteUtils.kt`

```kotlin
package com.tije.led.poc.protocol.bx5

object Bx5ByteUtils {
    private const val MARKER: Byte = 0xA6.toByte()
    private const val ESCAPED_A5: Byte = 0x02   // 0xA6 0x02 → 0xA5
    private const val ESCAPED_A6: Byte = 0x01   // 0xA6 0x01 → 0xA6

    fun escape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        for (b in data) {
            when (b) {
                0xA5.toByte() -> { buffer.add(MARKER); buffer.add(ESCAPED_A5) }
                MARKER -> { buffer.add(MARKER); buffer.add(ESCAPED_A6) }
                else -> buffer.add(b)
            }
        }
        return buffer.toByteArray()
    }

    fun unescape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        var i = 0
        while (i < data.size) {
            if (data[i] == MARKER && i + 1 < data.size) {
                when (data[i + 1]) {
                    ESCAPED_A5 -> { buffer.add(0xA5.toByte()); i += 2 }
                    ESCAPED_A6 -> { buffer.add(MARKER); i += 2 }
                    else -> { buffer.add(data[i]); i++ }
                }
            } else {
                buffer.add(data[i]); i++
            }
        }
        return buffer.toByteArray()
    }

    fun toHexString(data: ByteArray): String =
        data.joinToString(" ") { "%02X".format(it) }
}
```

### Unit Tests

File: `app/src/test/kotlin/com/tije/led/poc/protocol/bx5/`

- `Bx5ChecksumTest.kt` — verify CRC-16 against known MODBUS test vectors
  - `"123456789".toByteArray()` should give CRC = `0x4B37`
- `Bx5ByteUtilsTest.kt` — escape/unescape round-trip
  - `escape(unescape(data)) == escape(data)` for random data
  - `unescape(escape(data)) == data` for data containing 0xA5 and 0xA6

---

## Step 3.2 — Message Header + Frame Builder

### `Bx5MessageHeader.kt`

Referensi: `decompile-result/04-bx-protocol.md` bagian "Header Structure"

```kotlin
data class Bx5MessageHeader(
    val dstAddr: Byte = 0x01,
    val srcAddr: Byte = 0xFE.toByte(),
    val protocolVer: Byte = 0x02,      // PROTOCOL_5G
    val protocolType: Byte = 0x00,
    val deviceType: ByteArray = byteArrayOf(0x52, 0x05), // BX-5 R5
    val phyType: Byte = 0x00,          // RS232
    val msgSeq: Int = 0,
    val frameLenMax: Int = 1024,
    val encryptionType: Byte = 0x00,
    val randomNumber: Byte = 0x00,
    val secret: ByteArray = byteArrayOf(),
) {
    fun serialize(): ByteArray { /* Pack all fields into ByteArray */ }

    companion object {
        fun deserialize(data: ByteArray): Bx5MessageHeader { /* Parse from ByteArray */ }
    }
}
```

> **Catatan**: Exact serialization byte order perlu diverifikasi.
> Referensi: `decompile-result/03-tjbx-led-controller.md` class `BxMessageHeader`.

### `Bx5FrameBuilder.kt`

```kotlin
class Bx5FrameBuilder(private val header: Bx5MessageHeader) {
    private var msgSeq = 0

    fun buildFrame(commandBody: ByteArray): ByteArray {
        val headerBytes = header.copy(msgSeq = msgSeq++).serialize()
        val raw = headerBytes + commandBody
        val crc = Bx5Checksum.crc16(raw)
        val crcBytes = byteArrayOf(
            (crc and 0xFF).toByte(),
            (crc shr 8 and 0xFF).toByte(),
        )
        val withCrc = raw + crcBytes
        return Bx5ByteUtils.escape(withCrc)
    }
}
```

---

## Step 3.3 — Commands + Response Parser

### `Bx5Commands.kt`

Setiap command menghasilkan `ByteArray` yang menjadi body pada `buildFrame()`.

Commands yang perlu diimplementasi:

| Method | Fungsi |
|---|---|
| `buildPing()` | Cek koneksi + status controller |
| `buildProgramLock(type)` | LOCK / UNLOCK / SAVE_NO_POWER |
| `buildGetMemVolume()` | Cek memori tersedia |
| `buildSwitchScreen(on)` | Nyala/mati display |
| `buildStartFileTransf(name, len, overwrite)` | Mulai transfer file |
| `buildWriteFileBlock(offset, data)` | Kirim data per block |
| `buildEndFileTransf()` | Selesai transfer |
| `buildFileDelete(name)` | Hapus file |

### Enum `ProgramLockType`

```kotlin
enum class ProgramLockType {
    LOCK, UNLOCK, SAVE_NO_POWER, UNSAVE_NO_POWER
}
```

### `Bx5ResponseParser.kt`

Parse response yang sudah di-unescape:

```kotlin
sealed class ParsedResponse {
    data class Ack(val success: Boolean) : ParsedResponse()
    data class PingStatus(val result: PingResult) : ParsedResponse()
    data class MemVolume(val total: Int, val available: Int) : ParsedResponse()
    data class Error(val errorType: String, val message: String) : ParsedResponse()
    object CrcError : ParsedResponse()
    object Unknown : ParsedResponse()
}
```

> **Catatan**: Exact command byte IDs dan response format perlu diverifikasi
> dengan hardware. Referensi: `decompile-result/04-bx-protocol.md`.
> Jika command bytes tidak diketahui, gunakan serial traffic capture
> dari TJBX.exe sebagai ground truth.

---

## Step 3.4 — Bitmap Renderer + Color Encoder

### `Bx5BitmapRenderer.kt`

```kotlin
object Bx5BitmapRenderer {
    fun renderText(
        text: String,
        width: Int,
        height: Int,
        fontSize: Float,
        textColor: Int,        // ARGB color dari TextColor.argb
        fontName: String = "sans-serif",
    ): Bitmap {
        val paint = TextPaint().apply {
            textSize = fontSize
            typeface = Typeface.create(fontName, Typeface.NORMAL)
            isAntiAlias = false  // LED = pixel-perfect
            color = textColor
        }
        val textWidth = paint.measureText(text).toInt()
        val bitmapWidth = maxOf(textWidth, width)

        val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(text, 0f, yPos, paint)
        return bitmap
    }
}
```

### `Bx5ColorEncoder.kt`

Tiga encoding modes sesuai ColorType:

```kotlin
object Bx5ColorEncoder {
    fun encodeColorR(bitmap: Bitmap): ByteArray    // ColorType=1, monochrome
    fun encodeColorRG(bitmap: Bitmap): ByteArray   // ColorType=2, dual RG
    fun encodeColor565(bitmap: Bitmap): ByteArray  // ColorType=3, RGB565
    fun encode(bitmap: Bitmap, colorType: Int): ByteArray // dispatcher
}
```

Implementasi detail ada di `plan-poc-tjbx/03-protocol-detail.md` section 2.9.

Catatan penting untuk `encodeColorRG`:
- Output = `[Red layer][Green layer]`
- 8 pixel = 1 byte, MSB = leftmost pixel
- `bytesPerRow = (width + 7) / 8`
- Total per layer = `bytesPerRow * height`

---

## Step 3.5 — BX-5 Adapter (Orchestrator)

### `Bx5Adapter.kt` — `app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt`

Implements `LEDAdapter`. Key flow:

```kotlin
class Bx5Adapter(
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    private var frameBuilder: Bx5FrameBuilder? = null
    private var screenConfig: Bx5ScreenConfig = Bx5ScreenConfig()

    override suspend fun connect(portName: String, baudRate: Int, screenConfig: Bx5ScreenConfig?) {
        this.screenConfig = screenConfig ?: Bx5ScreenConfig()
        val header = Bx5MessageHeader(
            dstAddr = this.screenConfig.controllerAddress.toByte(),
            // ... other header fields from config
        )
        frameBuilder = Bx5FrameBuilder(header)
        return serialPortManager.connect(portName, baudRate)
    }

    override suspend fun ping(): Result<PingResult> {
        val frame = frameBuilder!!.buildFrame(Bx5Commands.buildPing())
        val response = serialPortManager.sendAndReceive(frame)
        return response.map { data ->
            val parsed = Bx5ResponseParser.parseResponse(data)
            // extract PingResult from parsed
        }
    }

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        // Full WriteProgram flow:
        // 1. ProgramLock(UNLOCK)
        // 2. Ping
        // 3. GetMemVolume
        // 4. DeletePrograms
        // 5. For each enabled section:
        //    a. Render text → Bitmap
        //    b. Encode color
        //    c. Generate BxProgramFile
        //    d. StartFileTransf → WriteFileBlock loop → EndFileTransf
        // 6. ProgramLock(SAVE_NO_POWER)
    }
}
```

### Error Handling

Setiap command-response pair harus:
1. Send command
2. Wait response (timeout 3s default)
3. Check ACK/NACK
4. If error → emit LogEntry.error + return Result.failure
5. If success → proceed to next step

---

## Step 3.6 — Wire Bx5Adapter ke App

Update `App.kt`:

```kotlin
class App : Application() {
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }

    fun createAdapter(type: AdapterType): LEDAdapter = when (type) {
        AdapterType.SIMPLE_TEXT -> SimpleTextAdapter(serialPortManager)
        AdapterType.BX_5 -> Bx5Adapter(serialPortManager)
    }
}
```

Update `MainViewModel` to use `createAdapter()` when adapter type changes.

---

## Validasi Phase 3 — Checklist

### Unit Tests ✅
- [x] CRC-16 test vector: `"123456789"` → `0x4B37` (`Bx5ChecksumTest.kt`)
- [x] Byte stuffing round-trip: `unescape(escape(data)) == data` (`Bx5ByteUtilsTest.kt`)
- [x] Frame builder produces valid structure (header + body + CRC) (`Bx5FrameBuilderTest.kt`)
- [x] Color encoder output size correct: `encodeColorRG` = `2 * bytesPerRow * height` (`Bx5ColorEncoderTest.kt`)
- [x] Message header serialize/deserialize (`Bx5MessageHeaderTest.kt`)
- [x] Command byte structure validation (`Bx5CommandsTest.kt`)

### Integration Tests (dengan hardware) ⏳
- [ ] Ping command → mendapat response → parse PingStatus berhasil
- [ ] WriteProgram → teks muncul di LED display
- [ ] Warna kuning, merah, hijau tampil benar
- [ ] Error handling: timeout → proper error message di UI
- [ ] Log menunjukkan TX/RX hex dump

---

## Implementation Notes (4 Nov 2026)

### Files Created

| File | Lines | Description |
|------|-------|-------------|
| `Bx5Checksum.kt` | 95 | CRC-16/MODBUS with full 256-entry lookup table |
| `Bx5ByteUtils.kt` | 134 | Escape/unescape + LE conversion utilities |
| `Bx5MessageHeader.kt` | 130 | Header with serialize/deserialize + constants |
| `Bx5FrameBuilder.kt` | 64 | Frame builder with auto-increment msgSeq |
| `Bx5Commands.kt` | 244 | All command builders (LED + OFS groups) |
| `Bx5ResponseParser.kt` | 258 | Response parser with sealed class hierarchy |
| `Bx5BitmapRenderer.kt` | 110 | Text to Bitmap with anti-alias OFF |
| `Bx5ColorEncoder.kt` | 145 | Mono/RG/RGB565 color encoding |
| `Bx5ProgramFile.kt` | 182 | Program file generator |
| `Bx5Adapter.kt` | 420 | Full WriteProgram flow orchestrator |

### Test Coverage

| Test File | Tests | All Pass |
|-----------|-------|----------|
| `Bx5ChecksumTest.kt` | 7 | ✅ |
| `Bx5ByteUtilsTest.kt` | 14 | ✅ |
| `Bx5FrameBuilderTest.kt` | 5 | ✅ |
| `Bx5CommandsTest.kt` | 8 | ✅ |
| `Bx5MessageHeaderTest.kt` | 5 | ✅ |
| `Bx5ColorEncoderTest.kt` | 5 | ✅ |

### Catatan Implementasi

1. ✅ **Command byte IDs** — Menggunakan best-effort mapping dari decompile result:
   - LED Group (0x01): Ping=0x00, ProgramLock=0x01, SwitchScreen=0x02
   - OFS Group (0x02): GetMemVolume=0x00, FileDelete=0x03, StartFileTransf=0x10, WriteFileBlock=0x11, EndFileTransf=0x12
   
2. ✅ **BxProgramFile format** — Implemented simplified format dengan:
   - File header (20 bytes): magic + metadata
   - Area descriptor (20 bytes): position, dimensions, mode
   - Pixel data (variable): encoded bitmap
   
3. ✅ **Screen dimensions** — Diambil dari `Bx5ScreenConfig` di connect()

4. ✅ **Bitmap width** — Auto-extend untuk text lebih panjang dari screen width (untuk scroll)

5. ✅ **Anti-alias** — Disabled via `TextPaint.isAntiAlias = false`

6. ✅ **ViewModel** — Added ping(), screenOn(), screenOff() quick actions

### Next: Phase 4 — Polish
Lanjut ke `phase-4-polish.md` untuk UI enhancements dan testing.
