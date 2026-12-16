# Pengetahuan LED Display PoC

Dokumen ini menjelaskan aplikasi `led-display-poc` sebagaimana kode yang berjalan, termasuk uji panel BX-5U1 pada 14 Desember 2026. Draf November di [plan-poc-tjbx](referensi/plan-poc-tjbx/) dan [decompile-result/04-bx-protocol.md](referensi/decompile-result/04-bx-protocol.md) masih memuat CRC MODBUS, header pendek, dan ID perintah yang panel tolak. Jangan dipakai untuk byte di kabel.

Jika dokumen dan kode berbeda, **kode yang berlaku**.

## Dua kasus kirim

| Kasus | Kapan | Baud | RX protokol |
|---|---|---|---|
| [Simple Text](01-case-simple-text.md) | Papan LED yang sudah paham `$000~teks%`, seperti OBU Mikrotrans | 2400 | Tidak. Satu arah |
| [BX-5 sambung dan Ping](02-case-bx5-sambung-dan-ping.md) | Controller ONBON di RS-485 | 57600, 8N1 | Ya. Tanpa jawaban, sambungan gagal |
| [BX-5 tulis program](03-case-bx5-tulis-program.md) | Menampilkan teks di panel ONBON | 57600 | Ya. Tiap langkah menunggu ACK |
| [Kontrol layar dan diagnostik](04-case-kontrol-dan-diagnostik.md) | Nyala/mati, kunci program, cari baud, coba alamat | 57600 (sweep 9600–115200) | Ya, kecuali saat port sedang ditutup |

## Rujukan teknis bersama

| Dokumen | Isi |
|---|---|
| [00-konteks.md](00-konteks.md) | Posisi aplikasi di bus, lapisan kode, peta file |
| [05-protokol-frame.md](05-protokol-frame.md) | Header 22 byte, amplop 27 byte, escape, CRC, perintah, jawaban |
| [06-layar-bitmap-dan-warna.md](06-layar-bitmap-dan-warna.md) | BTID, dua area, file `P000`, warna Mono/RG/RGB565 |
| [07-serial-dan-rx.md](07-serial-dan-rx.md) | Kenapa RX ada, RS-485 half-duplex, kumpul frame, byte `nPort` |

## Panel yang sudah menjawab

Controller **BX-5U1**, alamat **3**, device type **`55 02`**, layar **64×16** mono, firmware `16110305`, port Android `ttysWK2`. Device `52 05` membuat Ping diam. Blok tulis file **512 byte**. Timeout satu perintah **3000 ms**.

## Log

Tag Logcat `LedSend` untuk TX/RX serial. `Bx5Debug` untuk langkah adapter. `Bx5RxParse` untuk isi jawaban. Tab **Log** di aplikasi menampilkan arah yang sama.

## Salinan dari luar repo

Konfigurasi layar, sumber C# TJBX, catatan uji 14 Desember, dan draf November ada di [referensi](referensi/README.md). Repo ini tidak bergantung pada folder induk Liliput.
