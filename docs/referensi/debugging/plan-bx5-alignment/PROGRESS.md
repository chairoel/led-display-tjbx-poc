# Progress Implementasi BX-5 Protocol Alignment

**Terakhir diupdate**: 14 Desember 2026, 11:13 WIB  
**Build status**: ✅ 199 unit test pass, 0 gagal (`./gradlew :app:testDebugUnitTest`, 14 Des 2026 14:2x)  
**Hardware**: ✅ Ping BX-5U1 addr=3 (09:57). SendText **berjalan** (konfirmasi 11:13). Kegagalan WFB 10:58 sudah lewat; lihat catatan di bawah  
**Referensi plan**: [00-overview.md](00-overview.md)

---

## Status per Step

| Step | File Plan | Status | Tanggal | Catatan |
|------|-----------|--------|---------|---------|
| 1b | [01-frame-dan-header.md](01-frame-dan-header.md) | ✅ **SELESAI** | 14 Des 2026 | Header 22B, escape 4 pola, wrapping 8×A5+5A5A, envelope |
| 1a | [02-checksum.md](02-checksum.md) | ✅ **SELESAI** | 14 Des 2026 | CRC-16/ARC (init=0), CRC-32, XOR, verifyCrc dihapus |
| 1c | [03-message-envelope.md](03-message-envelope.md) | ✅ **SELESAI** | 14 Des 2026 | BxMessage.kt + FrameBuilder.kt baru, Bx5FrameBuilder refactored to delegate |
| 1f | [04-commands.md](04-commands.md) | ✅ **SELESAI** | 14 Des 2026 | CmdGroup 0xA1/0xA2, semua Cmd ID fix, API + adapter updated |
| 1g | header target panel | ✅ **SELESAI** | 14 Des 2026 | Ping diam: addr `01 00` + device `52 05`. Default sekarang addr **3** + device **`55 02`** (BX-5U1 / `VQI=`) |
| 2b | [05-program-file.md](05-program-file.md) | ✅ **SELESAI** | 14 Des 2026 | Kode berjalan. Plan 05 sudah disamakan dengan kode, bukan sebaliknya |
| 2c | [06-response-parser.md](06-response-parser.md) | ✅ **SELESAI** | 14 Des 2026 | Status 2 byte (`bit0` NACK, `bit1` online), error 2 byte LE di offset 5. Koreksi 11:10, lihat bagian SendText |
| 2d | WriteProgram di panel | ✅ **SELESAI** | 14 Des 2026 | Berjalan di panel (11:13). Blok tetap 512. CRC SWF = 4 byte terakhir file |
| — | [07-file-mapping.md](07-file-mapping.md) | ✅ **SELESAI** | 14 Des 2026 | Disinkronkan dengan kode (as-built). `BxEscape.kt`/`BxFrameBuilder.kt` tidak dibuat; nilai header dikoreksi; alur adapter 7 langkah |
| — | [08-test-plan.md](08-test-plan.md) | ✅ **SELESAI** | 14 Des 2026 | Disinkronkan dengan kode + hasil hardware. 199 unit test pass. Tambah `PingGoldenFrameTest` (frame Ping hardware 09:57). Celah terbuka di bagian 6 dokumen |

---

## Detail Step yang Sudah Selesai

### ✅ Step 01 — Frame & Header (`01-frame-dan-header.md`)

**File yang diubah** (5 source + 3 test):

#### 1. `Bx5MessageHeader.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5MessageHeader.kt`

Perubahan dari 15 byte → 22 byte:

| Field | Sebelum | Sesudah |
|-------|---------|---------|
| `dstAddr` | `Byte` (1B, default 0x01) | `ByteArray` (2B LE, default 0xFE 0xFF) |
| `srcAddr` | `Byte` (1B, 0xFE) | `ByteArray` (2B LE, selalu 0x00 0x00) |
| `protocolVer` | `Byte` = 0x02 | `Int` = 5 (0x05) |
| `msgSeq` | `Int` auto-increment | `Int` = 10 (fixed) |
| `frameLenMax` | `Int` 1024, serialize 2 byte | `Int` 400, serialize **1 byte** (& 0xFF → 0x90) |
| `encryptionType` | `Byte` 0x00 | `Int` 150 (0x96 = NO encryption) |
| `randomNumber` | `Byte` 0x00 | `Int` random 1-128 |
| `secret` | `ByteArray()` (empty) | `ByteArray(6)` (6 byte nol) |

API baru:
- `Bx5MessageHeader.HEADER_SIZE` = 22 (menggantikan `BASE_HEADER_SIZE` = 15)
- `Bx5MessageHeader.withAddress(controllerAddress: Int, deviceType: ByteArray)` — factory method
- `deserialize()` **DIHAPUS** (akan ditulis ulang di step 06)
- Konstanta lama dihapus: `PROTOCOL_5G`, `PROTOCOL_3G`, `PROTOCOL_4G`, `ENCRYPTION_DEFAULT`, `ENCRYPTION_CUSTOM`

#### 2. `Bx5ByteUtils.kt` — 🟡 MAJOR EDIT

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ByteUtils.kt`

Escape/unescape dari 2 pola → 4 pola menggunakan `replaceBytes()`:

```
Escape (urutan KRITIS):
  1. 0x5B → 5B 01
  2. 0x5A → 5B 02
  3. 0xA6 → A6 01
  4. 0xA5 → A6 02

