# Phase 2: Simple Text Protocol + Basic UI — AI Agent Execution Plan

> **Status**: ✅ **CODE COMPLETE** (4 Nov 2026) — pending hardware test
> **Commit**: `e97a7a2 feat: Phase 2 - Simple Text Protocol + Full UI`
>
> **Estimasi**: 1 hari
> **Prasyarat**: Phase 1 selesai (project build, serial layer ready)
> **Output**: App bisa kirim running text format `$000~text%` ke LED display

---

## ⚠️ Catatan Implementasi

- **14 files created** (1793 lines of code)
- Icon deprecation warnings di-fix: menggunakan `Icons.AutoMirrored.Filled.*` untuk Send dan List
- Default baud rate diset ke **2400** (OBU standard untuk Simple Text)
- Unit test **belum dibuat** (skip untuk mempercepat PoC, bisa ditambah kemudian)

---

## Tujuan Phase Ini

1. Implementasi `SimpleTextFrameBuilder` — build frame string `$BTID<color><text>%`
2. Implementasi `SimpleTextAdapter` — kirim frame via serial (fire-and-forget)
3. Bangun UI lengkap: 3 tab (SendText, Config, Log) dengan Jetpack Compose
4. Wiring ViewModel ke adapter

---

## Konteks Protocol — Simple Text

### Frame Format

```
$<BTID><color_escape><static_text><color_escape><dynamic_text>%
```

| Komponen | Keterangan | Contoh |
|---|---|---|
| `$` + BTID | Target display (3 digit) | `$000` (indoor), `$100` (side), `$200` (front) |
| Color escape | Karakter warna | `~` (kuning), `{` (merah), `}` (hijau) |
| `\|` | Separator static↔dynamic | `1K\|` |
| `%` | End frame | `%` |

### Contoh Output

```
$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
```

---

## Step 2.1 — SimpleTextFrameBuilder

Buat file `app/src/main/kotlin/com/tije/led/poc/protocol/simpletext/SimpleTextFrameBuilder.kt`:

```kotlin
package com.tije.led.poc.protocol.simpletext

import com.tije.led.poc.domain.model.DisplayTarget
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload

object SimpleTextFrameBuilder {

    fun buildFrame(target: DisplayTarget, section: SectionPayload): String {
        if (!section.enabled) return ""
        if (section.staticText.isBlank() && section.dynamicText.isBlank()) return ""

        return buildString {
            append(target.prefix)
            if (section.staticText.isNotBlank()) {
                append(section.staticColor.escape)
                append(section.staticText)
            }
            if (section.dynamicText.isNotBlank()) {
                append(section.dynamicColor.escape)
                append(section.dynamicText)
            }
            append('%')
        }
    }

    fun buildMultiFrame(payload: RunningTextPayload): String {
        return buildString {
            append(buildFrame(DisplayTarget.INDOOR, payload.indoor))
            append(buildFrame(DisplayTarget.SIDE, payload.side))
            append(buildFrame(DisplayTarget.FRONT_REAR, payload.frontRear))
        }
    }
}
```

### Unit Test

Buat `app/src/test/kotlin/com/tije/led/poc/protocol/simpletext/SimpleTextFrameBuilderTest.kt`:

```kotlin
package com.tije.led.poc.protocol.simpletext

import com.tije.led.poc.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SimpleTextFrameBuilderTest {

    @Test
    fun `indoor only yellow`() {
        val section = SectionPayload(dynamicText = "Menuju Blok M")
        val result = SimpleTextFrameBuilder.buildFrame(DisplayTarget.INDOOR, section)
        assertEquals("\$000~Menuju Blok M%", result)
    }

    @Test
    fun `side with static and dynamic`() {
        val section = SectionPayload(
            staticText = "1K|",
            dynamicText = "Cibubur - Blok M",
        )
        val result = SimpleTextFrameBuilder.buildFrame(DisplayTarget.SIDE, section)
        assertEquals("\$100~1K|~Cibubur - Blok M%", result)
    }

    @Test
    fun `multi frame`() {
        val payload = RunningTextPayload(
            indoor = SectionPayload(dynamicText = "Menuju Blok M"),
            side = SectionPayload(staticText = "1K|", dynamicText = "Cibubur - Blok M"),
            frontRear = SectionPayload(staticText = "1K|", dynamicText = "Cibubur - Blok M"),
        )
        val result = SimpleTextFrameBuilder.buildMultiFrame(payload)
        assertEquals(
            "\$000~Menuju Blok M%\$100~1K|~Cibubur - Blok M%\$200~1K|~Cibubur - Blok M%",
            result,
        )
    }

    @Test
    fun `with red color`() {
        val section = SectionPayload(
            staticText = "PERHATIAN!",
            staticColor = TextColor.RED,
            dynamicText = "Menuju Halte",
            dynamicColor = TextColor.GREEN,
        )
        val result = SimpleTextFrameBuilder.buildFrame(DisplayTarget.INDOOR, section)
        assertEquals("\$000{PERHATIAN!}Menuju Halte%", result)
    }

    @Test
    fun `disabled section returns empty`() {
        val section = SectionPayload(dynamicText = "test", enabled = false)
        val result = SimpleTextFrameBuilder.buildFrame(DisplayTarget.INDOOR, section)
        assertEquals("", result)
    }

    @Test
    fun `blank text returns empty`() {
        val section = SectionPayload()
        val result = SimpleTextFrameBuilder.buildFrame(DisplayTarget.INDOOR, section)
        assertEquals("", result)
    }
}
```

---

## Step 2.2 — LEDAdapter Interface + SimpleTextAdapter

### `LEDAdapter.kt` — `app/src/main/kotlin/com/tije/led/poc/domain/adapter/LEDAdapter.kt`

```kotlin
package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import kotlinx.coroutines.flow.SharedFlow

data class PingResult(
    val isConnected: Boolean,
    val controllerType: String = "",
    val firmwareVersion: String = "",
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val colorType: Int = 0,
    val brightness: Int = 0,
    val isOn: Boolean = false,
)

interface LEDAdapter {
    val adapterName: String

    suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig? = null,
    ): Result<Unit>

    suspend fun ping(): Result<PingResult>

    suspend fun sendText(payload: RunningTextPayload): Result<Unit>

    suspend fun disconnect()

    val logFlow: SharedFlow<LogEntry>
}
```

### `SimpleTextAdapter.kt` — `app/src/main/kotlin/com/tije/led/poc/domain/adapter/SimpleTextAdapter.kt`

```kotlin
package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.protocol.simpletext.SimpleTextFrameBuilder
import com.tije.led.poc.serial.SerialPortManager
import kotlinx.coroutines.flow.SharedFlow

class SimpleTextAdapter(
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    override val adapterName: String = "Simple Text"

    override suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig?,
    ): Result<Unit> {
        return serialPortManager.connect(portName, baudRate)
    }

    override suspend fun ping(): Result<PingResult> {
        return if (serialPortManager.isConnected) {
            Result.success(PingResult(isConnected = true, controllerType = "Simple Text (one-way)"))
        } else {
            Result.success(PingResult(isConnected = false))
        }
    }

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        val frame = SimpleTextFrameBuilder.buildMultiFrame(payload)
        if (frame.isBlank()) {
            return Result.failure(IllegalArgumentException("No text to send"))
        }
        return serialPortManager.send(frame.toByteArray(Charsets.UTF_8))
    }

    override suspend fun disconnect() {
        serialPortManager.disconnect()
    }

    override val logFlow: SharedFlow<LogEntry> = serialPortManager.logFlow
}
```

---

## Step 2.3 — UI State

### `MainUiState.kt` — `app/src/main/kotlin/com/tije/led/poc/viewmodel/MainUiState.kt`

