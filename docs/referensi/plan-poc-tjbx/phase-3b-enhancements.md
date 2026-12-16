# Phase 3B: Sample Data, Smart Defaults & Baud Rate Info — AI Agent Execution Plan

> **Estimasi**: 0.5 hari
> **Prasyarat**: Phase 3 selesai (BX-5 protocol working)
> **Output**: Sample data presets, auto baud rate per adapter, UI notifikasi baud rate

---

## Latar Belakang

Berdasarkan update dokumentasi di `decompile-result/` (terutama `08-sample-data.md`
dan `07-config-reference.md`), ada 3 hal yang belum ter-cover di Phase 1–3:

1. **Sample Data Presets** — Data contoh real dari bus Transjakarta belum bisa dikirim
   dengan cepat. User harus ketik manual setiap kali test.
2. **Smart Default per Adapter** — Saat pindah adapter, baud rate tidak otomatis
   berubah. Padahal Simple Text = 2400, BX-5 = 57600.
3. **UI Notifikasi Baud Rate** — User tidak tahu baud rate mana yang benar untuk
   protocol yang dipilih. Bisa salah konfigurasi saat test hardware.

---

## Step 3B.1 — Sample Data Presets

### Tujuan

Tambahkan tombol "Sample Data" di `SendTextScreen` yang bisa mengisi form
dengan data contoh real dari skenario bus Transjakarta.

### Data Model

Buat file `app/src/main/kotlin/com/tije/led/poc/domain/model/SampleData.kt`:

```kotlin
package com.tije.led.poc.domain.model

data class SamplePreset(
    val name: String,
    val description: String,
    // Indoor ($000)
    val indoorDynamic: String,
    val indoorDynamicColor: TextColor = TextColor.YELLOW,
    val indoorStatic: String = "",
    val indoorStaticColor: TextColor = TextColor.YELLOW,
    // Side ($100)
    val sideStatic: String = "",
    val sideStaticColor: TextColor = TextColor.YELLOW,
    val sideDynamic: String = "",
    val sideDynamicColor: TextColor = TextColor.YELLOW,
    // Front/Rear ($200)
    val frontStatic: String = "",
    val frontStaticColor: TextColor = TextColor.YELLOW,
    val frontDynamic: String = "",
    val frontDynamicColor: TextColor = TextColor.YELLOW,
)

object SampleDataPresets {

    val ALL: List<SamplePreset> = listOf(
        rute1kBlokM,
        rute1aPik,
        menujuDepo,
        persiapanLayanan,
        ruteB13Bekasi,
        pesanDarurat,
        selamatDatang,
    )

    /**
     * Skenario: Bus rute 1K mendekati halte Blok M
     * Source: decompile-result/08-sample-data.md — Skenario utama
     * Raw: $000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
     */
    val rute1kBlokM = SamplePreset(
        name = "Rute 1K — Blok M",
        description = "Bus rute 1K (Cibubur - Blok M), mendekati halte Blok M",
        indoorDynamic = "Menuju Blok M",
        sideStatic = "1K|",
        sideDynamic = "Cibubur - Blok M",
        frontStatic = "1K|",
        frontDynamic = "Cibubur - Blok M",
    )

    /**
     * Skenario A: Rute PIK (1A), mendekati Shelter NICE
     * Raw: $000~Menuju NICE%$100~1A|~PIK 2 - PIK Avenue via Nice%$200~1A|~PIK 2 - PIK Avenue via Nice%
     */
    val rute1aPik = SamplePreset(
        name = "Rute 1A — PIK NICE",
        description = "Bus rute 1A (PIK 2 - PIK Avenue), mendekati shelter NICE",
        indoorDynamic = "Menuju NICE",
        sideStatic = "1A|",
        sideDynamic = "PIK 2 - PIK Avenue via Nice",
        frontStatic = "1A|",
        frontDynamic = "PIK 2 - PIK Avenue via Nice",
    )

    /**
     * Skenario C: Menuju Depo (non-rute)
     * Raw: $000~Menuju Depo%$100~TJ|~Menuju Depo%
     */
    val menujuDepo = SamplePreset(
        name = "Menuju Depo",
        description = "Status non-rute, bus menuju depo",
        indoorDynamic = "Menuju Depo",
        sideStatic = "TJ|",
        sideDynamic = "Menuju Depo",
    )

    /**
     * Skenario E: Persiapan Layanan
     * Raw: $000~Persiapan Layanan%$100~TJ|~Persiapan Layanan%
     */
    val persiapanLayanan = SamplePreset(
        name = "Persiapan Layanan",
        description = "Persiapan sebelum beroperasi",
        indoorDynamic = "Persiapan Layanan",
        sideStatic = "TJ|",
        sideDynamic = "Persiapan Layanan",
    )

    /**
     * Skenario D: Rute panjang Bekasi - Blok M (B13)
     * Raw: $000~Menuju Halte Cipinang%$100~B13|~Bekasi Barat - Blok M%$200~B13|~Bekasi Barat - Blok M%
     */
    val ruteB13Bekasi = SamplePreset(
        name = "Rute B13 — Cipinang",
        description = "Bus rute B13 (Bekasi Barat - Blok M), mendekati halte Cipinang",
        indoorDynamic = "Menuju Halte Cipinang",
        sideStatic = "B13|",
        sideDynamic = "Bekasi Barat - Blok M",
        frontStatic = "B13|",
        frontDynamic = "Bekasi Barat - Blok M",
    )

    /**
     * Skenario B: Pesan darurat dengan warna merah
     * Raw: $000{PERHATIAN!}Menuju Halte Berikutnya%$100~1K|{DARURAT%
     */
    val pesanDarurat = SamplePreset(
        name = "⚠️ DARURAT",
        description = "Pesan darurat dengan warna merah",
        indoorStatic = "PERHATIAN!",
        indoorStaticColor = TextColor.RED,
        indoorDynamic = "Menuju Halte Berikutnya",
        indoorDynamicColor = TextColor.GREEN,
        sideStatic = "1K|",
        sideStaticColor = TextColor.YELLOW,
        sideDynamic = "DARURAT",
        sideDynamicColor = TextColor.RED,
    )

    /**
     * Selamat Datang (dari button SLMT DATANG di AUTORUN)
     * Source: decompile-result/06-bustrack-flow.md — Button Map
     */
    val selamatDatang = SamplePreset(
        name = "Selamat Datang",
        description = "Pesan selamat datang untuk penumpang",
        indoorDynamic = "Selamat Datang di Bus Transjakarta",
        sideStatic = "TJ|",
        sideDynamic = "Selamat Datang",
    )
}
```

