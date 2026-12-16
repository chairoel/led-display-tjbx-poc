# Protokol BX-5 di led-display-poc (as-built)

> **Status: ✅ diselaraskan dengan kode (14 Des 2026).**
> Dokumen 00–08 awalnya rencana penyesuaian dari implementasi yang ditolak panel. Kode sudah berjalan (Ping 09:57, SendText 11:13). Jika dokumen dan kode berbeda, **kode yang benar**. Riwayat perubahan ada di [PROGRESS.md](PROGRESS.md).

Aplikasi Android `led-display-poc` berbicara ke controller ONBON BX-5 lewat RS-485, 57600 8N1. Frame yang dikirim mengikuti [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx) ([`TJBX/Protocol/`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Protocol) dan [`TJBX/Screen/`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Screen)), dengan dua perbedaan yang **sengaja dipertahankan** karena panel sudah menerima:

| Yang berjalan | Jangan diubah menjadi |
|---|---|
| Blok tulis file **512** byte (`Bx5Adapter.fileBlockSize`) | 1024 seperti C# |
| Font default Android, ukuran dalam piksel | Tahoma GDI+ hanya supaya glyph sama |

Panel uji: BX-5U1, alamat **3**, device type **`55 02`**, layar **64×16** mono, firmware `16110305`. Device `52 05` (BX-5R5) membuat Ping diam.

---

## Yang terbukti di panel

| Operasi | Hasil |
|---|---|
| Ping, addr `03 00`, device `55 02` | TX 42 byte, RX 78 byte dalam 89 ms |
| SendText | Teks tampil (konfirmasi 11:13). Urutan SFT → SRD → RDB → GMV → SWF → WFB → EFT |
| Unit test | 199 tes, 0 gagal (`./gradlew :app:testDebugUnitTest`) |

Frame Ping yang dikunci tes: [08-test-plan.md](08-test-plan.md) bagian golden frame, kelas `PingGoldenFrameTest`.

---

## Bentuk frame di kabel

```
[A5 × 8] [escape( header 22 + BodyLen 2 + CRC16(body) 2 + XOR 1 + body )] [5A 5A]
```

| Lapisan | Isi | File |
|---|---|---|
| Header 22 byte | Alamat, protocol 5, device, msgSeq 10, enkripsi `0x96` | [01](01-frame-dan-header.md) · `Bx5MessageHeader.kt` |
| Checksum | CRC-16/ARC init 0, CRC-32 init 0, XOR | [02](02-checksum.md) · `Bx5Checksum.kt` |
| Envelope 27 byte | Header + BodyLen + CRC16(body) + XOR | [03](03-message-envelope.md) · `BxMessage.kt` |
| Body perintah | RtnReq + CmdGroup `A2`/`A1` + Cmd + DataLen + data | [04](04-commands.md) · `Bx5Commands.kt` |
| File `P000` | Header 23 byte, area, CRC-32 di ekor | [05](05-program-file.md) · `Bx5ProgramFile.kt` |
| Respons | Strip preamble, unescape, data mulai offset 36 | [06](06-response-parser.md) · `Bx5ResponseParser.kt` |

Escape (urutan wajib, di `Bx5ByteUtils`, bukan file terpisah): `5B→5B 01`, `5A→5B 02`, `A6→A6 01`, `A5→A6 02`. Unescape urutan kebalikan.

---

## Alur aplikasi

`Bx5Adapter` memakai `Bx5FrameBuilder.buildFrame()`, yang mendelegasikan ke `BxMessage`.

**Connect:** `ProgramLock(unlocked)` lalu Ping. Header dari `Bx5MessageHeader.withAddress(controllerAddress)` dengan device `DEVICE_TYPE_BX_U2` (`55 02`). Default alamat di `Bx5ScreenConfig` = 3.

**SendText:** satu area (`areas.first()`), `generateProgramFile`, lalu `transferProgramFile`:

| Langkah | Perintah | Catatan di kode |
|---|---|---|
| 1 | SFT `A1:08` | body 5 byte, tanpa data |
| 2 | SRD `A1:06` | `fileType=0`, `dirSize=5`. Timeout = batal, NACK = peringatan |
| 3 | RDB `A1:07` | sampai `lastBlock`, maks 32. Timeout = batal, NACK = peringatan |
| 4 | GMV `A1:12` | timeout = batal. NACK = lanjut. Memori jelas kurang = batal |
| 5 | SWF `A1:02` | CRC = **4 byte terakhir file**, bukan `crc32` atas seluruh file |
| 6 | WFB `A1:03` | blok **512** byte, `lastBlockFlag=1` di blok terakhir |
| 7 | EFT `A1:09` | body 5 byte |

**Disconnect:** `ProgramLock(locked=true)`.

Timeout perintah di `exchange()` = **3000 ms**. Diagnostik ping memakai 2000 ms. `SerialPortManager.sendAndReceive` default 15000 ms tidak dipakai adapter. Idle 200 ms hanya setelah dua `A5` berturut-turut. Tidak ada set DTR/RTS di kode ini.

---

## Peta dokumen

| File | Isi |
|---|---|
| [01-frame-dan-header.md](01-frame-dan-header.md) | Header 22 byte, wrapping, escape |
| [02-checksum.md](02-checksum.md) | CRC-16/ARC, CRC-32, XOR, jebakan CRC nol |
| [03-message-envelope.md](03-message-envelope.md) | `BxMessage`, `FrameBuilder`, jalur kirim vs terima |
| [04-commands.md](04-commands.md) | Grup `0xA2` / `0xA1`, layout tiap perintah, alur tulis |
| [05-program-file.md](05-program-file.md) | File `P000`, area, bitmap |
| [06-response-parser.md](06-response-parser.md) | Prefix 9 byte, NACK, Ping/Mem/Dir |
| [07-file-mapping.md](07-file-mapping.md) | C# → Kotlin |
| [08-test-plan.md](08-test-plan.md) | Tes dan hasil hardware |

---

## Draf lama yang jangan dikembalikan

Draf awal dokumen ini menggambarkan Android yang gagal, lalu menyuruh menulis ulang. Bagian itu sudah dikerjakan. Jangan “perbaiki” kode agar mengikuti draf itu:

| Draf lama | Kode yang berjalan |
|---|---|
| CRC-16 init `0xFFFF` (MODBUS) | CRC-16/ARC, init 0. `"123456789"` → `0xBB3D` |
| Header 15 byte, SOF + DataLen | Header 22 byte, preamble 8×`A5`, trailer `5A 5A` |
| CmdGroup `0x01` / `0x02` | LED `0xA2`, OFS `0xA1` |
| CRC di akhir atas seluruh frame | CRC-16 atas **body saja**, di dalam header 27 byte |
| File program header `"BX5\0"` atau 16+16, area `0x14` | Header 23 byte, area 12 byte, CRC-32 di ekor |
| Parser skip 15 atau 27 byte; error di byte status | Data di offset **36**. NACK = bit0 status. Kode error LE di byte 5–6 body |
| Blok tulis 1024 | **512** |
| `BxEscape.kt`, `BxFrameBuilder.kt` | Tidak ada. Escape di `Bx5ByteUtils`. Builder bernama `FrameBuilder.kt` |
| CRC `StartWriteFile` = `crc32(seluruh file)` | 4 byte terakhir file. `crc32(data+crc32(data))` selalu 0 → NACK `FILE_DOWNLOAD` |
| Random 1–128, alamat default 1, device `52 05` | Random **1–127**. Default alamat 3, device `55 02` |

---

*Detail frame: [01-frame-dan-header.md](01-frame-dan-header.md)*
