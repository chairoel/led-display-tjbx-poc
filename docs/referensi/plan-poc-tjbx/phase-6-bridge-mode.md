# Phase 6: Bridge / Daemon Mode — AI Agent Execution Plan

> **Estimasi**: 2 hari
> **Prasyarat**: Phase 5 selesai (Multi-Screen & BTID routing working)
> **Output**: Auto-listen mode, terima Simple Text → route → kirim BX-5 ke LED
> **Tujuan**: Mereplikasi mode operasi daemon TJBX.exe

---

## Latar Belakang

TJBX.exe berjalan sebagai **daemon** (background process) yang:

1. **Listen** pada RTPort (COM5 @ 2400 baud) — terima Simple Text dari AUTORUN.EXE
2. **Parse** incoming `$000~text%$100~text%` frames secara realtime
3. **Route** per BTID ke screen yang sesuai
4. **Kirim** BX-5 WriteProgram ke masing-masing LED controller via BTPort (@ 57600)
5. **Loop** terus-menerus sampai process dihentikan

```mermaid
graph LR
    subgraph INPUT["Input (RTPort)"]
        RT["Serial @ 2400 baud<br/>Receive Simple Text"]
    end

    subgraph BRIDGE["Bridge Logic"]
        PARSE["Parse Frames<br/>$000~text%$100~text%"]
        ROUTE["BTID Router"]
        RENDER["Per-Screen Render<br/>Text → Bitmap"]
    end

    subgraph OUTPUT["Output (BTPort)"]
        BX5["BX-5 Protocol<br/>@ 57600 baud"]
        LED1["LED Screen 1"]
        LED2["LED Screen 2"]
        LED3["LED Screen 3"]
    end

    RT --> PARSE --> ROUTE --> RENDER --> BX5
    BX5 --> LED1
    BX5 --> LED2
    BX5 --> LED3
```

### Yang Belum Ada di POC

POC saat ini:
- User harus **manual** ketik teks dan klik "Kirim"
- Tidak bisa menerima data dari source serial lain
- Tidak ada background service

Yang dibutuhkan:
- **Auto-listen** pada serial port input (RTPort)
- **Auto-parse** dan forward ke LED output (BTPort)
- **Android Foreground Service** agar tetap jalan di background
- **Dual serial port** — RTPort (input) dan BTPort (output) terpisah

---

## Step 6.1 — Dual Serial Port Support

### Perubahan Arsitektur

Saat ini `SerialPortManager` hanya mengelola **satu** serial port.
Untuk bridge mode, butuh **dua** port:

| Port | Fungsi | Baud Rate | Direction |
|------|--------|-----------|-----------|
| **RTPort** (Input) | Terima Simple Text dari AUTORUN/OBU | 2400 | RX only |
| **BTPort** (Output) | Kirim BX-5 ke LED controllers | 57600 | TX + RX (command-response) |

### Buat `DualPortManager.kt`

File: `app/src/main/kotlin/com/tije/led/poc/serial/DualPortManager.kt`

