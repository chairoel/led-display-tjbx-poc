# PoC LED Display Controller — Arsitektur

## Layer Diagram

```mermaid
graph TB
    subgraph UI["UI Layer (Jetpack Compose)"]
        direction LR
        SendScreen["SendTextScreen<br/>Input teks + warna"]
        ConfigScreen["ConfigScreen<br/>Port + adapter config"]
        LogScreen["LogScreen<br/>Real-time TX/RX log"]
    end

    subgraph VM["ViewModel Layer"]
        MainVM["MainViewModel<br/>State management<br/>+ orchestration"]
    end

    subgraph Domain["Domain Layer"]
        direction LR
        LEDAdapter["«interface»<br/>LEDAdapter"]
        SimpleAdapter["SimpleTextAdapter<br/>$000~text%"]
        Bx5Adapter["Bx5Adapter<br/>BX-5 binary protocol"]
    end

    subgraph Protocol["Protocol Layer"]
        direction LR
        STF["SimpleTextFrameBuilder"]
        BFB["Bx5FrameBuilder"]
        BCS["Bx5Checksum"]
        BBU["Bx5ByteUtils"]
        BCMD["Bx5Commands"]
        BRP["Bx5ResponseParser"]
        BBR["Bx5BitmapRenderer"]
        BCE["Bx5ColorEncoder"]
    end

    subgraph Serial["Serial Layer"]
        SPM["SerialPortManager"]
        BSC["BidirectionalSerialController<br/>(extends SerialHelper)"]
    end

    subgraph Lib["Local Module: serial-port"]
        MASCILL["serial-port module<br/>(SerialModuleAccess, SerialHelper,<br/>SerialPort JNI)"]
    end

    UI --> VM
    VM --> Domain
    LEDAdapter --> SimpleAdapter
    LEDAdapter --> Bx5Adapter
    SimpleAdapter --> STF
    SimpleAdapter --> Serial
    Bx5Adapter --> BFB
    Bx5Adapter --> BCMD
    Bx5Adapter --> BBR
    Bx5Adapter --> BCE
    BFB --> BCS
    BFB --> BBU
    BCMD --> BFB
    BCMD --> BRP
    Serial --> Lib

    style LEDAdapter fill:#FF9800,stroke:#333,color:#fff
    style SimpleAdapter fill:#4CAF50,stroke:#333,color:#fff
    style Bx5Adapter fill:#ff6b35,stroke:#333,color:#fff
```

## Project File Structure

