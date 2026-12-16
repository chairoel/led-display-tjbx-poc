# Kasus: kontrol layar dan diagnostik

Perintah ini tidak mengubah teks. Semuanya tetap frame BX-5 dengan `RtnReq = 01`, jadi host menunggu RX. Bedanya hanya body, dan sebagian tombol boleh dijalankan tanpa sesi CONNECT yang hijau.

## Nyala dan mati

Tombol **ON** / **OFF** di Config, hanya saat sudah tersambung. Mereka memakai alamat sesi (`frameBuilder` saat ini), yaitu screen online pertama setelah CONNECT, atau alamat yang terakhir dipakai kirim.

| Tombol | Body |
|---|---|
| ON | `01 A2 05 01 00 01` |
| OFF | `01 A2 05 01 00 00` |

Grup `A2`, perintah `05`, data length 1, data `01` nyala atau `00` mati.

RX berupa ACK melanjutkan sebagai sukses. NACK menjadi error di UI. Timeout 3000 ms sama seperti perintah lain. Tidak ada data layar di jawaban; cukup tahu perintah diterima.

Alasan RX: mematikan panel yang salah alamat terlihat identik dengan “perintah terkirim” bila host tidak membaca. ACK membedakan “controller di alamat ini menerima” dari “byte hanya keluar ke kabel”.

## Kunci program

Bukan tombol terpisah. Byte-nya:

```
01 A2 0E 0A 00
01          nonvolatile, selalu simpan ke flash
00 atau 01  00 = unlocked, 01 = locked
50 30 30 30 "P000"
00 00 00 00 durasi kunci 0
```

| Saat | Locked | RX |
|---|---|---|
| Awal `sendText` tiap screen online | 0 | Kegagalan diabaikan, transfer tetap jalan |
| `disconnect()` tiap screen online | 1 | Lewat `sendCommand`. NACK selain `FILE_NOT_EXIST` gagal, lalu port tetap ditutup setelah loop |

`connectScreens` tidak mengirim kunci.

## Baud rate sweep

Tombol **BAUD RATE SWEEP**. CONNECT tidak diperlukan. Yang diperlukan hanya nama port.

```mermaid
flowchart TD
    A["Untuk 9600, 19200, 38400, 57600, 115200"] --> B["Tutup port"]
    B --> C["Buka port pada baud ini"]
    C --> D{"Port terbuka?"}
    D -->|tidak| A
    D -->|ya| E["Ping alamat 3, tunggu 2000 ms, terima byte apa pun"]
    E --> F{"Ada RX?"}
    F -->|ya| G["Catat baud pertama yang menjawab"]
    F -->|tidak| A
    G --> A
    A --> H["Tutup port. Laporkan baud yang menjawab, atau tidak ada"]
```

Frame Ping memakai `Bx5FrameBuilder.createDefault(3)`, device `55 02`. Kriteria selesai longgar: `isComplete = { it.isNotEmpty() }`, bukan parser frame utuh. Tujuannya menemukan baud yang menghasilkan byte balik, bukan memvalidasi `ReturnPingStatus`.

RX di sini adalah seluruh isi tes. Tanpa byte balik, sweep tidak bisa membedakan baud yang benar dari empat baud yang salah. Port ditutup di akhir, termasuk bila salah satu baud menjawab, jadi sweep tidak meninggalkan sesi Connected.

Daftar sweep tidak mencakup 2400. 2400 adalah baud Simple Text, bukan baud controller ONBON yang dicari tombol ini.

## Diagnostic ping

Tombol **DIAGNOSTIC**, saat port sesi sudah terbuka (dipakai setelah CONNECT). Ia mengirim Ping ke alamat 3, 1, 2, 4, broadcast `0xFEFF`, dan alamat di kartu, masing-masing timeout 2000 ms, device `55 02`. Jawaban apa pun dicatat. Lalu host diam 2 detik (`passive listen`) untuk melihat apakah kabel RX mengirim byte tanpa diminta.

Passive listen yang kosong dicatat sebagai petunjuk bahwa jalur RX mungkin mati, bukan sebagai kegagalan parser. Ini sengaja memisahkan “perintah salah” dari “kabel terima tidak membawa apa-apa”.

## Kenapa diagnostik tetap membaca RX

Kesalahan yang paling sering di lapangan (baud, alamat, device type, kabel A/B tertukar) tidak menghasilkan exception di `open()`. Satu-satunya sinyal adalah ada atau tidaknya byte setelah Ping. Karena RS-485 half-duplex, byte itu datang di port yang sama, setelah jeda 20 ms yang `sendAndReceive` sisipkan agar transceiver sempat beralih dari kirim ke terima. Detail jeda dan penyambungan chunk ada di [07-serial-dan-rx.md](07-serial-dan-rx.md).
