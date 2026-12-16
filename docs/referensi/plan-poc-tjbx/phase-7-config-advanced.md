# Phase 7: Config Persistence & Advanced Features — AI Agent Execution Plan

> **Estimasi**: 1.5 hari
> **Prasyarat**: Phase 6 selesai (Bridge mode working)
> **Output**: Persistent config, file management, DeviceType support, parity TJBX.exe
> **Tujuan**: Tutup semua gap tersisa agar POC setara penuh dengan TJBX.exe

---

## Latar Belakang

Setelah Phase 5 (Multi-Screen) dan Phase 6 (Bridge Mode), tersisa beberapa
fitur TJBX.exe yang belum ter-implementasi:

| Gap | Deskripsi | Prioritas |
|-----|-----------|-----------|
| Config Persistence | TJBX.exe baca config dari TJBX.txt (XML), POC in-memory | **High** |
| ReadDirBlock | List file di controller, berguna untuk diagnostik | Medium |
| DeviceType | Support BX-U2 selain BX-5 R5 | Medium |
| Font Matching | TJBX.exe pakai Tahoma, POC pakai sans-serif | Low |
| Memory Check | Verifikasi memori cukup sebelum transfer | Medium |
| Ping All Screens | Ping per-screen di multi-screen mode | Medium |

---

## Step 7.1 — Config Persistence (JSON)

### Tujuan

Simpan dan load konfigurasi screen, port, dan bridge settings ke file JSON.
Format mirror dari TJBX.txt tapi dalam JSON (lebih natural di Android).

### Buat `ConfigRepository.kt`

File: `app/src/main/kotlin/com/tije/led/poc/data/ConfigRepository.kt`

```kotlin
package com.tije.led.poc.data

import android.content.Context
import com.tije.led.poc.domain.model.ScreenDefinition
import com.tije.led.poc.serial.DualPortManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Repository untuk simpan/load konfigurasi ke JSON file.
 *
 * File disimpan di app internal storage:
 * - /data/data/com.tije.led.poc/files/config.json
 *
 * Struktur mirror dari TJBX.txt:
 * - BTPort settings
 * - RTPort settings
 * - List of Screen definitions
 */
class ConfigRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val configFile: File
        get() = File(context.filesDir, "config.json")

    /**
     * Save configuration ke file.
     */
    fun save(config: AppConfig) {
        val jsonStr = json.encodeToString(AppConfig.serializer(), config)
        configFile.writeText(jsonStr)
    }

    /**
     * Load configuration dari file.
     * Returns null jika file tidak ada atau corrupt.
     */
    fun load(): AppConfig? {
        return try {
            if (configFile.exists()) {
                val jsonStr = configFile.readText()
                json.decodeFromString(AppConfig.serializer(), jsonStr)
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Load configuration, atau return default jika tidak ada.
     */
    fun loadOrDefault(): AppConfig = load() ?: AppConfig.DEFAULT

    /**
     * Delete config file (reset ke default).
     */
    fun reset() {
        if (configFile.exists()) configFile.delete()
    }
}
```

### Buat `AppConfig.kt`

File: `app/src/main/kotlin/com/tije/led/poc/data/AppConfig.kt`