### UI: Tombol Sample Data di SendTextScreen

Tambahkan dropdown/bottom sheet "📋 Sample Data" di atas section inputs:

```kotlin
// Di SendTextScreen.kt — tambahkan parameter
onLoadPreset: (SamplePreset) -> Unit,

// UI: Row dengan tombol
Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    // Dropdown button yang menampilkan list preset
    var showPresetMenu by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { showPresetMenu = true },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Default.DataArray, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("📋 Isi Sample Data")
    }

    DropdownMenu(
        expanded = showPresetMenu,
        onDismissRequest = { showPresetMenu = false },
    ) {
        SampleDataPresets.ALL.forEach { preset ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(preset.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            preset.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = {
                    onLoadPreset(preset)
                    showPresetMenu = false
                },
            )
        }
    }
}
```

### ViewModel: Load Preset

Tambahkan method di `MainViewModel.kt`:

```kotlin
fun loadSamplePreset(preset: SamplePreset) {
    _uiState.update {
        it.copy(
            indoorStatic = preset.indoorStatic,
            indoorDynamic = preset.indoorDynamic,
            indoorStaticColor = preset.indoorStaticColor,
            indoorDynamicColor = preset.indoorDynamicColor,
            sideStatic = preset.sideStatic,
            sideDynamic = preset.sideDynamic,
            sideStaticColor = preset.sideStaticColor,
            sideDynamicColor = preset.sideDynamicColor,
            frontStatic = preset.frontStatic,
            frontDynamic = preset.frontDynamic,
            frontStaticColor = preset.frontStaticColor,
            frontDynamicColor = preset.frontDynamicColor,
        )
    }
}
```

---

## Step 3B.2 — Smart Default Baud Rate per Adapter

### Tujuan

Saat user mengganti adapter type, baud rate otomatis berubah ke default yang benar:

| Adapter | Default Baud Rate | Sumber |
|---------|------------------|--------|
| Simple Text | **2400** | `decompile-result/07-config-reference.md` — RTPORT baud rate |
| BX-5 | **57600** | `decompile-result/07-config-reference.md` — BTPort baud rate |

### Referensi dari Decompile

Dari `07-config-reference.md` → Ringkasan Semua Baud Rate:

```
VSP0 → COM5 : 2400   (AUTORUN → TJBX, Simple Text protocol)
BTPort (VSP1): 57600  (TJBX → LED, BX-5 binary protocol)
```

### Perubahan di ViewModel

Update `setAdapterType()` di `MainViewModel.kt`:

```kotlin
fun setAdapterType(type: AdapterType) {
    if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
        disconnect()
    }
    _uiState.update {
        it.copy(
            adapterType = type,
            baudRate = type.defaultBaudRate,  // Auto-set baud rate
        )
    }
}
```

### Perubahan di AdapterType

Update `AdapterType.kt` untuk include default baud rate:

```kotlin
enum class AdapterType(
    val label: String,
    val defaultBaudRate: Int,
) {
    SIMPLE_TEXT(
        label = "Simple Text Protocol (\$000~text%)",
        defaultBaudRate = 2400,
    ),
    BX_5(
        label = "ONBON BX-5 Protocol (binary)",
        defaultBaudRate = 57600,
    ),
}
```

---

## Step 3B.3 — UI Notifikasi Baud Rate

### Tujuan

Tampilkan info banner di `ConfigScreen` yang memberitahu user:
1. Baud rate yang **direkomendasikan** untuk adapter yang dipilih
2. **Warning** jika user mengubah baud rate ke nilai non-standard
3. **Info** tentang baud rate yang dipakai controller display tujuan

### Desain UI

Tambahkan `BaudRateInfoBanner` composable di `ConfigScreen.kt`, ditaruh
**di bawah BaudRateDropdown**:

```kotlin
@Composable
fun BaudRateInfoBanner(
    adapterType: AdapterType,
    currentBaudRate: Int,
    modifier: Modifier = Modifier,
) {
    val isDefault = currentBaudRate == adapterType.defaultBaudRate

    // Info card — selalu tampil
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isDefault) {
                Color(0xFF1B5E20).copy(alpha = 0.15f)  // Green tint
            } else {
                Color(0xFFE65100).copy(alpha = 0.15f)  // Orange/warning tint
            },
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isDefault) "ℹ️" else "⚠️",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isDefault) {
                        "Baud Rate Sesuai"
                    } else {
                        "Baud Rate Tidak Standar"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isDefault) {
                        Color(0xFF4CAF50)
                    } else {
                        Color(0xFFFF9800)
                    },
                )
            }

            Spacer(Modifier.height(4.dp))

            // Adapter-specific info
            when (adapterType) {
                AdapterType.SIMPLE_TEXT -> {
                    Text(
                        text = "Simple Text protocol ke LED controller menggunakan " +
                            "baud rate 2400 (standar OBU ↔ LED).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AdapterType.BX_5 -> {
                    Text(
                        text = "BX-5 protocol ke ONBON LED controller menggunakan " +
                            "baud rate 57600 (TJBX → LED hardware).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Warning jika baud rate non-standard
            if (!isDefault) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "⚡ Baud rate saat ini ($currentBaudRate) berbeda dari " +
                        "standar ${adapterType.defaultBaudRate}. " +
                        "Pastikan controller display sudah di-set ke baud rate ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF9800),
                )
            }

            // Tabel referensi (selalu tampil, compact)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Referensi baud rate controller:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "• Simple Text (OBU → LED): 2400\n" +
                    "• BX-5 Binary (TJBX → ONBON): 57600",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
```

### Posisi di ConfigScreen

```
ConfigScreen
├── Adapter Card
│   └── Protocol Type Dropdown
├── Serial Port Card
│   ├── Port Dropdown
│   ├── Baud Rate Dropdown
│   ├── 🆕 BaudRateInfoBanner        ← TAMBAHKAN DI SINI
│   └── Connect / Disconnect buttons
├── BX-5 Screen Config (jika BX-5)
└── Quick Actions (jika BX-5)
```

---

## Step 3B.4 — Baud Rate Info di Ping Result (BX-5)

### Tujuan

Saat Ping berhasil di mode BX-5, response dari controller menyertakan info baud rate
hardware (`ReturnPingStatus.Baudrate`). Tampilkan ini di UI agar user bisa **verifikasi**
bahwa baud rate app sama dengan baud rate controller.

### Referensi dari Decompile

Dari `decompile-result/03-tjbx-led-controller.md`:

```kotlin
class ReturnPingStatus {
    +ControllerType : byte
    +FirmwareVersion : String
    +ScreenWidth : int
    +ScreenHeight : int
    +Color : int
    +Baudrate : int          // ← Baud rate yang di-set di controller
    +CurrentBrigtness : int
    +CurrentOnOffStatus : byte
}
```

Log format: `%S@%S, screen:(%s,%s), color:%s, brightness:%s, onOff:%s, ver:%s`

### Perubahan di PingResult

Update `PingResult` di `LEDAdapter.kt` untuk include `baudRate`:

```kotlin
data class PingResult(
    val isConnected: Boolean,
    val controllerType: String = "",
    val firmwareVersion: String = "",
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val colorType: Int = 0,
    val brightness: Int = 0,
    val isOn: Boolean = false,
    val baudRate: Int = 0,          // ← TAMBAHKAN
)
```

### UI: Ping Result Card di ConfigScreen

Setelah Ping berhasil, tampilkan card dengan info controller **termasuk perbandingan
baud rate**:

```kotlin
@Composable
fun PingResultCard(
    pingResult: PingResult,
    appBaudRate: Int,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("📡 Controller Info", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))

            // Info grid
            InfoRow("Type", pingResult.controllerType)
            InfoRow("Firmware", pingResult.firmwareVersion)
            InfoRow("Screen", "${pingResult.screenWidth}×${pingResult.screenHeight} px")
            InfoRow("Color", when(pingResult.colorType) {
                1 -> "Mono (Red)"
                2 -> "Dual (RG)"
                3 -> "Full Color (RGB565)"
                else -> "Unknown (${pingResult.colorType})"
            })
            InfoRow("Brightness", "${pingResult.brightness}")
            InfoRow("Status", if (pingResult.isOn) "🟢 ON" else "⬛ OFF")

            // Baud rate comparison
            if (pingResult.baudRate > 0) {
                Spacer(Modifier.height(8.dp))
                val baudMatch = pingResult.baudRate == appBaudRate
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (baudMatch) "✅" else "⚠️",
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (baudMatch) {
                            "Baud rate cocok: $appBaudRate"
                        } else {
                            "Baud rate TIDAK cocok! " +
                                "Controller: ${pingResult.baudRate}, App: $appBaudRate"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (baudMatch) Color(0xFF4CAF50) else Color(0xFFF44336),
                    )
                }
            }
        }
    }
}
```

---

## Ringkasan File yang Perlu Dibuat / Diubah

### File Baru

| File | Deskripsi |
|------|-----------|
| `domain/model/SampleData.kt` | Data class `SamplePreset` + object `SampleDataPresets` (7 preset) |

### File yang Diubah

| File | Perubahan |
|------|-----------|
| `domain/model/AdapterType.kt` | Tambah `defaultBaudRate` property (2400 / 57600) |
| `domain/adapter/LEDAdapter.kt` | Tambah `baudRate: Int` di `PingResult` |
| `viewmodel/MainViewModel.kt` | Tambah `loadSamplePreset()`, update `setAdapterType()` auto-set baud rate |
| `ui/screen/SendTextScreen.kt` | Tambah tombol "📋 Isi Sample Data" + dropdown menu preset |
| `ui/screen/ConfigScreen.kt` | Tambah `BaudRateInfoBanner`, `PingResultCard` |
| `ui/MainScreen.kt` | Wire `onLoadPreset` callback |

---

## Validasi Phase 3B — Checklist

- [x] `SampleDataPresets.ALL` berisi minimal 7 preset berdasarkan `08-sample-data.md`
- [x] Klik preset → semua field (indoor/side/front, static/dynamic, color) terisi otomatis
- [x] Preview panel menampilkan frame string yang benar setelah load preset
- [x] Ganti adapter ke Simple Text → baud rate otomatis jadi 2400
- [x] Ganti adapter ke BX-5 → baud rate otomatis jadi 57600
- [x] `BaudRateInfoBanner` tampil di bawah baud rate dropdown
- [x] Banner hijau saat baud rate = default, orange saat baud rate non-standard
- [x] Ping result menampilkan info controller lengkap + perbandingan baud rate
- [x] Warning merah jika baud rate app ≠ baud rate controller (dari ping response)

**Phase 3B COMPLETED** — Nov 4, 2026

---

## Catatan untuk AI Agent

1. **SampleDataPresets** menggunakan data **persis** dari `decompile-result/08-sample-data.md`.
   Jangan ubah teks — itu data produksi yang sudah terverifikasi.
2. **BaudRateInfoBanner** harus selalu visible (bukan hanya saat warning). Ini penting
   karena user mungkin tidak tahu baud rate yang benar untuk protocol yang dipilih.
3. Saat `setAdapterType()`, baud rate auto-set tapi **bisa diubah manual** oleh user.
   Jangan lock/disable dropdown baud rate.
4. `PingResult.baudRate` mungkin 0 jika controller tidak merespons field tersebut.
   Handle gracefully — jangan tampilkan perbandingan jika `baudRate == 0`.
5. Preset darurat (`pesanDarurat`) menggunakan **multi-color** — pastikan static dan
   dynamic color berbeda di section indoor.
6. Setelah Phase 3B selesai, lanjut ke `phase-4-polish.md`.
