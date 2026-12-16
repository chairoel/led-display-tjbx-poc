# BX-5 Protocol Debugging Context

**Tanggal mulai debugging**: 8 Desember 2026
**Status**: 🔴 Controller tidak merespon — semua format frame gagal

---

## 1. Overview Problem

Aplikasi Android (LED Display POC) mengirim data ke **ONBON BX-5 LED running text controller** via **RS485** (melalui converter RS232-to-RS485). **Controller tidak merespon sama sekali** — 0 bytes response untuk semua perintah yang dikirim.

### Hardware Setup

| Komponen | Detail |
|----------|--------|
| Controller | ONBON BX-5 (5th gen protocol) |
| Koneksi | RS485 half-duplex (2 kabel: A+/B-) |
| Converter | RS232-to-RS485 |
| Android Port | `tthsWK4` |
| Baud Rate | 57600 (default BX-5) |
| LED Display | 1 unit running text (kemungkinan Screen 2, 3, atau 4 dari TJBX.txt) |

### Yang Sudah Dikonfirmasi ✅

1. **Kabel benar** — polaritas A+/B- sudah benar
2. **TX berfungsi** — indicator pengiriman menyala saat kirim data
3. **Port benar** — `tthsWK4` terkonfirmasi dari TX indicator
4. **RS485 converter berfungsi untuk TX** — sudah test kirim Simple Text ke running text lain berhasil
5. **RX berfungsi** — sudah test kirim dari device lain ke device tempat app berjalan, data diterima normal
6. **Bukan masalah timeout** — sudah coba dari 3 detik sampai 15 detik, tetap 0 bytes

---

## 2. TJBX.txt Configuration

File konfigurasi asli dari TJBX.exe:

```xml
<?xml version="1.0" encoding="utf-8"?>
<Configuration>
  <BTPort>VSP1</BTPort>
  <RTPort>COM5</RTPort>
  <Screens>
    <Screen id="1">   <!-- Front 128x32, BTID=$100, FontSize=28, Speed=2 -->
      <DeviceType>UgU=</DeviceType>  <!-- Base64 → 0x52,0x05 = BX-5 R5 -->
      <ColorType>2</ColorType>
      <Width>128</Width>
      <Height>32</Height>
      <FontSize>28</FontSize>
      <Speed>2</Speed>
      <BTID>$100</BTID>
    </Screen>
    <Screen id="2">   <!-- Indoor 96x16, BTID=$000, FontSize=12, Speed=4 -->
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$000</BTID>
    </Screen>
    <Screen id="3">   <!-- Side 96x16, BTID=$100, FontSize=12, Speed=4 -->
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$100</BTID>
    </Screen>
    <Screen id="4">   <!-- Side/Rear 96x16, BTID=$100, FontSize=12, Speed=4 -->
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$100</BTID>
    </Screen>
  </Screens>
</Configuration>
```

**Semua screen**: DeviceType=UgU= (BX-5 R5), ColorType=2

---

## 3. Protocol Architecture

### BX-5 5G Protocol Frame Structure

```
┌──────────────────────────────────────────────────────────────────┐
│ SOF (0xA5)  │ DataLen (2B LE) │ Escaped(Header + CmdBody + CRC) │
└──────────────────────────────────────────────────────────────────┘
```

- **SOF**: Start of Frame marker = `0xA5`
- **DataLen**: Panjang escaped payload (2 bytes little-endian)
- **Payload**: Byte-stuffed data (Header + Command Body + CRC-16)

### Header Structure (15 bytes)

```
Offset  Size  Field           Default
─────── ───── ─────────────── ──────────────────
0       1     DstAddr         0x01 (controller)
1       1     SrcAddr         0xFE (host)
2       1     ProtocolVer     0x02 (5G)
3       1     ProtocolType    0x00
4-5     2     DeviceType      0x52 0x05 (BX-5 R5)
6       1     PhyType         0x00 (RS232)
7       1     Reserved1       0x00
8-9     2     MsgSeq          auto-increment (LE)
10      1     Reserved2       0x00
11-12   2     FrameLenMax     0x0400 (1024)
13      1     EncryptionType  0x00
14      1     RandomNumber    0x00
```