```
led-display-poc/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── kotlin/com/tije/led/poc/
│   │   │   │
│   │   │   ├── MainActivity.kt
│   │   │   ├── App.kt                         ← Application class (manual DI init)
│   │   │   │
│   │   │   ├── ui/
│   │   │   │   ├── MainScreen.kt               ← Scaffold + Bottom nav (3 tabs)
│   │   │   │   ├── screen/
│   │   │   │   │   ├── SendTextScreen.kt       ← Input teks, warna, target, tombol KIRIM
│   │   │   │   │   ├── ConfigScreen.kt         ← Adapter, port, baud, BX-5 params
│   │   │   │   │   └── LogScreen.kt            ← TX/RX log, filter, clear
│   │   │   │   ├── component/
│   │   │   │   │   ├── ColorPicker.kt          ← Row of Yellow/Red/Green chips
│   │   │   │   │   ├── SectionInput.kt         ← Static + Dynamic text per section
│   │   │   │   │   ├── PortDropdown.kt         ← Serial port dropdown
│   │   │   │   │   └── StatusBar.kt            ← Connection status indicator
│   │   │   │   └── theme/
│   │   │   │       └── Theme.kt
│   │   │   │
│   │   │   ├── viewmodel/
│   │   │   │   ├── MainViewModel.kt            ← All state + business logic
│   │   │   │   └── MainUiState.kt              ← UI state data classes
│   │   │   │
│   │   │   ├── domain/
│   │   │   │   ├── model/
│   │   │   │   │   ├── DisplayTarget.kt        ← enum INDOOR, SIDE, FRONT_REAR
│   │   │   │   │   ├── TextColor.kt            ← enum YELLOW(~), RED({), GREEN(})
│   │   │   │   │   ├── RunningTextPayload.kt   ← 3 sections with color + text
│   │   │   │   │   ├── AdapterType.kt          ← enum SIMPLE_TEXT, BX_5
│   │   │   │   │   ├── ConnectionConfig.kt     ← port, baud, adapter type
│   │   │   │   │   ├── Bx5ScreenConfig.kt      ← width, height, fontSize, colorType
│   │   │   │   │   └── LogEntry.kt             ← timestamp, direction, data, message
│   │   │   │   └── adapter/
│   │   │   │       ├── LEDAdapter.kt            ← Interface
│   │   │   │       ├── SimpleTextAdapter.kt     ← Fire-and-forget
│   │   │   │       └── Bx5Adapter.kt           ← Full BX-5 orchestration
│   │   │   │
│   │   │   ├── protocol/
│   │   │   │   ├── simpletext/
│   │   │   │   │   └── SimpleTextFrameBuilder.kt
│   │   │   │   └── bx5/
│   │   │   │       ├── Bx5FrameBuilder.kt       ← Header + Body + CRC-16 + Escape
│   │   │   │       ├── Bx5Checksum.kt           ← CRC-16 (MODBUS) lookup table
│   │   │   │       ├── Bx5ByteUtils.kt          ← Escape/Unescape byte stuffing
│   │   │   │       ├── Bx5Commands.kt           ← Ping, ProgramLock, OFS commands
│   │   │   │       ├── Bx5ResponseParser.kt     ← Parse ACK, PingStatus, MemVolume
│   │   │   │       ├── Bx5BitmapRenderer.kt     ← Text → Bitmap (Android Canvas)
│   │   │   │       └── Bx5ColorEncoder.kt       ← R, RG, RGB565 encoding
│   │   │   │
│   │   │   └── serial/
│   │   │       ├── SerialPortManager.kt          ← Wrapper: list, connect, send, receive
│   │   │       └── BidirectionalSerialController.kt ← extends SerialHelper
│   │   │
│   │   └── res/
│   │       ├── values/
│   │       │   ├── strings.xml
│   │       │   └── themes.xml
│   │       └── mipmap-*/
│   │
│   └── build.gradle.kts
│
├── serial-port/                                ← Local module (copy dari repo lokal)
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/mascill/serialport/
│   │   │   ├── SerialPort.kt                   ← JNI wrapper (native open/close)
│   │   │   ├── access/
│   │   │   │   ├── SerialModuleAccess.kt        ← High-level API (connect, send, list)
│   │   │   │   └── SerialControl.kt             ← SerialHelper impl with DispatchQueue
│   │   │   ├── helper/
│   │   │   │   ├── SerialHelper.kt              ← Abstract base (send, sendHex, onDataReceived)
│   │   │   │   ├── DataFormatUtils.kt           ← Hex/Byte conversion utilities
│   │   │   │   ├── DeviceSerialHelper.kt        ← Hardware serial number reader
│   │   │   │   ├── AssistBean.kt                ← Test data bean
│   │   │   │   ├── ShellUtils.kt                ← Shell command executor
│   │   │   │   └── thread/
│   │   │   │       ├── ReadThread.kt            ← Serial read loop (1024 buf, prepend nPort)
│   │   │   │       ├── SendThread.kt            ← Periodic send loop
│   │   │   │       └── DispatchQueueThread.kt   ← Async dispatch queue
│   │   │   └── constant/
│   │   │       ├── SerialAccess.kt              ← Port detection constants
│   │   │       ├── BaudRates.kt                 ← Baud rate list + adapter
│   │   │       └── ParityOptions.kt             ← Parity options
│   │   └── cpp/
│   │       ├── CMakeLists.txt                   ← Native build config
│   │       ├── SerialPort.c                     ← JNI: open/close/parity (termios)
│   │       └── SerialPort.h                     ← JNI header
│   └── build.gradle.kts
│
├── gradle/
│   └── libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## LEDAdapter Interface

```kotlin
/**
 * Pluggable adapter for different LED controller protocols.
 * Implementations handle protocol translation from RunningTextPayload
 * to hardware-specific serial frames.
 */
interface LEDAdapter {

    /** Human-readable adapter name for UI display */
    val adapterName: String

