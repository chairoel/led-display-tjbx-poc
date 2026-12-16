# PoC LED Display Controller — Implementation Steps

## Progress Summary

| Phase | Status | Completed | Commit | Notes |
|-------|--------|-----------|--------|-------|
| Phase 1: Foundation | ✅ Done | 4 Nov 2026 | `1bb6f42` | AGP/Kotlin versi disesuaikan |
| Phase 2: Simple Text | ✅ Code Done | 4 Nov 2026 | `e97a7a2` | Pending: unit test, hardware test |
| Phase 3: BX-5 Protocol | ✅ Code Done | 4 Nov 2026 | `b1890ca` | 22 files, 3164 lines, 44 unit tests |
| Phase 3B: Enhancements | ⏳ Pending | - | - | Sample data, smart defaults, baud rate info |
| Phase 4: Polish | ⏳ Pending | - | - | |

---

## Roadmap Overview

```mermaid
flowchart LR
    subgraph P1["Phase 1: Foundation ✅"]
        direction TB
        P1A["Project setup + deps"] --> P1B["Domain models"]
        P1B --> P1C["Serial layer\nbidirectional"]
    end

    subgraph P2["Phase 2: Simple Text ✅"]
        direction TB
        P2A["SimpleTextFrameBuilder"] --> P2B["SimpleTextAdapter"]
        P2B --> P2C["Basic UI\nSendText + Config"]
    end

    subgraph P3["Phase 3: BX-5 Protocol ✅"]
        direction TB
        P3A["Checksum + ByteUtils"] --> P3B["FrameBuilder + Header"]
        P3B --> P3C["Commands + ResponseParser"]
        P3C --> P3D["BitmapRenderer\n+ ColorEncoder"]
        P3D --> P3E["Bx5Adapter\norchestrator"]
    end

    subgraph P3B["Phase 3B: Enhancements ⏳"]
        direction TB
        P3B1["Sample Data\nPresets"] --> P3B2["Smart Default\nBaud Rate"]
        P3B2 --> P3B3["Baud Rate\nInfo Banner"]
    end

    subgraph P4["Phase 4: Polish ⏳"]
        direction TB
        P4A["LogScreen"] --> P4B["Config UI BX-5"]
        P4B --> P4C["Quick actions\nPing / On / Off"]
        P4C --> P4D["Testing + bug fix"]
    end

    P1 --> P2 --> P3 --> P3B --> P4

    style P1 fill:#2E7D32,color:#fff
    style P2 fill:#2E7D32,color:#fff
    style P3 fill:#2E7D32,color:#fff
    style P3B fill:#FF6F00,color:#fff
    style P4 fill:#6A1B9A,color:#fff
```

---

## Prasyarat Development Environment

Sebelum mulai, pastikan tools berikut sudah ter-install:

| Tool | Versi | Keterangan |
|---|---|---|
| Android Studio | **Panda 4 (2025.3.4 Patch 1)** | Bundled AGP 9.2.1, Kotlin 2.2.10 |
| JDK | **21** (bundled AS) / build: 17+ | `compileOptions.sourceCompatibility = JavaVersion.VERSION_17` |
| Gradle | **9.4.1** | Minimum untuk AGP 9.2; diset via `gradle-wrapper.properties` |
| Android NDK | Terbaru via SDK Manager | Dibutuhkan untuk compile `SerialPort.c` (JNI native code) |
| CMake | 3.22.1 | Dibutuhkan oleh `serial-port/src/main/cpp/CMakeLists.txt` |
| Android SDK | compileSdk 36, minSdk 24 | API 36 platform |

> **Install NDK + CMake**: Android Studio → Settings → SDK Manager → SDK Tools tab
> → centang "NDK (Side by side)" dan "CMake" → Apply

---

## Phase 1: Foundation (Estimasi: 1 hari)

### Step 1.1 — Copy Serial Port Module (As-Is)

- [ ] Copy folder serial-port library ke dalam project
  ```bash
  # Source: repo lokal serial-port
  cp -r /Users/chairulamri/Documents/Transjakarta/AndroidLibrary/serial-port/serial-port \
        led-display-poc/serial-port
  ```
- [ ] Bersihkan build artifacts dari copy (folder `build/`, `.cxx/`)
  ```bash
  cd led-display-poc/serial-port
  rm -rf build .cxx .gradle .DS_Store
  ```
- [ ] **JANGAN modifikasi** `serial-port/build.gradle.kts` — keep as-is
  (publish config dan `kotlinOptions` tetap ada; tidak mengganggu build)