### Command Body Structure

```
Offset  Size  Field
─────── ───── ───────────
0       1     RtnReq (0x01 = expect return)
1       1     CmdGroup (0x01=LED, 0x02=OFS)
2       1     Cmd (command ID)
3-4     2     DataLen (LE)
5+      var   Data
```

### Byte Stuffing

- `0xA5` → `0xA6 0x02`
- `0xA6` → `0xA6 0x01`

### CRC-16/MODBUS

- Polynomial: 0x8005
- Initial value: 0xFFFF
- Dihitung pada raw data (sebelum escape), result ditambahkan di akhir

### Command Flow

```
Connect:
  ProgramLock(UNLOCK) → Ping

WriteProgram:
  SFT(StartFileTransf) → RDB(ReadDirBlock) → GMV(GetMemVolume)
  → SWF(StartWriteFile) → WFB(WriteFileBlock) loop → EFT(EndFileTransf)

Disconnect:
  ProgramLock(SAVE_NO_POWER)
```

---

## 4. Contoh Frame yang Dikirim

### Ping Command (addr=0x01, SOF+len wrapper)

```
Frame (25 bytes):
A5 16 00 01 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 1F
├─────────┤                                                           ├─────┤
 SOF+Len                                                              CRC-16

Breakdown:
A5       = SOF
16 00    = DataLen = 22 (0x0016)
01       = DstAddr (controller)
FE       = SrcAddr (host)
02       = ProtocolVer (5G)
00       = ProtocolType
52 05    = DeviceType (BX-5 R5)
00       = PhyType (RS232)
00       = Reserved1
00 00    = MsgSeq = 0
00       = Reserved2
04 00    = FrameLenMax = 1024
00       = EncryptionType
00       = RandomNumber
01       = RtnReq (expect return)
01       = CmdGroup (LED)
00       = Cmd (Ping)
00 00    = DataLen = 0
E4 1F    = CRC-16/MODBUS
```

---

## 5. Diagnostic Test Results (8 Des 2026, 12:33)

Diagnostic ping mengirim 10 kombinasi format + passive listen test:

```
╔══════════════════════════════════════
║ DIAGNOSTIC PING — Testing all formats
╚══════════════════════════════════════
❌ addr=0x01 SOF+len (25B)   → no response
❌ addr=0x01 NO wrapper (22B) → no response
❌ addr=0x01 8xA5 (30B)      → no response
❌ addr=0x01 2xA5+len (26B)  → no response
❌ addr=0x00 SOF+len (25B)   → no response  (broadcast)
❌ addr=0x00 NO wrapper (22B) → no response  (broadcast)
❌ addr=0xFE SOF+len (25B)   → no response
❌ addr=0xFE NO wrapper (22B) → no response
❌ addr=0xFF SOF+len (25B)   → no response  (broadcast)
❌ addr=0xFF NO wrapper (22B) → no response  (broadcast)
⬛ Passive listen (2s)        → nothing received
```

**Semua format dicoba, semua gagal.**

### Hex Dump Setiap Test

| Test | Hex Frame |
|------|-----------|
| addr=0x01 SOF+len | `A5 16 00 01 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 1F` |
| addr=0x01 NO wrap | `01 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 1F` |
| addr=0x01 8xA5 | `A5 A5 A5 A5 A5 A5 A5 A5 01 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 1F` |
| addr=0x01 2xA5+len | `A5 A5 16 00 01 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 1F` |
| addr=0x00 SOF+len | `A5 16 00 00 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 D9 CE` |
| addr=0x00 NO wrap | `00 FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 D9 CE` |
| addr=0xFE SOF+len | `A5 16 00 FE FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 04` |
| addr=0xFE NO wrap | `FE FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 E4 04` |
| addr=0xFF SOF+len | `A5 16 00 FF FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 D9 D5` |
| addr=0xFF NO wrap | `FF FE 02 00 52 05 00 00 00 00 00 00 04 00 00 01 01 00 00 00 D9 D5` |