```kotlin
package com.tije.led.poc.serial

import com.tije.led.poc.domain.model.LogEntry
import kotlinx.coroutines.flow.SharedFlow

/**
 * Manages dual serial ports untuk bridge mode.
 *
 * RTPort: Input — receive Simple Text dari source (AUTORUN/OBU)
 * BTPort: Output — send BX-5 protocol ke LED controllers
 *
 * Kedua port berjalan secara independen pada baud rate berbeda.
 */
class DualPortManager(
    val rtPort: SerialPortManager,   // Input port (Simple Text, 2400 baud)
    val btPort: SerialPortManager,   // Output port (BX-5, 57600 baud)
) {

    data class DualPortConfig(
        val rtPortName: String,
        val rtBaudRate: Int = 2400,
        val btPortName: String,
        val btBaudRate: Int = 57600,
    )

    var config: DualPortConfig? = null
        private set

    /**
     * Connect kedua port.
     * RTPort connect dulu (input), lalu BTPort (output).
     */
    suspend fun connect(cfg: DualPortConfig): Result<Unit> {
        this.config = cfg

        // Connect RTPort (input)
        val rtResult = rtPort.connect(cfg.rtPortName, cfg.rtBaudRate)
        if (rtResult.isFailure) {
            return Result.failure(
                Exception("RTPort connect failed: ${rtResult.exceptionOrNull()?.message}")
            )
        }

        // Connect BTPort (output)
        val btResult = btPort.connect(cfg.btPortName, cfg.btBaudRate)
        if (btResult.isFailure) {
            rtPort.disconnect() // Rollback
            return Result.failure(
                Exception("BTPort connect failed: ${btResult.exceptionOrNull()?.message}")
            )
        }

        return Result.success(Unit)
    }

    /**
     * Disconnect kedua port.
     */
    fun disconnect() {
        rtPort.disconnect()
        btPort.disconnect()
        config = null
    }

    val isConnected: Boolean
        get() = rtPort.isConnected && btPort.isConnected
}
```

---

## Step 6.2 — Serial Listener (RTPort Input)

### Buat `SerialTextListener.kt`

File: `app/src/main/kotlin/com/tije/led/poc/serial/SerialTextListener.kt`

```kotlin
package com.tije.led.poc.serial

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Listener yang membaca data serial dari RTPort dan mengumpulkan
 * byte-byte menjadi frame Simple Text yang lengkap.
 *
 * Frame dimulai dengan '$' (0x24) dan diakhiri '%' (0x25).
 * Bisa ada multiple frame yang datang berurutan:
 * "$000~text1%$100~text2%$200~text3%"
 *
 * Listener akan buffer incoming bytes dan emit complete frame set
 * saat semua frames sudah diterima (detected by % followed by non-$ or timeout).
 */
class SerialTextListener(
    private val dataFlow: SharedFlow<ByteArray>,
) {
    /**
     * Observe incoming complete frame sets.
     *
     * Setiap emission adalah satu batch frames dari AUTORUN:
     * e.g., "$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%"
     *
     * Flow akan buffer partial data dan emit hanya saat frame
     * set sudah lengkap.
     */
    fun frameSetFlow(): Flow<String> = flow {
        val buffer = StringBuilder()
        var inFrame = false
        var frameCount = 0

        dataFlow.collect { data ->
            val text = String(data, Charsets.UTF_8)

            for (ch in text) {
                when (ch) {
                    '$' -> {
                        if (frameCount > 0 && !inFrame) {
                            // Previous frame set complete, emit
                            emit(buffer.toString())
                            buffer.clear()
                            frameCount = 0
                        }
                        inFrame = true
                        buffer.append(ch)
                    }
                    '%' -> {
                        buffer.append(ch)
                        inFrame = false
                        frameCount++
                    }
                    else -> {
                        buffer.append(ch)
                    }
                }
            }
        }
    }
}
```

> **Catatan**: Real implementation mungkin perlu debounce/timeout karena
> data serial datang byte-by-byte. Jika setelah '%' tidak ada '$' baru
> dalam ~100ms, anggap frame set sudah lengkap.

---

## Step 6.3 — Bridge Service Logic

### Buat `BridgeController.kt`

File: `app/src/main/kotlin/com/tije/led/poc/domain/bridge/BridgeController.kt`