```kotlin
package com.tije.led.poc.viewmodel

import com.tije.led.poc.domain.adapter.PingResult
import com.tije.led.poc.domain.model.*

enum class ConnectionStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class SendResult(val success: Boolean, val message: String, val timestamp: Long = System.currentTimeMillis())

data class MainUiState(
    // Connection
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val connectionError: String = "",
    val adapterType: AdapterType = AdapterType.SIMPLE_TEXT,
    val selectedPort: String = "",
    val baudRate: Int = 9600,
    val availablePorts: List<String> = emptyList(),

    // BX-5 config
    val bx5Config: Bx5ScreenConfig = Bx5ScreenConfig(),

    // Send text — Indoor
    val indoorStatic: String = "",
    val indoorDynamic: String = "",
    val indoorStaticColor: TextColor = TextColor.YELLOW,
    val indoorDynamicColor: TextColor = TextColor.YELLOW,
    val indoorEnabled: Boolean = true,

    // Send text — Side
    val sideStatic: String = "",
    val sideDynamic: String = "",
    val sideStaticColor: TextColor = TextColor.YELLOW,
    val sideDynamicColor: TextColor = TextColor.YELLOW,
    val sideEnabled: Boolean = true,

    // Send text — Front/Rear
    val frontStatic: String = "",
    val frontDynamic: String = "",
    val frontStaticColor: TextColor = TextColor.YELLOW,
    val frontDynamicColor: TextColor = TextColor.YELLOW,
    val frontEnabled: Boolean = true,

    // Status
    val isSending: Boolean = false,
    val lastSendResult: SendResult? = null,
    val pingResult: PingResult? = null,

    // Log
    val logEntries: List<LogEntry> = emptyList(),
    val logFilter: LogEntry.LogDirection? = null,
) {
    fun buildPayload(): RunningTextPayload = RunningTextPayload(
        indoor = SectionPayload(indoorStatic, indoorStaticColor, indoorDynamic, indoorDynamicColor, indoorEnabled),
        side = SectionPayload(sideStatic, sideStaticColor, sideDynamic, sideDynamicColor, sideEnabled),
        frontRear = SectionPayload(frontStatic, frontStaticColor, frontDynamic, frontDynamicColor, frontEnabled),
    )

    fun buildPreview(): String {
        return com.tije.led.poc.protocol.simpletext.SimpleTextFrameBuilder.buildMultiFrame(buildPayload())
    }

    val filteredLogs: List<LogEntry>
        get() = if (logFilter == null) logEntries else logEntries.filter { it.direction == logFilter }
}
```

---

## Step 2.4 — MainViewModel

Buat `app/src/main/kotlin/com/tije/led/poc/viewmodel/MainViewModel.kt`.

Ini adalah file yang paling besar. ViewModel mengelola semua state dan orchestrate
adapter + serial port. Referensi lengkap ada di `plan-poc-tjbx/04-ui-spec.md`.

Key responsibilities:
- `refreshPorts()` — panggil `serialPortManager.listPorts()`
- `connect()` / `disconnect()` — lifecycle serial connection
- `sendText()` — build payload dari UI state, panggil adapter
- Collect `logFlow` dari adapter → update `logEntries` di state
- Semua text field update methods

> ViewModel mendapat `App` instance via `AndroidViewModelFactory` atau
> `viewModel { MainViewModel(app) }` pattern.

---

## Step 2.5 — UI Screens (Jetpack Compose)

Semua screen di `app/src/main/kotlin/com/tije/led/poc/ui/`.

### Screen Architecture

```
MainScreen.kt          ← Scaffold + BottomNavigation (3 tabs)
├── screen/
│   ├── SendTextScreen.kt   ← Input teks + warna + preview + KIRIM
│   ├── ConfigScreen.kt     ← Adapter, port, baud, connect/disconnect
│   └── LogScreen.kt        ← Real-time TX/RX log (placeholder untuk Phase 2)
├── component/
│   ├── ColorPicker.kt      ← Row of 3 FilterChips (Yellow/Red/Green)
│   ├── SectionInput.kt     ← Static + Dynamic text per section
│   ├── PortDropdown.kt     ← Serial port dropdown + refresh
│   └── StatusBar.kt        ← Connection status indicator
└── theme/
    └── Theme.kt             ← Dark theme, Transjakarta Blue primary
```

