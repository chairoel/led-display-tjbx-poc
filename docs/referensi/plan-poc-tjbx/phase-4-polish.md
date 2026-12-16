# Phase 4: Polish & Testing — AI Agent Execution Plan

> **Estimasi**: 1 hari
> **Prasyarat**: Phase 3 selesai (BX-5 protocol working)
> **Output**: UI lengkap dan polished, semua fitur tervalidasi

---

## Tujuan Phase Ini

1. LogScreen lengkap — real-time scrolling, filter, stats, color-coded
2. ConfigScreen BX-5 — semua parameter BX-5 configurable
3. Quick Actions — Ping, Screen On/Off buttons
4. End-to-end testing dengan hardware
5. Bug fix & edge cases

---

## Step 4.1 — LogScreen (Full Implementation)

File: `app/src/main/kotlin/com/tije/led/poc/ui/screen/LogScreen.kt`

### Requirements

| Feature | Detail |
|---|---|
| Log list | `LazyColumn` dengan `LogEntry` items |
| Auto-scroll | Scroll ke bottom otomatis saat ada entry baru |
| Filter chips | `All` / `TX` / `RX` / `Status` — single select |
| Clear button | Hapus semua log entries |
| Stats bar | TX count, RX count, Error count, Timeout count |
| Color coding | TX = Cyan `#00BCD4`, RX = Lime `#CDDC39`, Status = White, Error = Red `#F44336` |
| Hex display | Tampilkan hex dump untuk TX/RX data |
| Parsed info | Untuk BX-5: tampilkan parsed command/response name di samping hex |

### Log Item Layout

```
┌─────────────────────────────────────────────┐
│ 14:32:05.123 TX  $000~Menuju Blok M%$100..  │  ← Simple Text (ASCII)
│ 14:32:05.125 TX  A6 02 FE 00 52 05 00 00..  │  ← BX-5 (hex dump)
│ 14:32:05.340 RX  A6 02 01 00 52 05 00 01..  │  ← Response hex
│ 14:32:05.341 ✅  ACK received (ProgramLock)  │  ← Parsed status
│ 14:32:05.500 ❌  Timeout: no response 3000ms │  ← Error
└─────────────────────────────────────────────┘
```

### Display Rules

| Adapter | TX Display | RX Display |
|---|---|---|
| Simple Text | Raw string (ASCII readable) | N/A (one-way) |
| BX-5 | Hex dump + command name | Hex dump + parsed response |

### Implementation Notes

- Gunakan `LazyListState.animateScrollToItem()` untuk auto-scroll
- Limit max log entries di memory (e.g. 1000) — drop oldest saat overflow
- Gunakan `monospace` font untuk hex dump

---

## Step 4.2 — ConfigScreen BX-5 Enhancement

File: `app/src/main/kotlin/com/tije/led/poc/ui/screen/ConfigScreen.kt`

### BX-5 Screen Config Section

Hanya visible saat `adapterType == BX_5`. Fields:

| Field | Type | Default | Validation | Keterangan |
|---|---|---|---|---|
| Screen Width | Number input | 96 | 8 - 9999 | Pixel width display |
| Screen Height | Number input | 16 | 8 - 9999 | Pixel height display |
| Font Size | Number input | 12 | 8 - 64 | Font rendering size |
| Color Type | Dropdown | RG Dual (2) | Mono(1) / RG(2) / RGB565(3) | Encoding method |
| Controller Address | Number input | 1 | 0 - 255 | DstAddr di header |
| Scroll Speed | Number input | 4 | 1 - 8 | Program scroll speed |

### Behavior saat Adapter Switch

Saat user ganti adapter type:
1. **Disconnect** jika sedang connected
2. **Show/hide** BX-5 config section
3. **Update preview mode** di SendTextScreen (string vs hex)
4. **Enable/disable** Quick Actions (BX-5 only)
5. **Suggest baud rate**: Simple Text → 2400, BX-5 → 9600

### Baud Rate Dropdown Values

```kotlin
val baudRates = listOf(2400, 9600, 19200, 38400, 57600, 115200)
```

### Default configs dari TJBX.txt aktual di bus

Untuk referensi user:

| Screen | Dimensi | Font | Speed | BTID |
|---|---|---|---|---|
| Depan | 128×32 | 28 | 2 | $100 |
| Dalam | 96×16 | 12 | 4 | $000 |
| Samping | 96×16 | 12 | 4 | $100 |

---

## Step 4.3 — Quick Actions (BX-5 only)

Di ConfigScreen, section "Quick Actions":

### Buttons

| Button | Label | Action | Adapter |
|---|---|---|---|
| PING | 🔍 PING | Send Ping → show PingResult card | BX-5 only |
| SCREEN ON | 💡 ON | Send SwitchOnOffScreen(true) | BX-5 only |
| SCREEN OFF | ⬛ OFF | Send SwitchOnOffScreen(false) | BX-5 only |