---

## 6. Hal yang Sudah Dicoba

| # | Perubahan | Hasil |
|---|-----------|-------|
| 1 | Frame tanpa wrapper (raw header+cmd+CRC) | 0 bytes |
| 2 | Frame dengan 8× A5 preamble | 0 bytes |
| 3 | Frame dengan SOF(A5) + length wrapper | 0 bytes |
| 4 | Frame dengan 2× A5 + length wrapper | 0 bytes |
| 5 | Timeout dinaikkan ke 15 detik | 0 bytes |
| 6 | RS485 turnaround delay 20ms | Tidak berpengaruh |
| 7 | Address 0x00 (broadcast) | 0 bytes |
| 8 | Address 0xFE | 0 bytes |
| 9 | Address 0xFF (broadcast) | 0 bytes |
| 10 | Passive listen (tanpa kirim) | 0 bytes |

---

## 7. Code Architecture & Debug Tags

### Logcat Filter

```
package:mine (tag:MainVM | tag:Bx5Debug | tag:Bx5Frame | tag:Bx5ProgFile | tag:Bx5RxParse | tag:LedSend | tag:SerialCtrl)
```

### Tag Map

| Tag | File | Tanggung Jawab |
|-----|------|----------------|
| `MainVM` | `MainViewModel.kt` | UI → ViewModel, state management |
| `Bx5Debug` | `Bx5Adapter.kt` | Protocol adapter: connect, ping, sendText, diagnosticPing |
| `Bx5Frame` | `Bx5FrameBuilder.kt` | Frame construction: header + CRC + escape + wrapper |
| `Bx5ProgFile` | `Bx5ProgramFile.kt` | Program file generation (bitmap, areas) |
| `Bx5RxParse` | `Bx5ResponseParser.kt` | Response parsing, strip wrapper, CRC verify |
| `LedSend` | `SerialPortManager.kt` | Serial TX/RX, timing, timeout, collectResponse |
| `SerialCtrl` | `BidirectionalSerialController.kt` | Raw serial data handler, receive queue |

### Data Flow

```
UI (SendTextScreen / ConfigScreen)
  ↓
MainViewModel (tag: MainVM)
  ↓
Bx5Adapter (tag: Bx5Debug)
  ├── Bx5FrameBuilder (tag: Bx5Frame)  — builds frame
  ├── Bx5ProgramFile (tag: Bx5ProgFile) — generates bitmap program
  └── Bx5Commands — builds command bodies
        ↓
  SerialPortManager (tag: LedSend)
    ├── send() / sendAndReceive() — TX + wait for RX
    ├── collectResponse() — gather RX chunks with timeout
    └── BidirectionalSerialController (tag: SerialCtrl)
          ├── SerialHelper.send(ByteArray) — JNI write
          └── onDataReceived() — JNI read callback → Channel
                ↓
  Bx5ResponseParser (tag: Bx5RxParse)
    ├── stripWrapper() — remove SOF + length header
    ├── isCompleteFrame() — check CRC validity
    └── parseResponse() — decode header, status, payload
```

### Key Files