Unescape (urutan KEBALIKAN):
  1. A6 02 → 0xA5
  2. A6 01 → 0xA6
  3. 5B 02 → 0x5A
  4. 5B 01 → 0x5B
```

Fungsi baru ditambahkan:
- `replaceBytes(data, find, replacement)` — internal, port dari `BxUtility.ReplaceBytes`
- `xorChecksum(data)` — XOR semua byte, digunakan oleh envelope

#### 3. `Bx5FrameBuilder.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5FrameBuilder.kt`

Frame assembly sekarang:
```
1. Header = baseHeader.serialize()          → 22 bytes
2. BodyLen = commandBody.size               → 2 bytes LE
3. BodyCrc = Bx5Checksum.crc16Bytes(body)   → 2 bytes LE
4. XOR = xorChecksum(header + bodyLen + crc) → 1 byte
5. Payload = header + bodyLen + crc + xor + body
6. Escaped = Bx5ByteUtils.escape(payload)   → 4 pola
7. Frame = [A5×8] + escaped + [5A 5A]
```

Perubahan lain:
- `msgSeq` auto-increment **dihapus** — fixed 10 dari header
- `resetSequence()` → no-op (kept for API compat)
- `currentSequence()` → returns `baseHeader.msgSeq` (always 10)
- `createDefault(controllerAddress)` → pakai `Bx5MessageHeader.withAddress()`

#### 4. `Bx5ResponseParser.kt` — 🟡 PARTIAL EDIT

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ResponseParser.kt`

Perubahan:
- `stripWrapper()` — sekarang handle kedua format:
  - New: strip semua leading A5 (preamble) + trailing 5A5A (trailer)
  - Old: strip SOF(A5) + DataLen(2B) jika hanya 1 A5 di depan
- `isCompleteFrame()` — sekarang baca `BodyLen` di offset 22-23 untuk cek completeness (bukan CRC trailing)
- `MIN_RESPONSE_SIZE` = 28 (22 header + 5 envelope + 1 min body)
- `RESPONSE_BODY_OFFSET` = 27 (22 header + 5 envelope overhead)
- Dependency ke `Bx5MessageHeader.deserialize()` **dihapus**
- `parseResponse()` — masih parsing body setelah offset 27, **belum fully ported ke step 06**

**⚠️ KNOWN ISSUE**: Response parser masih menggunakan heuristic sederhana untuk detect response type. Full rewrite ada di step 06.

#### 5. `Bx5Adapter.kt` — 🟡 EDIT

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt`

Perubahan:
- `connect()` — header dibuat via `Bx5MessageHeader.withAddress(controllerAddress, deviceType)` 
- `diagnosticBaudRateSweep()` — pakai `Bx5FrameBuilder.createDefault()` (tidak lagi manual frame build)
- `diagnosticPing()` — TestConfig disederhanakan: hanya test alamat berbeda (wrap mode dihapus, semua pakai format benar)
- `exchange()` — log `seq` tanpa `-1` (tidak ada auto-increment lagi)
- Import `Bx5Checksum` dihapus (tidak dipakai langsung lagi)

#### 6. Test Files — REWRITE

| Test File | Jumlah Test | Status |
|-----------|------------|--------|
| `Bx5MessageHeaderTest.kt` | 9 test | ✅ All pass |
| `Bx5ByteUtilsTest.kt` | 22 test | ✅ All pass |
| `Bx5FrameBuilderTest.kt` | 15 test | ✅ All pass |
| `Bx5ChecksumTest.kt` | 17 test | ✅ Rewritten for ARC+CRC32+XOR, all pass |
| `Bx5CommandsTest.kt` | 26 test | ✅ Rewritten for 0xA1/0xA2 + new API signatures, all pass |
| `BxMessageTest.kt` | 22 test | ✅ New (step 03), all pass |
| `FrameBuilderTest.kt` | 11 test | ✅ New (step 03), all pass |
| `Bx5ResponseParserTest.kt` | 38 test | ✅ New (step 06), skip 36B, Ping/MemVol/Dir/NACK/ErrorType/stripWrapper |

---

### ✅ Step 02 — Checksum (`02-checksum.md`)

**File yang diubah** (1 source + 1 test):

#### 1. `Bx5Checksum.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5Checksum.kt`

Perubahan:

| Item | Sebelum | Sesudah |
|------|---------|---------|
| CRC-16 initial | `0xFFFF` (MODBUS) | `0` (ARC) |
| CRC-16 test vector | "123456789" → 0x4B37 | "123456789" → 0xBB3D |
| CRC-16 table format | Hex (0xC0C1) | Decimal (49345) — match C# source |
| CRC-32 | ❌ Tidak ada | ✅ `crc32()` + `crc32Bytes()` + tabel 256 entries |
| XOR | ❌ Tidak ada | ✅ `xorChecksum()` (duplikat dari Bx5ByteUtils) |
| `verifyCrc()` | Ada (CRC-MODBUS trailing) | **DIHAPUS** — tidak valid lagi |
| KDoc | CRC-16/MODBUS | CRC-16/ARC + CRC-32 + XOR |

**DAMPAK**: `Bx5FrameBuilder.buildFrame()` memanggil `Bx5Checksum.crc16Bytes(commandBody)` — sekarang menghasilkan CRC-16/ARC yang benar. Frame yang dikirim ke panel akan memiliki CRC yang diterima.

#### 2. `Bx5ChecksumTest.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/test/kotlin/com/tije/led/poc/protocol/bx5/Bx5ChecksumTest.kt`

Dari 7 test → 17 test:
- 7 test CRC-16/ARC (termasuk anti-regression test NOT MODBUS)
- 5 test CRC-32 (empty, deterministic, bytes LE, single byte zero/nonzero)
- 5 test XOR (empty, single, identical, multi-byte, cross-check Bx5ByteUtils)

---

### ✅ Step 03 — Message Envelope (`03-message-envelope.md`)

**File baru** (2 source + 2 test):

#### 1. `FrameBuilder.kt` — 🆕 BARU

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/FrameBuilder.kt`