### PingResult Card

Ditampilkan setelah Ping berhasil:

```
┌─ Ping Result ──────────────────────┐
│ Controller: BX-5 R5                 │
│ Firmware: v2.1.3                    │
│ Screen: 96×16 px                    │
│ Color: RG Dual                      │
│ Brightness: 100%                    │
│ Status: ON                          │
└─────────────────────────────────────┘
```

### Disabled States

- Semua Quick Actions disabled saat **disconnected**
- Semua Quick Actions disabled saat **adapter = Simple Text**
- Loading indicator saat command in-flight

---

## Step 4.4 — Testing & Bug Fix

### Test Matrix

| Test Case | Adapter | Input | Expected |
|---|---|---|---|
| Basic indoor text | Simple Text | "Menuju Blok M" (yellow) | LED shows yellow text |
| Multi-frame | Simple Text | Indoor + Side + Front | All 3 displays update |
| Red color | Simple Text | "PERHATIAN!" (red) | LED shows red text |
| Green color | Simple Text | Dynamic text (green) | LED shows green text |
| Mixed color | Simple Text | Static=red, Dynamic=yellow | Both colors correct |
| Empty text | Both | All fields empty | KIRIM disabled / error |
| Long text | Both | 100+ chars | Text scrolls on LED |
| BX-5 Ping | BX-5 | Click PING | PingResult card shows |
| BX-5 Write | BX-5 | "Test 123" (yellow) | LED shows yellow text |
| BX-5 Screen ON/OFF | BX-5 | Click ON/OFF | Display toggles |
| Disconnect during send | Both | Unplug cable during send | Error shown, no crash |
| Rapid sends | Both | Click KIRIM repeatedly | Queue or debounce |
| Port refresh | Both | Plug/unplug USB adapter | Port list updates |
| Special chars | Both | `~{}\|%$` in text | No protocol corruption |

### Edge Cases to Handle

1. **Serial port not found** → clear error message + suggest refresh
2. **Connection lost mid-send** → timeout error + allow reconnect
3. **BX-5 NACK response** → show error type from `ErrorTypes` enum
4. **Memory full on controller** → show "MEM not enough" error
5. **CRC mismatch on response** → retry once, then error
6. **Empty text submission** → validate before send, show toast
7. **Text with protocol chars** (`$`, `%`, `~`, `{`, `}`) → simple text: these ARE protocol chars, should work as-is. For BX-5: rendered as bitmap pixels, no escaping needed

### Performance Considerations

1. **Log list** — virtualized with `LazyColumn`, cap at 1000 entries
2. **Bitmap rendering** — do on IO dispatcher, not main thread
3. **SharedFlow buffer** — 64 for response, 256 for log — drop oldest
4. **UI state updates** — debounce rapid text input for preview

---

## Step 4.5 — Final Cleanup

- [ ] Remove any TODO/FIXME comments that are resolved
- [ ] Ensure all `Result.failure` cases show user-friendly messages
- [ ] Verify dark theme looks good on all screens
- [ ] Test orientation change (ViewModel survives)
- [ ] Check memory — no leaks from SharedFlow collectors

---

## Validasi Phase 4 — Checklist (Final)

### LogScreen
- [ ] Log entries show with correct colors (TX=Cyan, RX=Lime, Error=Red)
- [ ] Auto-scroll works when new entries arrive
- [ ] Filter chips work (All/TX/RX/Status)
- [ ] Clear button removes all entries
- [ ] Stats bar shows correct counts
- [ ] Hex dump readable in monospace font

### ConfigScreen
- [ ] BX-5 config section shows/hides based on adapter type
- [ ] All number inputs have validation (reject out of range)
- [ ] Adapter switch disconnects if connected
- [ ] Quick Actions disabled when disconnected
- [ ] Ping shows PingResult card
- [ ] Screen ON/OFF toggles display

### End-to-End
- [ ] Simple Text: full flow from input → preview → KIRIM → LED display
- [ ] BX-5: full WriteProgram → text appears on LED
- [ ] Both adapters: connect → send → disconnect → reconnect works
- [ ] Error scenarios handled gracefully (no crash)
- [ ] App survives orientation change

---

## Catatan untuk AI Agent

1. **Phase 4 adalah polish** — jangan refactor arsitektur, fokus pada UX dan robustness
2. **LogScreen harus performant** — jangan hold semua logs in memory selamanya
3. **Quick Actions adalah bonus** — jika Ping belum working karena command bytes unknown,
   tetap buat UI-nya dengan proper error handling
4. **Dark theme** — ini default, pastikan semua text readable di dark background
5. **Test dengan hardware** — ini fase terakhir, validasi end-to-end sangat penting
6. Setelah Phase 4 selesai → **PoC complete** 🎉
