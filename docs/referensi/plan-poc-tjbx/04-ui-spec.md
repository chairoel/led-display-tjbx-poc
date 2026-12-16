# PoC LED Display Controller — UI Specification

## Navigation Structure

```mermaid
graph LR
    subgraph BottomNav["Bottom Navigation (3 tabs)"]
        T1["📝 Send Text"]
        T2["⚙️ Config"]
        T3["📋 Log"]
    end

    T1 --> S1["SendTextScreen"]
    T2 --> S2["ConfigScreen"]
    T3 --> S3["LogScreen"]
```

## Global: Status Bar

Di bagian **atas** setiap screen, ada persistent status bar:

```
┌──────────────────────────────────────────────────┐
│ 🟢 Connected — ttyS1 @ 9600 baud (BX-5 Adapter)│
│ ─────────────────────────────────────────────── │
│              (Screen content below)              │
```

| Status | Icon | Warna | Text |
|---|---|---|---|
| Disconnected | 🔴 | Red | `Disconnected` |
| Connecting | 🟡 | Amber | `Connecting to {port}...` |
| Connected | 🟢 | Green | `Connected — {port} @ {baud} ({adapter})` |
| Error | ⚠️ | Red | `Error: {message}` |

---

## Screen 1: SendTextScreen (Tab "Send Text")

### Layout

```
┌─────────────────────────────────────────────────────┐
│ [Status Bar]                                         │
├─────────────────────────────────────────────────────┤
│                                                      │
│  ┌─ Indoor ($000) ─────────────────────────────┐    │
│  │ Static Text: [          ] Color: [🟡][🔴][🟢]│   │
│  │ Dynamic Text: [                    ] [🟡][🔴][🟢]│
│  └──────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Side ($100) ───────────────────────────────┐    │
│  │ Static Text: [          ] Color: [🟡][🔴][🟢]│   │
│  │ Dynamic Text: [                    ] [🟡][🔴][🟢]│
│  └──────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Front/Rear ($200) ────────────────────────┐     │
│  │ Static Text: [          ] Color: [🟡][🔴][🟢]│   │
│  │ Dynamic Text: [                    ] [🟡][🔴][🟢]│
│  └──────────────────────────────────────────────┘    │
│                                                      │
│  ┌──────────────────────────────────────────────┐    │
│  │          [ 🚀 KIRIM KE DISPLAY ]             │    │
│  └──────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Preview ───────────────────────────────────┐    │
│  │ $000~Menuju Blok M%$100~1K|~Cibubur - Blo.. │    │
│  └──────────────────────────────────────────────┘    │
│                                                      │
│  Last sent: ✅ Success at 14:32:05                   │
│                                                      │
├─────────────────────────────────────────────────────┤
│   [📝 Send]     [⚙️ Config]     [📋 Log]           │
└─────────────────────────────────────────────────────┘
```

### Komponen

#### SectionInput

Setiap display section (Indoor / Side / Front-Rear) punya:

| Field | Type | Default | Keterangan |
|---|---|---|---|
| Static Text | `TextField` | `""` | Teks statis (kode rute, misal "1K\|") |
| Static Color | `FilterChip` row | Yellow | Warna teks statis |
| Dynamic Text | `TextField` | `""` | Teks scrolling (nama halte/rute) |
| Dynamic Color | `FilterChip` row | Yellow | Warna teks dinamis |
| Enable | `Checkbox` | ✅ Indoor, ✅ Side, ✅ Front | Bisa matikan per section |

#### ColorPicker

Row of 3 `FilterChip`:
- 🟡 **Yellow** (`~`) — chip color: `#FFC107`
- 🔴 **Red** (`{`) — chip color: `#F44336`
- 🟢 **Green** (`}`) — chip color: `#4CAF50`

Selectable (single select per field).

#### Preview Panel

Real-time preview string yang akan dikirim, format:
- Simple Text mode: raw string `$000~text%$100~text%`
- BX-5 mode: hex dump dari frame `A5 02 FE 00 52 05 ...`

#### Tombol KIRIM

- `Button` full width
- Disabled saat disconnected
- Loading state saat mengirim
- Warna: Primary (enabled), Gray (disabled)

