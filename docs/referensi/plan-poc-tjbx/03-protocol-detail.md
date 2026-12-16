# PoC LED Display Controller — Protocol Implementation Detail

> **Bukan rujukan byte di kabel.** Bagian BX-5 di bawah masih memakai CRC-16/MODBUS. Byte yang panel terima ada di [05-protokol-frame.md](../../05-protokol-frame.md).

## 1. Simple Text Protocol

### Frame Format

```
$<BTID><color><static_text><color><dynamic_text>%
```

### SimpleTextFrameBuilder

```kotlin
object SimpleTextFrameBuilder {

    fun buildFrame(
        target: DisplayTarget,
        staticText: String,
        staticColor: TextColor,
        dynamicText: String,
        dynamicColor: TextColor,
    ): String {
        if (staticText.isBlank() && dynamicText.isBlank()) return ""
        return buildString {
            append(target.prefix)  // "$000", "$100", "$200"
            if (staticText.isNotBlank()) {
                append(staticColor.escape)  // "~", "{", "}"
                append(staticText)          // "1K|"
            }
            append(dynamicColor.escape)
            append(dynamicText)
            append('%')
        }
    }

    fun buildMultiFrame(payload: RunningTextPayload): String {
        return buildString {
            append(buildFrame(INDOOR, payload.indoor))
            append(buildFrame(SIDE, payload.side))
            append(buildFrame(FRONT_REAR, payload.frontRear))
        }
    }
}
```

### Contoh Output

| Input | Output |
|---|---|
| Indoor: "Menuju Blok M" (yellow) | `$000~Menuju Blok M%` |
| Side: static "1K\|" + dynamic "Cibubur - Blok M" | `$100~1K\|~Cibubur - Blok M%` |
| Multi-frame (3 target) | `$000~Menuju Blok M%$100~1K\|~Cibubur - Blok M%$200~1K\|~Cibubur - Blok M%` |

### Kirim via Serial

```kotlin
class SimpleTextAdapter(private val serial: SerialPortManager) : LEDAdapter {
    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        val frame = SimpleTextFrameBuilder.buildMultiFrame(payload)
        log(TX, frame.toByteArray())
        return serial.send(frame)
    }
}
```

---

## 2. ONBON BX-5 Protocol

### 2.1 Frame Structure

```
┌────────────────────────────────────────────────────────────────┐
│          BX-5 Protocol Frame (sebelum escape)                  │
├──────────────┬──────────────────┬──────────────────────────────┤
│   Header     │      Body        │          CRC-16              │
│  (variable)  │  (command data)  │         (2 bytes)            │
├──────────────┴──────────────────┴──────────────────────────────┤
│              ↓ Escape() ↓                                      │
│  Byte stuffing: 0xA5→0xA6,0x02 dan 0xA6→0xA6,0x01            │
├────────────────────────────────────────────────────────────────┤
│              → Serial TX                                       │
└────────────────────────────────────────────────────────────────┘
```

### 2.2 Header — BxMessageHeader

```kotlin
data class Bx5MessageHeader(
    val dstAddr: Byte = 0x01,          // Controller address (dari config)
    val srcAddr: Byte = 0xFE.toByte(), // Host address (fixed)
    val protocolVer: Byte = 0x02,      // PROTOCOL_5G
    val protocolType: Byte = 0x00,
    val deviceType: ByteArray,         // [0x52, 0x05] = BX-5 series
    val phyType: Byte = 0x00,         // RS232
    val msgSeq: Int = 0,              // Sequence number (auto increment)
    val frameLenMax: Int = 1024,      // Max frame size
    val encryptionType: Byte = 0x00,  // DEFAULT
    val randomNumber: Byte = 0x00,
    val secret: ByteArray = byteArrayOf(),
) {
    fun serialize(): ByteArray { /* pack fields into byte array */ }
}
```

### 2.3 CRC-16 Checksum

