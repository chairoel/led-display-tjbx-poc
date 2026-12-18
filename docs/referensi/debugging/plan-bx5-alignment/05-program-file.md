# 05 — Program File (BxProgramFile) & Bitmap Encoding

> **Status: ✅ as-built, dicek ulang 14 Des 2026** terhadap `Bx5ProgramFile.kt`, `BxTextCaptionArea.kt`, `Bx5ColorEncoder.kt`, `Bx5BitmapRenderer.renderCaptionPages()`. Layout di bawah ini sama dengan kode yang berjalan di panel. Jangan kembalikan header 16+16 byte, `AreaType 0x14`, atau teks hitam di latar putih.

Sumber C# di [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx): [`BxProgramFile.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxProgramFile.cs), [`BxTextCaptionArea.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxTextCaptionArea.cs), [`BxUtility.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxUtility.cs).

Draf lama dokumen ini (header 16 byte + frame header 16 byte, area `0x14`, bit 1 = piksel hitam murni) **tidak** ada di sumber C# dan tidak dipakai.

---

## 1. Format file `P000`

`Bx5ProgramFile.build(name, areas)`. Nama file 4 karakter ASCII (`P000`), tanpa `.PRG`. Semua integer little-endian.

```
Offset  Size  Isi
0       1     0x00
1       4     Nama, ASCII, zero-padded ("P000")
5       1     0x00
6       1     0x00
7       1     0x01
8       2     0x0000
10      1     0xFF
11      2     FF FF
13      1     0x04
14      1     0x03
15      2     99 20
17      1     0x12
18      1     0x31
19      1     0x00
20      1     0x00
21      1     0x00
22      1     Jumlah area
─── 23 byte header (HEADER_SIZE) ───
per area   4  AreaLen + data area (BxTextCaptionArea.data)
akhir      4  CRC-32 atas SEMUA byte sebelumnya
```

Byte header tidak diberi nama di C#. Nilai di atas disalin apa adanya dari `GenerateBxProgramFile`.

CRC untuk perintah `StartWriteFile` adalah **4 byte terakhir file**, bukan `crc32` dihitung ulang atas seluruh file. `crc32(data + crc32(data))` pada polinomial ini selalu 0, dan panel membalas NACK `FILE_DOWNLOAD`.

---

## 2. Area (`BxTextCaptionArea`)

Teks yang lebih lebar dari area dipotong menjadi beberapa page selebar area. Page ke-`i` di-encode dengan `targetX = i * width`.

```
Area header (12 byte)
0       1     0x00
1       2     X
3       2     Y
5       2     Width
7       2     Height
9       1     0x00
10      2     PageCount

Per page, diulang PageCount kali
0       4     PageLen = 13 + panjang bitmap
4       13    Page header:
                0   1  0x00
                1   1  DisplayMode
                2   1  0x00
                3   1  Speed
                4   2  0x0000
                6   1  0x01
                7   2  BitmapLen
                9   4  0x00000000
17      N     Bitmap (Bx5ColorEncoder)
```

`DisplayMode` yang dikirim TJBX ([`Program.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs)):

| Konstanta | Nilai | Pemakaian di C# |
|-----------|-------|-----------------|
| `DISPLAY_MODE_STATIC` | 1 | label kiri pada layout dua teks |
| `DISPLAY_MODE_SCROLL_LEFT` | 4 | teks tunggal |

Satu teks di Android memakai mode 4. Arti byte di firmware tidak didokumentasikan di sumber; jangan menggantinya dengan 0x00–0x04 dari draf lama.

---

## 3. Bitmap

### Render (`renderCaptionPages`)

- Newline dibuang.
- Latar **hitam**, teks berwarna (bukan teks hitam di latar putih).
- Tanpa anti-alias.
- Caption memakai PT Sans Regular atau Bold dari `assets/fonts/`, dipilih per screen (`fontStyle`). Keduanya dimuat `CaptionFont.install`. Default Regular. Ukuran dalam piksel, default 14, bukan point GDI+ dan bukan Tahoma. Anti-alias mati. Lebar memakai tepi tinta face yang dipilih; area statis dibulatkan ke kelipatan 8 supaya area berjalan tidak menimpa huruf terakhir. Jarak antar huruf, pada statis maupun teks berjalan, adalah 1 kolom mati. Spasi antar kata tetap memakai lebar spasi font. Sisa pembulatan dibagi ke kiri teks statis, sebelum `|`, dan sesudah batang, tanpa bergantung pada jumlah huruf. Simbol `|` sendiri 1 kolom mati di kiri lalu 2 kolom menyala.
- Teks berjalan mulai di x = 0 halamannya. Statis dan berjalan memakai baseline yang sama dari sampel garis font, jadi tingginya sama dan ukuran font mengubah keduanya.
- Jumlah page = `ceil(lebar teks / lebar area)`, minimal 1.

### EncodeColorR (ColorType 1, mono)

Port `BxUtility.EncodeColorR`. Bit **terbalik**:

- bit = 1 jika `R < 127` dan `G < 127` (piksel gelap, termasuk latar hitam)
- bit = 0 jika `R >= 127` atau `G >= 127` (piksel teks)
- channel B diabaikan
- MSB = piksel paling kiri
- baris dipad ke kelipatan 8; padding (piksel 0) menjadi bit 1

`targetX % 8` menggeser gambar ke kanan agar kolom area sejajar batas byte.

### EncodeColorRG (ColorType 2)

Port `BxUtility.EncodeColorRG`. Per 8 piksel dua byte berurutan `[merah][hijau]`, bukan dua layer terpisah. bit = 1 jika channel `< 127`.

### EncodeColor565 (ColorType 3)

Port `BxUtility.EncodeColor565`. 2 byte per piksel, little-endian, tidak di-invert. `colorType` selain 1, 2, 3 melempar `IllegalArgumentException`.

---

## 4. File kode

| File | Peran |
|------|--------|
| `Bx5ProgramFile.kt` | Header 23 byte + area + CRC-32. `generateProgramFile()` tetap API untuk adapter |
| `BxTextCaptionArea.kt` | `create()` merender; `fromPages()` membangun byte tanpa Android |
| `Bx5ColorEncoder.kt` | Inti pada `IntArray` ARGB |
| `Bx5BitmapRenderer.kt` | `renderCaptionPages()`. Fungsi render lama tidak dipakai alur program |
| `Bx5Adapter.kt` | CRC `StartWriteFile` = 4 byte terakhir file. Blok tulis **512** byte |

Tes: `Bx5ProgramFileTest.kt`.

---

*Selanjutnya: [06-response-parser.md](06-response-parser.md)*