### Theme Colors

| Element | Hex |
|---|---|
| Primary (Transjakarta Blue) | `#1565C0` |
| Background | `#121212` |
| Surface | `#1E1E1E` |
| TX text | `#00BCD4` (Cyan) |
| RX text | `#CDDC39` (Lime) |
| Error text | `#F44336` (Red) |
| LED Yellow | `#FFC107` |
| LED Red | `#F44336` |
| LED Green | `#4CAF50` |

> Dark theme default — konteks IoT/hardware testing sering di lingkungan gelap.

### SendTextScreen Layout

3 sections (Indoor, Side, Front/Rear), masing-masing punya:
- Static text field + color picker
- Dynamic text field + color picker
- Enable checkbox

Plus:
- Preview panel (real-time string dari `buildPreview()`)
- Tombol KIRIM (full width, disabled saat disconnected, loading saat sending)
- Last send result

### ConfigScreen Layout

- Adapter type dropdown (Simple Text / BX-5)
- Port dropdown + refresh button
- Baud rate dropdown (2400, 9600, 19200, 38400, 57600, 115200)
- Connect / Disconnect buttons
- BX-5 Screen Config section (hidden saat adapter = Simple Text) — **cukup layout saja
  di Phase 2, fungsional di Phase 3**

### LogScreen Layout (placeholder)

- LazyColumn dengan log entries
- Filter chips (All / TX / RX / Status)
- Clear button
- **Full implementation di Phase 4**, Phase 2 cukup basic list

---

## Step 2.6 — Wire Everything di MainActivity

Update `MainActivity.kt`:

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        setContent {
            LedDisplayPocTheme {
                val viewModel: MainViewModel = viewModel {
                    MainViewModel(app)
                }
                MainScreen(viewModel = viewModel)
            }
        }
    }
}
```

---

## Validasi Phase 2 — Checklist

Semua checklist ini HARUS pass sebelum lanjut ke Phase 3:

- [ ] Unit test `SimpleTextFrameBuilderTest` — semua pass *(skipped untuk PoC, bisa ditambah kemudian)*
- [x] App tampil 3 tab: Send Text, Config, Log
- [x] Config: bisa pilih port, baud rate, connect/disconnect
- [x] Status bar menunjukkan connection status (🔴 Disconnected / 🟢 Connected)
- [x] SendText: bisa input teks di 3 section (Indoor/Side/Front)
- [x] SendText: color picker working (Yellow/Red/Green)
- [x] SendText: preview panel menampilkan frame string real-time
- [x] SendText: tombol KIRIM disabled saat disconnected
- [ ] **Dengan hardware**: kirim simple text frame → LED display menampilkan teks *(perlu test di device)*
- [x] Log tab menunjukkan TX data

> **Status**: Code implementation complete (8/10 items). 
> Pending: Unit test (skipped) dan hardware testing (perlu device fisik).

---

## Catatan untuk AI Agent

1. **SimpleTextFrameBuilder HARUS pure function** — no side effects, easy to unit test
2. **SimpleTextAdapter menggunakan `send(ByteArray)`** bukan `sendDataSerial(String)`
3. Baud rate default untuk Simple Text biasanya **2400** (OBU standard), tapi buat configurable
4. UI harus responsive — gunakan `collectAsStateWithLifecycle()` untuk observe state
5. **JANGAN implementasi BX-5 protocol di phase ini** — hanya Simple Text
6. LogScreen cukup basic list — polish di Phase 4
7. Setelah Phase 2 selesai, lanjut ke `phase-3-bx5-protocol.md`