    /** Connect to LED controller via serial */
    suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig? = null,  // only used by BX-5
    ): Result<Unit>

    /** Ping / check connection. BX-5: full ping. Simple: check serial open */
    suspend fun ping(): Result<PingResult>

    /** Send running text payload to LED display(s) */
    suspend fun sendText(payload: RunningTextPayload): Result<Unit>

    /** Disconnect and release serial resources */
    suspend fun disconnect()

    /** Observe TX/RX log events for debugging */
    val logFlow: SharedFlow<LogEntry>
}
```

## Dependency Graph

```mermaid
graph LR
    subgraph External
        COMPOSE["Compose BOM<br/>2026.06.01"]
        MATERIAL3["Material3"]
        LIFECYCLE["Lifecycle 2.10.0<br/>ViewModel + Compose"]
        COROUTINES["Coroutines<br/>1.11.0"]
    end

    subgraph SerialMod["serial-port module (local)"]
        SERIAL["SerialHelper<br/>SerialModuleAccess<br/>SerialPort (JNI)"]
    end

    subgraph App["app module"]
        UI_CODE["UI + ViewModel"]
        DOMAIN_CODE["Domain + Protocol"]
        SERIAL_CODE["Serial Layer"]
    end

    UI_CODE --> COMPOSE
    UI_CODE --> MATERIAL3
    UI_CODE --> LIFECYCLE
    DOMAIN_CODE --> COROUTINES
    SERIAL_CODE --> SerialMod
    SERIAL_CODE --> COROUTINES
```

## Data Flow

```mermaid
sequenceDiagram
    participant User as User (UI)
    participant VM as MainViewModel
    participant Adapter as LEDAdapter<br/>(Simple / BX-5)
    participant Serial as SerialPortManager
    participant HW as LED Hardware

    Note over User: Tab "Config"
    User->>VM: Select adapter, port, baud
    VM->>Adapter: connect(port, baud, config)
    Adapter->>Serial: open port
    Serial->>HW: Serial connection established

    Note over User: Tab "Send Text"
    User->>VM: Input text, color, target → KIRIM
    VM->>Adapter: sendText(payload)

    alt SimpleTextAdapter
        Adapter->>Adapter: Build "$000~text%$100~text%"
        Adapter->>Serial: send(stringBytes)
        Serial->>HW: Fire-and-forget
    else Bx5Adapter
        Adapter->>Serial: ProgramLock(UNLOCK)
        HW-->>Serial: ACK
        Adapter->>Serial: Ping
        HW-->>Serial: PingStatus
        Adapter->>Adapter: text → Canvas → Bitmap
        Adapter->>Adapter: Bitmap → EncodeColorRG → byte[]
        Adapter->>Adapter: byte[] → BxProgramFile
        Adapter->>Serial: StartFileTransf
        HW-->>Serial: ACK
        loop every block
            Adapter->>Serial: WriteFileBlock(data)
            HW-->>Serial: ACK
        end
        Adapter->>Serial: EndFileTransf
        HW-->>Serial: ACK
        Adapter->>Serial: ProgramLock(SAVE)
        HW-->>Serial: ACK
    end

    Adapter-->>VM: Result<Unit>
    VM-->>User: Update status (Success / Error)

    Note over User: Tab "Log"
    Serial-->>VM: logFlow emits TX/RX entries
    VM-->>User: Real-time log display
```

## Manual DI (tanpa Hilt)

Karena ini PoC standalone, DI dilakukan manual di `App.kt`:

```kotlin
class App : Application() {
    // Serial module (local module — com.mascill.serialport)
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }
    
    // Adapters (created on demand based on config)
    fun createAdapter(type: AdapterType): LEDAdapter = when (type) {
        AdapterType.SIMPLE_TEXT -> SimpleTextAdapter(serialPortManager)
        AdapterType.BX_5 -> Bx5Adapter(serialPortManager)
    }
}
```

ViewModel mendapat `App` instance via `AndroidViewModelFactory`.

## Perbedaan Kunci dari OBU Mikrotrans

| Aspek | OBU Mikrotrans | PoC LED Display |
|---|---|---|
| DI | Hilt + @Module | Manual (no DI framework) |
| Serial mode | **One-way** (send only) | **Bidirectional** (send + receive) |
| Adapter | Hardcoded simple text | **Pluggable** (Simple / BX-5) |
| Baud rate | Fixed 2400 | **Configurable** |
| Screen config | Tidak ada | BX-5: width, height, font, color type |
| Bus type logic | STANDARD/ARTICULATED/LOW_ENTRY | Tidak ada (PoC = direct send) |
| onDataReceived | Empty (ignored) | **Parses response** (ACK, Ping, etc) |
| Module structure | Multi-module (core/domain/hardware/...) | **Two modules** (app + serial-port local) |