```kotlin
package com.tije.led.poc.data

import kotlinx.serialization.Serializable

/**
 * Konfigurasi aplikasi yang di-persist ke JSON.
 *
 * Mirror dari TJBX.txt structure:
 * <Configuration>
 *   <BTPort>VSP1</BTPort>
 *   <RTPort>COM5</RTPort>
 *   <Screens>...</Screens>
 * </Configuration>
 */
@Serializable
data class AppConfig(
    val btPort: PortConfig = PortConfig(baudRate = 57600),
    val rtPort: PortConfig = PortConfig(baudRate = 2400),
    val screens: List<ScreenConfig> = emptyList(),
    val bridgeAutoStart: Boolean = false,
    val lastAdapterType: String = "SIMPLE_TEXT",
) {
    companion object {
        val DEFAULT = AppConfig(
            screens = listOf(
                ScreenConfig(
                    id = 1,
                    btid = "\$000",
                    width = 96,
                    height = 16,
                    fontSize = 12,
                    colorType = 2,
                    scrollSpeed = 4,
                    controllerAddress = 1,
                    label = "Default Screen",
                ),
            ),
        )

        /** Config yang mirror TJBX.txt aktual dari bus B586 */
        val STANDARD_BUS = AppConfig(
            btPort = PortConfig(baudRate = 57600),
            rtPort = PortConfig(baudRate = 2400),
            screens = listOf(
                ScreenConfig(1, "\$100", 128, 32, 28, 2, 2, 1, "Depan"),
                ScreenConfig(2, "\$000", 96, 16, 12, 2, 4, 2, "Dalam"),
                ScreenConfig(3, "\$100", 96, 16, 12, 2, 4, 3, "Samping Kiri"),
                ScreenConfig(4, "\$100", 96, 16, 12, 2, 4, 4, "Samping Kanan"),
            ),
        )
    }
}

@Serializable
data class PortConfig(
    val portName: String = "",
    val baudRate: Int = 57600,
)

@Serializable
data class ScreenConfig(
    val id: Int = 1,
    val btid: String = "\$000",
    val width: Int = 96,
    val height: Int = 16,
    val fontSize: Int = 12,
    val colorType: Int = 2,
    val scrollSpeed: Int = 4,
    val controllerAddress: Int = 1,
    val label: String = "",
    val enabled: Boolean = true,
    val deviceType: String = "BX5_R5", // "BX5_R5" | "BX_U2"
)
```

### Contoh JSON Output

```json
{
  "btPort": {
    "portName": "/dev/ttyS1",
    "baudRate": 57600
  },
  "rtPort": {
    "portName": "/dev/ttyS0",
    "baudRate": 2400
  },
  "screens": [
    {
      "id": 1,
      "btid": "$100",
      "width": 128,
      "height": 32,
      "fontSize": 28,
      "colorType": 2,
      "scrollSpeed": 2,
      "controllerAddress": 1,
      "label": "Depan",
      "enabled": true,
      "deviceType": "BX5_R5"
    },
    {
      "id": 2,
      "btid": "$000",
      "width": 96,
      "height": 16,
      "fontSize": 12,
      "colorType": 2,
      "scrollSpeed": 4,
      "controllerAddress": 2,
      "label": "Dalam",
      "enabled": true,
      "deviceType": "BX5_R5"
    }
  ],
  "bridgeAutoStart": false,
  "lastAdapterType": "BX_5_MULTI"
}
```

### Gradle Dependency

```kotlin
// Tambahkan di app/build.gradle.kts:
plugins {
    kotlin("plugin.serialization")
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}
```

### Wire ke ViewModel

```kotlin
// Di MainViewModel:
private val configRepo = ConfigRepository(app)

init {
    // Load saved config on startup
    val savedConfig = configRepo.loadOrDefault()
    applyConfig(savedConfig)
}

fun saveConfig() {
    val config = buildConfigFromState()
    configRepo.save(config)
}

// Auto-save saat user mengubah settings
fun setAdapterType(type: AdapterType) {
    // ... existing logic ...
    saveConfig()
}
```

---

## Step 7.2 — ReadDirBlock (File Listing)

### Tujuan

Tampilkan daftar file yang ada di controller (program, config, dll).
Berguna untuk diagnostik: "apakah program sudah terkirim?"

### Perubahan di `Bx5Adapter` / `MultiScreenBx5Adapter`

```kotlin
/**
 * List files on the controller.
 *
 * @param fileType Type of files to list (default: PROGRAM)
 * @return List of file names on controller
 */
suspend fun listFiles(
    fileType: FileType = FileType.PROGRAM,
): Result<List<String>> {
    val builder = frameBuilder
        ?: return Result.failure(IllegalStateException("Not connected"))

    // StartReadDir
    val startResult = sendCommand(builder, Bx5Commands.buildStartReadDir(fileType))
    if (startResult.isFailure) return Result.failure(startResult.exceptionOrNull()!!)

    // ReadDirBlock loop
    val allFiles = mutableListOf<String>()
    var blockIndex = 0
    var hasMore = true

    while (hasMore) {
        val blockResult = sendCommand(builder, Bx5Commands.buildReadDirBlock(blockIndex))
        blockResult.fold(
            onSuccess = { parsed ->
                when (parsed) {
                    is ParsedResponse.DirBlock -> {
                        allFiles.addAll(parsed.fileNames)
                        hasMore = parsed.hasMore
                        blockIndex++
                    }
                    else -> hasMore = false
                }
            },
            onFailure = { hasMore = false },
        )
    }

    return Result.success(allFiles)
}
```

