# Phase 5: Multi-Screen & BTID Routing — AI Agent Execution Plan

> **Estimasi**: 2-3 hari
> **Prasyarat**: Phase 3B selesai (BX-5 protocol + sample data working)
> **Output**: Multi-screen management, BTID routing, per-screen config & rendering
> **Tujuan**: Mereplikasi core logic TJBX.exe yang mengelola 4 screen fisik

---

## Latar Belakang

TJBX.exe mengelola **4 screen LED fisik** yang masing-masing punya konfigurasi
berbeda (width, height, fontSize, speed). Saat menerima Simple Text frame
seperti `$000~text%$100~text%`, TJBX.exe:

1. Parse frame → extract BTID + content
2. Match BTID ke screen config (bisa 1-ke-many)
3. Render text → bitmap **per-screen** (sesuai dimensi masing-masing)
4. Kirim BX-5 WriteProgram ke masing-masing controller

### Layout di Bus (dari TJBX.txt aktual)

```
Screen 1: BTID=$100, 128×32 px, Font 28, Speed 2, Addr=1  (depan)
Screen 2: BTID=$000,  96×16 px, Font 12, Speed 4, Addr=2  (dalam)
Screen 3: BTID=$100,  96×16 px, Font 12, Speed 4, Addr=3  (samping kiri)
Screen 4: BTID=$100,  96×16 px, Font 12, Speed 4, Addr=4  (samping kanan)
```

**Catatan**: Screen 1, 3, 4 berbagi BTID `$100` — saat frame `$100~text%` masuk,
ketiga screen di-update. Tapi karena dimensi Screen 1 berbeda, bitmap di-render
ulang per-screen.

### Yang Belum Ada di POC

Saat ini POC hanya punya 1 `Bx5ScreenConfig` global dan semua section digabung
jadi 1 program. Belum ada konsep:
- Multiple screen definitions
- BTID → screen routing
- Per-screen rendering dan pengiriman

---

## Step 5.1 — Screen Config Model

### Buat `ScreenDefinition.kt`

File: `app/src/main/kotlin/com/tije/led/poc/domain/model/ScreenDefinition.kt`

```kotlin
package com.tije.led.poc.domain.model

/**
 * Definisi satu screen LED fisik.
 * Mirror dari TJBX.txt <Screen> element.
 *
 * @param id Screen ID (1-based, dari config)
 * @param btid BTID yang di-handle screen ini ($000, $100, $200, dll)
 * @param width Lebar display (pixel)
 * @param height Tinggi display (pixel)
 * @param fontSize Ukuran font rendering (pixel)
 * @param colorType Tipe warna: 1=Mono, 2=RG, 3=RGB565
 * @param scrollSpeed Kecepatan scroll (1-8)
 * @param controllerAddress Alamat controller BX-5 (DstAddr di header)
 * @param label Label deskriptif untuk UI (e.g. "Depan", "Dalam")
 * @param enabled Aktif/nonaktif (untuk skip screen tertentu)
 */
data class ScreenDefinition(
    val id: Int,
    val btid: String,             // "$000", "$100", "$200"
    val width: Int = 96,
    val height: Int = 16,
    val fontSize: Int = 12,
    val colorType: Int = 2,       // 1=Mono, 2=RG, 3=RGB565
    val scrollSpeed: Int = 4,
    val controllerAddress: Int = 1,
    val label: String = "",
    val enabled: Boolean = true,
) {
    /** Convert to Bx5ScreenConfig for adapter compatibility */
    fun toBx5Config(): Bx5ScreenConfig = Bx5ScreenConfig(
        width = width,
        height = height,
        fontSize = fontSize,
        colorType = colorType,
        controllerAddress = controllerAddress,
        scrollSpeed = scrollSpeed,
    )
}
```

### Preset: Default Screen Layout