- [ ] Register module di `settings.gradle.kts`:
  ```kotlin
  include(":serial-port")
  ```
- [ ] Tambahkan dependency di `app/build.gradle.kts`:
  ```kotlin
  dependencies {
      implementation(project(":serial-port"))
  }
  ```

### Step 1.2 — Project Setup

- [ ] Buat Android project baru `led-display-poc`
  - Package: `com.tije.led.poc`
  - Min SDK 24, Target SDK 36
  - Kotlin DSL, Version Catalog
- [ ] Setup `libs.versions.toml` dengan dependencies:
  ```toml
  [versions]
  # Sesuai AS Panda 4 (2025.3.4 Patch 1)
  agp = "9.2.1"
  kotlin = "2.2.10"
  compose-bom = "2026.06.01"
  lifecycle = "2.10.0"
  coroutines = "1.11.0"
  coreKtx = "1.17.0"
  activity-compose = "1.13.0"
  navigation-compose = "2.9.8"

  [plugins]
  android-application = { id = "com.android.application", version.ref = "agp" }
  android-library = { id = "com.android.library", version.ref = "agp" }
  kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
  compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }

  [libraries]
  # Serial-port module dependency (shared — dipakai juga oleh serial-port/build.gradle.kts)
  androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "coreKtx" }

  # Compose
  compose-bom = { module = "androidx.compose:compose-bom", version.ref = "compose-bom" }
  compose-material3 = { module = "androidx.compose.material3:material3" }
  compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
  compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
  compose-material-icons-extended = { module = "androidx.compose.material:material-icons-extended" }
  activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activity-compose" }

  # Lifecycle
  lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
  lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }

  # Navigation
  navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigation-compose" }

  # Coroutines
  coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
  coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
  ```
  > **Penting**: `agp`, `kotlin`, `coreKtx`, dan plugin entries (`android-library`, `kotlin-android`)
  > HARUS ada karena `serial-port/build.gradle.kts` menggunakan `alias(libs.plugins.*)` dan
  > `libs.androidx.core.ktx`. Kalau tidak ada, build serial-port module akan gagal.
  >
  > **Lifecycle 2.10.0** (bukan 2.11.0) — karena 2.11.0 membutuhkan compileSdk 37.
  > Kita pakai compileSdk 36 agar konsisten dengan serial-port module.
- [ ] Setup `settings.gradle.kts`
  ```kotlin
  dependencyResolutionManagement {
      repositories {
          google()
          mavenCentral()
          // Jitpack TIDAK diperlukan — serial-port sudah local module
      }
  }
  include(":app")
  include(":serial-port")
  ```

### Step 1.3 — Domain Models

- [ ] `DisplayTarget.kt`
  ```kotlin
  enum class DisplayTarget(val prefix: String, val label: String) {
      INDOOR("\$000", "Indoor"),
      SIDE("\$100", "Side"),
      FRONT_REAR("\$200", "Front/Rear"),
  }
  ```
- [ ] `TextColor.kt`
  ```kotlin
  enum class TextColor(val escape: String, val label: String, val argb: Int) {
      YELLOW("~", "Yellow", 0xFFFFFF00.toInt()),
      RED("{", "Red", 0xFFFF0000.toInt()),
      GREEN("}", "Green", 0xFF00FF00.toInt()),
  }
  ```
- [ ] `AdapterType.kt`, `RunningTextPayload.kt`, `ConnectionConfig.kt`,
      `Bx5ScreenConfig.kt`, `LogEntry.kt`

### Step 1.4 — Serial Layer

- [ ] `BidirectionalSerialController.kt` — extends `SerialHelper`
  - Override `onDataReceived()` → emit ke `SharedFlow<ByteArray>`
  - **Catatan**: data dari `onDataReceived` format `[nPort][payload...]`
    byte pertama = port index, skip saat parsing response
- [ ] `SerialPortManager.kt` — wrapper di atas `SerialModuleAccess`
  - `listPorts()` — via `serialModuleAccess.getListPort()`
  - `connect()` — via `serialModuleAccess.connect()`
  - `send(ByteArray)` — via `controller.send(ByteArray)` langsung
    (BUKAN `sendDataSerial(String)` — agar support binary BX-5)
  - `sendAndReceive()` — send + collect response dari `responseFlow` + strip nPort byte
  - `disconnect()` — via `controller.close()`
  - Emit `LogEntry` pada setiap TX/RX