---

## Screen 2: ConfigScreen (Tab "Config")

### Layout

```
┌─────────────────────────────────────────────────────┐
│ [Status Bar]                                         │
├─────────────────────────────────────────────────────┤
│                                                      │
│  ┌─ Adapter ──────────────────────────────────┐     │
│  │ Type: [▼ BX-5 Protocol          ]          │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Serial Port ──────────────────────────────┐     │
│  │ Port:      [▼ ttyS1                ]       │     │
│  │ Baud Rate: [▼ 9600                 ]       │     │
│  │                                             │     │
│  │ [ 🔌 CONNECT ]  [ ❌ DISCONNECT ]          │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ BX-5 Screen Config ──────────────────────┐     │
│  │ (hanya muncul jika adapter = BX-5)         │     │
│  │                                             │     │
│  │ Screen Width:  [ 96  ] px                  │     │
│  │ Screen Height: [ 16  ] px                  │     │
│  │ Font Size:     [ 12  ] px                  │     │
│  │ Color Type:    [▼ RG Dual-Color     ]      │     │
│  │ Controller Address: [ 1 ] (0-255)          │     │
│  │ Scroll Speed:  [ 4   ] (1-8)              │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Quick Actions ────────────────────────────┐     │
│  │ [ 🔍 PING ]  [ 💡 SCREEN ON ] [ ⬛ OFF ]  │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Ping Result ──────────────────────────────┐     │
│  │ Controller: BX-5 R5                         │     │
│  │ Firmware: v2.1.3                            │     │
│  │ Screen: 96×16 px                            │     │
│  │ Color: RG Dual                              │     │
│  │ Brightness: 100%                            │     │
│  │ Status: ON                                  │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
├─────────────────────────────────────────────────────┤
│   [📝 Send]     [⚙️ Config]     [📋 Log]           │
└─────────────────────────────────────────────────────┘
```

### Komponen

#### Adapter Type Dropdown

| Value | Label |
|---|---|
| `SIMPLE_TEXT` | Simple Text Protocol ($000~text%) |
| `BX_5` | ONBON BX-5 Protocol (binary) |

Saat ganti adapter:
- Disconnect jika connected
- Show/hide BX-5 Screen Config section
- Update preview mode di SendTextScreen

#### Serial Port Dropdown

- Populate dari `serialModuleAccess.getListPort()`
- Refresh button di samping dropdown
- Show "No ports found" jika kosong

#### Baud Rate Dropdown

| Value | Keterangan |
|---|---|
| `2400` | OBU standard / Simple Text default |
| `9600` | BX-5 common default |
| `19200` | |
| `38400` | |
| `57600` | BX-5 alternative |
| `115200` | |

#### BX-5 Screen Config

Hanya visible saat `adapter = BX_5`. Default values dari TJBX.txt:

| Field | Type | Default | Validation |
|---|---|---|---|
| Width | `NumberField` | 96 | 8 - 9999 |
| Height | `NumberField` | 16 | 8 - 9999 |
| Font Size | `NumberField` | 12 | 8 - 64 |
| Color Type | Dropdown | RG Dual (2) | Mono(1) / RG(2) / RGB565(3) |
| Controller Address | `NumberField` | 1 | 0 - 255 |
| Scroll Speed | `NumberField` | 4 | 1 - 8 |

#### Quick Actions

| Button | Adapter | Action |
|---|---|---|
| PING | BX-5 only | Send Ping command, show response |
| SCREEN ON | BX-5 only | Send SwitchOnOffScreen(ON) |
| SCREEN OFF | BX-5 only | Send SwitchOnOffScreen(OFF) |

---

## Screen 3: LogScreen (Tab "Log")

### Layout