```kotlin
/**
 * Screen layout presets dari konfigurasi bus Transjakarta yang sudah ada.
 */
object ScreenPresets {

    /** Layout standar dari TJBX.txt project B586 */
    val STANDARD_BUS: List<ScreenDefinition> = listOf(
        ScreenDefinition(
            id = 1,
            btid = "\$100",
            width = 128,
            height = 32,
            fontSize = 28,
            scrollSpeed = 2,
            controllerAddress = 1,
            label = "Depan (Front)",
        ),
        ScreenDefinition(
            id = 2,
            btid = "\$000",
            width = 96,
            height = 16,
            fontSize = 12,
            scrollSpeed = 4,
            controllerAddress = 2,
            label = "Dalam (Indoor)",
        ),
        ScreenDefinition(
            id = 3,
            btid = "\$100",
            width = 96,
            height = 16,
            fontSize = 12,
            scrollSpeed = 4,
            controllerAddress = 3,
            label = "Samping Kiri (Side L)",
        ),
        ScreenDefinition(
            id = 4,
            btid = "\$100",
            width = 96,
            height = 16,
            fontSize = 12,
            scrollSpeed = 4,
            controllerAddress = 4,
            label = "Samping Kanan (Side R)",
        ),
    )

    /** Layout single screen (untuk testing sederhana) */
    val SINGLE_SCREEN: List<ScreenDefinition> = listOf(
        ScreenDefinition(
            id = 1,
            btid = "\$000",
            width = 96,
            height = 16,
            fontSize = 12,
            scrollSpeed = 4,
            controllerAddress = 1,
            label = "Single Test Screen",
        ),
    )
}
```

---

## Step 5.2 — BTID Router

### Buat `BtidRouter.kt`

File: `app/src/main/kotlin/com/tije/led/poc/domain/routing/BtidRouter.kt`

```kotlin
package com.tije.led.poc.domain.routing

import com.tije.led.poc.domain.model.ScreenDefinition
import com.tije.led.poc.domain.model.TextColor

/**
 * Parsed frame dari Simple Text protocol.
 * Hasil parsing dari string seperti "$000~Menuju Blok M%"
 */
data class ParsedFrame(
    val btid: String,            // "$000", "$100", "$200"
    val staticText: String,      // Teks statis (sebelum |)
    val staticColor: TextColor,
    val dynamicText: String,     // Teks dinamis (setelah |)
    val dynamicColor: TextColor,
)

/**
 * Routing result: frame + matching screens.
 */
data class RouteResult(
    val frame: ParsedFrame,
    val targetScreens: List<ScreenDefinition>,
)

/**
 * BTID Router — core logic TJBX.exe.
 *
 * Parse incoming Simple Text frames dan route ke screen yang sesuai
 * berdasarkan BTID matching.
 *
 * Flow:
 * 1. Parse raw string → List<ParsedFrame>
 * 2. Untuk setiap frame, cari screen(s) yang BTID-nya cocok
 * 3. Return RouteResult untuk setiap frame-screen pair
 */
object BtidRouter {

    /**
     * Parse raw Simple Text string menjadi list of frames.
     * Input: "$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%"
     * Output: [ParsedFrame(btid=$000, ...), ParsedFrame(btid=$100, ...)]
     */
    fun parseFrames(raw: String): List<ParsedFrame> {
        val frames = mutableListOf<ParsedFrame>()
        var i = 0

        while (i < raw.length) {
            // Cari start marker '$'
            val start = raw.indexOf('$', i)
            if (start == -1) break

            // Cari end marker '%'
            val end = raw.indexOf('%', start)
            if (end == -1) break

            // Extract frame content (termasuk $ tapi tanpa %)
            val frameStr = raw.substring(start, end)
            parseOneFrame(frameStr)?.let { frames.add(it) }

            i = end + 1
        }

        return frames
    }

    /**
     * Parse satu frame.
     * Input: "$000~Menuju Blok M" (tanpa trailing %)
     * Input: "$100~1K|~Cibubur - Blok M" (dengan static|dynamic)
     */
    private fun parseOneFrame(frame: String): ParsedFrame? {
        if (frame.length < 4) return null

        // BTID = $NNN (4 chars: $000, $100, $200)
        val btid = frame.substring(0, 4)

        // Content setelah BTID
        val content = frame.substring(4)
        if (content.isEmpty()) return null

        // Parse color escapes dan text
        // Format: <color><text> atau <color><static>|<color><dynamic>
        val pipeIndex = content.indexOf('|')

        return if (pipeIndex != -1) {
            // Ada separator | → static + dynamic
            val staticPart = content.substring(0, pipeIndex)
            val dynamicPart = content.substring(pipeIndex + 1)

            ParsedFrame(
                btid = btid,
                staticText = extractText(staticPart),
                staticColor = extractColor(staticPart),
                dynamicText = extractText(dynamicPart),
                dynamicColor = extractColor(dynamicPart),
            )
        } else {
            // Tidak ada | → semua dynamic
            ParsedFrame(
                btid = btid,
                staticText = "",
                staticColor = TextColor.YELLOW,
                dynamicText = extractText(content),
                dynamicColor = extractColor(content),
            )
        }
    }

    /** Extract color dari prefix content (pertama char) */
    private fun extractColor(content: String): TextColor {
        if (content.isEmpty()) return TextColor.YELLOW
        return when (content[0]) {
            '~' -> TextColor.YELLOW
            '{' -> TextColor.RED
            '}' -> TextColor.GREEN
            else -> TextColor.YELLOW
        }
    }

    /** Extract text — skip color escape di awal */
    private fun extractText(content: String): String {
        if (content.isEmpty()) return ""
        return when (content[0]) {
            '~', '{', '}' -> content.substring(1)
            else -> content
        }
    }

    /**
     * Route parsed frames ke matching screens.
     *
     * @param frames Parsed frames dari parseFrames()
     * @param screens Semua screen definitions
     * @return List of RouteResult, satu per frame-screen pair
     */
    fun route(
        frames: List<ParsedFrame>,
        screens: List<ScreenDefinition>,
    ): List<RouteResult> {
        return frames.map { frame ->
            val targets = screens.filter {
                it.enabled && it.btid == frame.btid
            }
            RouteResult(frame = frame, targetScreens = targets)
        }
    }
}
```