### UI: File List di ConfigScreen

Tambahkan button "📂 List Files" di Quick Actions section:

```kotlin
OutlinedButton(
    onClick = onListFiles,
    enabled = isConnected,
) {
    Text("📂 FILES")
}
```

Setelah list files, tampilkan card:

```
┌─ Controller Files ────────────────────┐
│ 📄 P000.PRG   (program)              │
│ 📄 P001.PRG   (program)              │
│                                        │
│ Total: 2 files                         │
└────────────────────────────────────────┘
```

---

## Step 7.3 — DeviceType Support

### Tujuan

TJBX.exe mendukung 2 tipe controller:

| DeviceType | Base64 | Bytes | Chip Series |
|-----------|--------|-------|-------------|
| BX-5 R5 | `UgU=` | `0x52, 0x05` | ONBON BX-5 series (current) |
| BX-U2 | `VQI=` | `0x55, 0x02` | ONBON BX-U2 series |

### Perubahan

#### `Bx5MessageHeader.kt`

```kotlin
companion object {
    // Device types
    val DEVICE_TYPE_BX5_R5 = byteArrayOf(0x52, 0x05)
    val DEVICE_TYPE_BX_U2 = byteArrayOf(0x55, 0x02)
}
```

#### `DeviceType` enum

```kotlin
enum class DeviceType(
    val label: String,
    val bytes: ByteArray,
    val base64: String,
) {
    BX5_R5("ONBON BX-5 (R5)", byteArrayOf(0x52, 0x05), "UgU="),
    BX_U2("ONBON BX-U2", byteArrayOf(0x55, 0x02), "VQI="),
}
```

#### `ScreenConfig` → tambah `deviceType`

Sudah di-cover di Step 7.1 (`deviceType: String` di `ScreenConfig`).

#### Frame Builder

Saat buat `Bx5FrameBuilder`, gunakan device type dari screen config:

```kotlin
val deviceBytes = when (screen.deviceType) {
    "BX_U2" -> Bx5MessageHeader.DEVICE_TYPE_BX_U2
    else -> Bx5MessageHeader.DEVICE_TYPE_BX5_R5
}

val header = Bx5MessageHeader(
    dstAddr = screen.controllerAddress.toByte(),
    deviceType = deviceBytes,
)
```

---

## Step 7.4 — Memory Verification

### Tujuan

TJBX.exe cek memori controller sebelum transfer file:
- `GetMemVolume` → `ReturnMemVolume(total, available)`
- Jika `available < fileSize` → abort dengan error "MEM not enough"

### Perubahan di WriteProgram Flow

```kotlin
// Step 3: Check memory (sudah ada, tapi belum verifikasi)
emitStatus("Checking memory...")
val memResult = getMemoryVolume(builder)
memResult.fold(
    onSuccess = { memVolume ->
        val needed = programFile.data.size
        if (memVolume.availableBytes < needed) {
            return Result.failure(
                Bx5ProtocolException(
                    "MEM not enough: need $needed bytes, " +
                    "available ${memVolume.availableBytes} of ${memVolume.totalBytes}"
                )
            )
        }
        emitStatus("Memory OK: ${memVolume.availableBytes}/${memVolume.totalBytes} bytes available")
    },
    onFailure = {
        emitStatus("Warning: Could not check memory, continuing anyway...")
    },
)
```

---

## Step 7.5 — Ping All Screens

### Tujuan

Di multi-screen mode, ping semua screen dan tampilkan status per-screen.

### Perubahan di `MultiScreenBx5Adapter`

