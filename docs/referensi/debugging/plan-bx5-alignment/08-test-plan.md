# 08 — Test Plan & Debugging Strategy

> **Status: ✅ disinkronkan dengan kode dan hasil hardware (14 Des 2026).**
> Draf awal berisi contoh kode tes yang memakai nama yang tidak ada (`BxEscape`, `BxMessageHeader()` dengan default `0x0001`/`0x8000`) dan nilai Ping yang salah. Dokumen ini sekarang mencatat tes yang **benar-benar ada**, hasil hardware, dan celah yang tersisa. Jika berbeda dengan kode, kode yang benar.

Tes dijalankan bertahap per phase. Unit test jalan di JVM tanpa panel; hardware test butuh panel BX-5U1 dan adapter RS-485.

---

## 1. Unit test (JVM, tanpa hardware)

Perintah:

```bash
cd led-display-poc && ./gradlew :app:testDebugUnitTest
```

Hasil 14 Des 2026: **199 tes, 0 gagal, 0 dilewati**.

| Test class | Tes | Mencakup |
|---|---|---|
| `Bx5ChecksumTest` | 17 | CRC-16/ARC (bukan MODBUS), CRC-32, XOR |
| `Bx5ByteUtilsTest` | 31 | Escape/unescape 4 pola, urutan, roundtrip, helper LE |
| `Bx5MessageHeaderTest` | 10 | Header 22 byte, nilai default, `withAddress` |
| `BxMessageTest` | 24 | Envelope 27 byte, serialize, escape/unescape, kesetaraan byte dengan builder lama |
| `FrameBuilderTest` | 11 | `appendByte/Bytes/Int/String` |
| `Bx5FrameBuilderTest` | 15 | Preamble, trailer, BodyLen, CRC, XOR, alamat berbeda, roundtrip |
| `Bx5CommandsTest` | 26 | Semua body LED (`0xA2`) dan OFS (`0xA1`), `commandName` |
| `Bx5ResponseParserTest` | 42 | Ping, MemVolume, DirSize, DirBlock, NACK (`FILE_DOWNLOAD`), ErrorType, `stripWrapper`, byte sampah di depan preamble |
| `Bx5ProgramFileTest` | 16 | Header 23 byte, area 12 byte, page, CRC-32 di ekor |
| `Bx5ColorEncoderTest` | 6 | Bit 1 jika R dan G < 127, RG interleaved |
| `PingGoldenFrameTest` | 1 | Frame Ping 42 byte tertangkap dari hardware (lihat bagian 2) |

Jumlah ini dihitung dari laporan JUnit, bukan dari `grep @Test`.

### Aturan untuk tes baru

- Tes yang menyentuh `Bx5FrameBuilder.buildFrame()` atau `Bx5ResponseParser.parseResponse()` memanggil `android.util.Log`; sudah aman karena `unitTests.isReturnDefaultValues = true`.
- Kode yang butuh `android.graphics.Bitmap` (`Bx5BitmapRenderer`) tidak bisa dites di JVM. Logika murni dipisah ke `BxTextCaptionArea.fromPages()` dan `Bx5ColorEncoder` (ARGB `IntArray`).
- Test vector: CRC-16/ARC `"123456789"` → `0xBB3D`. CRC-32 di kode memakai init 0 tanpa XorOut (port `Checksum.cs`), jadi **jangan** mengasumsikan `0xCBF43926` (nilai CRC-32/ISO-HDLC standar) seperti di draf lama. Nilai CRC-32 yang sah adalah yang cocok dengan output C#.

---

## 2. Cross-validation dengan hardware / [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx)

### Golden frame Ping (hardware, 09:57)

Parameter: addr `03 00`, device `55 02`, randomNumber `0x1B`. Panel membalas 78 byte dalam 89 ms.

```text
A5×8
03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 1B 00 00 00 00 00 00   header 22 B
05 00                                                               BodyLen
1E 78                                                               CRC-16/ARC([01 A2 00 00 00])
25                                                                  XOR 26 byte sebelumnya
01 A2 00 00 00                                                      body Ping
5A 5A
```

`PingGoldenFrameTest` mengunci 42 byte ini. Tes gagal berarti byte di kabel berubah.