### Unit Tests `BtidRouterTest.kt`

```kotlin
// Test cases:
// 1. Parse "$000~Menuju Blok M%" → 1 frame, btid=$000, dynamic="Menuju Blok M"
// 2. Parse multi-frame → 3 frames (indoor + side + front)
// 3. Parse "$100~1K|~Cibubur - Blok M%" → static="1K", dynamic="Cibubur - Blok M"
// 4. Parse "$000{PERHATIAN!}Menuju Halte%" → static="PERHATIAN!" RED, dynamic="Menuju Halte" GREEN
// 5. Route $000 frame → match Screen 2 only
// 6. Route $100 frame → match Screen 1, 3, 4
// 7. Route $200 frame → no match (skip)
// 8. Route with disabled screen → excluded
```

---

## Step 5.3 — Multi-Screen Adapter

### Buat `MultiScreenBx5Adapter.kt`

File: `app/src/main/kotlin/com/tije/led/poc/domain/adapter/MultiScreenBx5Adapter.kt`

```kotlin
package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.ScreenDefinition
import com.tije.led.poc.domain.routing.BtidRouter
import com.tije.led.poc.domain.routing.ParsedFrame
import com.tije.led.poc.protocol.bx5.*
import com.tije.led.poc.serial.SerialPortManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

/**
 * Multi-screen BX-5 adapter.
 *
 * Mengelola multiple LED screens pada satu serial port (BTPort),
 * masing-masing screen diidentifikasi oleh controller address yang berbeda.
 *
 * Flow mirip TJBX.exe:
 * 1. Receive payload → build Simple Text frame string
 * 2. Parse frames → extract BTID + content
 * 3. Route per BTID → match ke screen definitions
 * 4. Per screen: render bitmap (sesuai dimensi) → WriteProgram
 *
 * Satu serial port, multiple controller addresses.
 */
class MultiScreenBx5Adapter(
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    override val adapterName: String = "BX-5 Multi-Screen"

    private var screens: List<ScreenDefinition> = emptyList()
    private val frameBuilders = mutableMapOf<Int, Bx5FrameBuilder>() // controllerAddress → builder

    private val interCommandDelayMs = 50L
    private val commandTimeoutMs = 3000L
    private val fileBlockSize = 512

    override suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: com.tije.led.poc.domain.model.Bx5ScreenConfig?,
    ): Result<Unit> {
        // Connect serial port (shared by all screens)
        val connectResult = serialPortManager.connect(portName, baudRate)
        if (connectResult.isFailure) return connectResult

        // Create frame builders per controller address
        screens.filter { it.enabled }.forEach { screen ->
            val header = Bx5MessageHeader(
                dstAddr = screen.controllerAddress.toByte(),
                deviceType = Bx5MessageHeader.DEVICE_TYPE_BX5_R5,
                frameLenMax = 1024,
            )
            frameBuilders[screen.controllerAddress] = Bx5FrameBuilder(header)
        }

        return Result.success(Unit)
    }

    /**
     * Set screen definitions sebelum connect.
     * Harus dipanggil sebelum connect().
     */
    fun setScreenDefinitions(defs: List<ScreenDefinition>) {
        this.screens = defs
    }

    override suspend fun ping(): Result<PingResult> {
        // Ping screen pertama yang enabled sebagai health check
        val firstScreen = screens.firstOrNull { it.enabled }
            ?: return Result.failure(IllegalStateException("No screens configured"))

        val builder = frameBuilders[firstScreen.controllerAddress]
            ?: return Result.failure(IllegalStateException("Not connected"))

        return try {
            val frame = builder.buildFrame(Bx5Commands.buildPing())
            val response = serialPortManager.sendAndReceive(frame, commandTimeoutMs)
            response.fold(
                onSuccess = { data ->
                    val unescaped = Bx5ByteUtils.unescape(data)
                    when (val parsed = Bx5ResponseParser.parseResponse(unescaped)) {
                        is ParsedResponse.PingStatus -> Result.success(
                            PingResult(
                                isConnected = true,
                                controllerType = "BX-5 (type=${parsed.controllerType})",
                                firmwareVersion = parsed.firmwareVersion,
                                screenWidth = parsed.screenWidth.takeIf { it > 0 }
                                    ?: firstScreen.width,
                                screenHeight = parsed.screenHeight.takeIf { it > 0 }
                                    ?: firstScreen.height,
                                colorType = parsed.colorType.takeIf { it > 0 }
                                    ?: firstScreen.colorType,
                                brightness = parsed.brightness,
                                isOn = parsed.isOn,
                                baudRate = parsed.baudrate,
                            ),
                        )
                        else -> Result.success(
                            PingResult(isConnected = true, controllerType = "BX-5 (ACK)")
                        )
                    }
                },
                onFailure = { Result.success(PingResult(isConnected = false)) },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        if (screens.isEmpty()) {
            return Result.failure(IllegalStateException("No screens configured"))
        }

        return try {
            // Step 1: Build Simple Text frame string dari payload
            val frameString = com.tije.led.poc.protocol.simpletext
                .SimpleTextFrameBuilder.buildMultiFrame(payload)
            if (frameString.isBlank()) {
                return Result.failure(IllegalArgumentException("No text to send"))
            }

            // Step 2: Parse frames
            val parsedFrames = BtidRouter.parseFrames(frameString)

            // Step 3: Route to screens
            val routeResults = BtidRouter.route(parsedFrames, screens)

            // Step 4: Per matching screen, render + WriteProgram
            var successCount = 0
            var errorCount = 0

            for (routeResult in routeResults) {
                for (screen in routeResult.targetScreens) {
                    val result = writeProgramToScreen(screen, routeResult.frame)
                    if (result.isSuccess) {
                        successCount++
                    } else {
                        errorCount++
                        emitError("Screen ${screen.id} (${screen.label}): ${result.exceptionOrNull()?.message}")
                    }
                }
            }

            if (successCount > 0) {
                emitStatus("Sent to $successCount screen(s)" +
                    if (errorCount > 0) ", $errorCount failed" else "")
                Result.success(Unit)
            } else if (errorCount > 0) {
                Result.failure(Exception("All $errorCount screen(s) failed"))
            } else {
                emitStatus("No matching screens for given BTIDs")
                Result.success(Unit) // No error, tapi tidak ada screen yang match
            }
        } catch (e: Exception) {
            emitError("Multi-screen send failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * WriteProgram ke satu screen.
     * Render bitmap sesuai dimensi screen, lalu transfer via BX-5 protocol.
     */
    private suspend fun writeProgramToScreen(
        screen: ScreenDefinition,
        frame: ParsedFrame,
    ): Result<Unit> {
        val builder = frameBuilders[screen.controllerAddress]
            ?: return Result.failure(IllegalStateException("No builder for address ${screen.controllerAddress}"))

        emitStatus("Screen ${screen.id} (${screen.label}): starting WriteProgram...")

        // Build combined text
        val text = buildString {
            if (frame.staticText.isNotBlank()) append(frame.staticText)
            if (frame.dynamicText.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append(frame.dynamicText)
            }
        }

        if (text.isBlank()) return Result.success(Unit) // Nothing to write

        // Determine primary color
        val textColor = if (frame.staticText.isNotBlank()) {
            frame.staticColor.argb
        } else {
            frame.dynamicColor.argb
        }

        // Build area config per screen dimensions
        val areaConfig = TextCaptionArea(
            text = text,
            textColor = textColor,
            fontSize = screen.fontSize,
            scrollSpeed = screen.scrollSpeed,
            displayMode = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
        )

        // Generate program file
        val programFile = Bx5ProgramFile.generateProgramFile(
            areaConfig = areaConfig,
            screenWidth = screen.width,
            screenHeight = screen.height,
            colorType = screen.colorType,
        )

        // Execute WriteProgram flow
        // ... (same 7-step flow as Bx5Adapter)
        // Step 1: Unlock → 2: Ping → 3: GetMem → 4: Delete → 5-7: Transfer → 8: Save

        return Result.success(Unit) // Placeholder — full flow di bawah
    }

    override suspend fun disconnect() {
        frameBuilders.values.forEach { it.resetSequence() }
        frameBuilders.clear()
        serialPortManager.disconnect()
    }

    override val logFlow: SharedFlow<LogEntry> = serialPortManager.logFlow

    private fun emitStatus(message: String) = serialPortManager.emitStatus(message)
    private fun emitError(message: String) = serialPortManager.emitError(message)
}
```

