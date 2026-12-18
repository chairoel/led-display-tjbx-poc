# Layar, bitmap, dan warna

Dokumen ini menjelaskan isi file yang dikirim langkah WFB. Amplop yang membungkus tiap blok ada di [05-protokol-frame.md](05-protokol-frame.md). Keputusan satu atau dua area ada di [03-case-bx5-tulis-program.md](03-case-bx5-tulis-program.md).

## Siapa menerima bagian mana

```mermaid
flowchart TD
    P["Payload form: Indoor, Side, Front"]
    S["Screen online, masing-masing punya BTID"]
    P --> S
    S -->|"$000"| I["Hanya Indoor"]
    S -->|"$100"| D["Hanya Side"]
    S -->|"$200"| F["Hanya Front/Rear"]
    I --> A["1 atau 2 TextCaptionArea"]
    D --> A
    F --> A
    A --> FILE["File P000"]
```

Default kartu:

| Alamat | BTID | Ukuran awal | Catatan |
|---|---|---|---|
| 1 | `$200` | 128×32 | Layar depan bus |
| 2 | `$000` | 96×16 | Dalam |
| 3 | `$100` | 64×16, color type 1 | Panel uji BX-5U1 |
| 4 | `$100` | 96×16 | Samping, BTID sama dengan screen 3 |

Ping yang berhasil menimpa width, height, dan color type bila masuk daftar: lebar kelipatan 16 dari 16 sampai 512, tinggi 16/32/48/64, warna 1/2/3. Angka di luar daftar dicatat di `pingNote` dan nilai lama tetap. Address Response terisi dari offset 11 dan tidak mengganti Address Request. Font (px) default 14. Speed dropdown 1–8, default 4. Address Request dan Font (px) adalah isian angka dengan hint, bukan batas yang menolak nilai. Dropdown Font memilih PT Sans Regular atau Bold, default Regular. Ping tidak mengubah ukuran maupun style. Selagi tersambung, style hanya bisa diganti pada screen yang menjawab, sama seperti BTID. Kiriman berikutnya memakai style itu.

BTID boleh diganti selagi tersambung. Kiriman berikutnya memakai nilai baru. Hanya `$000`, `$100`, dan `$200` yang memilih bagian. String lain membuat screen itu terlewati.

## Dari teks ke file

```mermaid
flowchart LR
    T["Teks + warna ARGB"] --> C["Canvas, anti-alias mati"]
    C --> P["Halaman selebar area"]
    P --> E["Bx5ColorEncoder"]
    E --> AREA["Area 12 byte + page"]
    AREA --> H["Header program 23 byte"]
    H --> CRC["CRC-32 di ekor"]
```

`Bx5BitmapRenderer` menggambar teks berwarna di atas latar hitam, dengan PT Sans Regular atau Bold sesuai pilihan kartu screen. Statis dan teks berjalan memakai satu baseline dari garis font yang sama, jadi tingginya sama dan ukuran font mengubah keduanya. Memusatkan tinta tiap string sendiri membuat label statis yang pendek, misalnya `1K|`, lebih rendah dari teks berjalan; teks berjalan sudah mengisi panel, sehingga mengubah ukuran font tampak hanya menggeser bagian statis. Keduanya baru kelihatan sama ketika ukuran font mengisi tinggi panel, misalnya 16 pada panel 16 baris. Anti-alias mati. Teks yang lebih lebar dari area dipotong menjadi beberapa page selebar area. `BxTextCaptionArea` menyimpan page itu. Lebar yang diukur mencakup tepi tinta huruf. Area statis lalu dibulatkan ke kelipatan 8 kolom, juga sesudah batang `|`, supaya area berjalan tidak menimpa huruf terakhir. Jarak antar huruf, pada statis maupun teks berjalan, adalah 1 kolom mati. Spasi antar kata tetap memakai lebar spasi font. Sisa pembulatan dibagi ke kiri teks statis, sebelum batang, dan sesudah batang, pada Regular dan Bold, tanpa bergantung pada jumlah huruf. Simbol `|` sendiri 1 kolom mati di kiri lalu 2 kolom menyala, tanpa celah wajib di kanannya.

### Header program, 23 byte

Integer little-endian. Nama field tidak ada di sumber C#; byte dipertahankan persis.

