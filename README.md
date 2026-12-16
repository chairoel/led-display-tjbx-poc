# LED Display PoC

Aplikasi Android untuk mengirim teks ke papan LED bus Transjakarta lewat port serial. Dipakai untuk membuktikan jalur yang sama dengan program TJBX: pilih port, sambungkan ke controller, lalu kirim teks indoor, side, dan front/rear.

Ada dua protokol:

| Adapter | Baud default | Perilaku |
|---|---|---|
| **Simple Text** | 2400 | Satu arah. Frame teks `$000~…%$100~…%$200~…%`. |
| **ONBON BX-5** | 57600, 8N1 | Dua arah lewat RS-485. Frame biner, jawaban Ping, lalu tulis file program `P000`. |

Panel yang sudah menjawab: controller **BX-5U1**, alamat **3**, device type **`55 02`**, layar **64×16** mono. Device type `52 05` (BX-5R5) membuat Ping diam.

## Menjalankan

Perangkat yang dipakai harus punya port serial (`/dev/tty*`), misalnya OBU di bus. Daftar port di layar Config diambil dari `/sys/class/tty`.

1. Buka tab **Config**.
2. Pilih adapter. Baud rate mengikuti default adapter itu (2400 atau 57600).
3. Pilih port, lalu tekan **CONNECT**.
4. Untuk BX-5, CONNECT men-Ping setiap screen. Yang menjawab dipakai untuk kirim teks. Yang diam dilewati.
5. Buka tab **Send Text**. Isi teks, atau pakai **Isi Sample Data** (contoh rute Transjakarta).
6. Tekan kirim. Tab **Log** menampilkan TX, RX, status, dan error. Tag Logcat: `LedSend`.

Bagian teks mengikuti BTID screen:

| BTID | Bagian |
|---|---|
| `$000` | Indoor |
| `$100` | Side |
| `$200` | Front/Rear |

Empat screen awal mengikuti [TJBX.txt](docs/referensi/konfigurasi/TJBX.txt), kecuali screen 3 yang diset ke panel uji 64×16, alamat 3. **Ping semua screen** menimpa lebar, tinggi, dan tipe warna dari balasan controller. Font, kecepatan scroll, alamat, dan BTID tetap dari isian.

Di Config, saat sudah tersambung: **PING**, **ON** / **OFF** layar, dan **DIAGNOSTIC**. **BAUD RATE SWEEP** (9600–115200) cukup memilih port; CONNECT tidak diperlukan.

Warna Simple Text: `~` kuning, `{` merah, `}` hijau. Contoh frame:

```
$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
```

Pada BX-5, screen hanya menerima bagian yang BTIDnya cocok. Teks statis dan dinamis yang muat jadi dua area (diam di kiri, berjalan ke kiri di kanan). Kalau statis terlalu lebar, keduanya digabung jadi satu teks berjalan.

## Build

- JDK 17
- Android SDK, compile/target 36, minSdk 24
- Android Gradle Plugin 8.11.1, Kotlin 2.0.21, Gradle 8.13 (wrapper)
- NDK dan CMake 3.22.1 untuk modul `serial-port`

Dari folder ini:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :bx-communication:testDebugUnitTest
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`.

Pasang ke perangkat yang tersambung:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` (path SDK) dibuat Android Studio dan tidak di-commit.

## Modul

```
led-display-poc/
├── app/                 UI Compose, Simple Text, dan orkestrasi
├── bx-communication/    protokol ONBON BX-5, package com.mascill.bx
└── serial-port/         akses /dev/tty lewat JNI (lib serial_port)
```

`app` bergantung ke `bx-communication` dan `serial-port`. Modul BX bergantung ke `serial-port` dan tidak melihat `app`.

Kode aplikasi ada di `app/src/main/kotlin/com/tije/led/poc/`:

| Paket | Isi |
|---|---|
| `ui` | Tiga tab: Send Text, Config, Log |
| `viewmodel` | Koneksi, kirim teks, ping, log |
| `domain/adapter` | `SimpleTextAdapter`, `Bx5AdapterBridge` |
| `domain/model` | Payload, warna, preset contoh |
| `protocol/simpletext` | Pembentuk frame teks |
| `serial` | `SerialPortManager` untuk Simple Text, daftar port, dan log app |

Kode BX ada di `bx-communication/src/main/kotlin/com/mascill/bx/`:

| Paket | Isi |
|---|---|
| `protocol/bx5` | Header, checksum, perintah, file program, parser jawaban |
| `adapter` | `Bx5Adapter`, `LEDAdapter`, `PingResult` |
| `model` | `Bx5ScreenConfig`, `TjbxScreens`, payload, log |
| `serial` | `SerialPortManager` yang dipakai adapter BX |

`App` membuat adapter sesuai pilihan di Config. BX-5 mengirim lewat `Bx5AdapterBridge` → `Bx5Adapter` → `Bx5FrameBuilder` → `SerialPortManager.sendAndReceive` di modul BX.

Beberapa tipe masih ada di dua package, `com.tije.led.poc` dan `com.mascill.bx`: `SerialPortManager`, `BidirectionalSerialController`, `LogEntry`, `RunningTextPayload` (beserta `SectionPayload`), `TextColor`, `DisplayTarget`, dan `LEDAdapter`. Ubah keduanya sampai duplikasi ini dihapus. `PingResult` hanya ada di modul BX. Tab Log menggabungkan `logFlow` kedua manager.

Urutan tulis program BX-5: buka kunci program, lalu SFT → SRD → RDB → GMV → SWF → WFB → EFT. Blok tulis file **512 byte**. Timeout perintah 3000 ms.

Tes unit protokol ada di `bx-communication/src/test`. Frame Ping yang dikunci ada di `PingGoldenFrameTest`. Pemetaan payload dan log app ke modul BX ada di `BxMappersTest`.

## Protokol BX-5

Bentuk frame di kabel:

```
[A5 × 8] [escape( header 22 + panjang body + CRC-16 body + XOR + body )] [5A 5A]
```

Header memakai protocol 5, device `55 02`, dan alamat controller. CRC-16 adalah CRC-16/ARC (init 0) atas body saja. Escape: `5B→5B 01`, `5A→5B 02`, `A6→A6 01`, `A5→A6 02`.

Penjelasan per kasus (alur, contoh data, alasan RX) ada di [`docs/`](docs/README.md). Catatan penyelarasan byte dengan C# TJBX dan uji hardware ada di [`docs/referensi/debugging/plan-bx5-alignment/`](docs/referensi/debugging/plan-bx5-alignment/00-overview.md). Konfigurasi layar, sumber C#, dan draf lama ada di [`docs/referensi/`](docs/referensi/README.md). Jika dokumen dan kode berbeda, kode yang berlaku.