**Validasi Phase 1:**
- [ ] App bisa build dan run (termasuk serial-port native build via NDK)
- [ ] `listPorts()` return daftar port serial
- [ ] Bisa connect + disconnect ke serial port

---

## Phase 2: Simple Text Adapter (Estimasi: 1 hari)

### Step 2.1 — SimpleTextFrameBuilder

- [ ] Build frame `$BTID<color><text>%`
- [ ] Support multi-frame (concat 3 targets)
- [ ] Unit test: verify output string exact match

### Step 2.2 — SimpleTextAdapter

- [ ] Implement `LEDAdapter` interface
- [ ] `connect()` → serial connect
- [ ] `sendText()` → build frame string → serial send
- [ ] `ping()` → cek `controller.isOpen`
- [ ] `disconnect()` → serial close
- [ ] Log setiap TX

### Step 2.3 — Basic UI

- [ ] `MainActivity.kt` + `App.kt` (manual DI)
- [ ] `MainScreen.kt` — Scaffold + BottomNavigation (3 tabs)
- [ ] `SendTextScreen.kt`
  - 3× SectionInput (Indoor/Side/Front-Rear)
  - ColorPicker per field
  - Preview panel (real-time string)
  - Tombol KIRIM
- [ ] `ConfigScreen.kt`
  - Adapter dropdown (Simple Text / BX-5)
  - Port dropdown + refresh
  - Baud rate dropdown
  - Connect / Disconnect buttons
- [ ] `MainViewModel.kt` — state management

**Validasi Phase 2:**
- [ ] Bisa input teks → lihat preview frame
- [ ] Bisa connect ke serial port
- [ ] Bisa kirim simple text frame → LED display menampilkan teks
- [ ] Log menunjukkan TX data

---

## Phase 3: BX-5 Protocol ✅ (Completed: 4 Nov 2026)

> **Commit**: `b1890ca`
> **Unit Tests**: 44 tests, all passing

### Step 3.1 — Checksum + ByteUtils ✅

- [x] `Bx5Checksum.kt` — CRC-16/MODBUS
  - Lookup table 256 entries
  - `crc16(ByteArray): Int`
  - Unit test: verify known CRC values (`"123456789"` → `0x4B37`)
- [x] `Bx5ByteUtils.kt` — Escape/Unescape
  - `escape(ByteArray): ByteArray`
  - `unescape(ByteArray): ByteArray`
  - Unit test: round-trip escape→unescape = original

### Step 3.2 — Frame Builder + Header ✅

- [x] `Bx5MessageHeader.kt` — serialize header fields
  - `dstAddr`, `srcAddr`, `protocolVer`, `deviceType`, etc
  - `serialize(): ByteArray`
  - `companion fun deserialize(ByteArray): Bx5MessageHeader`
- [x] `Bx5FrameBuilder.kt`
  - `buildFrame(commandBody: ByteArray): ByteArray`
  - Flow: header + body → CRC-16 → escape
  - Unit test: verify frame structure

### Step 3.3 — Commands + Response Parser ✅

- [x] `Bx5Commands.kt`
  - `buildPing(): ByteArray`
  - `buildProgramLock(type): ByteArray`
  - `buildGetMemVolume(): ByteArray`
  - `buildStartFileTransf(name, len, overwrite): ByteArray`
  - `buildWriteFileBlock(offset, data): ByteArray`
  - `buildEndFileTransf(): ByteArray`
  - `buildSwitchScreen(on): ByteArray`
  - `buildFileDelete(name): ByteArray`
  - `buildStartReadDir(fileType): ByteArray`
  - `buildReadDirBlock(blockIndex): ByteArray`
- [x] `Bx5ResponseParser.kt`
  - `parseResponse(ByteArray): ParsedResponse`
  - Support: ACK, AckWithData, Nack, PingStatus, MemVolume, DirBlock, Error, CrcError
  - ErrorType enum dengan semua ONBON error codes

### Step 3.4 — Bitmap Renderer + Color Encoder ✅

- [x] `Bx5BitmapRenderer.kt`
  - `renderText(text, width, height, fontSize, textColor): Bitmap`
  - `renderTextCentered(...)` — untuk static text
  - `measureTextWidth(...)` — untuk scroll area calculation
  - Anti-alias OFF (pixel-perfect untuk LED)
- [x] `Bx5ColorEncoder.kt`
  - `encodeColorR(Bitmap): ByteArray` — monochrome (ColorType=1)
  - `encodeColorRG(Bitmap): ByteArray` — dual RG (ColorType=2)
  - `encodeColor565(Bitmap): ByteArray` — full color (ColorType=3)
  - `encode(Bitmap, colorType): ByteArray` — dispatcher
  - `calculateEncodedSize(width, height, colorType): Int`
