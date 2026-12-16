# PoC LED Display Controller — Overview

## Tujuan

Membangun aplikasi Android standalone (Proof of Concept) yang dapat mengirim
running text ke LED display melalui serial port, mendukung **dua mode adapter**:

1. **Simple Text Protocol** — format `$000~text%` (identik dengan OBU Mikrotrans)
2. **ONBON BX-5 Protocol** — binary protocol langsung ke LED controller hardware

## Kenapa PoC Ini Dibutuhkan?

Di ekosistem Transjakarta saat ini ada dua arsitektur LED:

| Arsitektur | Flow | Contoh Device |
|---|---|---|
| **OBU Mikrotrans** | Android → `$000~text%` via serial 2400 baud → LED board (built-in parser) | OBU standard |
| **Liliput BX-5** | WinCE → `$000~text%` → TJBX.exe → BX-5 binary → ONBON LED controller | Liliput mini PC |

PoC ini menyatukan kedua arsitektur ke dalam **satu aplikasi Android** dengan
pluggable adapter, sehingga satu app bisa support berbagai hardware LED.

## Scope

| In Scope | Out of Scope |
|---|---|
| Kirim running text ke LED display | GPS tracking / geofence |
| Pilih warna (Yellow/Red/Green) | Audio announcement |
| Config port serial + baud rate | MQTT / server communication |
| Config screen (width, height, color type) | Multi-bus-type logic (ARTICULATED/LOW_ENTRY) |
| Real-time TX/RX log | Route management |
| Ping / test koneksi ke controller (BX-5) | Card reader integration |
| Connect / disconnect serial | Persistent storage / DataStore |

## Project Info

| Item | Detail |
|---|---|
| Nama Project | `led-display-poc` |
| Package | `com.tije.led.poc` |
| Language | Kotlin |
| Min SDK | 24 (Android 7.0) |
| Target SDK | 36 |
| UI | Jetpack Compose + Material3 |
| DI | Manual (no Hilt — PoC, keep simple) |
| Serial Library | Local module `serial-port` (copy as-is dari repo lokal, tidak dimodifikasi) |
| Architecture | MVVM + Pluggable Adapter Pattern |
| Build | Gradle Kotlin DSL + Version Catalog |

## Serial Port Library (Local Module)

Library serial port tersedia di repo lokal dan akan di-copy sebagai local Gradle
module ke dalam project PoC:

| Item | Detail |
|---|---|
| Source Repo | `/Users/chairulamri/Documents/Transjakarta/AndroidLibrary/serial-port/serial-port` |
| Copy Target | `led-display-poc/serial-port/` (sebagai Gradle module) |
| Package | `com.mascill.serialport` |
| Native Code | `SerialPort.c` → `libserial_port.so` (JNI, perlu NDK) |
| Key Classes | `SerialHelper` (abstract, bidirectional), `SerialModuleAccess` (wrapper) |

### Kenapa Local Module (bukan JitPack)?

1. **Akses langsung ke source** — bisa modifikasi jika perlu di masa depan
2. **Tidak perlu network saat build** — no JitPack dependency
3. **`SerialHelper.send(ByteArray)`** — bisa kirim binary data langsung
   (menghilangkan risiko "serial lib hanya support String send")
4. **Konsisten** dengan workflow development TJ yang sudah ada

### Serial-Port Module Dijaga As-Is

Module serial-port di-copy **tanpa modifikasi apapun** ke `build.gradle.kts`
maupun source code. Ini aman karena:

- Module membaca AGP/Kotlin dari version catalog root project (`alias(libs.plugins.*)`)
- `kotlinOptions { jvmTarget = "17" }` → deprecated di Kotlin 2.2+ tapi **masih functional**
  (hanya deprecation warning saat build, tidak error)
- `maven-publish` config → tetap berjalan, hanya menambah Gradle tasks yang tidak dipakai
- `compileSdk = 36` → AGP 9.2 mendukung compileSdk 36

### Catatan Penting dari Source Code

| Item | Detail |
|---|---|
| Binary send | `SerialHelper.send(ByteArray)` menulis langsung ke `OutputStream` ✅ |
| Hex send | `SerialHelper.sendHex(String)` konversi hex string ke byte lalu send |
| Text send | `SerialModuleAccess.sendDataSerial(String)` → UTF-8 encode → send |
| Read buffer | `ReadThread` baca 1024 bytes, **prepend `nPort` byte di index [0]** |
| Read callback | `onDataReceived(comRecData: ByteArray)` — data[0]=portIndex, data[1..]=payload |