```kotlin
package com.tije.led.poc.domain.bridge

import com.tije.led.poc.domain.adapter.MultiScreenBx5Adapter
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.ScreenDefinition
import com.tije.led.poc.domain.routing.BtidRouter
import com.tije.led.poc.serial.DualPortManager
import com.tije.led.poc.serial.SerialTextListener
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * Bridge controller — core engine untuk bridge mode.
 *
 * Mengelola flow:
 * RTPort (listen) → Parse → Route → BTPort (BX-5 WriteProgram)
 *
 * State machine:
 * IDLE → CONNECTING → RUNNING → STOPPED
 *                 ↓
 *              ERROR → RETRY → CONNECTING
 */
class BridgeController(
    private val dualPortManager: DualPortManager,
    private val screens: List<ScreenDefinition>,
) {

    enum class BridgeState {
        IDLE,
        CONNECTING,
        RUNNING,
        STOPPED,
        ERROR,
    }

    private val _state = MutableStateFlow(BridgeState.IDLE)
    val state: StateFlow<BridgeState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(BridgeStats())
    val stats: StateFlow<BridgeStats> = _stats.asStateFlow()

    private var bridgeJob: Job? = null

    /**
     * Start bridge mode.
     *
     * @param config Dual port configuration
     * @param scope CoroutineScope untuk bridge loop
     */
    fun start(
        config: DualPortManager.DualPortConfig,
        scope: CoroutineScope,
    ) {
        if (_state.value == BridgeState.RUNNING) return

        bridgeJob = scope.launch {
            _state.value = BridgeState.CONNECTING

            // Connect kedua port
            val connectResult = dualPortManager.connect(config)
            if (connectResult.isFailure) {
                _state.value = BridgeState.ERROR
                return@launch
            }

            _state.value = BridgeState.RUNNING

            // Create listener untuk RTPort
            val listener = SerialTextListener(
                dualPortManager.rtPort.controller.responseFlow
            )

            // Create BX-5 adapter untuk BTPort
            val bx5Adapter = MultiScreenBx5Adapter(dualPortManager.btPort)
            bx5Adapter.setScreenDefinitions(screens)
            bx5Adapter.connect(
                portName = "", // Already connected via DualPortManager
                baudRate = config.btBaudRate,
            )

            // Main bridge loop
            try {
                listener.frameSetFlow().collect { frameSet ->
                    _stats.update { it.copy(framesReceived = it.framesReceived + 1) }

                    // Parse → Route → Send
                    val parsedFrames = BtidRouter.parseFrames(frameSet)
                    val routeResults = BtidRouter.route(parsedFrames, screens)

                    for (routeResult in routeResults) {
                        for (screen in routeResult.targetScreens) {
                            // WriteProgram per screen
                            // ... (delegate ke bx5Adapter internal method)
                            _stats.update {
                                it.copy(programsSent = it.programsSent + 1)
                            }
                        }
                    }

                    _stats.update {
                        it.copy(
                            lastFrameText = frameSet,
                            lastUpdateTime = System.currentTimeMillis(),
                        )
                    }
                }
            } catch (e: CancellationException) {
                // Normal stop
            } catch (e: Exception) {
                _state.value = BridgeState.ERROR
            }
        }
    }

    /**
     * Stop bridge mode.
     */
    fun stop() {
        bridgeJob?.cancel()
        bridgeJob = null
        dualPortManager.disconnect()
        _state.value = BridgeState.STOPPED
    }
}

/**
 * Bridge mode statistics.
 */
data class BridgeStats(
    val framesReceived: Int = 0,
    val programsSent: Int = 0,
    val errors: Int = 0,
    val lastFrameText: String = "",
    val lastUpdateTime: Long = 0L,
    val startTime: Long = 0L,
)
```

---

## Step 6.4 — Android Foreground Service

### Buat `BridgeService.kt`

File: `app/src/main/kotlin/com/tije/led/poc/service/BridgeService.kt`