Draf lama menulis header `01 00 00 80 05 00 54 00 ...` dan CRC "XX XX" belum dihitung. Itu dibuang: nilai asli sudah ada dari hardware.

### Metode untuk command lain

1. Sniff TX Windows (TJBX) dan TX Android untuk operasi yang sama.
2. Bandingkan byte per byte setelah unescape. `randomNumber` (offset 15) dan XOR (offset 26) boleh beda.
3. Catat selisih di `PROGRESS.md`.

Sniff 11:00 membandingkan sebagian: urutan command sama (SFT → SRD → RDB → GMV → SWF → WFB → EFT); file Windows 188 B (1 page) vs Android 333 B (2 page). Log RX saat itu terpotong 48 byte.

Sniff 14 Des sore menutup perbandingan itu. TJBX 464 B, dua area; perintah dan header sama dengan Android. Fisik ✅ 15:21 (`1K|` diam + `Cibubur - Blok M` berjalan). Lihat [09](09-hardware-test-belum-teruji.md).

---

## 3. Hardware test — Phase 1 (Ping) ✅

Setup: Android + USB-RS485 → BX-5U1, 57600 8N1.

| Kriteria | Hasil |
|---|---|
| Mendapat respons > 0 byte | ✅ 78 byte, 89 ms (2 chunk: 66 + 12) |
| Frame lolos `isCompleteFrame` | ✅ |
| Unescape tanpa error | ✅ |
| Ping terbaca benar | ✅ `16110305`, 64×16, addr 3, baud 2 (57600), mono (setelah fix skip 36 B) |

### Diagnosis kegagalan (hasil nyata, bukan tebakan)

| Gejala | Penyebab yang terbukti | Solusi |
|---|---|---|
| 0 byte respons | Alamat `01 00` + device `52 05` (BX-5R5) | Addr 3 + device `55 02` |
| Firmware terbaca `12337×12339` | Parser skip 27 B, seharusnya 36 B | Step 06 |
| NACK dibaca sebagai BUSY | Kode error dibaca dari byte status | Error LE di body offset 5–6 |
| Respons "too short: 1 byte" | Pengumpul berhenti di byte sampah `DF` | Idle 200 ms hanya setelah `A5 A5` |
| Timeout | Baud/wiring | 57600, cek A+/B-/GND |

Tentang DTR/RTS: draf lama mewajibkan DTR/RTS = true. Ping dan SendText berjalan tanpa itu di kode saat ini, jadi bukan syarat.

---

## 4. Hardware test — Phase 2 (WriteProgram) ✅

Teks Side `TJ| Menuju Depo`, 64×16 mono, font 12, speed 4, addr 3. Berjalan di panel (11:13).

| Langkah | Command | Hasil |
|---|---|---|
| 1 | SFT `A1:08` | ACK ~37 ms |
| 2 | SRD `A1:06` | ACK, Dir 1 file |
| 3 | RDB `A1:07` | loop sampai `lastBlock` (maks 32) |
| 4 | GMV `A1:12` | total 1.482.752 B, tersedia 1.478.656 B |
| 5 | SWF `A1:02` | ACK ~576 ms, CRC = 4 byte terakhir file |
| 6 | WFB `A1:03` | blok 512; file 333 B = satu blok |
| 7 | EFT `A1:09` | |

### Diagnosis kegagalan (hasil nyata)

| Gejala | Penyebab yang terbukti | Solusi |
|---|---|---|
| WFB NACK `00 A0 01 03 00 08 00 00 00` (`FILE_DOWNLOAD`) | CRC SWF `00 00 00 00`: `crc32` atas seluruh file termasuk CRC-nya sendiri selalu 0 | CRC = 4 byte terakhir file (`BxProgramFile.CRC`) |
| WFB dianggap gagal "1 byte" | Idle 200 ms berlaku sebelum preamble | `hasFrameStart` |
| Tampil terbalik / kontras salah | Encoder dibalik atau latar putih | Jangan dibalik. Bit 1 = R dan G < 127, latar hitam |
| Tampil tapi font/lebar beda dari TJBX | Tahoma GDI+ vs font default Android | Diputuskan 16:22: tetap 14 px seperti `Bx5ScreenConfig` |

Jangan "mengoreksi" blok 512 menjadi 1024 atau layout program file mengikuti draf lama.