> **Catatan untuk Agent**: `writeProgramToScreen` harus mengimplementasi full 7-step
> WriteProgram flow yang identik dengan `Bx5Adapter.sendText()`, tapi menggunakan
> dimensi screen yang berbeda-beda. Refactor common WriteProgram logic menjadi
> shared utility function agar tidak duplikasi kode.

---

## Step 5.4 — Update UI State untuk Multi-Screen

### Perubahan `MainUiState.kt`

```kotlin
// Tambahkan:
val screenDefinitions: List<ScreenDefinition> = ScreenPresets.SINGLE_SCREEN,
val selectedPreset: String = "single", // "single" | "standard_bus" | "custom"
```

### Perubahan `MainViewModel.kt`

```kotlin
// Tambahkan methods:
fun setScreenDefinitions(defs: List<ScreenDefinition>) { ... }
fun loadScreenPreset(preset: String) { ... }
fun addScreen(screen: ScreenDefinition) { ... }
fun removeScreen(screenId: Int) { ... }
fun updateScreen(screenId: Int, updater: (ScreenDefinition) -> ScreenDefinition) { ... }
```

---

## Step 5.5 — Screen Management UI

### Buat `ScreenConfigScreen.kt`

File: `app/src/main/kotlin/com/tije/led/poc/ui/screen/ScreenConfigScreen.kt`