> ⚠️ Saat parsing response BX-5, harus **skip byte pertama** (port index) dari
> `onDataReceived` — actual serial data mulai dari index 1.

## Referensi

| Dokumen | Lokasi |
|---|---|
| Decompile TJBX.exe | `decompile-result/03-tjbx-led-controller.md` |
| BX-5 Protocol | `decompile-result/04-bx-protocol.md` |
| Simple Text Format | `decompile-result/05-running-text-format.md` |
| Serial Port Lib Source | `serial-port/` (local module, copy dari repo lokal) |
| OBU PublishRunningTextUseCase | `obu-mikrotrans/.../PublishRunningTextUseCase.kt` |
| OBU SerialController | `obu-mikrotrans/.../SerialController.kt` |
| OBU InternalPortRepositoryImpl | `obu-mikrotrans/.../InternalPortRepositoryImpl.kt` |

## Daftar Dokumen Plan

### Dokumen Referensi

| # | File | Isi |
|---|---|---|
| 01 | `01-overview.md` | Overview & tujuan (file ini) |
| 02 | `02-architecture.md` | Arsitektur, module structure, dependency graph |
| 03 | `03-protocol-detail.md` | Detail implementasi Simple Text & BX-5 protocol |
| 04 | `04-ui-spec.md` | Spesifikasi UI screens (Compose) |
| 05 | `05-implementation-steps.md` | Roadmap implementasi step-by-step |

### Plan Per-Fase (untuk AI Agent)

Dokumen berikut di-design **self-contained** agar AI Agent bisa langsung eksekusi
tanpa harus baca semua dokumen lain. Jalankan secara berurutan:

| # | File | Isi | Estimasi | Status |
|---|---|---|---|---|
| P1 | `phase-1-foundation.md` | Project setup, serial-port module, domain models, serial layer | 1 hari | ✅ Done |
| P2 | `phase-2-simple-text.md` | SimpleTextFrameBuilder, SimpleTextAdapter, full UI (3 tabs) | 1 hari | ✅ Code Done |
| P3 | `phase-3-bx5-protocol.md` | CRC, escape, frame builder, commands, bitmap, Bx5Adapter | 3-4 hari | ✅ Code Done |
| P3B | `phase-3b-enhancements.md` | Sample data presets, smart defaults, baud rate info | 0.5 hari | ⏳ Pending |
| P4 | `phase-4-polish.md` | LogScreen, BX-5 config UI, quick actions, testing & bug fix | 1 hari | ⏳ Pending |

---

## Progress Log

### Phase 1: Foundation — ✅ COMPLETED (4 Nov 2026)

**Commit**: `1bb6f42 feat: initial Phase 1 foundation setup`

Catatan penyesuaian dari plan:
- **Versi AGP/Kotlin diubah** dari plan (9.2.1/2.2.10) ke versi yang compatible:
  - AGP: `8.11.1` (bukan 9.2.1 — ada konflik plugin)
  - Kotlin: `2.0.21` (bukan 2.2.10)
  - Gradle: `8.13` (minimum untuk AGP 8.11.1)
  - Compose BOM: `2024.12.01`
  - Lifecycle: `2.8.7`
- **Alasan**: AGP 9.2.1 + Kotlin 2.2.10 menyebabkan error "Cannot add extension with name 'kotlin'"
- Serial-port module ter-copy as-is dan native build sukses untuk 4 arch (arm64-v8a, armeabi-v7a, x86, x86_64)

### Phase 2: Simple Text Protocol + UI — ✅ CODE COMPLETE (4 Nov 2026)

**Commit**: `e97a7a2 feat: Phase 2 - Simple Text Protocol + Full UI`

Files created (14 files, 1793 lines):
- Protocol: `SimpleTextFrameBuilder.kt`
- Domain: `LEDAdapter.kt`, `SimpleTextAdapter.kt`
- ViewModel: `MainViewModel.kt`, `MainUiState.kt`
- UI: `MainScreen.kt`, `SendTextScreen.kt`, `ConfigScreen.kt`, `LogScreen.kt`
- Components: `StatusBar.kt`, `ColorPicker.kt`, `SectionInput.kt`, `PortDropdown.kt`

Checklist status (8/10):
- [x] 3 tab UI (Send/Config/Log)
- [x] Port/baud rate selection + connect/disconnect
- [x] Status bar, color picker, preview panel
- [x] Log dengan filter
- [ ] Unit test (skipped untuk PoC)
- [ ] Hardware test (pending — perlu device fisik)

Catatan:
- Icon deprecation warnings di-fix (menggunakan `Icons.AutoMirrored.Filled.*`)
- Ready untuk test dengan hardware Simple Text