```kotlin
object Bx5Checksum {
    // CRC-16/MODBUS lookup table (256 entries × 2 bytes = 512 bytes)
    // Polynomial: 0x8005, Init: 0xFFFF, XorOut: 0x0000
    private val CRC16_TABLE: IntArray = intArrayOf(
        0x0000, 0xC0C1, 0xC181, 0x0140, 0xC301, 0x03C0, 0x0280, 0xC241,
        // ... 256 entries total
        // Dari decompile: ditemukan di $$method0x6000142-1
    )

    fun crc16(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = (crc ushr 8) xor CRC16_TABLE[(crc xor b.toInt()) and 0xFF]
        }
        return crc and 0xFFFF
    }
}
```

> **Catatan**: CRC-16 table perlu di-extract dari binary TJBX.exe. Alternatif:
> gunakan standard CRC-16/MODBUS polynomial — ONBON BX-5 menggunakan standar ini.

### 2.4 Byte Stuffing (Escape / Unescape)

```kotlin
object Bx5ByteUtils {
    private const val ESCAPE_MARKER: Byte = 0xA6.toByte()
    private const val ESCAPED_A5: Byte = 0x02    // 0xA6 0x02 → 0xA5
    private const val ESCAPED_A6: Byte = 0x01    // 0xA6 0x01 → 0xA6

    fun escape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        for (b in data) {
            when (b) {
                0xA5.toByte() -> {
                    buffer.add(ESCAPE_MARKER)
                    buffer.add(ESCAPED_A5)
                }
                ESCAPE_MARKER -> {
                    buffer.add(ESCAPE_MARKER)
                    buffer.add(ESCAPED_A6)
                }
                else -> buffer.add(b)
            }
        }
        return buffer.toByteArray()
    }

    fun unescape(data: ByteArray): ByteArray {
        val buffer = mutableListOf<Byte>()
        var i = 0
        while (i < data.size) {
            if (data[i] == ESCAPE_MARKER && i + 1 < data.size) {
                when (data[i + 1]) {
                    ESCAPED_A5 -> { buffer.add(0xA5.toByte()); i += 2 }
                    ESCAPED_A6 -> { buffer.add(ESCAPE_MARKER); i += 2 }
                    else -> { buffer.add(data[i]); i++ }
                }
            } else {
                buffer.add(data[i]); i++
            }
        }
        return buffer.toByteArray()
    }
}
```

### 2.5 Frame Builder

```kotlin
class Bx5FrameBuilder(private val header: Bx5MessageHeader) {

    private var msgSeq = 0

    fun buildFrame(commandBody: ByteArray): ByteArray {
        // 1. Serialize header with incremented sequence
        val headerBytes = header.copy(msgSeq = msgSeq++).serialize()

        // 2. Combine: header + body
        val raw = headerBytes + commandBody

        // 3. Calculate CRC-16 over raw
        val crc = Bx5Checksum.crc16(raw)
        val crcBytes = byteArrayOf(
            (crc and 0xFF).toByte(),
            (crc shr 8 and 0xFF).toByte()
        )

        // 4. Append CRC
        val withCrc = raw + crcBytes

        // 5. Escape
        return Bx5ByteUtils.escape(withCrc)
    }
}
```

### 2.6 Command Set — Bx5Commands

```mermaid
classDiagram
    class Bx5Commands {
        +buildPing() ByteArray
        +buildProgramLock(type: ProgramLockType) ByteArray
        +buildGetMemVolume() ByteArray
        +buildSwitchScreen(on: Boolean) ByteArray
        +buildStartFileTransf(fileName: String, fileLen: Int, overwrite: Boolean) ByteArray
        +buildWriteFileBlock(offset: Int, data: ByteArray) ByteArray
        +buildEndFileTransf() ByteArray
        +buildFileDelete(fileName: String) ByteArray
    }

    class ProgramLockType {
        <<enumeration>>
        LOCK
        UNLOCK
        SAVE_NO_POWER
        UNSAVE_NO_POWER
    }
```

### Command Bytes (dari decompile)