Port dari [`FrameBuilder.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/FrameBuilder.cs). Buffer builder utility:
- `appendByte(b)` — tambah 1 byte
- `appendBytes(bytes)` — tambah byte array
- `appendInt(value, size)` — tambah integer LE (1/2/4 byte)
- `appendString(str, length)` — tambah string fixed-length, zero-padded

#### 2. `BxMessage.kt` — 🆕 BARU

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/BxMessage.kt`

Port dari [`BxMessage.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/BxMessage.cs). Envelope wrapper:

| Member | Fungsi |
|--------|--------|
| `header: ByteArray` | Build 27-byte header: MsgHeader(22) + BodyLen(2 LE) + CRC16(body)(2 LE) + XOR(1) |
| `serialize()` | Header(27) + Body(N) — belum di-escape |
| `escape(bytes)` | Static: [A5×8] + escape(payload) + [5A5A] |
| `unescape(bytes)` | Static: reverse of escape — strip preamble+trailer, unescape bytes |
| `ENVELOPE_OVERHEAD` | Const = 5 (BodyLen + CRC + XOR) |
| `FULL_HEADER_SIZE` | Const = 27 (22 + 5) |

**Known limitation**: `unescape()` — jika payload dimulai dengan 0xA5, byte tersebut merge dengan preamble (sama dengan behavior C# source). Tidak masalah di praktek karena serialized message selalu dimulai dengan dstAddr.

#### 3. `Bx5FrameBuilder.kt` — 🟡 REFACTORED

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5FrameBuilder.kt`

`buildFrame()` sekarang delegate ke `BxMessage`:
```
// Sebelum (inline logic):
  headerBytes + bodyLenBytes + bodyCrc + xor + body → escape → wrap

// Sesudah (via BxMessage):
  val message = BxMessage(baseHeader, commandBody)
  val serialized = message.serialize()
  val frame = BxMessage.escape(serialized)
```

API publik **tidak berubah** — `Bx5Adapter` dan kode lain yang menggunakan `Bx5FrameBuilder` tidak perlu dimodifikasi.
Konstanta `PREAMBLE` dan `TRAILER` dihapus dari `Bx5FrameBuilder` (sekarang di `BxMessage`).

#### 4. Test Files — 🆕 BARU

| Test File | Jumlah Test | Status |
|-----------|------------|--------|
| `BxMessageTest.kt` | 22 test | ✅ All pass |
| `FrameBuilderTest.kt` | 11 test | ✅ All pass |
| `Bx5FrameBuilderTest.kt` | 15 test | ✅ Unchanged, still pass (byte-exact compatible) |

Test highlights:
- Header construction: 27 byte, correct BodyLen/CRC/XOR fields
- Serialize: Header(27) + Body(N)
- Escape: preamble, trailer, no raw A5/5A in escaped section
- Unescape roundtrip: simple + special bytes + limitation documented
- **Byte-exact equivalence**: `BxMessage` output == old inline build output

---

### ✅ Step 04 — Commands (`04-commands.md`)

**File yang diubah** (1 source + 1 test + 1 adapter):

#### 1. `Bx5Commands.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5Commands.kt`

Semua command groups, command IDs, dan method bodies diubah per C# reference.

**Command Group Changes**:

| Grup | Sebelum | Sesudah |
|------|---------|---------|
| LED | `0x01` | **`0xA2`** (162) |
| OFS | `0x02` | **`0xA1`** (161) |

**Command ID Changes**:

| Command | Sebelum (Group:Cmd) | Sesudah (Group:Cmd) |
|---------|---------------------|---------------------|
| Ping | `01:00` | **`A2:00`** |
| ProgramLock | `01:01` | **`A2:0E`** |
| SwitchScreen | `01:02` | **`A2:05`** |
| GetMemVolume | `02:00` | **`A1:12`** |
| StartReadDir | `02:01` | **`A1:06`** |
| ReadDirBlock | `02:02` | **`A1:07`** |
| FileDelete | `02:03` | **`A1:01`** |
| StartFileTransf | `02:10` | **`A1:08`** |
| WriteFileBlock | `02:11` | **`A1:03`** |
| EndFileTransf | `02:12` | **`A1:09`** |
| StartWriteFile | `02:13` | **`A1:02`** |

**API Signature Changes**:

| Method | Sebelum | Sesudah |
|--------|---------|---------|
| `buildProgramLock` | `(lockType: ProgramLockType, programName: String, lockDuration: Int)` → data 22B | `(locked: Boolean, programName: String)` → data 10B (Nonvolatile+Locked+Name4B+Duration4B) |
| `buildStartFileTransf` | `(fileName, fileLen, overwrite)` → data 21B | **Tanpa parameter** → data 0B (5 byte total) |
| `buildStartWriteFile` | `(fileName, fileLen)` → data 20B, fileName 16B | `(fileName, fileType, fileLen, overwrite, crc)` → data 14B, fileName 4B + CRC-32 |
| `buildWriteFileBlock` | `(fileOffset, blockData)` | `(fileName, lastBlockFlag, fileOffset, data)` → tambah fileName 4B + lastBlockFlag |
| `buildFileDelete` | `(fileName: String)` → fileName 16B | `(fileNames: List<String>)` → FileNum(2B) + fileNames(4B each) |
| `buildStartReadDir` | `(fileType: FileType)` | `(fileType: Int, dirSize: Int)` → 2 byte data |
| `buildReadDirBlock` | `(blockIndex: Int)` → 4B LE | `(dirOffset: Int)` → 2B LE |

**Dihapus**: `ProgramLockType` enum (diganti `locked: Boolean`)

**Ditambahkan**: Semua OFS commands menggunakan `FrameBuilder` untuk data layout yang complex. `commandName()` lookup diupdate ke byte values baru.

#### 2. `Bx5CommandsTest.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/test/kotlin/com/tije/led/poc/protocol/bx5/Bx5CommandsTest.kt`

Dari 10 test → **26 test**:
- 7 test LED commands (Ping byte-exact, ProgramLock lock/unlock/programName/truncation/duration, SwitchScreen)
- 11 test OFS commands (GMV, SFT, EFT, SRD defaults, RDB offset, SWF 14B data, WFB fileName+lastFlag, FileDelete single/multi)
- 4 test commandName (LED commands, OFS commands, unknown hex, short body)
- 2 anti-regression test (all LED = 0xA2, all OFS = 0xA1)

#### 3. `Bx5Adapter.kt` — 🟡 EDIT

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt`

Perubahan:
- Import `ProgramLockType` **dihapus**, import `Bx5Checksum` ditambahkan
- Import `FileType` dihapus (tidak dipakai langsung lagi)
- `connect()`: `buildProgramLock(ProgramLockType.UNLOCK)` → `buildProgramLock(locked = false)`
- `disconnect()`: `buildProgramLock(ProgramLockType.SAVE_NO_POWER)` → `buildProgramLock(locked = true)`
- `transferProgramFile()`:
  - Step 1 SFT: `buildStartFileTransf(fileName, fileLen, overwrite=true)` → `buildStartFileTransf()` (tanpa data)
  - Step 2 SRD: `buildStartReadDir(FileType.PROGRAM)` → `buildStartReadDir()` (defaults: fileType=0, dirSize=5)
  - Step 4 SWF: `buildStartWriteFile(fileName, fileLen)` → `buildStartWriteFile(...)`. CRC awalnya `crc32Bytes(seluruh file)` — **salah**, hasilnya selalu 0. Sejak `d16c96e` CRC = 4 byte terakhir file (`BxProgramFile.CRC`)
  - Step 5 WFB: `buildWriteFileBlock(offset, blockData)` → `buildWriteFileBlock(fileName, lastBlockFlag, offset, blockData)`

---

## Hasil tes hardware — 14 Des 2026, 09:57 WIB

Ping ke panel uji **berhasil**. Sebelum perbaikan alamat/device type, respons 0 byte. Setelah addr `03 00` dan device type `55 02`, controller membalas.

TX (42 byte):

```text
A5 A5 A5 A5 A5 A5 A5 A5 03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 1B 00 00 00 00 00 00 05 00 1E 78 25 01 A2 00 00 00 5A 5A
```

RX: 78 byte dalam 89 ms, dua chunk (66 lalu 12). `isCompleteFrame=true`.

UI menampilkan `Ping 12337×12339 fw=0.0.0.31`. Itu parser, bukan data panel. `ReturnPingStatus.Deserialize` di C# meng-skip **36 byte** lalu membaca ControllerType(2) + Firmware ASCII(8) + ScreenParaStatus(1) + Address(2) + Baudrate(1) + Width(2) + Height(2). Android masih skip 27 byte dan memakai layout lama, jadi potongan ASCII firmware `16110305` terbaca sebagai lebar/tinggi.

Isi yang benar, dari byte yang sama:

| Field | Byte | Nilai |
|---|---|---|
| ControllerType | `55 02` | BX-5U1 |
| Firmware | `31 36 31 31 30 33 30 35` | `16110305` |
| ScreenParaStatus | `01` | ada parameter layar |
| Address | `03 00` | screen 3 |
| Baudrate | `02` | 57600 |
| Width × Height | `40 00` × `10 00` | 64×16 |
| Color | `01` | monokrom |

Preamble respons 9×`A5` (bukan 8). Trailer `5A 5A` belum terlihat utuh di ujung buffer; completeness memakai BodyLen, dan frame tetap lolos.

---

### ✅ Step 06 — Response Parser (`06-response-parser.md`)

**File yang diubah** (1 source + 1 test + 1 adapter + 1 build):

#### 1. `Bx5ResponseParser.kt` — 🔴 REWRITE

**Lokasi**: `led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ResponseParser.kt`

**Root cause bug**: Android skip 27 byte (header saja), C# `Deserialize` skip **36 byte** (27 header + 9 body prefix). Firmware ASCII `16110305` terbaca sebagai width/height → `12337×12339`.

**Body prefix 9 byte** (body[0..8]), dikoreksi dari balasan WFB 10:58:

```
byte 0:   Flag
byte 1:   CmdGroup (echo; NACK umum memakai 0xA0, bukan group permintaan)
byte 2:   Cmd (echo, sering | 0x80; NACK umum = 0x01)
byte 3-4: Status LE. bit0 = NACK, bit1 = online. 0x0002 = ACK online, 0x0003 = NACK online
byte 5-6: Error LE (Response.ErrorTypes). 0 = tidak ada error
byte 7-8: DataLen LE
```

Catatan lama yang salah: byte 3 bukan kode error. Status `0x03` bukan `BUSY`; `BUSY` adalah error `3` di byte 5–6. Contoh NACK WFB: `00 A0 01 03 00 08 00 00 00` → error 8 `FILE_DOWNLOAD`.

Perubahan utama:

| Item | Sebelum | Sesudah |
|------|---------|---------|
| Data offset | 27 (header saja) | **36** (27 header + 9 body prefix) |
| NACK detection | `body[0] == 0x01` (false positive/negative) | bit0 status (byte 3). Kode error = LE di byte 5–6, bukan byte 3 |
| Response dispatch | Size heuristic (`payload.size >= 16`) | **CmdGroup + Cmd** dari prefix |
| Ping: ControllerType | 1 byte | **2 byte LE** (match `ReturnPingStatus.cs`) |
| Ping: Firmware | 4 byte → joinToString(".") | **8 byte ASCII** (match `ReturnPingStatus.cs`) |
| Ping: Address | 1 byte | **2 byte LE** (match `ReturnPingStatus.cs`) |
| Ping: Baudrate | 4 byte LE int | **1 byte** (match `ReturnPingStatus.cs`) |
| MemVolume | Offset dari size heuristic | CmdGroup 0xA1, Cmd 0x12, TotalMem(4B)+AvailMem(4B) |
| DirSize | ❌ Tidak ada | ✅ `ParsedResponse.DirSize(dirNum)` |
| DirBlock | Hanya fileNames + hasMore | ✅ Full: lastBlock, dirOffset, `List<DirFileInfo>` |
| Envelope verify | ❌ Tidak ada | ✅ CRC-16 body + XOR header (log-only) |

**Dispatch logic**:
```
CmdGroup 0xA2, Cmd 0x00 → PingStatus
CmdGroup 0xA1, Cmd 0x12 → MemVolume
CmdGroup 0xA1, Cmd 0x06 → DirSize
CmdGroup 0xA1, Cmd 0x07 → DirBlock
No data → Ack
Else → AckWithData
```

#### 2. `ErrorType` enum — 🔴 REWRITE

Semua error codes digeser +1 untuk match C# `Response.ErrorTypes`:

| Error | Sebelum (byte) | Sesudah (code) | C# |
|-------|----------------|----------------|----|
| OUT_OF_GROUP | 0x00 | **1** | 1 |
| NO_CMD | 0x01 | **2** | 2 |
| BUSY | 0x02 | **3** | 3 |
| FILE_NOT_EXIST | 0x05 | **6** | 6 |
| ... | ... | ... | ... |
| RTC | ❌ | **24** | 24 |

API: `fromByte(Byte)` → deprecated, `fromCode(Int)` baru.

#### 3. `ParsedResponse` sealed class — 🟡 EXTENDED

Tipe baru ditambahkan:
- `DirSize(dirNum: Int)` — dari `ReturnDirSize.cs`
- `DirBlock` — extended: `lastBlock`, `dirOffset`, `List<DirFileInfo>`
  - Backward-compat properties: `fileNames`, `hasMore`
- `DirFileInfo` data class: fileName, fileType, fileLen, crc

#### 4. `Bx5Adapter.kt` — 🟡 MINOR EDIT

- `describe()`: tambah branch `is ParsedResponse.DirSize`
- `sendCommand()`: tambah `DirSize` ke success branch

#### 5. `build.gradle.kts` — 🟡 MINOR EDIT

- Tambah `testOptions { unitTests.isReturnDefaultValues = true }` untuk `android.util.Log` stub di JVM tests.

#### 6. `Bx5ResponseParserTest.kt` — 🆕 BARU

**Lokasi**: `led-display-poc/app/src/test/kotlin/com/tije/led/poc/protocol/bx5/Bx5ResponseParserTest.kt`

38 tests:
- 10 test Ping (ControllerType 2B, firmware 8B ASCII, address 2B, baudrate 1B, dimensions, anti-regression)
- 3 test MemVolume (normal, short data error)
- 2 test DirSize
- 2 test DirBlock (single file, multiple files, backward-compat properties)
- 5 test NACK/Error (errorCode mapping, BUSY, CHECKSUM, unknown, errorCode=0 NOT NACK)
- 2 test ACK (unknown cmd with data, no data)
- 2 test edge cases (too short, tiny body)
- 1 test envelope verification (CRC + XOR correct)
- 5 test ErrorType (codes match C#, fromCode lookup, fromByte compat)
- 4 test stripWrapper (preamble, 9×A5, no trailer, empty)
- 2 test isCompleteFrame (empty, well-formed)

---

### ✅ Step 05 — Program File (`05-program-file.md`)

**Build**: `assembleDebug` OK, 195 unit test pass (17 test baru di `Bx5ProgramFileTest.kt`). **Panel**: berjalan (konfirmasi 11:13).

Draf awal `05-program-file.md` (header 16+16, area `0x14`, teks hitam di latar putih) tidak sama dengan C#. Kode mengikuti `BxProgramFile.cs`, `BxTextCaptionArea.cs`, `BxUtility.cs`, dan plan 05 sudah ditulis ulang agar sama dengan kode itu. Jangan ubah kode supaya mengikuti draf lama.

Format yang berjalan: header **23 byte**, area **12 byte** + page (PageLen 4 + header 13 + bitmap), mono `bit=1` jika R dan G `< 127`, teks berwarna di latar hitam, RG interleaved, `targetX % 8`, CRC-32 di ekor. Detail di [05-program-file.md](05-program-file.md).

**File**:
- `Bx5ProgramFile.kt` — 🔴 REWRITE: `build(name, areas)` + `generateProgramFile()` (API lama dipertahankan). Nama file kini `P000` (4 byte, tanpa `.PRG`). `DISPLAY_MODE_*` dikurangi menjadi `STATIC=1` dan `SCROLL_LEFT=4`, sesuai pemakaian `Program.cs` (TJBX memakai mode 4 untuk teks tunggal). Arti mode belum terverifikasi di firmware. `displayDuration` dihapus (tidak ada di format).
- `BxTextCaptionArea.kt` — 🆕 `create()` (render) dan `fromPages()` (murni, bisa dites di JVM).
- `Bx5ColorEncoder.kt` — 🔴 REWRITE: inti bekerja pada `IntArray` ARGB; `colorType` tidak dikenal kini melempar `IllegalArgumentException`.
- `Bx5BitmapRenderer.kt` — `renderCaptionPages()` baru (latar hitam, tanpa anti-alias, vertikal tengah). Fungsi lama tidak dipakai lagi tapi dibiarkan.
- `Bx5Adapter.kt` — pemanggilan `generateProgramFile` tidak berubah di step ini. CRC `StartWriteFile` (4 byte terakhir file) ada di commit `d16c96e`.

**Belum identik dengan TJBX**: font. TJBX memakai Tahoma (GDI+, ukuran dalam point); Android memakai font default dengan ukuran dalam piksel. Bentuk glyph dan lebar teks bisa berbeda dari TJBX.

---

## Hasil tes SendText — 14 Des 2026, 10:58 WIB

Teks Side `TJ| Menuju Depo`, layar 64×16 mono, font 12, speed 4, addr 3. File `P000` = **333 byte**, 2 page, bitmap 128×16. CRC-32 di ekor file = `B0 D3 70 B4`.

| Langkah | Hasil | Catatan |
|---------|-------|---------|
| SFT `A1 08` | ACK ~37 ms | |
| SRD `A1 06` | ACK, Dir 1 file | |
| RDB `A1 07` | tidak dikirim | Windows mengirimnya; C# mengulang sampai `LastBlockFlag = 1` |
| GMV `A1 12` | ACK | total 1.482.752 B, tersedia 1.478.656 B |
| SWF `A1 02` | ACK ~576 ms | CRC yang dikirim `00 00 00 00` |
| WFB `A1 03` | gagal | frame 386 B. Yang tertangkap 1 byte `DF`, lalu idle 200 ms |
| balasan asli | NACK | datang 10:58:46, ~1,3 dtk setelah TX |

Body NACK (9 byte, `5A` sesudahnya sisa trailer):

```text
00 A0 01  03 00  08 00  00 00
flag grp cmd | status | error | dataLen
```

Status `0x0003` = NACK + online. Error `0x0008` = `FILE_DOWNLOAD`. Aplikasi membacanya sebagai "Response too short: 1 bytes" karena pengumpul respons berhenti di byte sampah `DF`.

**Penyebab CRC nol.** `crc32` dihitung atas seluruh file, padahal 4 byte terakhir sudah CRC-nya sendiri. Polinomial ini tidak punya XorOut, jadi CRC(data + CRC(data)) = 0. C# tidak menghitung ulang: `BxProgramFile.CRC` = `fileBytes` 4 byte terakhir, lalu `startWriteFile.CRC = pf.CRC`.

**Sniffing Windows, 11:00.** Urutan: SFT → SRD → **RDB** → GMV → SWF → WFB → EFT, lalu SFT ke alamat 4. File Windows 188 B (`BC 00`, 1 page) terhadap 333 B Android (2 page). Selisih 145 B = header page 13 B + bitmap 64×16 (128 B). Log RX saat itu terpotong di 48 byte, jadi isi SWF/WFB Windows belum bisa dibandingkan pada sesi itu. Windows juga menunggu balasan WFB sekitar 650 ms. Perbandingan penuh ada di sniff sore: TJBX 464 B, dua area, perintah dan header sama (H5, fisik ✅ 15:21).

---

### Perbaikan di commit `d16c96e` — belum dites di panel

| File | Perubahan |
|------|-----------|
| `Bx5Adapter.kt` | CRC SWF = `fileData` 4 byte terakhir. Setelah SRD, loop RDB sampai `lastBlock`, maks 32; SRD/RDB/GMV timeout membatalkan kiriman, NACK hanya peringatan |
| `SerialPortManager.kt` | Idle 200 ms baru berlaku setelah dua `A5` berturut-turut. Sebelum itu (misalnya hanya `DF`) tetap ditunggu sampai timeout 3000 ms. Log RX sampai 1200 byte |
| `Bx5ResponseParser.kt` | `hasFrameStart()`. `stripWrapper` membuang byte sebelum `A5` pertama. Kode NACK dari body offset 5–6 |
| `Bx5ResponseParserTest.kt` | 38 → 42: NACK hardware `FILE_DOWNLOAD`, error tidak diambil dari status, byte `DF` di depan preamble |

Untuk file tes 10:58, ekor SWF yang benar adalah `... 01 B0 D3 70 B4`.

Ukuran blok tetap **512** (C# memakai 1024). File 333 B tetap satu blok, jadi ini bukan penyebab NACK tadi.

---

## Yang BELUM Dikerjakan (Urutan Selanjutnya)

SendText sudah berjalan. Jangan ubah `Bx5ProgramFile`, encoder, ukuran blok 512, atau `fontSize` 14 agar “menyamai” draf plan lama atau `TJBX.txt`.

`07-file-mapping.md` dan `08-test-plan.md` sudah disinkronkan dengan kode dan hasil hardware. Di [10-celah-tersisa.md](10-celah-tersisa.md): RDB/GMV timeout dan `connect()` Connected-palsu sudah diperbaiki di kode (14 Des sore, belum dites di panel). Kartu Screen Config (Phase 3c) sudah bisa diedit di kode (belum dilihat di perangkat). Yang masih terbuka: Baud Rate Sweep dan kartu Screen Config belum di-commit.

Sudah ditutup: sniff SWF/WFB (H5, 15:21), file multi-blok (H4, 15:05), font tetap 14 px (16:22), filter BTID screen 3 (16:20), blok tulis tetap 512. Simple Text dikeluarkan dari lingkup (15:01). ProgramLock dan SwitchScreen lulus di panel (14:50–15:01).

---

Rencana dan hasil tes hardware untuk celah yang belum teruji: [09-hardware-test-belum-teruji.md](09-hardware-test-belum-teruji.md). Dijalankan 14 Des 14:36–14:46 lewat adb (port **`ttysWK2`**, bukan WK4):

| Tes | Hasil protokol | Sisa |
|---|---|---|
| H1 baseline 333 B | ✅ | lihat teks di panel |
| H2 SwitchScreen | ✅ ACK, Ping `on=0`/`on=1`; fisik: padam saat OFF, menyala saat ON, teks sama seperti sebelum OFF (pengguna, 14:58/15:01) | — |
| H3a ProgramLock | ✅ unlock + lock ACK | — |
| H3b persistensi flash | ✅ `PERSIST TEST` bertahan setelah DISCONNECT + cabut daya (pengguna, 14:50) | — |
| H3c kontrol negatif | ✅ `NO SAVE` bertahan setelah cabut daya tanpa lock (pengguna, 14:53). Flash tersimpan sejak EFT; lock tidak menentukan | — |
| H4 multi-blok | ✅ 623 B (2 blok), 1348 B (3 blok), flag/offset/CRC cocok di hex. **Fisik ✅:** teks 1348 B tampil lengkap di panel (pengguna, 15:05) | — |
| H5 sniff Windows | ✅ perintah/header identik; beda di `P000` 2 area (464 B). Android kini mengirim area statis + berjalan. Fisik ✅ (pengguna, 15:21) | lihat 09 |
| H6 Simple Text | ➖ dikeluarkan dari lingkup (fokus BX-5, keputusan pengguna 15:01) | — |

Temuan baru: `connect()` melaporkan "Connected" walau ProgramLock dan Ping timeout (terlihat di WK4); belum diperbaiki.

---

## Status file protokol

| File | Status | Catatan |
|------|--------|---------|
| `BxMessage.kt` | ✅ Envelope wrapper | Baru di step 03 |
| `FrameBuilder.kt` | ✅ Buffer builder utility | Baru di step 03 |
| `Bx5Checksum.kt` | ✅ CRC-16/ARC + CRC-32 + XOR | Fixed di step 02 |
| `Bx5Commands.kt` | ✅ CmdGroup 0xA1/0xA2, semua Cmd ID fix | Rewritten di step 04 |
| `Bx5ResponseParser.kt` | ✅ Skip 36B; NACK dari error LE | Step 06, dikoreksi di `d16c96e` |
| `Bx5ProgramFile.kt` | ✅ Format C# asli | Rewritten di step 05 |
| `Bx5BitmapRenderer.kt` | ✅ `renderCaptionPages()` | Step 05 |
| `Bx5ColorEncoder.kt` | ✅ Inverted + interleaved RG | Rewritten di step 05 |
| `SerialPortManager.kt` | ✅ Idle timeout setelah preamble | `d16c96e` |
| `BidirectionalSerialController.kt` | ✅ Tidak perlu diubah | Keep as-is |

---

## Milestone Tracking

```
Phase 1 — Frame Foundation
  ├── 1a. CRC-16/ARC (initial=0)                ✅ SELESAI → Bx5Checksum.kt
  ├── 1b. Header 22 byte                         ✅ SELESAI → Bx5MessageHeader.kt
  ├── 1c. Envelope BodyLen+CRC16+XOR             ✅ SELESAI → BxMessage.kt + FrameBuilder.kt + Bx5FrameBuilder refactored
  ├── 1d. Escape 4 pola                          ✅ SELESAI → Bx5ByteUtils.kt
  ├── 1e. Wrapping 8×A5 + 5A5A                   ✅ SELESAI → Bx5FrameBuilder.kt
  └── 1f. Commands 0xA1/0xA2                     ✅ SELESAI → Bx5Commands.kt + Bx5Adapter.kt
  
  🧪 TEST: Ping → 78 byte dalam 89 ms            ✅ LULUS (09:57, addr=3, device 55 02)
       Parser fix: skip 36 byte                  ✅ SELESAI (step 06)
       Expect: firmware 16110305, 64×16          ✅ 42 unit test parser pass

Phase 2 — Write Program
  ├── 2a. OFS commands 0xA1                      ✅ SELESAI (step 04)
  ├── 2b. Program File page-based                ✅ SELESAI (step 05, 17 test)
  ├── 2c. Response Parser full                   ✅ SELESAI (step 06, 42 test)
  └── 2d. WriteProgram flow                      ✅ berjalan di panel (11:13)
          CRC SWF = 4 byte terakhir file         ✅ (d16c96e)
          ukuran blok 512                        ✅ biarkan; panel menerima
  
  🧪 TEST: SendText → teks di panel              ✅ berjalan (konfirmasi 11:13)

Phase 3 — Polish
  ├── 3a. BxTextCaptionArea                      ✅ SELESAI (step 05)
  ├── 3b. Bitmap encoding                        ✅ SELESAI (step 05)
  └── 3c. Config support                         ⬜ BELUM
```

---

## Instruksi untuk AI Agent Selanjutnya

1. **Baca file ini dulu** sebelum mulai mengerjakan apapun.
2. **Jangan ubah file yang sudah ✅** kecuali memang diperlukan oleh step selanjutnya.
3. **Kode program file sudah benar dan berjalan.** Penyesuaian dokumen ada di `05-program-file.md`. Jangan ubah `Bx5ProgramFile`, `Bx5ColorEncoder`, `BxTextCaptionArea`, atau blok 512. Jangan kembalikan pembacaan NACK ke byte status: error ada di body offset 5–6. CRC `StartWriteFile` = 4 byte terakhir file.
4. **Prinsip**: Port apa adanya dari C# [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx). Byte-exact. Satu perubahan, satu test.
5. **Referensi utama**: [`TJBX/Protocol/`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Protocol) dan [`TJBX/Screen/`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Screen).
6. **Setelah selesai**: Update file `PROGRESS.md` ini dengan status terbaru.

---

## Catatan Teknis

### Bagaimana frame dibangun sekarang (setelah step 03):

```
Input: commandBody (dari Bx5Commands, misal buildPing() → 5 byte)

→ Bx5FrameBuilder.buildFrame(commandBody):
  message = BxMessage(baseHeader, commandBody)
  
  → BxMessage.header (27 byte):
    fb.appendBytes(msgHeader.serialize())         // 22 byte
    fb.appendInt(body.size, 2)                    // BodyLength, 2 byte LE
    fb.appendBytes(Bx5Checksum.crc16Bytes(body))  // CRC-16/ARC atas body ← ✅
    fb.appendByte(Bx5Checksum.xorChecksum(fb))    // XOR atas 26 byte
  
  → BxMessage.serialize():
    header(27) + body(N)
  
  → BxMessage.escape(serialized):
    escaped = Bx5ByteUtils.escape(payload)        // 4 pola
    frame = [A5×8] + escaped + [5A 5A]            // final frame

Contoh Ping (addr=3, deviceType=55 02, randomNumber=42):
  Header: 03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 2A 00 00 00 00 00 00
  Body:   01 A2 00 00 00     ← CmdGroup 0xA2 ✅ (fixed step 04)
  CRC:    1E 78              ← CRC-16/ARC atas body Ping (tidak berubah oleh addr/deviceType)
```

### Bagaimana response di-parse sekarang (setelah koreksi 11:10, commit `d16c96e`):

```
Input: raw bytes dari serial

→ SerialPortManager.collectResponse:
  idle 200 ms HANYA setelah hasFrameStart (dua A5 berturut-turut).
  Byte sampah sebelum preamble (contoh DF) tidak mengakhiri tunggu.

→ Bx5ResponseParser.stripWrapper(data):
  buang byte sebelum A5 pertama
  if preambleLen >= 2: strip semua A5 di depan + 5A5A di belakang (new format)
  if preambleLen == 1: strip A5 + 2B DataLen (old format)

→ Bx5ByteUtils.unescape(stripped):
  4 pola dalam urutan kebalikan

→ Bx5ResponseParser.isCompleteFrame(data):
  strip + unescape → baca BodyLen di offset 22-23 → cek size >= 27 + bodyLen

→ Bx5ResponseParser.parseResponse(unescaped):
  1. verifyEnvelope: CRC-16 body + XOR header (log-only)
  2. Extract body dari offset 27
  3. Parse body prefix 9 byte:
     body[0]   = Flag
     body[1]   = CmdGroup (echo; NACK umum = 0xA0)
     body[2]   = Cmd (echo, sering | 0x80; NACK umum = 0x01)
     body[3-4] = Status LE. bit0 = NACK, bit1 = online
     body[5-6] = Error LE (Response.ErrorTypes)
     body[7-8] = DataLen LE
  4. NACK check: (status & 1) != 0 → Nack(ErrorType.fromCode(error))
     JANGAN baca kode error dari byte status. 0x03 = NACK+online, bukan BUSY.
  5. Data = body[9:] (offset 36 dari start, match C# SubArray(36, ...))
  6. Dispatch berdasarkan CmdGroup + Cmd (cmd di-mask 0x7F):
     0xA2 + 0x00 → PingStatus (ControllerType 2B + Firmware 8B ASCII + ...)
     0xA1 + 0x12 → MemVolume (Total 4B + Available 4B)
     0xA1 + 0x06 → DirSize (DirNum 2B)
     0xA1 + 0x07 → DirBlock (LastBlock + DirOffset + FileInfo[])
     no data     → Ack
     else        → AckWithData

Ping result yang benar: firmware=16110305, 64×16, addr=3, baud=2(57600), color=1
NACK WFB 10:58: body 00 A0 01 03 00 08 00 00 00 → FILE_DOWNLOAD (8)
SWF CRC: 4 byte terakhir file P000, bukan crc32 atas seluruh file
```
