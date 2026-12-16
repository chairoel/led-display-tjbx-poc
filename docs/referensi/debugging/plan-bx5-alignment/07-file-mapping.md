# 07 — File Mapping (C# → Kotlin)

> **Status: ✅ disinkronkan dengan kode (14 Des 2026).**
> Dokumen ini awalnya rencana. Sekarang menjadi peta **as-built**: file C# di [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx) → file Kotlin di `led-display-poc`, lengkap dengan commit dan tes. Jika dokumen dan kode berbeda, **kode yang benar**.

Path Kotlin relatif terhadap `led-display-poc/app/src/main/kotlin/com/tije/led/poc/`.
Path tes relatif terhadap `led-display-poc/app/src/test/kotlin/com/tije/led/poc/`.

---

## 1. Peta C# → Kotlin

| C# ([rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx) `TJBX/...`) | Kotlin | Step | Commit | Tes |
|---|---|---|---|---|
| `Protocol/Checksum.cs` | `protocol/bx5/Bx5Checksum.kt` | 02 | `27efa13` | `Bx5ChecksumTest` (17) |
| `Protocol/BxMessageHeader.cs` | `protocol/bx5/Bx5MessageHeader.kt` | 01 | `c928a85` | `Bx5MessageHeaderTest` (10) |
| `Protocol/BxMessage.cs` (envelope + escape + wrap) | `protocol/bx5/BxMessage.kt` | 03 | `c4725c9` | `BxMessageTest` (24) |
| `Protocol/FrameBuilder.cs` | `protocol/bx5/FrameBuilder.kt` | 03 | `c4725c9` | `FrameBuilderTest` (11) |
| `Screen/BxUtility.cs` (`ReplaceBytes`, escape) | `protocol/bx5/Bx5ByteUtils.kt` | 01 | `c928a85` | `Bx5ByteUtilsTest` (31) |
| `Commands/Led/*.cs`, `Commands/Ofs/*.cs` | `protocol/bx5/Bx5Commands.kt` | 04 | `f29ef0f` | `Bx5CommandsTest` (26) |
| `Commands/Led/ReturnPingStatus.cs`, `Commands/Ofs/Return*.cs` | `protocol/bx5/Bx5ResponseParser.kt` | 06 | `3992217`, `237f8c1`, `d16c96e` | `Bx5ResponseParserTest` (42) |
| `Screen/BxProgramFile.cs` | `protocol/bx5/Bx5ProgramFile.kt` | 05 | `f51e4b0` | `Bx5ProgramFileTest` (16) |
| `Screen/BxTextCaptionArea.cs` | `protocol/bx5/BxTextCaptionArea.kt` | 05 | `f51e4b0` | via `Bx5ProgramFileTest` |
| `Screen/BxUtility.cs` (`EncodeColorR`) | `protocol/bx5/Bx5ColorEncoder.kt` | 05 | `f51e4b0` | `Bx5ColorEncoderTest` |
| (render teks GDI+) | `protocol/bx5/Bx5BitmapRenderer.kt` | 05 | `f51e4b0` | tidak ada (butuh Android `Bitmap`) |
| `Screen/BxScreen.cs` (alur kirim) | `domain/adapter/Bx5Adapter.kt` | 01–06 | banyak | tidak ada (butuh serial) |
| — | `protocol/bx5/Bx5FrameBuilder.kt` (pembungkus tipis atas `BxMessage`) | 03 | `c4725c9` | `Bx5FrameBuilderTest` (15) |

### Selisih dari draf lama

Draf awal 07 merencanakan file yang **tidak jadi dibuat**:

| Draf lama | Kenyataan |
|---|---|
| `BxEscape.kt` (baru) | Tidak ada. Escape 4 pola ada di `Bx5ByteUtils.kt` (`escape`/`unescape`), dipakai `BxMessage.escape`/`unescape` |
| `BxFrameBuilder.kt` (baru) | Dinamai `FrameBuilder.kt` (tanpa prefiks Bx5) |
| `BxTextCaptionArea.kt` | Dibuat sesuai rencana |

---

## 2. File yang tidak berubah