| Command | Group | Cmd ID | Keterangan |
|---|---|---|---|
| `led.Ping` | LED | TBD | Cek koneksi, return status controller |
| `led.ProgramLock` | LED | TBD | Lock/unlock/save program |
| `led.SwitchOnOffScreen` | LED | TBD | Nyala/mati display |
| `ofs.GetMemVolume` | OFS | TBD | Cek memori tersedia |
| `ofs.StartFileTransf` | OFS | TBD | Mulai transfer file |
| `ofs.WriteFileBlock` | OFS | TBD | Kirim data per block |
| `ofs.EndFileTransf` | OFS | TBD | Selesai transfer file |
| `ofs.FileDelete` | OFS | TBD | Hapus file di controller |

> **TBD**: Exact command byte IDs perlu diverifikasi saat testing dengan hardware.
> ONBON BX-5 SDK documentation (jika tersedia) bisa jadi referensi tambahan.

### 2.7 Response Parser

```kotlin
object Bx5ResponseParser {

    data class PingResult(
        val isConnected: Boolean,
        val controllerType: Byte = 0,
        val firmwareVersion: String = "",
        val screenWidth: Int = 0,
        val screenHeight: Int = 0,
        val colorType: Int = 0,
        val brightness: Int = 0,
        val isOn: Boolean = false,
    )

    data class MemVolumeResult(
        val totalMem: Int,
        val availableMem: Int,
    )

    fun parseResponse(escaped: ByteArray): ParsedResponse {
        // 1. Unescape
        val raw = Bx5ByteUtils.unescape(escaped)

        // 2. Verify CRC-16
        val payload = raw.sliceArray(0 until raw.size - 2)
        val receivedCrc = (raw[raw.size - 2].toInt() and 0xFF) or
                          ((raw[raw.size - 1].toInt() and 0xFF) shl 8)
        val calculatedCrc = Bx5Checksum.crc16(payload)
        if (receivedCrc != calculatedCrc) return ParsedResponse.CrcError

        // 3. Parse header
        val header = Bx5MessageHeader.deserialize(payload)

        // 4. Parse body based on response type
        return parseBody(header, body)
    }
}
```

### 2.8 Bitmap Renderer (Android Canvas)

```mermaid
flowchart LR
    A["Input<br/>'Menuju Halte X'<br/>font: 12px"] --> B["Android Canvas<br/>Paint + TextPaint"]
    B --> C["Measure text width<br/>paint.measureText()"]
    C --> D["Create Bitmap<br/>(width × height)"]
    D --> E["Canvas(bitmap)<br/>.drawText()"]
    E --> F["Bitmap.getPixels()"]
    F --> G{"ColorType?"}
    G -->|1 Mono| H["EncodeColorR"]
    G -->|2 RG| I["EncodeColorRG"]
    G -->|3 RGB565| J["EncodeColor565"]
    H --> K["byte[]"]
    I --> K
    J --> K
```

```kotlin
object Bx5BitmapRenderer {

    fun renderText(
        text: String,
        width: Int,
        height: Int,
        fontSize: Float,
        fontName: String = "sans-serif",  // Android equivalent of Tahoma
    ): Bitmap {
        // Measure text width
        val paint = TextPaint().apply {
            textSize = fontSize
            typeface = Typeface.create(fontName, Typeface.NORMAL)
            isAntiAlias = false  // LED = pixel-perfect, no anti-alias
            color = Color.WHITE
        }

        val textWidth = paint.measureText(text).toInt()
        val bitmapWidth = maxOf(textWidth, width)  // at least screen width

        val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)  // background

        // Vertical centering
        val yPos = (height / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(text, 0f, yPos, paint)

        return bitmap
    }
}
```

### 2.9 Color Encoder

