# Kasus: BX-5 sambung dan Ping

Jalur ini membuka RS-485 ke controller ONBON, lalu membuktikan ada perangkat yang menjawab. Tanpa jawaban Ping, UI tidak menjadi Connected dan port ditutup.

Baud default **57600**, 8N1. Device type di header **`55 02`** (BX-5U1, Base64 `VQI=`). Device `52 05` (BX-5 R5, `UgU=`) membuat panel uji diam. Alamat default kartu screen 3 adalah **3**.

Rincian amplop frame ada di [05-protokol-frame.md](05-protokol-frame.md). Mekanisme kumpul byte ada di [07-serial-dan-rx.md](07-serial-dan-rx.md).

## Alur CONNECT

Tombol CONNECT pada adapter BX-5 memanggil `Bx5Adapter.connectScreens`, bukan `connect` satu screen.

```mermaid
sequenceDiagram
    participant VM as MainViewModel
    participant AD as Bx5Adapter
    participant SP as SerialPortManager
    participant HW as Controller

    VM->>AD: connectScreens(port, baud, 4 screen)
    AD->>SP: buka port
    loop alamat tiap screen
        AD->>HW: Ping ke alamat itu
        alt ada frame jawaban
            HW-->>AD: ReturnPingStatus
            AD->>AD: tandai online, timpa ukuran bila valid
        else timeout 3000 ms
            AD->>AD: online=false, lanjut screen lain
        end
    end
    alt tidak ada yang online
        AD->>SP: tutup port
        AD-->>VM: gagal
    else minimal satu online
        AD-->>VM: Connected
    end
```

Urutan di kode:

1. `SerialPortManager.connect`.
2. Untuk tiap `Bx5ScreenConfig` di daftar UI, `pingAddress(alamat)`.
3. `pingAddress` mengganti `Bx5FrameBuilder` sementara, mengirim Ping, lalu mengembalikan builder sesi.
4. Jawaban Ping yang memuat width, height, dan color type menimpa kartu bila nilainya ada di daftar UI (`withPing`). Address Response diisi dari field Address di offset 11. Address Request, font, speed, dan BTID tidak berubah.
5. `onlineScreens` hanya yang `online == true`. Screen pertama yang online menjadi screen sesi.
6. Kalau daftar online kosong, port ditutup dan CONNECT gagal.

Method `connect()` satu screen masih ada: buka port, `ProgramLock(unlocked)` (kegagalan hanya peringatan), lalu Ping. Timeout atau I/O pada Ping itu menutup port. NACK (`Bx5ProtocolException`) dianggap controller masih hidup. UI produksi tidak memakai method ini.

## Kartu screen

Empat baris, kiri lalu kanan:

| Kiri | Kanan |
|---|---|
| BTID | Address Request |
| Font (px) | Scroll speed |
| Address Response | Color type |
| Width (px) | Height (px) |

Address Request adalah `controllerAddress`: alamat yang ditulis di header Ping. Hint-nya `(1-4 untuk running text TJ saat ini)`. Field angka tidak menolak nilai di luar hint. Mengubah Address Request mengosongkan Address Response. Selagi tersambung, field ini terkunci.

Dropdown **Font** (PT Sans Regular atau Bold) mengikuti BTID. Selagi tersambung, hanya screen yang menjawab yang bisa diganti. Pilihan itu ditulis ke screen online tersebut, dan kiriman berikutnya digambar dengan style itu. Ukuran font (px) tetap terkunci.

Address Response adalah `responseAddress`: 2 byte little-endian di offset 11 data Ping. Field-nya nonaktif dan tidak punya hint. Sebelum ada `PingStatus`, isinya tanda minus. Angka ini ditampilkan saja dan tidak menjadi alamat kirim.

Width, height, dan color type tetap dropdown. Ping menimpa ketiganya hanya bila nilai balasan ada di daftar. Scroll speed dropdown 1–8, default 4. Font default 14, hint `(12 untuk running text TJ saat ini)`.

Tombol PING satu alamat menulis Address Response ke kartu yang Address Request-nya sama dengan alamat yang ditanya. Ping yang gagal mengosongkan Address Response kartu itu. Kartu hasil Ping menampilkan Address Request, dan Address Response di samping BTID.

## Contoh frame Ping yang panel terima

Uji 14 Desember 2026, 09:57. Alamat 3, device `55 02`, `randomNumber = 0x1B`. 42 byte. Dikunci di `PingGoldenFrameTest`.