| File | Alasan |
|---|---|
| `domain/adapter/LEDAdapter.kt` | Interface |
| `domain/adapter/SimpleTextAdapter.kt` | Protokol simple text 2400 baud |
| `domain/model/*` | Model data |
| `protocol/simpletext/SimpleTextFrameBuilder.kt` | Bukan BX-5 |
| `serial/BidirectionalSerialController.kt` | Abstraksi serial |
| `viewmodel/*`, `ui/**`, `MainActivity.kt`, `App.kt` | UI dan state |

## 3. File di luar rencana awal yang ikut berubah

| File | Perubahan | Commit |
|---|---|---|
| `serial/SerialPortManager.kt` | Idle 200 ms (`RX_IDLE_MS`) hanya berlaku setelah `hasFrameStart` (dua `A5`). Byte noise sebelum preamble tidak memutus tunggu. Log RX sampai 1200 byte | `d16c96e` |
| `app/build.gradle.kts` | `testOptions { unitTests.isReturnDefaultValues = true }` untuk stub `android.util.Log` | step 06 |
| `domain/model/Bx5ScreenConfig.kt` | Default `controllerAddress = 3`. Device `55 02` default di `Bx5MessageHeader` (`DEVICE_TYPE_BX_U2`) | `237f8c1` |

Draf lama menulis "SerialPortManager: timeout → 2000 ms, DTR/RTS → true". Tidak dikerjakan dan tidak dibutuhkan: Ping dan SendText jalan tanpa itu. `SerialPortManager.sendAndReceive` default 15000 ms; adapter memakai `commandTimeoutMs` atau 2000 ms untuk ping/diagnostik. Tidak ada kode DTR/RTS di repo; bila perlu, itu di lapisan `BidirectionalSerialController`.

---

## 4. Nilai yang berbeda dari draf lama

Draf 5b menulis nilai default header yang salah (DstAddr `0x0001`, SrcAddr `0x8000`, DeviceType `0x0054`, PhyType `1`, MsgSeq `0`, FrameLenMax `4`, Random `0`). Nilai di kode (`Bx5MessageHeader.kt`), sesuai C# dan terbukti di panel:

| Field | Ukuran | Nilai kode |
|---|---|---|
| `dstAddr` | 2 B LE | alamat panel (`withAddress`), default broadcast `FE FF` |
| `srcAddr` | 2 B | `00 00` |
| `protocolVer` | 1 B | `5` |
| `protocolType` | 1 B | `0` |
| `deviceType` | 2 B | `55 02` (BX-5U1). `52 05` = BX-5R5 membuat Ping diam |
| `phyType` | 1 B | `0` (RS232) |
| `frmRsved1` | 1 B | `0` |
| `msgSeq` | 2 B LE | `10` tetap |
| `frmRsved2` | 1 B | `0` |
| `frameLenMax` | 1 B | `400 & 0xFF` = `0x90` |
| `encryptionType` | 1 B | `150` = `0x96` (tanpa enkripsi) |
| `randomNumber` | 1 B | acak 1–127 |
| `secret` | 6 B | nol |

Total 22 byte. Envelope menambah BodyLen (2) + CRC-16/ARC body (2) + XOR (1) = header 27 byte.

---

## 5. Perubahan per file (as-built)

