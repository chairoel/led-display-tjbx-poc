# BX-5 Debugging Session — 8 Desember 2026

**Waktu**: 14:54 - 17:37 WIB  
**Status Akhir**: 🔴 Belum solved — masalah spesifik BX-5 (converter CLEARED)  
**Target**: Screen 3 (Side 96x16, BTID $100)

---

## 📋 Summary
    
Aplikasi Android tidak bisa berkomunikasi dengan controller BX-5 via RS485, padahal **TJBX.exe dari PC Windows berhasil**. 

**Update**: RS232-to-RS485 converter **CLEARED** sebagai suspect — terbukti bekerja dengan controller non-BX-5 di mode simple text. Masalah sekarang diduga **spesifik pada kombinasi Android + BX-5**.

---

## 🔬 Eksperimen yang Dilakukan

### 1. Diagnostic Ping (Semua Format Frame)

Menguji 10 kombinasi format frame + passive listen:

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

**Hasil**: Semua gagal — controller tidak merespon format apapun.

---

### 2. Eksperimen Polaritas Kabel A/B

#### Kabel A↔B Terbalik (Salah)
```
✅ Semua test "berhasil" — mendapat response 1B = 00
Response time: 1ms (sangat cepat)
```

**Log contoh:**
```
onDataReceived raw(2 B): 00 00
payload(1 B): 00
✅ addr=0x01 SOF+len: GOT RESPONSE! 1B = 00
```

#### Kabel A/B Benar
```
❌ Semua test gagal — no response
⬛ Passive listen: nothing received
```

**Kesimpulan**: 
- Response `0x00` saat kabel terbalik adalah **TX echo/loopback** (sinyal TX dipantulkan balik)
- Ini membuktikan **TX dan RX hardware berfungsi normal**
- Polaritas kabel yang benar = tidak ada echo, tapi juga tidak ada response dari controller

---

### 3. Test Baud Rate Manual

| Baud Rate | Hasil |
|-----------|-------|
| 9600 | ❌ No response |
| 19200 | ❌ No response |
| 38400 | ❌ No response |
| 57600 | ❌ No response (default BX-5) |
| 115200 | ❌ No response |

**Kesimpulan**: Baud rate **BUKAN** masalahnya.

---

### 4. Test Simple Text Protocol

- **Protocol**: `$<BTID><color><text>%`
- **Test string**: `$100RTest%`
- **Target**: Screen 3 (BTID $100)
- **Hasil**: LED display **TIDAK berubah**

**Kesimpulan**: Data TX tidak sampai ke controller sama sekali.

---

### 5. 🆕 Test Converter dengan Controller Non-BX-5

**Tanggal**: 8 Desember 2026, ~17:30 WIB

**Setup**:
- Sama: RS232-to-RS485 converter yang sama
- Berbeda: Controller bukan BX-5
- Mode: Simple text

**Hasil**: ✅ **BERHASIL** — LED display berubah sesuai text yang dikirim

**Kesimpulan PENTING**:
- RS232-to-RS485 converter **BUKAN masalah**
- Converter berfungsi normal untuk komunikasi RS485
- Masalah **SPESIFIK pada BX-5** controller

---

## ✅ Yang Sudah Dikonfirmasi

| Check | Status | Bukti |
|-------|--------|-------|
| TX hardware | ✅ Berfungsi | TX indicator menyala, echo test dengan kabel terbalik |
| RX hardware | ✅ Berfungsi | Echo test berhasil menangkap data |
| Polaritas kabel | ✅ Benar | Tidak ada echo saat kabel benar |
| LED display hidup | ✅ Ya | Menampilkan konten |
| Controller tipe | ✅ BX-5 | Konfirmasi dari user |
| TJBX.exe berhasil | ✅ Ya | PC Windows bisa kirim ke LED via RS485 |
| **RS232-RS485 converter** | ✅ **OK** | 🆕 Berhasil dengan controller non-BX-5 |

---

## ❌ Yang Gagal

| Test | Hasil |
|------|-------|
| BX-5 Protocol (semua format) | No response |
| Semua baud rate | No response |
| Semua controller address | No response |
| Simple Text protocol | LED tidak berubah |
| Passive listen | Nothing received |

---

## 🎯 Root Cause Analysis

### Fakta Kunci

1. **TJBX.exe dari PC Windows BERHASIL** mengirim ke LED display yang sama via RS485
2. **🆕 RS232-to-RS485 converter BERHASIL** dipakai dengan controller non-BX-5 dalam mode simple text

Ini berarti:
- ✅ Controller BX-5 berfungsi normal (TJBX.exe bisa)
- ✅ RS232-to-RS485 converter berfungsi normal (controller lain bisa)
- ✅ Wiring RS485 ke controller OK
- ❌ **Masalah SPESIFIK pada kombinasi: Android + BX-5**

### Perbedaan Setup

| Aspek | TJBX.exe (PC) | Android + Controller Lain | Android + BX-5 |
|-------|---------------|---------------------------|----------------|
| Serial Port | COM5 | tthsWK4 | tthsWK4 |
| Converter | ? (mungkin USB-RS485) | RS232-to-RS485 | RS232-to-RS485 |
| Hasil | ✅ Berhasil | ✅ Berhasil | ❌ Gagal |

### Hipotesis Utama (Updated)

~~1. RS232-to-RS485 converter bermasalah~~ ❌ **CLEARED** — terbukti bekerja dengan controller lain

**Hipotesis Baru:**

1. **BX-5 membutuhkan timing khusus**
   - Inter-byte delay yang lebih ketat
   - RS485 turnaround time requirement
   - Wake-up sequence sebelum command

