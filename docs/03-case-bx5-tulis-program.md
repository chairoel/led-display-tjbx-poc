# Kasus: BX-5 tulis program

Kasus ini mengubah teks di form menjadi file program `P000` lalu menulisnya ke controller yang tadi menjawab Ping. Controller menyimpan program dan panel menampilkannya. Tidak ada perintah “gambar string ini”; yang dikirim adalah bitmap di dalam file.

Prasyarat: CONNECT BX-5 sudah hijau, jadi `onlineScreens` tidak kosong. Baud sesi tetap baud CONNECT, normalnya 57600.

## Alur keseluruhan

```mermaid
sequenceDiagram
    participant UI as Send Text
    participant AD as Bx5Adapter
    participant SEG as Bx5TextSegments
    participant PF as Bx5ProgramFile
    participant HW as Controller

    UI->>AD: sendText(payload)
    loop tiap screen online
        AD->>HW: ProgramLock unlocked
        Note over HW: NACK kunci hanya peringatan
        AD->>SEG: bagian yang BTIDnya cocok
        alt tidak ada teks untuk BTID ini
            SEG-->>AD: daftar area kosong
            Note over AD: screen dilewati, panel tidak diubah
        else ada teks
            SEG-->>AD: 1 atau 2 area
            AD->>PF: susun P000 + CRC-32
            AD->>HW: SFT
            HW-->>AD: ACK
            AD->>HW: SRD lalu RDB
            HW-->>AD: daftar file, atau timeout yang membatalkan
            AD->>HW: GMV
            HW-->>AD: memori, atau NACK yang dilanjutkan
            AD->>HW: SWF dengan CRC ekor file
            HW-->>AD: ACK
            loop blok 512 byte
                AD->>HW: WFB
                HW-->>AD: ACK
            end
            AD->>HW: EFT
            HW-->>AD: ACK
        end
    end
```

Satu screen harus selesai sebelum screen berikutnya, karena mereka berbagi satu port. Jeda antar perintah **50 ms**. Timeout tiap `exchange` **3000 ms**.

## Memilih teks

BTID dibaca dari kartu screen (`Bx5ScreenConfig.btid`), bukan dari tabel keras saat kirim. Nilai yang dikenali:

| BTID | Field form |
|---|---|
| `$000` | Indoor |
| `$100` | Side |
| `$200` | Front/Rear |

Screen 3 panel uji memakai `$100`. Mengisi Indoor atau Front saja tidak mengubah panel itu; kiriman gagal dengan pesan bahwa tidak ada screen yang menerima teks itu bila semua target terlewati. Bagian yang `enabled = false` atau kedua field-nya kosong juga dilewati.

Contoh preset 1K saat hanya screen 3 (`$100`) yang online:

| Field form | Dipakai? |
|---|---|
| Indoor `Menuju Blok M` | Tidak |
| Side statis `1K\|`, dinamis `Cibubur - Blok M` | Ya |
| Front `1K\|` / `Cibubur - Blok M` | Tidak |

## Satu area atau dua area

`Bx5TextSegments` mengikuti [Program.cs](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs) di [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx).

| Isi bagian | Hasil |
|---|---|
| Statis dan dinamis ada, dan lebar statis muat | Area kiri diam (`displayMode = 1`), area kanan berjalan ke kiri (`displayMode = 4`) |
| Statis terlalu lebar untuk sisa layar | Keduanya digabung `"statis dinamis"` menjadi satu area berjalan, warna statis |
| Hanya salah satu | Satu area berjalan selebar layar |