### 5a. `Bx5Checksum.kt`
- CRC-16/ARC (init 0, tabel desimal seperti C#), `crc16Bytes` 2 B LE.
- CRC-32 (init 0, tanpa XorOut), `crc32Bytes`.
- `xorChecksum`. `verifyCrc` (MODBUS) dihapus.
- Pengingat: CRC-32 tanpa XorOut membuat `CRC(data + CRC(data)) = 0`. CRC SWF **bukan** `crc32` atas seluruh file.

### 5b. `Bx5MessageHeader.kt`
Lihat tabel di bagian 4. `deserialize()` dihapus; respons dibaca `Bx5ResponseParser` dengan offset tetap.

### 5c. `BxMessage.kt` + `Bx5FrameBuilder.kt`
```
BxMessage(header, body).serialize()  → header(27) + body
BxMessage.escape(serialized)         → [A5×8] + escape4(payload) + [5A 5A]
Bx5FrameBuilder.buildFrame(body)     → delegasi ke dua langkah di atas
```
Escape (urutan penting): `5B→5B 01`, `5A→5B 02`, `A6→A6 01`, `A5→A6 02`. Unescape urutan kebalikan.

### 5d. `Bx5Commands.kt`
- Grup: LED `0xA2`, OFS `0xA1`.
- Ping `A2:00`, ProgramLock `A2:0E`, SwitchScreen `A2:05`.
- FileDelete `A1:01`, StartWriteFile `A1:02`, WriteFileBlock `A1:03`, StartReadDir `A1:06`, ReadDirBlock `A1:07`, StartFileTransf `A1:08`, EndFileTransf `A1:09`, GetMemVolume `A1:12`.
- Body OFS dibangun dengan `FrameBuilder`. Detail layout di [04-commands.md](04-commands.md).

### 5e. `Bx5ResponseParser.kt`
- `stripWrapper` → `unescape` → `isCompleteFrame` (BodyLen di offset 22–23) → `parseResponse`.
- Body prefix 9 byte, data mulai di offset **36** (27 + 9).
- NACK = bit0 status (byte 3). Kode error = LE di byte 5–6 (`ErrorType.fromCode`), jangan baca dari byte status.
- Dispatch berdasarkan `CmdGroup` + `Cmd & 0x7F`: Ping, MemVolume, DirSize, DirBlock, Ack, AckWithData.
- `hasFrameStart()` dipakai `SerialPortManager`.

### 5f. `Bx5ProgramFile.kt`, `BxTextCaptionArea.kt`, `Bx5ColorEncoder.kt`, `Bx5BitmapRenderer.kt`
- Header 23 byte, nama file `P000`, area 12 byte, page = PageLen 4 + header 13 + bitmap, CRC-32 4 byte di ekor.
- Bit 1 jika R dan G < 127; RG interleaved; latar hitam, teks berwarna, tanpa anti-alias.
- Layout lengkap: [05-program-file.md](05-program-file.md). **Jangan** ubah agar mengikuti draf lama.
- Belum identik dengan TJBX: font (Tahoma GDI+ vs font default Android).

### 5g. `Bx5Adapter.kt` — alur `transferProgramFile`

| Langkah | Command | Catatan |
|---|---|---|
| 1 | SFT `A1:08` | tanpa data (5 B body) |
| 2 | SRD `A1:06` | `fileType=0`, `dirSize=5` |
| 3 | RDB `A1:07` | loop sampai `lastBlock`, maks `MAX_DIR_BLOCKS = 32`. Timeout = batal, NACK = peringatan |
| 4 | GMV `A1:12` | cek `availableBytes ≥ fileLen`. Timeout = batal, NACK = peringatan, lanjut |
| 5 | SWF `A1:02` | `fileName` 4 B, `fileType=0`, `fileLen`, `overwrite=1`, CRC = **4 byte terakhir file** |
| 6 | WFB `A1:03` | blok **512** B (`fileBlockSize`), `lastBlockFlag=1` di blok terakhir |
| 7 | EFT `A1:09` | |

Tambahan: `ProgramLock` unlock saat `connect()`, lock saat `disconnect()` / setelah kirim. Blok 512 sudah terbukti diterima panel; C# memakai 1024, jangan disamakan.

---

## 6. Urutan implementasi (realisasi)

```
Phase 1 — Frame Foundation   ✅ 1a–1g, Ping hardware lulus (09:57)
  Bx5Checksum → Bx5MessageHeader → Bx5ByteUtils → BxMessage/FrameBuilder
  → Bx5Commands → Bx5ResponseParser

Phase 2 — Write Program      ✅ SendText berjalan di panel (11:13)
  Bx5ColorEncoder → Bx5BitmapRenderer → BxTextCaptionArea → Bx5ProgramFile
  → Bx5Adapter.transferProgramFile

Phase 3 — Polish             ⬜ 3c Config support, uji ProgramLock/SwitchScreen di panel
```

---

## 7. Checklist verifikasi dokumen ini

- [x] Setiap file Kotlin di tabel bagian 1 ada di repo.
- [x] Tidak ada file yang disebut di dokumen tetapi tidak ada (`BxEscape.kt`, `BxFrameBuilder.kt` dicatat sebagai tidak dibuat).
- [x] Nilai header, grup/ID command, offset parser, dan alur adapter dicocokkan dengan kode.
- [x] Jumlah tes sama dengan laporan JUnit (lihat [08-test-plan.md](08-test-plan.md)).

---

*Selanjutnya: [08-test-plan.md](08-test-plan.md)*