```kotlin
/**
 * Ping semua enabled screens.
 *
 * @return Map dari screen ID ke PingResult
 */
suspend fun pingAll(): Map<Int, PingResult> {
    val results = mutableMapOf<Int, PingResult>()

    for (screen in screens.filter { it.enabled }) {
        val builder = frameBuilders[screen.controllerAddress] ?: continue

        try {
            val frame = builder.buildFrame(Bx5Commands.buildPing())
            val response = serialPortManager.sendAndReceive(frame, commandTimeoutMs)

            response.fold(
                onSuccess = { data ->
                    val unescaped = Bx5ByteUtils.unescape(data)
                    val parsed = Bx5ResponseParser.parseResponse(unescaped)
                    results[screen.id] = when (parsed) {
                        is ParsedResponse.PingStatus -> PingResult(
                            isConnected = true,
                            controllerType = "BX-5 (type=${parsed.controllerType})",
                            firmwareVersion = parsed.firmwareVersion,
                            screenWidth = parsed.screenWidth,
                            screenHeight = parsed.screenHeight,
                            colorType = parsed.colorType,
                            brightness = parsed.brightness,
                            isOn = parsed.isOn,
                            baudRate = parsed.baudrate,
                        )
                        else -> PingResult(isConnected = true, controllerType = "ACK")
                    }
                },
                onFailure = {
                    results[screen.id] = PingResult(
                        isConnected = false,
                        controllerType = "Error: ${it.message}",
                    )
                },
            )
        } catch (e: Exception) {
            results[screen.id] = PingResult(
                isConnected = false,
                controllerType = "Error: ${e.message}",
            )
        }

        delay(interCommandDelayMs) // Delay between pings
    }

    return results
}
```

### UI: Multi-Ping Result

```
┌─ Ping All Screens ────────────────────┐
│ Screen 1 (Depan)     ✅ Connected     │
│   BX-5 R5, 128×32, v2.1.3            │
│                                        │
│ Screen 2 (Dalam)     ✅ Connected     │
│   BX-5 R5, 96×16, v2.1.3             │
│                                        │
│ Screen 3 (Samping L) ❌ No Response   │
│                                        │
│ Screen 4 (Samping R) ✅ Connected     │
│   BX-5 R5, 96×16, v2.1.3             │
│                                        │
│ Result: 3/4 screens online             │
└────────────────────────────────────────┘
```

---

## Step 7.6 — Font Matching (Best Effort)

### Tujuan

TJBX.exe menggunakan font **Tahoma** (.NET GDI+). Android tidak punya Tahoma.
Best effort: gunakan font yang paling mirip secara visual.

### Opsi

| Opsi | Font | Keterangan |
|------|------|------------|
| 1 | **sans-serif** (default) | Roboto — cukup mirip, sudah dipakai |
| 2 | **sans-serif-condensed** | Lebih narrow, mirip Tahoma di ukuran kecil |
| 3 | **Custom TTF** | Bundle Tahoma.ttf di assets (licensing concern) |

### Rekomendasi

Gunakan **sans-serif** (Roboto) sebagai default. Tambahkan opsi font di
`ScreenDefinition` untuk user yang ingin customize:

```kotlin
data class ScreenDefinition(
    // ... existing fields ...
    val fontFamily: String = "sans-serif", // "sans-serif", "serif", "monospace"
)
```

Implemen di `Bx5BitmapRenderer`:

```kotlin
fun renderText(
    text: String,
    width: Int,
    height: Int,
    fontSize: Float,
    textColor: Int,
    fontName: String = "sans-serif", // ← sudah ada parameter ini
): Bitmap { ... }
```

Tidak ada perubahan besar yang diperlukan — parameter sudah tersedia.

---

## Ringkasan File yang Perlu Dibuat / Diubah

### File Baru

| File | Deskripsi |
|------|-----------|
| `data/ConfigRepository.kt` | Simpan/load config ke JSON |
| `data/AppConfig.kt` | Data class konfigurasi + serialization |

### File yang Diubah

| File | Perubahan |
|------|-----------|
| `domain/adapter/Bx5Adapter.kt` | Tambah `listFiles()`, perbaiki memory check |
| `domain/adapter/MultiScreenBx5Adapter.kt` | Tambah `pingAll()`, DeviceType support |
| `domain/model/ScreenDefinition.kt` | Tambah `deviceType`, `fontFamily` |
| `protocol/bx5/Bx5MessageHeader.kt` | Tambah `DEVICE_TYPE_BX_U2` constant |
| `protocol/bx5/Bx5ResponseParser.kt` | Perbaiki `DirBlock` parsing |
| `viewmodel/MainViewModel.kt` | Wire ConfigRepository, auto-save |
| `ui/screen/ConfigScreen.kt` | Tambah "List Files" button, multi-ping result |
| `app/build.gradle.kts` | Tambah kotlinx-serialization dependency |