```kotlin
object Bx5ColorEncoder {

    /**
     * Monochrome encoding (ColorType = 1).
     * 8 horizontal pixels = 1 byte. Left-to-right, top-to-bottom.
     * Pixel aktif = bit 1, non-aktif = bit 0.
     */
    fun encodeColorR(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8
        val result = ByteArray(bytesPerRow * height)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val isActive = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) > 0
                if (isActive) {
                    val byteIndex = y * bytesPerRow + x / 8
                    val bitIndex = 7 - (x % 8)
                    result[byteIndex] = (result[byteIndex].toInt() or (1 shl bitIndex)).toByte()
                }
            }
        }
        return result
    }

    /**
     * Dual-color Red-Green encoding (ColorType = 2).
     * Two separate layers: [Red layer bytes][Green layer bytes]
     * R=1,G=0 → Red | R=0,G=1 → Green | R=1,G=1 → Yellow | R=0,G=0 → Off
     */
    fun encodeColorRG(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8
        val layerSize = bytesPerRow * height
        val redLayer = ByteArray(layerSize)
        val greenLayer = ByteArray(layerSize)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val byteIndex = y * bytesPerRow + x / 8
                val bitIndex = 7 - (x % 8)

                if (r > 128) {
                    redLayer[byteIndex] = (redLayer[byteIndex].toInt() or (1 shl bitIndex)).toByte()
                }
                if (g > 128) {
                    greenLayer[byteIndex] = (greenLayer[byteIndex].toInt() or (1 shl bitIndex)).toByte()
                }
            }
        }
        return redLayer + greenLayer
    }

    /**
     * Full-color RGB565 encoding (ColorType = 3).
     * Each pixel = 2 bytes: RRRR RGGG GGGB BBBB
     */
    fun encodeColor565(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val result = ByteArray(width * height * 2)

        var offset = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val rgb565 = ((r shr 3) shl 11) or ((g shr 2) shl 5) or (b shr 3)
                result[offset++] = (rgb565 and 0xFF).toByte()
                result[offset++] = (rgb565 shr 8 and 0xFF).toByte()
            }
        }
        return result
    }

    /**
     * Encode bitmap sesuai color type dari config.
     */
    fun encode(bitmap: Bitmap, colorType: Int): ByteArray = when (colorType) {
        1 -> encodeColorR(bitmap)
        2 -> encodeColorRG(bitmap)
        3 -> encodeColor565(bitmap)
        else -> encodeColorRG(bitmap) // default RG
    }
}
```

### 2.10 BX-5 Adapter — Orchestrator

WriteProgram flow lengkap:

```mermaid
flowchart TD
    A["sendText(payload)"] --> B["Untuk setiap section<br/>yang punya text"]
    B --> C["ProgramLock(UNLOCK)"]
    C --> D{"ACK OK?"}
    D -->|No| ERR1["Return Error:<br/>UNLOCK_FAILED"]
    D -->|Yes| E["Ping()"]
    E --> F{"Connected?"}
    F -->|No| ERR2["Return Error:<br/>CONN_BROKEN"]
    F -->|Yes| G["GetMemVolume()"]
    G --> H{"Cukup memori?"}
    H -->|No| ERR3["Return Error:<br/>MEM_NOT_ENOUGH"]
    H -->|Yes| I["DeletePrograms()"]
    I --> J["BitmapRenderer.renderText()"]
    J --> K["ColorEncoder.encode(bitmap, colorType)"]
    K --> L["Generate BxProgramFile"]
    L --> M["StartFileTransf(fileName, fileLen)"]
    M --> N{"ACK OK?"}
    N -->|No| ERR4["Return Error:<br/>FILE_TRANSFER_FAILED"]
    N -->|Yes| O["Loop: WriteFileBlock(offset, block)"]
    O --> P{"All blocks sent?"}
    P -->|No| O
    P -->|Yes| Q["EndFileTransf()"]
    Q --> R["ProgramLock(SAVE_NO_POWER)"]
    R --> S["Return Success ✅"]

    style A fill:#2196F3,color:#fff
    style S fill:#4CAF50,color:#fff
    style ERR1 fill:#f44336,color:#fff
    style ERR2 fill:#f44336,color:#fff
    style ERR3 fill:#f44336,color:#fff
    style ERR4 fill:#f44336,color:#fff
```

### 2.11 Warna pada BX-5

Saat render bitmap untuk BX-5, warna dari `TextColor` enum di-mapping ke pixel color:

| TextColor | Bitmap Color | EncodeColorRG Result |
|---|---|---|
| `YELLOW(~)` | `Color(255, 255, 0)` — R=255, G=255 | R=1, G=1 → Yellow |
| `RED({)` | `Color(255, 0, 0)` — R=255, G=0 | R=1, G=0 → Red |
| `GREEN(})` | `Color(0, 255, 0)` — R=0, G=255 | R=0, G=1 → Green |