| File | Path |
|------|------|
| Bx5Adapter | `app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt` |
| Bx5FrameBuilder | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5FrameBuilder.kt` |
| Bx5Commands | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5Commands.kt` |
| Bx5MessageHeader | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5MessageHeader.kt` |
| Bx5ResponseParser | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ResponseParser.kt` |
| Bx5Checksum | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5Checksum.kt` |
| Bx5ByteUtils | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ByteUtils.kt` |
| Bx5ProgramFile | `app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ProgramFile.kt` |
| SerialPortManager | `app/src/main/kotlin/com/tije/led/poc/serial/SerialPortManager.kt` |
| BidirectionalSerialController | `app/src/main/kotlin/com/tije/led/poc/serial/BidirectionalSerialController.kt` |
| MainViewModel | `app/src/main/kotlin/com/tije/led/poc/viewmodel/MainViewModel.kt` |
| ConfigScreen | `app/src/main/kotlin/com/tije/led/poc/ui/screen/ConfigScreen.kt` |
| MainScreen | `app/src/main/kotlin/com/tije/led/poc/ui/screen/MainScreen.kt` |

---

## 8. Diagnosis Sementara

### Yang Diketahui

1. **TX berfungsi** — data terkirim ke bus RS485
2. **RX berfungsi** — sudah diverifikasi dengan mengirim dari device lain
3. **BX-5 controller tidak merespon** — semua format, semua address, semua wrapper = 0 bytes
4. Passive listen juga kosong — controller tidak mengirim data apapun secara spontan

### Kemungkinan Root Cause

1. **BX-5 controller baud rate berbeda** — mungkin bukan 57600? Coba 9600, 19200, 38400, 115200
2. **Controller address salah** — sudah coba 0x00, 0x01, 0xFE, 0xFF tapi mungkin controller punya address custom
3. **Protocol version salah** — kita pakai `0x02` (5G), mungkin controller ini pakai versi lebih lama (3G=0x00, 4G=0x01)
4. **DeviceType salah** — kita pakai `0x52 0x05` (BX-5 R5), mungkin controller ini bukan R5
5. **Controller mati/rusak** — tidak merespon apapun termasuk broadcast
6. **Controller butuh init sequence khusus** — mungkin perlu kirim sesuatu dulu sebelum bisa ping
7. **RS485 half-duplex timing** — converter mungkin mengganggu transmisi dari controller

### Next Steps untuk Investigasi

1. **Coba baud rate lain** — tambahkan diagnostic yang test 9600, 19200, 38400, 57600, 115200
2. **Capture traffic TJBX.exe** — kalau ada akses ke PC Windows dengan TJBX.exe, capture serial traffic untuk lihat frame asli yang berhasil
3. **Protocol version test** — coba kirim dengan protocol version 0x00 (3G) dan 0x01 (4G)
4. **Cek dengan LedshowTW** — software resmi ONBON, apakah bisa connect ke controller ini?
5. **Test Simple Text ke controller ini** — apakah controller ini bisa menerima Simple Text protocol? (`$<BTID><color><text>%`)

---

## 9. Simple Text Protocol (Referensi)

Simple Text protocol yang sudah berhasil ke running text lain (fire-and-forget, no response):

```
Format: $<BTID><color><text>%

Contoh: $100RHello World%
         ├──┤├┤├─────────┤
         BTID C  Text

BTID dari TJBX.txt:
  Screen 1: $100
  Screen 2: $000
  Screen 3: $100
  Screen 4: $100

Color codes: R=Red, G=Green, Y=Yellow, etc.
```

---

## 10. SerialPortManager Config

```kotlin
// Timeout
commandTimeoutMs = 3_000L  // per-command timeout
RX_IDLE_MS = 200L          // idle timeout antara chunk

// RS485
RS485_TURNAROUND_MS = 20L  // delay setelah TX sebelum listen RX

// File Transfer
fileBlockSize = 512         // WFB block size
interCommandDelayMs = 50L   // delay antar command

// Serial
readBufferSize = 1024       // ReadThread buffer
readThreadSleepMs = 50      // ReadThread poll interval
```

---

## 11. Diagnostic Ping Feature

Tombol "🔬 DIAGNOSTIC (try all formats)" di ConfigScreen menjalankan `Bx5Adapter.diagnosticPing()` yang menguji:

- 4 controller addresses: `0x01`, `0x00`, `0xFE`, `0xFF`
- 4 wrapper modes: SOF+len, No wrapper, 8×A5, 2×A5+len
- 10 kombinasi total + 1 passive listen test
- Timeout 2 detik per test, total ±24 detik
- Hasil tercatat di Logcat (tag `Bx5Debug`) dan Log tab app

---

## 12. Temuan Baru (8 Des 2026, Sore)

### Eksperimen Polaritas Kabel

| Kondisi Kabel | Hasil | Kesimpulan |
|---------------|-------|------------|
| **A↔B terbalik** | RX dapat `0x00` (1 byte) setiap kirim | TX echo/loopback — sinyal terpantul karena polaritas salah |
| **A/B benar** | No response sama sekali | RX berfungsi, tapi controller tidak merespon |

**Kesimpulan**: Hardware TX dan RX berfungsi normal. Masalah ada di sisi controller atau protocol.

### Test Baud Rate Manual

Sudah dicoba semua baud rate standar:

| Baud Rate | Hasil |
|-----------|-------|
| 9600 | ❌ No response |
| 19200 | ❌ No response |
| 38400 | ❌ No response |
| 57600 | ❌ No response |
| 115200 | ❌ No response |

**Kesimpulan**: Baud rate BUKAN masalahnya.

### Test Simple Text Protocol

- **Target**: Screen 3 (Side 96x16, BTID $100)
- **Hasil**: LED display **TIDAK berubah**
- **Kesimpulan**: Data TX tidak sampai ke controller

### Konfirmasi Penting

| Fakta | Detail |
|-------|--------|
| **Controller tipe** | BX-5 (konfirmasi dari user) |
| **LED display hidup** | Ya, menampilkan konten |
| **TJBX.exe berhasil** | ✅ TJBX.exe dari PC Windows berhasil kirim ke LED ini via RS485 |
| **Koneksi fisik** | Android → RS232-to-RS485 converter → langsung ke controller BX-5 |

---

## 13. Diagnosis Update

### Root Cause Paling Mungkin

Karena **TJBX.exe berhasil** tapi **Android app gagal**, masalahnya ada di perbedaan hardware/setup:

| Aspek | TJBX.exe (PC) | Android App | Status |
|-------|---------------|-------------|--------|
| Serial Port | COM5 | tthsWK4 | ✅ Berbeda tapi OK |
| Converter | ? (mungkin USB-RS485 langsung) | RS232-to-RS485 (2-step) | ⚠️ **Suspect** |
| Baud Rate | 57600 | 57600 | ✅ Sama |
| Parity | ? | 8N1 | ? Belum diverifikasi |

### Hipotesis Utama

1. **RS232-to-RS485 converter bermasalah** — Converter mungkin tidak switch direction dengan benar, atau kualitas sinyal buruk

2. **Perbedaan level sinyal** — Android TTL → RS232 → RS485 adalah 2 kali konversi. TJBX mungkin pakai USB → RS485 langsung (1 kali konversi)

3. **Auto-direction control timing** — Converter RS485 mungkin tidak switch cukup cepat ke RX mode

---

## 14. Next Steps

### Prioritas Tinggi

1. **Capture traffic TJBX.exe** — Install Serial Port Monitor di PC Windows, capture frame yang berhasil dikirim TJBX.exe
   
2. **Test dengan converter yang sama** — Gunakan converter RS485 yang sama dengan yang dipakai TJBX.exe

3. **Ganti converter** — Coba USB-to-RS485 langsung (bukan RS232-to-RS485)

### Prioritas Sedang

4. **Cek serial settings TJBX.exe** — Parity, stop bits, flow control

5. **Test protocol version** — Coba 3G (0x00) dan 4G (0x01) selain 5G (0x02)

6. **Cek wiring detail** — Apakah ada resistor termination, biasing, dll

---

*Last updated: 8 Desember 2026, 17:30*