```
A5 A5 A5 A5 A5 A5 A5 A5
03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 1B 00 00 00 00 00 00
05 00 1E 78 25
01 A2 00 00 00
5A 5A
```

| Byte | Isi |
|---|---|
| `A5` × 8 | Pembuka frame |
| `03 00` | Alamat tujuan 3, little-endian |
| `00 00` | Alamat sumber, selalu 0 |
| `05 00` | Protocol version 5, protocol type 0 |
| `55 02` | Device BX-5U1 |
| `00 00` | PHY RS-232, reserved |
| `0A 00` | `msgSeq` tetap 10 |
| `00` | Reserved |
| `90` | `frameLenMax` 400 disimpan 1 byte (`400 & 0xFF`) |
| `96` | Enkripsi 150 = tidak dienkripsi |
| `1B` | Angka acak contoh ini. Kiriman hidup memakai 1–127, jadi byte ini dan XOR berubah |
| `00` × 6 | Secret kosong |
| `05 00` | Panjang body = 5 |
| `1E 78` | CRC-16/ARC atas body `01 A2 00 00 00` |
| `25` | XOR atas 26 byte sebelumnya |
| `01 A2 00 00 00` | Body Ping: minta jawaban, grup LED `A2`, perintah `00`, data length 0 |
| `5A 5A` | Penutup |

Body Ping tidak mengandung `A5`, `A6`, `5A`, atau `5B`, jadi escape tidak menambah byte. Total 8 + 27 + 5 + 2 = 42.

Jawaban hardware pada uji itu 78 byte, sekitar 89 ms. Parser mengupas pembuka, unescape, lalu membaca data mulai offset 36. Awalan body yang tertangkap berbentuk `00 A2 80 02 00 00 00 1F 00`: perintah di-echo dengan bit 7 (`00` menjadi `80`), status `02` berarti online. Bit 0 status yang menyala baru berarti NACK.

Isi `ReturnPingStatus` setelah offset 36, 31 byte:

| Offset data | Ukuran | Field |
|---|---|---|
| 0 | 2 | Controller type |
| 2 | 8 | Firmware ASCII, contoh `16110305` |
| 10 | 1 | Screen parameter status |
| 11 | 2 | Address. Ditampilkan sebagai Address Response, bukan Address Request |
| 13 | 1 | Kode baud: `1` = 9600, `2` = 57600 |
| 14 | 2 | Width |
| 16 | 2 | Height |
| 18 | 1 | Color type 1 mono, 2 RG, 3 RGB565 |
| 19 | 1 | Brightness |
| 20 | 1 | `01` = nyala |
| 21 | 10 | Field scan/gray yang tidak dipakai UI |

## Kenapa RX wajib di kasus ini

RS-485 bus ini half-duplex: pasangan kabel yang sama dipakai kirim dan terima. `RtnReq` di body sengaja `0x01`, artinya host meminta balasan. Port yang berhasil `open()` hanya berarti file device Android kebuka. Controller bisa tidak ada, baud salah, alamat salah, atau device type salah. Semua itu terlihat sama sampai Ping dijawab atau waktu 3000 ms habis.

RX juga membawa lebar, tinggi, warna, firmware, kode baud, status nyala, dan alamat yang tersimpan di kontroller. CONNECT memakai lebar, tinggi, dan warna itu agar program yang ditulis berikutnya sesuai panel, bukan angka default kartu. Alamat di offset 11 hanya mengisi Address Response.

Tanpa RX, aplikasi akan menandai Connected pada port yang sepi, lalu rangkaian tulis program di [03-case-bx5-tulis-program.md](03-case-bx5-tulis-program.md) berjalan ke alamat yang tidak ada.

## Yang dianggap gagal dan yang tidak

| Jawaban | Akibat pada Ping | Akibat pada CONNECT banyak screen |
|---|---|---|
| `PingStatus` atau ACK | Screen online | Masuk daftar kirim |
| NACK, CRC, parse error | `Bx5ProtocolException` | Screen ini tidak online. Screen lain tetap dicoba |
| Tidak ada byte sampai 3000 ms | `TimeoutException` | Sama: screen dilewati |
| Semua screen timeout | — | Port ditutup, UI error |

`ProgramLock` tidak dikirim pada `connectScreens`. Kunci dibuka nanti, sekali per screen, di awal kirim teks.