- [x] `Bx5ProgramFile.kt`
  - `generateProgramFile(areaConfig, screenW, screenH, colorType): ProgramFileData`
  - `generateTestPattern(...)` — untuk debugging

### Step 3.5 — BX-5 Adapter (Orchestrator) ✅

- [x] `Bx5Adapter.kt` — implements `LEDAdapter`
  - `connect()` → serial connect + save screen config + create FrameBuilder
  - `ping()` → build Ping → sendAndReceive → parse PingStatus
  - `sendText()` → full WriteProgram flow:
    1. ProgramLock(UNLOCK)
    2. Ping (verify connection)
    3. GetMemVolume (check space)
    4. DeletePrograms
    5. Render text → Bitmap → Encode → BxProgramFile
    6. StartFileTransf → WriteFileBlock loop → EndFileTransf
    7. ProgramLock(SAVE_NO_POWER)
  - `turnOn()` / `turnOff()` — quick screen control
  - Error handling setiap step (timeout, NACK, CRC error)
  - Emit LogEntry untuk setiap command TX/RX

### Step 3.6 — Wire to App ✅

- [x] `App.kt` — `createAdapter(AdapterType): LEDAdapter`
- [x] `MainViewModel.kt` — ping(), screenOn(), screenOff(), BX-5 config setters
- [x] `MainUiState.kt` — isPinging, lastPingResult
- [x] `SerialPortManager.kt` — emitStatus(), emitError() helpers

**Validasi Phase 3 — Unit Tests:** ✅
- [x] CRC-16 test vector: `"123456789"` → `0x4B37`
- [x] Byte stuffing round-trip
- [x] Frame builder structure
- [x] Command byte structures
- [x] Header serialize/deserialize
- [x] Color encoder size calculations

**Validasi Phase 3 — Hardware:** ⏳ Pending
- [ ] Ping command mendapat response dari BX-5 controller
- [ ] WriteProgram berhasil menampilkan teks di LED hardware
- [ ] Color encoding sesuai (kuning/merah/hijau)
- [ ] Error handling: timeout, NACK → proper error message

---

## Phase 3B: Sample Data, Smart Defaults & Baud Rate Info (Estimasi: 0.5 hari)

> **Plan detail**: `phase-3b-enhancements.md`
> **Prasyarat**: Phase 3 selesai

### Step 3B.1 — Sample Data Presets

- [ ] `SampleData.kt` — 7 preset dari `08-sample-data.md` (Rute 1K, 1A, B13, Depo, Darurat, dll)
- [ ] Tombol "📋 Isi Sample Data" di `SendTextScreen` + dropdown menu
- [ ] `MainViewModel.loadSamplePreset()` — isi semua field dari preset
- [ ] Preview panel otomatis update setelah load preset

### Step 3B.2 — Smart Default Baud Rate

- [ ] Update `AdapterType.kt` — tambah `defaultBaudRate` (Simple Text=2400, BX-5=57600)
- [ ] Update `MainViewModel.setAdapterType()` — auto-set baud rate saat ganti adapter

### Step 3B.3 — UI Notifikasi Baud Rate

- [ ] `BaudRateInfoBanner` di `ConfigScreen` — info baud rate standar per protocol
- [ ] Hijau jika sesuai, orange+warning jika user ubah ke non-standard
- [ ] Referensi tabel baud rate (Simple Text: 2400, BX-5: 57600)

### Step 3B.4 — Baud Rate di Ping Result

- [ ] Tambah `baudRate` field di `PingResult`
- [ ] `PingResultCard` — tampilkan info controller + perbandingan baud rate
- [ ] Warning merah jika baud rate app ≠ baud rate controller

---

## Phase 4: Polish (Estimasi: 1 hari)

### Step 4.1 — LogScreen

- [ ] Real-time scrolling log list (LazyColumn)
- [ ] Auto-scroll ke bottom
- [ ] Filter chips (All / TX / RX / Status)
- [ ] Clear button
- [ ] Stats bar (TX count, RX count, errors, timeouts)
- [ ] Color coding per direction (TX=Cyan, RX=Lime, Error=Red)

### Step 4.2 — Config UI Enhancement

- [ ] BX-5 Screen Config section (show/hide based on adapter)
- [ ] Input validation (width > 0, height > 0, etc)
- [ ] Persist config across rotation (ViewModel)