```kotlin
package com.tije.led.poc.service

import android.app.*
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tije.led.poc.App
import com.tije.led.poc.MainActivity
import com.tije.led.poc.domain.bridge.BridgeController
import com.tije.led.poc.serial.DualPortManager
import kotlinx.coroutines.*

/**
 * Android Foreground Service untuk bridge mode.
 *
 * Memastikan bridge tetap berjalan saat app di-background.
 * Menampilkan persistent notification dengan status bridge.
 */
class BridgeService : Service() {

    private lateinit var bridgeController: BridgeController
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    companion object {
        const val CHANNEL_ID = "bridge_service_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.tije.led.poc.action.START_BRIDGE"
        const val ACTION_STOP = "com.tije.led.poc.action.STOP_BRIDGE"

        const val EXTRA_RT_PORT = "rt_port"
        const val EXTRA_RT_BAUD = "rt_baud"
        const val EXTRA_BT_PORT = "bt_port"
        const val EXTRA_BT_BAUD = "bt_baud"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val config = DualPortManager.DualPortConfig(
                    rtPortName = intent.getStringExtra(EXTRA_RT_PORT) ?: "",
                    rtBaudRate = intent.getIntExtra(EXTRA_RT_BAUD, 2400),
                    btPortName = intent.getStringExtra(EXTRA_BT_PORT) ?: "",
                    btBaudRate = intent.getIntExtra(EXTRA_BT_BAUD, 57600),
                )
                startBridge(config)
            }
            ACTION_STOP -> {
                stopBridge()
            }
        }
        return START_STICKY
    }

    private fun startBridge(config: DualPortManager.DualPortConfig) {
        val notification = buildNotification("Bridge running — listening on ${config.rtPortName}")
        startForeground(NOTIFICATION_ID, notification)

        // Initialize and start bridge
        val app = application as App
        val dualPort = DualPortManager(
            rtPort = app.createSerialPortManager(),
            btPort = app.createSerialPortManager(),
        )
        bridgeController = BridgeController(dualPort, /* screens from config */)
        bridgeController.start(config, serviceScope)

        // Update notification with stats periodically
        serviceScope.launch {
            bridgeController.stats.collect { stats ->
                val notification = buildNotification(
                    "Bridge: ${stats.framesReceived} received, " +
                    "${stats.programsSent} sent"
                )
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun stopBridge() {
        bridgeController.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LED Bridge Active")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "LED Bridge Service",
            NotificationManager.IMPORTANCE_LOW,
        )
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
```

### AndroidManifest.xml

```xml
<!-- Tambahkan di <application> -->
<service
    android:name=".service.BridgeService"
    android:foregroundServiceType="connectedDevice"
    android:exported="false" />
```

```xml
<!-- Tambahkan permissions -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
```

---

## Step 6.5 — Bridge Mode UI

### Buat `BridgeScreen.kt`

File: `app/src/main/kotlin/com/tije/led/poc/ui/screen/BridgeScreen.kt`

Tab baru di bottom navigation: "Bridge"

```
BridgeScreen
├── Mode Toggle Card
│   ├── "Manual Mode" ← current (default)
│   └── "Bridge Mode (TJBX)" ← auto-listen
│
├── Bridge Config (visible saat Bridge mode)
│   ├── RTPort Config
│   │   ├── Port Dropdown (input serial)
│   │   └── Baud Rate: 2400 (fixed/default)
│   ├── BTPort Config
│   │   ├── Port Dropdown (output serial)
│   │   └── Baud Rate: 57600 (fixed/default)
│   └── Screen Layout: [Preset Dropdown]
│
├── Bridge Controls
│   ├── [▶️ START BRIDGE] / [⏹️ STOP BRIDGE]
│   └── Status: IDLE / CONNECTING / RUNNING / ERROR
│
├── Live Stats Card
│   ├── Frames Received: 42
│   ├── Programs Sent: 126 (42 × 3 screens)
│   ├── Errors: 0
│   ├── Uptime: 2h 15m
│   └── Last Frame: "$000~Menuju Blok M%$100~..."
│
└── Last Activity Card
    ├── Timestamp: 14:32:05
    ├── Frame: "$000~Menuju Blok M%"
    ├── Routed to: Screen 2 (Indoor, 96×16)
    └── Status: ✅ Sent
```

### Navigation Update

Update `MainScreen.kt` untuk menambah tab Bridge:

```kotlin
enum class Screen(val title: String, val icon: ImageVector) {
    SEND_TEXT("Send", Icons.AutoMirrored.Filled.Send),
    CONFIG("Config", Icons.Default.Settings),
    BRIDGE("Bridge", Icons.Default.SwapHoriz),  // ← BARU
    LOG("Log", Icons.AutoMirrored.Filled.List),
}
```

---

## Step 6.6 — Auto-Reconnect

### Perubahan di `BridgeController`

Saat serial port disconnect (kabel tercabut), auto-retry:

```kotlin
// Di BridgeController:
private suspend fun reconnectLoop(config: DualPortConfig) {
    var retryCount = 0
    val maxRetries = 10
    val retryDelayMs = 5000L // 5 detik

    while (retryCount < maxRetries && _state.value == BridgeState.ERROR) {
        delay(retryDelayMs)
        retryCount++
        emitStatus("Reconnect attempt $retryCount/$maxRetries...")

        val result = dualPortManager.connect(config)
        if (result.isSuccess) {
            _state.value = BridgeState.RUNNING
            emitStatus("Reconnected!")
            return
        }
    }

    if (_state.value == BridgeState.ERROR) {
        emitStatus("Max retries reached. Bridge stopped.")
        _state.value = BridgeState.STOPPED
    }
}
```

---

## Validasi Phase 6 — Checklist

### Dual Port
- [ ] `DualPortManager` bisa connect RTPort (2400) dan BTPort (57600) bersamaan
- [ ] Disconnect satu port → disconnect kedua port (graceful)
- [ ] Error pada RTPort connect → rollback, tidak connect BTPort

### Serial Listener
- [ ] `SerialTextListener` accumulate bytes → emit complete frame set
- [ ] Handle partial data (frame split across multiple serial reads)
- [ ] Handle rapid consecutive frames tanpa gap

### Bridge Logic
- [ ] Receive "$000~text%$100~text%" → parse → route → send ke matching screens
- [ ] Stats counter terupdate (frames received, programs sent)
- [ ] Error pada 1 screen tidak menghentikan bridge
- [ ] Bridge terus listen setelah kirim (loop, bukan one-shot)

### Foreground Service
- [ ] Service start → notification muncul "Bridge running"
- [ ] App di-background → bridge tetap berjalan
- [ ] Service stop → notification hilang, port disconnect
- [ ] Stats update di notification secara periodik

### UI
- [ ] Bridge tab visible di bottom navigation
- [ ] START/STOP button toggle state correctly
- [ ] Live stats card update real-time
- [ ] Last activity card menunjukkan frame terakhir yang diterima
- [ ] RTPort dan BTPort dropdown menunjukkan port yang tersedia

### Auto-Reconnect
- [ ] Cable unplug → detect disconnect → retry 5s interval
- [ ] Reconnect berhasil → bridge resume
- [ ] Max retries exceeded → bridge stopped, user notified

---

## Catatan untuk AI Agent

1. **Dua serial port** membutuhkan dua instance `SerialPortManager` yang
   independent. Saat ini `App.kt` hanya punya satu. Tambahkan factory method
   `createSerialPortManager()` di `App`.

2. **Frame buffering** — data serial datang byte-by-byte. Butuh timeout-based
   buffer: setelah menerima `%` dan tidak ada data baru dalam ~100ms, emit
   frame set. Bisa pakai `debounce()` di Kotlin Flow.

3. **Bridge mode dan Manual mode mutually exclusive** — saat bridge active,
   Send Text tab bisa disabled atau menampilkan warning bahwa bridge sedang
   aktif.

4. **RTPort vs BTPort validation** — user tidak boleh memilih port yang sama
   untuk RTPort dan BTPort. Validasi di UI.

5. **App harus request permissions** untuk Foreground Service di Android 12+.
   Tambahkan permission handling di `MainActivity`.

6. **Pisahkan concern**: `BridgeController` tidak boleh tahu tentang Android
   Service. Service hanya wrapper lifecycle. Ini memudahkan testing.

7. Setelah Phase 6 selesai, lanjut ke `phase-7-config-advanced.md`.