Lebar area statis = `8 * ceil(lebarTeks / 8)`, termasuk bila teks berakhir dengan `|`. Sisa layar untuk area berjalan. Pembulatan itu membuat area berjalan mulai di batas byte. Panel menyimpan piksel per 8 kolom; area berjalan yang mulai di tengah byte menimpa kolom terakhir teks statis, jadi sisi kanan huruf terakhir hilang. Jarak antar huruf, pada statis maupun teks berjalan, adalah 1 kolom mati. Spasi antar kata tetap memakai lebar spasi font. Sisa pembulatan ke batas byte dibagi ke tiga celah: kiri teks statis, sebelum batang `|`, dan sesudah batang. Celah pertama yang dapat kolom adalah kiri, lalu sebelum batang, lalu sesudah batang. Pembagian ini sama pada Regular maupun Bold, dan tidak bergantung pada jumlah huruf. Batang sendiri tetap 1 kolom mati di kiri lalu 2 kolom menyala; tidak ada celah wajib di kanan simbol. Kolom sisa yang jatuh di sesudah batang menambah celah di kanan batang. Sniff TJBX 14 Desember pada panel 64×16: `1K|` di x=0 lebar 32, mode 1; `Cibubur - Blok M` di x=32 lebar 32, mode 4.

Di jalur BX-5, `|` di field statis digambar sebagai 1 kolom mati di kiri lalu batang 2 kolom menyala, bukan glif font. Di jalur Simple Text, karakter yang sama adalah pemisah parser TJBX. Preset menyimpan `1K|` supaya string Simple Text tetap benar.

Setiap kartu screen memilih **Regular** atau **Bold**. Keduanya PT Sans, dari `bx-communication/src/main/assets/fonts/PTSans-Regular.ttf` dan `PTSans-Bold.ttf` (ParaType, SIL Open Font License, teks lisensi di `fonts/OFL.txt`). `App` memanggil `CaptionFont.install` saat proses mulai dan memuat keduanya. Pengukuran serta gambar memakai pilihan kartu itu, jadi lebar area statis mengikuti face yang benar-benar digambar. Selagi tersambung, dropdown ini hanya aktif pada screen yang menjawab, sama seperti BTID. Kiriman berikutnya memakai style yang baru. Default **Regular**. Ukuran kartu tetap piksel, default **14**. Anti-alias dimatikan. Lebar teks adalah pembulatan ke atas dari advance kursor, atau tepi kanan tinta bila outline melewati kursor, supaya sisi kanan huruf terakhir masuk bitmap. Ini bukan Tahoma GDI+ dari TJBX, dan bukan 12 px di `TJBX.txt`.

Susunan file, header area, dan encoding warna ada di [06-layar-bitmap-dan-warna.md](06-layar-bitmap-dan-warna.md).

## Perintah di kabel, berurutan

Setiap perintah dibungkus amplop yang sama seperti Ping. Yang berubah adalah body. Semua `RtnReq = 01`. Integer little-endian.

| Langkah | Nama | Body | RX yang menentukan lanjut/batal |
|---|---|---|---|
| 0 | ProgramLock buka | `01 A2 0E 0A 00` lalu 10 byte data: nonvolatile `01`, locked `00`, nama `P000`, durasi 0 | Kegagalan diabaikan |
| 1 | SFT | `01 A1 08 00 00` | ACK wajib. Timeout atau NACK membatalkan |
| 2 | SRD | `01 A1 06 02 00` + fileType `00` + dirSize `05` | Timeout membatalkan. NACK hanya peringatan |
| 2b | RDB | `01 A1 07 02 00` + offset 2 byte, diulang sampai `lastBlock` atau 32 kali | Timeout membatalkan. NACK keluar dari loop lalu lanjut GMV |
| 3 | GMV | `01 A1 12 00 00` | Timeout membatalkan. NACK: peringatan, lanjut. Balasan sukses dengan `available < ukuran file`: batal, `MEM not enough` |
| 4 | SWF | `01 A1 02 0E 00` + 14 byte data | ACK wajib |
| 5 | WFB | `01 A1 03` + data length + potongan | ACK tiap blok. NACK membatalkan |
| 6 | EFT | `01 A1 09 00 00` | ACK wajib |