```
┌─────────────────────────────────────────────────────┐
│ [Status Bar]                                         │
├─────────────────────────────────────────────────────┤
│                                                      │
│  Filter: [All] [TX] [RX] [Status]     [🗑️ Clear]   │
│                                                      │
│  ┌─ Log Output ───────────────────────────────┐     │
│  │ 14:32:05.123 TX  $000~Menuju Blok M%$100.. │     │
│  │ 14:32:05.125 TX  A6 02 FE 00 52 05 00 00.. │     │
│  │ 14:32:05.340 RX  A6 02 01 00 52 05 00 01.. │     │
│  │ 14:32:05.341 ✅  ACK received (ProgramLock)│     │
│  │ 14:32:05.342 TX  A6 02 FE 00 52 05 00 02.. │     │
│  │ 14:32:05.560 RX  A6 02 01 00 52 05 00 03.. │     │
│  │ 14:32:05.561 ✅  PingStatus: BX-5 R5, 96.. │     │
│  │ ...                                         │     │
│  │ (auto-scroll ke bawah)                      │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
│  ┌─ Stats ────────────────────────────────────┐     │
│  │ TX: 15 frames (2.4 KB) | RX: 12 frames    │     │
│  │ Errors: 0 | Timeouts: 1                    │     │
│  └─────────────────────────────────────────────┘    │
│                                                      │
├─────────────────────────────────────────────────────┤
│   [📝 Send]     [⚙️ Config]     [📋 Log]           │
└─────────────────────────────────────────────────────┘
```

### LogEntry Format

```kotlin
data class LogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val direction: LogDirection,
    val rawData: ByteArray? = null,
    val message: String = "",
) {
    enum class LogDirection { TX, RX, STATUS, ERROR }

    fun formatTimestamp(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))

    fun formatHex(): String =
        rawData?.joinToString(" ") { "%02X".format(it) } ?: ""

    companion object {
        fun tx(data: ByteArray) = LogEntry(direction = TX, rawData = data)
        fun rx(data: ByteArray) = LogEntry(direction = RX, rawData = data)
        fun status(msg: String) = LogEntry(direction = STATUS, message = msg)
        fun error(msg: String) = LogEntry(direction = ERROR, message = msg)
    }
}
```

### Log Display Rules

| Mode | TX Display | RX Display |
|---|---|---|
| Simple Text | Raw string (ASCII readable) | N/A (one-way) |
| BX-5 | Hex dump + parsed command name | Hex dump + parsed response |

### Filter Chips

| Filter | Shows |
|---|---|
| All | Semua log entries |
| TX | Hanya data yang dikirim |
| RX | Hanya data yang diterima |
| Status | Status changes + parsed responses |

---

## Color Theme

| Element | Color | Hex |
|---|---|---|
| Primary | Transjakarta Blue | `#1565C0` |
| Background | Dark | `#121212` |
| Surface | Dark surface | `#1E1E1E` |
| TX text | Cyan | `#00BCD4` |
| RX text | Lime | `#CDDC39` |
| Status text | White | `#FFFFFF` |
| Error text | Red | `#F44336` |
| LED Yellow | Amber | `#FFC107` |
| LED Red | Red | `#F44336` |
| LED Green | Green | `#4CAF50` |

> Dark theme default karena konteks IoT/hardware testing sering di lingkungan
> gelap (workshop, garasi bus).

---

## State Management (MainUiState)

```kotlin
data class MainUiState(
    // Connection
    val connectionStatus: ConnectionStatus = DISCONNECTED,
    val adapterType: AdapterType = SIMPLE_TEXT,
    val selectedPort: String = "",
    val baudRate: Int = 9600,
    val availablePorts: List<String> = emptyList(),

    // BX-5 config
    val screenWidth: Int = 96,
    val screenHeight: Int = 16,
    val fontSize: Int = 12,
    val colorType: Int = 2,         // RG dual
    val controllerAddress: Int = 1,
    val scrollSpeed: Int = 4,

    // Send text
    val indoorStatic: String = "",
    val indoorDynamic: String = "",
    val indoorStaticColor: TextColor = YELLOW,
    val indoorDynamicColor: TextColor = YELLOW,
    val indoorEnabled: Boolean = true,
    // ... (sama untuk side, frontRear)

    // Status
    val isSending: Boolean = false,
    val lastSendResult: SendResult? = null,
    val pingResult: PingResult? = null,

    // Log
    val logEntries: List<LogEntry> = emptyList(),
    val logFilter: LogDirection? = null,  // null = all
)
```
