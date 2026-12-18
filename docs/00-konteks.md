# Konteks

Aplikasi Android ini mengirim teks ke papan LED bus Transjakarta lewat port serial. Satu aplikasi memuat dua adapter karena di lapangan ada dua arsitektur.

## Dua arsitektur di bus

```mermaid
flowchart LR
    subgraph obu ["OBU Mikrotrans"]
        A1["Android"] -->|"2400 baud, $000~teks%"| L1["Papan LED<br/>parser bawaan"]
    end

    subgraph liliput ["Liliput mini PC"]
        AU["AUTORUN.EXE"] -->|"RTPort COM5<br/>2400 baud, $000~teks%"| TJ["TJBX.exe"]
        TJ -->|"BTPort VSP1<br/>57600 baud, frame biner"| C1["Controller ONBON"]
        C1 --> L2["Panel LED"]
    end
```

[TJBX.txt](referensi/konfigurasi/TJBX.txt) adalah konfigurasi daemon WinCE itu: port masuk `COM5`, port keluar `VSP1`, empat screen.

PoC tidak menjalankan GPS, audio, atau MQTT. Pengguna mengisi teks di tab **Send Text**, memilih adapter di tab **Config**, lalu menekan kirim. Adapter Simple Text meniru jalur OBU. Adapter BX-5 meniru pekerjaan `TJBX.exe` ke controller, tanpa proses WinCE di tengah.

## Lapisan aplikasi

```mermaid
flowchart TB
    UI["Compose: Send Text, Config, Log"]
    VM["MainViewModel"]
    AD["LEDAdapter di app"]
    ST["SimpleTextAdapter"]
    BR["Bx5AdapterBridge"]
    BX["Bx5Adapter di bx-communication<br/>(Executor, FileTransfer, TextWriter, Diagnostics)"]
    FB["SimpleTextFrameBuilder"]
    PR["Bx5FrameBuilder → BxMessage<br/>Bx5Commands, Bx5ProgramFile"]
    TR["BxTransport di bx-communication"]
    SP["SerialPortManager di app"]
    HW["/dev/tty* lewat JNI serial-port"]

    UI --> VM --> AD
    AD --> ST --> FB --> SP
    AD --> BR --> BX --> PR --> TR
    TR -. diimplementasi .-> SP
    SP --> HW
```

`App.createAdapter()` memilih implementasi. Tidak ada framework dependency injection. Simple Text dan BX-5 memakai satu `SerialPortManager` yang sama, milik `app`. Untuk BX-5 ia mengimplementasikan `BxTransport`, jadi modul `bx-communication` tidak bergantung ke `serial-port`. Modul `serial-port` (`com.mascill.serialport`) disalin apa adanya; pengiriman biner memakai `SerialHelper.send(ByteArray)`, bukan `sendDataSerial(String)`.

Tidak ada tipe yang duplikat. Modul BX memiliki protokol dan tipe inputnya (`RunningTextPayload`, `SectionPayload`, `TextColor`, `DisplayTarget`, `PingResult`, `Bx5ScreenConfig`); `app` mengimpornya dari `com.mascill.bx.model`. `app` memiliki serial, `LogEntry`, dan `LEDAdapter`. Log TX/RX byte dibuat oleh `SerialPortManager`; modul BX hanya mengirim catatan tingkat protokol lewat `BxTransport.emitStatus` dan `emitError`. Tab Log mengumpulkan satu `logFlow`.

## Peta file