UI untuk manage screen definitions. Posisi: Tab baru "Screens" atau section
di ConfigScreen.

```
ScreenConfigScreen
├── Preset Selector (Dropdown)
│   ├── "Single Screen" → ScreenPresets.SINGLE_SCREEN
│   ├── "Standard Bus (4 screen)" → ScreenPresets.STANDARD_BUS
│   └── "Custom" → user-defined
├── Screen List (LazyColumn)
│   ├── Screen Card 1
│   │   ├── Label: "Depan (Front)"
│   │   ├── BTID: $100
│   │   ├── Size: 128×32 px
│   │   ├── Font: 28, Speed: 2
│   │   ├── Address: 1
│   │   ├── Enabled toggle
│   │   └── Edit / Delete buttons
│   ├── Screen Card 2 ...
│   └── Screen Card N ...
└── "➕ Add Screen" Button
```

### Screen Card Detail

```kotlin
@Composable
fun ScreenCard(
    screen: ScreenDefinition,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
)
```

Layout per card:
```
┌─────────────────────────────────────────────┐
│ 🟢 Screen 1 — Depan (Front)      [✓ ON]    │
│                                              │
│ BTID: $100   │  128 × 32 px                 │
│ Font: 28 px  │  Speed: 2                    │
│ Color: RG    │  Addr: 1                     │
│                                              │
│              [✏️ Edit]  [🗑️ Delete]          │
└─────────────────────────────────────────────┘
```