| Offset | Isi yang ditulis `build()` |
|---|---|
| 0 | `00` |
| 1–4 | Nama, `"P000"` untuk index 0 |
| 5–6 | `00 00` |
| 7 | `01` |
| 8–9 | `00 00` |
| 10 | `FF` |
| 11–12 | `FF FF` |
| 13 | `04` |
| 14 | `03` |
| 15–16 | `99 20` |
| 17 | `12` |
| 18 | `31` |
| 19–21 | `00 00 00` |
| 22 | Jumlah area, 1 atau 2 |

Sesudahnya, tiap area: 4 byte panjang area, lalu data area. Empat byte terakhir seluruh file adalah CRC-32 atas semua byte sebelumnya. SWF mengirim empat byte itu sebagai CRC, tidak menghitung ulang.

### Area

Header area 12 byte:

| Offset | Ukuran | Isi |
|---|---|---|
| 0 | 1 | `00` |
| 1 | 2 | X |
| 3 | 2 | Y, selalu 0 |
| 5 | 2 | Lebar area |
| 7 | 2 | Tinggi layar |
| 9 | 1 | `00` |
| 10 | 2 | Jumlah page |

Tiap page: 4 byte panjang page, lalu header page 13 byte, lalu bitmap.

Header page: `00`, display mode (`1` diam atau `4` jalan ke kiri), `00`, speed, `00 00`, `01`, panjang bitmap 2 byte, `00 00 00 00`, lalu bitmap.

Mode `1` dan `4` diambil dari [Program.cs](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs) di proyek Windows [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx). Arti firmware di luar dua nilai itu tidak diverifikasi di panel uji.

## Warna

`TextColor` di form:

| Pilihan | Escape Simple Text | ARGB bitmap |
|---|---|---|
| Kuning | `~` | `FF FF 00` |
| Merah | `{` | `FF 00 00` |
| Hijau | `}` | `00 FF 00` |

Color type layar memilih encoder. Panel uji mono memakai type **1**. Layar bus di [TJBX.txt](referensi/konfigurasi/TJBX.txt) type **2** (merah-hijau).

Ambang kanal 127. Untuk type 1 dan 2, bit **dibalik** relatif terhadap “kanal terang”: bit 1 bila kanal **gelap**. Latar hitam jadi bit 1, piksel teks jadi bit 0. MSB adalah piksel paling kiri. Area yang `targetX` tidak kelipatan 8 digeser `targetX % 8` piksel supaya kolom sejajar batas byte; piksel padding (nilai 0) ikut aturan bit gelap.

### Mono (type 1)

Satu bit per piksel. Bit 1 bila **bukan** (`R >= 127` atau `G >= 127`). Kanal biru diabaikan. Kuning, merah, dan hijau sama-sama “menyala” karena masing-masing punya R atau G di atas ambang. Ukuran = `ceil((lebar + shift) / 8) * tinggi`.

### Dual RG (type 2)

Bukan dua lapisan terpisah. Setiap 8 piksel menjadi **dua byte berurutan**: byte merah, lalu byte hijau. Bit 1 pada byte merah bila `R < 127`, bit 1 pada byte hijau bila `G < 127`.

| Piksel | Byte merah | Byte hijau | Tampilan RG |
|---|---|---|---|
| Hitam | bit 1 | bit 1 | Mati |
| Kuning R+G | bit 0 | bit 0 | Kuning |
| Merah | bit 0 | bit 1 | Merah |
| Hijau | bit 1 | bit 0 | Hijau |

Ukuran = `2 * ceil((lebar + shift) / 8) * tinggi`.

### RGB565 (type 3)

Tidak dibalik. Dua byte per piksel, little-endian: `RRRRR GGGGGG BBBBB` dengan R 5 bit, G 6 bit, B 5 bit. Biru dipakai. Ukuran = `lebar * tinggi * 2`.

## Yang tidak ikut dari XML

[TJBX.txt](referensi/konfigurasi/TJBX.txt) menyimpan `DeviceType` Base64 per screen (`UgU=` = `52 05`). Header kirim PoC memakai `55 02` untuk semua alamat, karena panel yang menjawab adalah BX-5U1. Width, height, font, dan speed XML adalah nilai awal kartu 1, 2, dan 4. Setelah Ping, width, height, dan color type boleh terganti. Ukuran font tidak disamakan ke 12 px. Face caption adalah PT Sans Regular atau Bold yang dibundel, dipilih per kartu screen, bukan Tahoma di XML.
