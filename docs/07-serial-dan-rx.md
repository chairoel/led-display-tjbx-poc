# Serial dan alasan RX

RX adalah jalur byte yang masuk dari port yang sama dengan TX. Untuk Simple Text ia tidak ikut keputusan. Untuk BX-5 ia adalah syarat setiap perintah. Kasus pemakaiannya: [01](01-case-simple-text.md), [02](02-case-bx5-sambung-dan-ping.md), [03](03-case-bx5-tulis-program.md), [04](04-case-kontrol-dan-diagnostik.md).

## Kenapa BX-5 harus menerima

```mermaid
flowchart TD
    A["Host menulis frame ke RS-485"] --> B["Transceiver half-duplex beralih ke terima"]
    B --> C{"Ada balasan sebelum timeout?"}
    C -->|tidak| D["Anggap controller tidak ada<br/>atau baud/alamat/device salah"]
    C -->|ya| E["Rakit frame sampai BodyLen terpenuhi"]
    E --> F{"Status bit 0?"}
    F -->|NACK| G["Baca kode error, biasanya batal"]
    F -->|bukan NACK| H["ACK atau data: lanjut langkah,<br/>atau simpan ukuran layar"]
```

Enam alasan yang konkret di kode ini:

1. **Satu kabel, dua arah.** Bus ke panel uji adalah RS-485 half-duplex. Jawaban controller datang di port Android yang sama. Tidak ada port RX terpisah.

2. **Protokol meminta balasan.** Setiap body diawali `RtnReq = 01`. Controller yang sehat membalas ACK, NACK, atau data (Ping, memori, direktori).

3. **`open()` tidak membuktikan ada controller.** CONNECT hanya hijau bila minimal satu alamat mengembalikan frame Ping. Timeout menutup port supaya UI tidak menulis program ke jalur mati.

4. **Transaksi file bergantung pada jawaban sebelumnya.** SFT, SWF, setiap WFB, dan EFT harus ACK. SRD, RDB, dan GMV yang tidak membalas sama sekali membatalkan tulis. GMV yang menjawab dengan sisa memori lebih kecil dari file juga membatalkan.

5. **Jawaban membawa data yang form tidak punya.** Ping mengisi lebar, tinggi, warna, firmware, kode baud (`1` = 9600, `2` = 57600), dan status nyala. RDB mengirim `lastBlock` dan offset berikutnya supaya loop direktori berhenti. GMV mengirim total dan sisa byte.

6. **NACK adalah RX, bukan keheningan.** Controller yang menolak CRC mengirim status bit 0 dan kode `FILE_DOWNLOAD` (8). Host yang tidak membaca akan mengira WFB sukses dan menutup dengan EFT di atas file yang ditolak.

Simple Text tidak memakai alasan ini. Papan OBU tidak menjawab. Menunggu RX di sana hanya menambah timeout palsu. Lihat [01-case-simple-text.md](01-case-simple-text.md).

## Jalan byte RX

```mermaid
sequenceDiagram
    participant JNI as ReadThread JNI
    participant SC as BidirectionalSerialController
    participant SP as SerialPortManager
    participant AD as Bx5Adapter
    participant PS as Bx5ResponseParser

    JNI->>SC: buffer, byte 0 = indeks port
    SC->>SC: buang byte 0
    SC->>SP: log RX + antrian chunk
    AD->>SP: sendAndReceive(frame, 3000 ms)
    SP->>SP: buang sisa antrian lama
    SP->>JNI: tulis TX
    Note over SP: tidur 20 ms, transceiver beralih
    SP->>SP: gabung chunk sampai frame utuh<br/>atau idle 200 ms setelah A5 A5
    SP-->>AD: byte mentah
    AD->>PS: strip pembuka, unescape, parse
```

`ReadThread` di modul `serial-port` menyalin terima ke buffer yang byte pertamanya adalah nomor port, baru payload. `BidirectionalSerialController.onDataReceived` memotong byte itu bila panjangnya lebih dari 1. Parser BX-5 tidak boleh melihat indeks port; kalau tidak, pembuka `A5` bergeser dan `BodyLen` terbaca salah.

Chunk disimpan di `Channel`, bukan hanya `SharedFlow`. Respons yang datang sebelum coroutine menunggu tetap ada. `drainIncoming()` sebelum tiap kirim membuang sisa jawaban perintah sebelumnya supaya ACK lama tidak disangka jawaban perintah baru.

## Kapan kumpul byte berhenti

`sendAndReceive` default timeout-nya 15000 ms. Adapter BX-5 tidak memakai default itu: `exchange` mengirim **3000 ms**, sweep dan diagnostic **2000 ms**.

Setelah TX, thread tidur **20 ms** (`RS485_TURNAROUND_MS`). Tanpa jeda itu, byte pertama jawaban hilang saat transceiver masih di mode kirim.

Lalu:

| Keadaan buffer | Tunggu berikutnya |
|---|---|
| Belum ada dua `A5` berurutan | Sampai timeout penuh. Noise tidak memulai idle pendek |
| Sudah ada `A5 A5` | Paling lama 200 ms (`RX_IDLE_MS`) untuk chunk berikut |
| `isCompleteFrame` true | Berhenti segera |

`isCompleteFrame` mengupas pembuka, unescape, membaca `BodyLen` di offset 22, dan selesai bila ukuran ≥ 27 + `BodyLen`. Satu jawaban Ping sering tiba lebih dari satu `read`. Idle 200 ms adalah cadangan bila `BodyLen` tidak bisa dihitung (frame rusak): sisa byte tetap di-parse, dengan catatan log “RX belum frame utuh”.

Tidak ada byte sama sekali sampai timeout → `TimeoutException`. Di CONNECT, screen itu offline. Di tulis program, timeout SFT/SWF/WFB/EFT/SRD/RDB/GMV membatalkan.

## Yang dicatat

| Tempat | Isi |
|---|---|
| Tab Log | Arah TX / RX / status / error, hex atau ASCII |
| Logcat `LedSend` | Ringkasan dan hex. RX dipotong di log supaya tidak memecah baris |
| `Bx5Debug` | Nama perintah, ukuran, hasil parse |
| `Bx5RxParse` | `BodyLen`, status, jenis jawaban |

TX Simple Text yang sebagian besar ASCII ditampilkan sebagai teks. Frame BX-5 ditampilkan sebagai hex karena mayoritas byte tidak bisa dicetak.

## Parameter yang jangan diubah tanpa uji panel

| Nilai | Alasan |
|---|---|
| Turnaround 20 ms | Byte awal jawaban hilang bila transceiver belum beralih |
| Timeout perintah 3000 ms | Cukup untuk Ping ~89 ms dan tulis yang ACK-nya lebih lambat, cukup pendek untuk gagal CONNECT |
| Idle 200 ms | Hanya setelah preamble. Lebih pendek berisiko memotong frame yang lambat |
| Blok 512 | Panel menerima. 1024 adalah angka C#, bukan angka yang diuji di sini |
| Device `55 02` | `52 05` membuat Ping diam di panel uji |