---

## Step 5.6 — Update AdapterType & App.kt

### Tambah adapter type baru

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
        label = "ONBON BX-5 Single Screen",
        defaultBaudRate = 57600,
    ),
    BX_5_MULTI(
        label = "ONBON BX-5 Multi-Screen (TJBX mode)",
        defaultBaudRate = 57600,
    ),
}
```

### Update `App.kt`

```kotlin
fun createAdapter(type: AdapterType): LEDAdapter = when (type) {
    AdapterType.SIMPLE_TEXT -> SimpleTextAdapter(serialPortManager)
    AdapterType.BX_5 -> Bx5Adapter(serialPortManager)
    AdapterType.BX_5_MULTI -> MultiScreenBx5Adapter(serialPortManager)
}
```

---

## Validasi Phase 5 — Checklist

### Model & Router
- [ ] `ScreenDefinition` memuat semua field yang ada di TJBX.txt `<Screen>`
- [ ] `ScreenPresets.STANDARD_BUS` menghasilkan 4 screen sesuai TJBX.txt config
- [ ] `BtidRouter.parseFrames()` parse "$000~text%$100~text%$200~text%" → 3 frame
- [ ] `BtidRouter.parseFrames()` parse "$000{PERHATIAN!}Menuju%" → static RED + dynamic GREEN
- [ ] `BtidRouter.route()` $000 → Screen 2 only (BTID match)
- [ ] `BtidRouter.route()` $100 → Screen 1, 3, 4 (1-to-many match)
- [ ] `BtidRouter.route()` $200 → empty (no screen configured with $200)

### Multi-Screen Adapter
- [ ] `MultiScreenBx5Adapter` creates per-screen `Bx5FrameBuilder` (beda controller address)
- [ ] WriteProgram render bitmap sesuai dimensi screen (128×32 vs 96×16)
- [ ] Satu serial port shared oleh semua screen (beda `DstAddr` di header)
- [ ] Error pada 1 screen tidak menghentikan pengiriman ke screen lain
- [ ] Status log menunjukkan per-screen progress

### UI
- [ ] Screen Management UI bisa add / edit / delete screen definitions
- [ ] Preset "Standard Bus" mengisi 4 screen otomatis
- [ ] Preset "Single Screen" untuk testing sederhana
- [ ] BX-5 Multi-Screen mode bisa connect dan kirim ke multiple screens
- [ ] Preview menunjukkan routing mana frame ke screen mana

---

## Catatan untuk AI Agent

1. **BTID routing** adalah core logic TJBX.exe. Parser harus handle:
   - Multi-color dalam satu frame: `$000{PERHATIAN!}Menuju Halte%`
   - Pipe separator: `$100~1K|~Cibubur - Blok M%`
   - Frame tanpa content: `$000%` → skip

2. **Controller address per screen** — di TJBX.exe, semua screen share BTPort
   (satu serial port), tapi masing-masing punya DstAddr berbeda di BX-5 header.
   Ini yang membedakan pengiriman ke screen mana.

3. **Jangan duplikasi WriteProgram logic** — refactor 7-step flow dari
   `Bx5Adapter` menjadi shared function yang bisa dipakai oleh
   `MultiScreenBx5Adapter` juga.

4. **Sequential per screen** — WriteProgram ke screen A harus selesai sebelum
   mulai screen B, karena share serial port yang sama.

5. Setelah Phase 5 selesai, lanjut ke `phase-6-bridge-mode.md`.