| Paket / file | Peran |
|---|---|
| `ui/screen/SendTextScreen.kt` | Tiga bagian teks: Indoor, Side, Front/Rear |
| `ui/screen/ConfigScreen.kt` | Adapter, port, baud, kartu screen, Ping, ON/OFF, diagnostik |
| `ui/screen/LogScreen.kt` | TX, RX, status, error |
| `viewmodel/MainViewModel.kt` | Sambung, kirim, ganti adapter (baud ikut default) |
| `domain/adapter/SimpleTextAdapter.kt` | Kirim string, tidak menunggu jawaban |
| `domain/adapter/Bx5AdapterBridge.kt` | Membungkus `Bx5Adapter` sebagai `LEDAdapter`, tanpa pemetaan tipe |
| `serial/SerialPortManager.kt` | Buka port, daftar port, kirim, kumpulkan RX, log. Juga `BxTransport` |
| `domain/model/SampleData.kt` | Preset rute Transjakarta |
| `domain/model/TjbxScreens.kt` | Preset layar bus: screen → BTID, dikirim ke BX lewat `BtidSections` |
| `bx-communication` `CaptionFont.kt` | Memuat PT Sans Regular dan Bold saat aplikasi mulai |
| `bx-communication` `model/CaptionFontStyle.kt` | Pilihan Regular atau Bold pada kartu screen |
| `bx-communication` `Bx5Adapter.kt` | Pintu masuk publik: connect, Ping per screen, kirim teks, nyala/mati, disconnect |
| `bx-communication` `BxTransport.kt` | Interface publik kirim-terima yang dipanggil `Bx5Adapter` |
| `bx-communication` `model/Bx5ScreenConfig.kt` | Ukuran, font, Address Request, Address Response, BTID, hasil Ping |
| `bx-communication` `model/` | `PingResult`, `RunningTextPayload`, `SectionPayload`, `TextColor`, `DisplayTarget` |
| `bx-communication` `BtidSections.kt` | Parameter: BTID → bagian payload. Preset bus tidak ada di modul ini |
| `bx-communication` `internal/Bx5CommandExecutor.kt` | Kirim satu perintah lewat `BxTransport`, parse jawaban (ACK, NACK, CRC) |
| `bx-communication` `internal/Bx5FileTransfer.kt` | Tulis program file: SFT, SRD, RDB, GMV, SWF, WFB, EFT |
| `bx-communication` `internal/Bx5TextWriter.kt` | Payload teks → area teks → program file `P000` untuk satu screen |
| `bx-communication` `internal/Bx5Diagnostics.kt` | Sweep baud rate dan ping beberapa format alamat |
| `bx-communication` `internal/Bx5TextSegments.kt` | Menyusun satu atau dua area dari bagian teks yang sudah dipilih |
| `bx-communication` `protocol/*` | Frame, checksum, perintah, bitmap, parser. Semua `internal` |

## Empat screen bus

Alamat RS-485 sama dengan `id` screen. BTID memilih bagian teks mana yang ditulis ke screen itu. Daftar ini ada di preset `TjbxScreens` di `app`, lalu dikirim ke adapter lewat `BtidSections`.

| Screen | Ukuran awal di UI | BTID | Bagian |
|---|---|---|---|
| 1 | 128×32 | `$200` | Front/Rear |
| 2 | 96×16 | `$000` | Indoor |
| 3 | 64×16 mono, alamat 3 | `$100` | Side. Ini panel uji, bukan 96×16 di [TJBX.txt](referensi/konfigurasi/TJBX.txt) |
| 4 | 96×16 | `$100` | Side |

[TJBX.txt](referensi/konfigurasi/TJBX.txt) sempat menulis `$100` untuk screen 1. Layar lebar 128 memakai `$200`. File XML itu sudah dikoreksi. Rencana November di [plan-poc-tjbx](referensi/plan-poc-tjbx/) masih menyalin nilai lama.

CONNECT pada adapter BX-5 men-Ping keempat screen. Yang menjawab disimpan dan dipakai saat kirim. Width, height, dan color type boleh tertimpa dari jawaban Ping bila angkanya ada di daftar UI. Address Response terisi dari offset 11 balasan dan tidak mengganti Address Request. Font, kecepatan, Address Request, dan BTID tetap dari isian. Style font, seperti BTID, hanya bisa diganti pada screen yang menjawab; kiriman berikutnya memakai style itu.

## Yang belum dibuat

Mode bridge (dengar RTPort 2400 lalu teruskan ke BTPort 57600), service foreground, dan simpan config ke JSON masih rencana di [phase-6](referensi/plan-poc-tjbx/phase-6-bridge-mode.md) dan [phase-7](referensi/plan-poc-tjbx/phase-7-config-advanced.md). Kirim ke beberapa panel dalam satu bus hanya terjadi bila lebih dari satu screen menjawab Ping pada koneksi yang sama. Uji hardware 14 Desember hanya punya satu panel, di alamat 3.