---

## 5. Regression — Simple Text protocol ➖ (dikeluarkan dari lingkup)

`SimpleTextAdapter` dan `SimpleTextFrameBuilder` tidak diubah (sudah dicek lewat `git status`: perubahan belum-commit hanya di `MainScreen.kt`, `ConfigScreen.kt`, `MainViewModel.kt`). Namun **belum diuji di panel non-BX-5**.

```
Tes: kirim pesan lewat Simple Text adapter (2400 baud, $BTID...%)
Expected: teks tampil di panel non-BX-5
```

---

## 6. Celah yang masih terbuka

| # | Celah | Risiko | Cara menutup |
|---|---|---|---|
| 1 | Regression Simple Text | ➖ Dikeluarkan dari lingkup (fokus BX-5, keputusan pengguna 15:01). Kode tidak disentuh | — |
| 2 | `ProgramLock` dan `SwitchScreen` | ✅ Protokol lulus 14 Des 14:40–14:46 (ACK; Ping `on=0/1`; unlock+lock ACK). H3b ✅ dan H3c ✅ (teks bertahan setelah cabut daya, dengan maupun tanpa lock). SwitchScreen fisik ✅ (padam/nyala, pengguna 14:58). Lihat [09](09-hardware-test-belum-teruji.md) | — |
| 3 | Isi SWF/WFB Windows vs Android | ✅ Ditutup 14 Des: sniff TJBX 464 B dibandingkan; perintah/header sama, beda 2 area sudah diperbaiki (`Bx5TwoAreaProgramTest`, `Bx5TextSegmentsTest`). Fisik ✅ (15:21) | — |
| 4 | File > 512 B | ✅ Protokol lulus 14 Des 14:41–14:44: 623 B (2 blok) dan 1348 B (3 blok), semua ACK, flag/offset/CRC cocok di hex. Fisik ✅: teks 1348 B tampil lengkap di panel (pengguna, 15:05) | — |
| 5 | Font Android ≠ Tahoma GDI+ | ✅ Untuk saat ini ikut kode: 14 px (keputusan 16:22). Tidak disamakan ke 12 px di `TJBX.txt` | — |
| 6 | Ukuran blok 512 vs 1024 di C# | ✅ Panel menerima 512. File 1348 B tampil utuh (15:05) | Jangan diubah |
| 7 | Config support (Phase 3c) | — | Kode selesai 14 Des sore (kartu bisa diedit, lihat [10](10-celah-tersisa.md) bagian 8). Belum dilihat di perangkat |

---

## 7. Checklist sesi debugging

```markdown
- [ ] Serial port terbuka, baud 57600
- [ ] Alamat panel dan device type benar (addr 3, `55 02` untuk panel uji)
- [ ] TX di-log sebagai hex; RX (atau timeout) di-log
- [ ] TX dibandingkan dengan `PingGoldenFrameTest` / sniff Windows
- [ ] Header 22 B, envelope 27 B, preamble 8×A5, trailer 5A 5A
- [ ] CmdGroup 0xA2 (LED) atau 0xA1 (OFS)
- [ ] Jika NACK: baca kode error di body offset 5–6, bukan byte status
- [ ] Jika respons terpotong: cek apakah `A5 A5` sudah terlihat (idle 200 ms)
- [ ] Jika SWF/WFB gagal: cek CRC SWF = 4 byte terakhir file
```

---

## 8. Risiko & mitigasi (setelah implementasi)

| Risiko | Status |
|---|---|
| Tabel CRC salah di-copy | ✅ Tertutup: test vector + golden frame |
| Urutan escape salah | ✅ Tertutup: roundtrip + tes urutan |
| EncryptionType/Secret salah | ✅ Tertutup: panel membalas Ping |
| Perubahan frame tak sengaja | ✅ `PingGoldenFrameTest` |
| Font beda | ✅ Ditutup 16:22: tetap 14 px (celah 5) |
| Ukuran blok / file multi-blok | ✅ Tertutup 15:05. Panel menerima 512; file 1348 B tampil utuh (celah 4) |
| Respons terpotong oleh noise RS-485 | ✅ Ditangani di `SerialPortManager` (`d16c96e`) |

---

*Kembali ke: [00-overview.md](00-overview.md)*