### 2.12 BxProgramFile Structure

```
BxProgramFile binary layout:
┌──────────────────────────────────────────┐
│ File Header                              │
│  - programType (PROGRAM)                 │
│  - programName ("P000")                  │
│  - displayMode (scroll left = default)   │
│  - speed (dari config, 1-8)             │
│  - stayTime                              │
├──────────────────────────────────────────┤
│ Area Definition                          │
│  - areaX, areaY (0, 0)                  │
│  - areaWidth, areaHeight (screen dims)  │
│  - colorType                             │
├──────────────────────────────────────────┤
│ Encoded Bitmap Data                      │
│  - byte[] dari ColorEncoder.encode()     │
└──────────────────────────────────────────┘
```

> **Catatan**: Exact byte layout dari BxProgramFile perlu diverifikasi.
> ONBON menyediakan SDK (LedShowTool / BxSDK) yang bisa jadi referensi
> untuk field positions dan sizes.

---

## 3. Serial Layer — Bidirectional Communication

### BidirectionalSerialController

```kotlin
class BidirectionalSerialController : SerialHelper() {

    private val _responseFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val responseFlow: SharedFlow<ByteArray> = _responseFlow.asSharedFlow()

    override fun onDataReceived(comRecData: ByteArray) {
        // Emit received data ke flow (berbeda dari OBU yang ignore)
        _responseFlow.tryEmit(comRecData)
    }
}
```

### SerialPortManager

```kotlin
class SerialPortManager(
    private val serialModuleAccess: SerialModuleAccess,
) {
    private val controller = BidirectionalSerialController()

    private val _logFlow = MutableSharedFlow<LogEntry>(extraBufferCapacity = 256)
    val logFlow: SharedFlow<LogEntry> = _logFlow.asSharedFlow()

    fun listPorts(): List<String> {
        return serialModuleAccess.getListPort()
            .filterNotNull()
            .filter { it != "unknown" }
    }

    suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
        return suspendCancellableCoroutine { cont ->
            serialModuleAccess.connect(controller, portName, baudRate) { ok, msg ->
                if (ok) cont.resume(Result.success(Unit))
                else cont.resume(Result.failure(Exception(msg)))
            }
        }
    }

    suspend fun send(data: ByteArray): Result<Unit> {
        _logFlow.emit(LogEntry.tx(data))
        return try {
            // Gunakan SerialHelper.send(ByteArray) langsung — support binary data
            // BUKAN SerialModuleAccess.sendDataSerial(String) yang text-only
            controller.send(data)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Wait for response with timeout */
    suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long = 3000,
    ): Result<ByteArray> {
        _logFlow.emit(LogEntry.tx(data))
        send(data)
        return withTimeoutOrNull(timeoutMs) {
            controller.responseFlow.first().also { raw ->
                // ReadThread prepend nPort byte di index [0]
                // Actual serial data mulai dari index 1
                val payload = raw.copyOfRange(1, raw.size)
                _logFlow.emit(LogEntry.rx(payload))
            }
        }?.let { raw ->
            val payload = raw.copyOfRange(1, raw.size)
            Result.success(payload)
        } ?: Result.failure(TimeoutException("No response within ${timeoutMs}ms"))
    }

    fun disconnect() {
        if (controller.isOpen) {
            controller.destroySend()
            controller.close()
        }
    }
}
```

> **Resolved**: Library serial-port (local module) mendukung binary send via
> `SerialHelper.send(ByteArray)` yang menulis langsung ke `OutputStream`.
> Untuk BX-5 protocol, gunakan method ini — **BUKAN** `SerialModuleAccess.sendDataSerial(String)`
> yang mengkonversi via `DataFormatUtils.getBytes()` (UTF-8 encoding, tidak cocok untuk binary).
>
> **Catatan ReadThread**: Data yang diterima di `onDataReceived(comRecData)` memiliki
> format `[nPort][payload...]` — byte pertama adalah port index, data serial sebenarnya
> mulai dari index 1. Ini karena `ReadThread` melakukan:
> ```
> bRec[0] = nPort
> System.arraycopy(buffer, 0, bRec, 1, size)
> ```