2. **BX-5 memiliki handshake/init sequence**
   - Mungkin TJBX.exe kirim init command dulu
   - Query status atau ping khusus sebelum send data

3. **Protocol version mismatch**
   - BX-5 mungkin perlu protocol 3G atau 4G, bukan 5G
   - Frame format berbeda dari dokumentasi

4. **BX-5 spesifik RS485 requirements**
   - Termination resistor
   - Bias voltage
   - Timing yang lebih ketat dari controller lain

---

## 🛠️ Fitur Baru yang Ditambahkan

### 1. Baud Rate Sweep (`diagnosticBaudRateSweep`)

**File**: `Bx5Adapter.kt`

```kotlin
suspend fun diagnosticBaudRateSweep(
    portName: String,
    onProgress: (String) -> Unit = {},
): Pair<Int?, String>
```

Fitur:
- Test otomatis semua baud rate: 9600, 19200, 38400, 57600, 115200
- Reconnect di setiap baud rate
- Report baud rate yang berhasil (jika ada)
- Tidak perlu CONNECT dulu — langsung tekan tombol setelah pilih port

**UI**: Tombol baru di ConfigScreen → Quick Actions:
```
📡 BAUD RATE SWEEP (9600→115200)
```

### 2. Update MainViewModel

**File**: `MainViewModel.kt`

Fungsi baru `diagnosticBaudRateSweep()` yang:
- Disconnect adapter saat ini
- Jalankan sweep
- Auto-set baud rate jika ditemukan yang berhasil

### 3. Update ConfigScreen

**File**: `ConfigScreen.kt`

- Parameter baru: `onDiagnosticBaudRateSweep`
- Tombol baru dengan warna biru
- Help text: "Baud Rate Sweep tidak perlu CONNECT dulu"

---

## 📁 File yang Dimodifikasi

| File | Perubahan |
|------|-----------|
| `Bx5Adapter.kt` | + `diagnosticBaudRateSweep()` function |
| `MainViewModel.kt` | + `diagnosticBaudRateSweep()` handler |
| `ConfigScreen.kt` | + Tombol Baud Rate Sweep, + parameter baru |
| `MainScreen.kt` | + Callback untuk baud rate sweep |

---

## 📋 Next Steps

### Prioritas Tinggi (Butuh PC Windows) ⭐⭐⭐

1. **Capture traffic TJBX.exe** — PALING PENTING
   - Install Serial Port Monitor (Free Serial Port Monitor, Portmon, atau Eltima)
   - Monitor COM5
   - Jalankan TJBX.exe dan kirim teks
   - Save hex dump traffic
   - **Ini akan menunjukkan EXACT protocol yang BX-5 butuhkan**

### Prioritas Tinggi (Bisa Tanpa PC) ⭐⭐

2. **Test protocol version lain** — sekarang jadi lebih penting
   - 3G (ProtocolVer = 0x00)
   - 4G (ProtocolVer = 0x01)
   - Saat ini pakai 5G (ProtocolVer = 0x02)
   - Mungkin BX-5 yang ini butuh versi protocol berbeda

3. **Test timing variations**
   - Tambah delay antar byte (1-5ms)
   - Tambah pre-transmission delay
   - Tambah turnaround time sebelum expect response

4. **Test init/wake-up sequence**
   - Kirim dummy bytes (0x00 atau 0xA5) sebagai wake-up
   - Coba kirim command 2x berturut-turut
   - Mungkin BX-5 butuh "warm up"

### Prioritas Sedang

5. **Cek dokumentasi BX-5 lebih detail**
   - Apakah ada init command?
   - Apakah ada query status yang harus dipanggil dulu?
   - Timing requirement spesifik?

~~6. **Ganti RS485 converter**~~ — ❌ TIDAK PERLU, converter sudah terbukti OK

### Prioritas Rendah

7. **Test dengan oscilloscope** (jika ada)
   - Bandingkan timing TJBX.exe vs Android
   - Lihat apakah ada perbedaan signifikan

---

## 📊 Hardware Setup

```
┌─────────────────┐
│  Android Device │
│   (tthsWK4)     │
└────────┬────────┘
         │ TTL Serial
         ▼
┌─────────────────┐
│  RS232-to-RS485 │  ✅ CLEARED — terbukti kerja dengan controller lain
│    Converter    │
└────────┬────────┘
         │ RS485 (A+/B-)
         ▼
┌─────────────────┐
│  BX-5 Controller│  ← SUSPECT: Spesifik BX-5
│  (Screen 3)     │
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  LED Display    │
│  96x16 pixels   │
│  (Menampilkan   │
│   konten)       │
└─────────────────┘
```

---

## 📝 Catatan Penting

1. **LED display hidup dan menampilkan konten** — controller tidak mati/rusak

2. **TJBX.exe berhasil** — protocol dan wiring ke controller sudah benar

3. **Echo test membuktikan TX/RX OK** — hardware serial di Android berfungsi

4. ~~**Masalah ada di converter RS232-to-RS485**~~ **CLEARED** — converter terbukti bekerja dengan controller lain

5. **🆕 Converter works with non-BX-5** — simple text ke controller lain berhasil

6. **Masalah spesifik BX-5** — ada sesuatu yang unik pada BX-5 yang tidak ada di controller lain

---

## 🔗 Referensi

- Debug context utama: `debugging/bx5-protocol-debug-context.md`
- Konfigurasi TJBX: `TJBX.txt`
- Plan POC: [plan-poc-tjbx](../plan-poc-tjbx/)

---

*Session ended: 8 Desember 2026, 17:33 WIB*