`FileDelete` (`A1:01`) ada di API dan tidak dipanggil. Penggantian program mengandalkan `overwrite = 1` di SWF.

### Data StartWriteFile (14 byte)

| Offset | Ukuran | Isi |
|---|---|---|
| 0 | 4 | `"P000"` |
| 4 | 1 | file type 0 (program) |
| 5 | 4 | panjang file |
| 9 | 1 | overwrite 1 |
| 10 | 4 | **Empat byte terakhir file**, yaitu CRC-32 yang sudah menempel di ekor `P000` |

Jangan menghitung CRC-32 ulang atas seluruh file termasuk CRC-nya sendiri. Hasilnya selalu 0. Panel membalas NACK `FILE_DOWNLOAD` (kode 8) pada blok terakhir.

### Data WriteFileBlock

| Offset | Ukuran | Isi |
|---|---|---|
| 0 | 4 | `"P000"` |
| 4 | 1 | `lastBlockFlag`: 1 hanya pada blok terakhir |
| 5 | 4 | offset di dalam file |
| 9 | N | paling besar **512** byte |

C# TJBX memakai 1024. Panel uji menerima 512, termasuk file satu blok (333 byte pada uji 11:13) dan file 1348 byte yang tampil utuh. Jangan menaikkan ke 1024 hanya agar sama dengan C#.

Contoh file 600 byte menjadi dua WFB: offset 0 ukuran 512 flag 0, lalu offset 512 ukuran 88 flag 1.

## Kenapa RX dipakai di setiap langkah

Menulis program adalah transaksi, bukan siaran. Langkah berikutnya baru aman bila langkah ini diterima:

- SFT yang tidak di-ACK berarti sesi file belum mulai. WFB sesudahnya tidak punya konteks.
- SRD/RDB memberitahu isi direktori. Timeout di sini, di kode sekarang, membatalkan kiriman (perilaku C# `WriteProgram`). Dulu NACK dan timeout sama-sama dilanjutkan; timeout sudah diperketat.
- GMV memberitahu `available` dan `total` (masing-masing 4 byte LE setelah offset 36). Host berhenti bila ruang kurang, supaya tidak mengisi flash yang tidak muat.
- SWF mengikat nama, panjang, dan CRC. Salah CRC baru kelihatan sebagai NACK `FILE_DOWNLOAD` saat WFB terakhir, karena controller memeriksa CRC setelah seluruh byte tiba.
- Tiap WFB harus ACK sebelum offset berikutnya. Melanjutkan setelah NACK menaruh potongan di offset yang controller tolak.
- EFT menutup sesi. Tanpa ACK, host tidak boleh melaporkan “write program success”.

NACK `FILE_NOT_EXIST` (kode 6) sengaja dianggap sukses di `sendCommand`, untuk jalur hapus file. NACK lain menggagalkan langkah.

Status di tab Log berbentuk `TX SFT · seq=10 · 42 B` lalu `RX SFT · ACK · N B`. `seq` selalu 10; protokol ini tidak menaikkan nomor urut.

## Hasil ke pengguna

| Hasil | Pesan |
|---|---|
| Minimal satu screen tertulis | Sukses. Screen yang BTIDnya tidak cocok disebut di status “Dilewati” |
| Semua screen terlewati | Gagal: tidak ada screen yang menerima teks ini |
| SFT/SWF/WFB/EFT gagal, atau memori kurang, atau SRD/RDB/GMV timeout | Gagal di screen itu dan screen berikutnya tidak dilanjutkan |
| Belum CONNECT | `Belum terkoneksi` |

DISCONNECT setelah sukses mengirim `ProgramLock(locked=true)` ke tiap screen online: nonvolatile `01`, locked `01`, nama `P000`. Itu menyimpan program ke flash. Kegagalan kunci saat kirim tidak membatalkan transfer; kegagalan saat putus ikut alur `sendCommand` biasa sebelum port ditutup.