---

## Validasi Phase 7 — Checklist

### Config Persistence
- [ ] Config disimpan saat user ubah settings (auto-save)
- [ ] Config di-load saat app start (restore last state)
- [ ] Reset config → kembali ke default
- [ ] JSON file valid dan human-readable
- [ ] Screen definitions survive app restart

### ReadDirBlock
- [ ] "List Files" button menampilkan daftar file di controller
- [ ] Handle empty directory (no files)
- [ ] Handle controller yang tidak merespons

### DeviceType
- [ ] BX-5 R5 frame header menggunakan `0x52, 0x05`
- [ ] BX-U2 frame header menggunakan `0x55, 0x02`
- [ ] Screen config bisa pilih device type per screen

### Memory Check
- [ ] GetMemVolume → cek available vs needed
- [ ] Abort transfer jika memory tidak cukup
- [ ] Tampilkan error "MEM not enough" di UI

### Ping All
- [ ] Ping semua screen → tampilkan status per-screen
- [ ] Screen yang offline ditandai merah
- [ ] Delay antar ping agar tidak overwhelm serial bus

### Overall TJBX.exe Parity
- [ ] ✅ Simple Text Protocol (Phase 2)
- [ ] ✅ BX-5 Binary Protocol — full WriteProgram flow (Phase 3)
- [ ] ✅ Color encoding — Mono, RG, RGB565 (Phase 3)
- [ ] ✅ Sample data presets (Phase 3B)
- [ ] ✅ Smart baud rate defaults (Phase 3B)
- [ ] ✅ Multi-screen BTID routing (Phase 5)
- [ ] ✅ Bridge / daemon mode (Phase 6)
- [ ] ✅ Config persistence (Phase 7)
- [ ] ✅ File listing on controller (Phase 7)
- [ ] ✅ DeviceType BX-5 R5 + BX-U2 (Phase 7)
- [ ] ✅ Memory verification before transfer (Phase 7)
- [ ] ✅ Ping all screens (Phase 7)

---

## Catatan untuk AI Agent

1. **kotlinx-serialization** perlu plugin Gradle. Tambahkan di `build.gradle.kts`:
   ```kotlin
   plugins {
       kotlin("plugin.serialization") version "<kotlin-version>"
   }
   ```

2. **Config auto-save** jangan terlalu agresif — debounce 1 detik setelah
   perubahan terakhir agar tidak spam disk I/O.

3. **ReadDirBlock parsing** — response format mungkin perlu fine-tuning karena
   `ParsedResponse.DirBlock` belum pernah ditest dengan hardware. Tambahkan
   proper error handling.

4. **DeviceType per screen** — dalam konfigurasi real, semua screen di satu bus
   biasanya tipe sama. Tapi tetap support mixed untuk fleksibilitas.

5. **Setelah Phase 7 selesai** → POC sudah **feature-parity** dengan TJBX.exe.
   Selanjutnya tinggal testing end-to-end dengan hardware real. 🎉

---

## Ringkasan Seluruh Roadmap

```
Phase 1  ✅  Foundation (project setup, serial port, UI skeleton)
Phase 2  ✅  Simple Text Protocol ($000~text%)
Phase 3  ✅  BX-5 Binary Protocol (WriteProgram, CRC, Color Encoding)
Phase 3B ✅  Sample Data + Smart Baud Rate + UI Enhancements
Phase 4  ⏳  Polish & Testing (LogScreen, ConfigScreen, Quick Actions)
Phase 5  📋  Multi-Screen & BTID Routing (4 screen fisik)
Phase 6  📋  Bridge / Daemon Mode (auto-listen, foreground service)
Phase 7  📋  Config Persistence & Advanced (JSON config, DeviceType, file list)

Coverage setelah Phase 7:
TJBX.exe Core Functions ██████████████████  ~95-100% ✅
```