### Step 4.3 — Quick Actions

- [ ] Ping button → show PingResult card
- [ ] Screen On / Off buttons
- [ ] Disabled state saat disconnected

### Step 4.4 — Testing & Bug Fix

- [ ] Test dengan Simple Text adapter + LED board
- [ ] Test dengan BX-5 adapter + ONBON controller
- [ ] Fix timing issues (response timeout, baud rate mismatch)
- [ ] Edge case: long text, empty text, special characters

---

## Risiko & Mitigasi

| # | Risiko | Impact | Mitigasi | Status |
|---|---|---|---|---|
| 1 | **BX-5 command byte IDs tidak tepat** | BX-5 adapter tidak bisa komunikasi | Sniff serial traffic dari TJBX.exe di Liliput yang aktif; cari ONBON BX-5 SDK docs online; trial-and-error dengan hardware | ⏳ Open |
| 2 | ~~Serial library tidak support binary send~~ | ~~Tidak bisa kirim BX-5 frame~~ | `SerialHelper.send(ByteArray)` menulis langsung ke OutputStream | ✅ Resolved |
| 3 | **Response parsing timing** | ACK terpotong / multiple packets | Implement frame accumulator buffer dengan delimiter detection | ⏳ Open |
| 4 | **BxProgramFile format salah** | LED display garbled/kosong | Sniff serial output dari TJBX.exe saat WriteProgram, compare byte-for-byte | ⏳ Open |
| 5 | **Baud rate mismatch** | No communication | Provide baud rate scanner (try 9600 → 57600 → 115200); cek `TJBX.txt` config | ⏳ Open |
| 6 | ~~Tidak ada hardware untuk test~~ | ~~Hanya bisa unit test~~ | **Hardware tersedia** — bisa integration test langsung | ✅ Resolved |
| 7 | **ReadThread nPort prefix** | Response BX-5 salah parse | Strip byte pertama di `sendAndReceive()` — sudah dihandle di plan | ✅ Resolved |
| 8 | **Version mismatch AGP/Kotlin** | Build gagal saat include serial-port module | Serial-port as-is + version catalog root AGP `9.2.1`, Kotlin `2.2.10`; `kotlinOptions` deprecated warning (bukan error) | ✅ Resolved |
| 9 | **NDK/CMake belum ter-install** | Build native `libserial_port.so` gagal | Tambahkan ke prasyarat dev environment; install via SDK Manager | ✅ Resolved |
| 10 | **`kotlinOptions` deprecated** | Build warning di serial-port module | Kosmetik saja, tidak mempengaruhi build. Tidak mengubah serial-port (as-is) | ✅ Accepted |

## Hardware yang Tersedia untuk Testing

> ✅ Hardware tersedia — memungkinkan integration test langsung dan
> serial traffic capture untuk validasi protocol.

| Item | Untuk test | Strategi |
|---|---|---|
| Android device | Menjalankan PoC app | Test serial port list, connect, send |
| ONBON BX-5 LED controller | BX-5 protocol test | Ping, WriteProgram, verifikasi visual |
| LED panel | Visual verification | Cek teks, warna, scroll speed |
| Liliput mini PC (existing) | **Serial traffic capture** | Jalankan TJBX.exe, capture output ke BX-5 untuk referensi command bytes & BxProgramFile format |

### Strategi Capture Serial Traffic (untuk risiko #1 & #4)

Jika perlu validasi protocol BX-5:
1. Jalankan TJBX.exe di Liliput seperti biasa
2. Tap/split kabel serial antara Liliput ↔ BX-5 controller
3. Capture binary data yang dikirim TJBX.exe
4. Bandingkan dengan frame yang kita generate di PoC
5. Ini memberi **ground truth** untuk command bytes dan BxProgramFile layout

---

## Estimasi Total

| Phase | Durasi | Output |
|---|---|---|
| Phase 1: Foundation | 1 hari | Project berjalan, serial connected |
| Phase 2: Simple Text | 1 hari | Kirim teks via simple text protocol |
| Phase 3: BX-5 Protocol | 3-4 hari | Full BX-5 binary protocol |
| Phase 3B: Enhancements | 0.5 hari | Sample data, smart defaults, baud rate info |
| Phase 4: Polish | 1 hari | UI lengkap, log, quick actions |
| **Total** | **6.5-7.5 hari** | **PoC complete** |

> ✅ Hardware tersedia — estimasi Phase 3 sudah termasuk integration test.
> Jika perlu serial traffic capture dari TJBX.exe, tambah ~0.5 hari.
