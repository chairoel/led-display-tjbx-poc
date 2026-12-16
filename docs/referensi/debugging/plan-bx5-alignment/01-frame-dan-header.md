# 01 — Frame & Header

> **Status: ✅ as-built (14 Des 2026).** Sumber: `Bx5MessageHeader.kt`, `Bx5ByteUtils.kt`, `BxMessage.kt`. Frame Ping di bawah ini sama dengan `PingGoldenFrameTest` (dibalas panel BX-5U1).

Di kabel, satu pesan adalah:

```
[A5 A5 A5 A5 A5 A5 A5 A5] [escape(pesan)] [5A 5A]
```

`pesan` = header 22 byte + envelope 5 byte + body. Envelope ada di [03-message-envelope.md](03-message-envelope.md).

---

## 1. Header 22 byte

`Bx5MessageHeader.serialize()`. Semua integer little-endian. `HEADER_SIZE = 22`. Tidak ada `deserialize()`; respons dibaca `Bx5ResponseParser` dengan offset tetap.

| Offset | Size | Field | Nilai di kode |
|---|---|---|---|
| 0–1 | 2 | DstAddr | `withAddress(n)` → `n` LE. Default konstruktor: `FE FF` (broadcast) |
| 2–3 | 2 | SrcAddr | `00 00` |
| 4 | 1 | ProtocolVer | `5` |
| 5 | 1 | ProtocolType | `0` |
| 6–7 | 2 | DeviceType | `55 02` (`DEVICE_TYPE_BX_U2`, BX-5U1). `52 05` = BX-5R5, Ping diam |
| 8 | 1 | PhyType | `0` (RS232, `PHY_RS232`) |
| 9 | 1 | FrmRsved1 | `0` |
| 10–11 | 2 | MsgSeq | `10` tetap (`0A 00`). Bukan auto-increment |
| 12 | 1 | FrmRsved2 | `0` |
| 13 | 1 | FrameLenMax | `400 & 0xFF` = `0x90`. Satu byte, bukan 1024 dalam 2 byte |
| 14 | 1 | EncryptionType | `150` = `0x96` (tanpa enkripsi) |
| 15 | 1 | RandomNumber | `(currentTimeMillis % 127) + 1` → **1–127** |
| 16–21 | 6 | Secret | nol |

`Bx5MessageHeader.withAddress(controllerAddress, deviceType)` mengisi DstAddr 2 byte LE. `Bx5FrameBuilder.createDefault()` memakai alamat **3** dan device `55 02`. `Bx5Adapter.connect()` membangun header yang sama dari `Bx5ScreenConfig.controllerAddress` (default 3).

`msgSeq` tidak naik. `Bx5FrameBuilder.resetSequence()` no-op. `currentSequence()` mengembalikan `baseHeader.msgSeq` (selalu 10).

---

## 2. Wrapping

`BxMessage.escape(serialized)`:

```
preamble 8× 0xA5  +  Bx5ByteUtils.escape(serialized)  +  5A 5A
```

Tidak ada SOF tunggal dan tidak ada medan DataLen di depan payload. Respons panel kadang memakai preamble **9×** `A5`; `stripWrapper` membuang semua `A5` di depan selama jumlahnya ≥ 2. Lihat [06-response-parser.md](06-response-parser.md).

---

## 3. Escape 4 pola

Ada di `Bx5ByteUtils.escape` / `unescape`. File `BxEscape.kt` tidak dibuat.

Escape, urutan ini wajib (byte yang baru ditulis tidak boleh di-escape lagi pada langkah berikutnya):

| Urutan | Dari | Menjadi |
|---|---|---|
| 1 | `5B` | `5B 01` |
| 2 | `5A` | `5B 02` |
| 3 | `A6` | `A6 01` |
| 4 | `A5` | `A6 02` |

Unescape, urutan kebalikan: `A6 02→A5`, `A6 01→A6`, `5B 02→5A`, `5B 01→5B`.

Penggantian lewat `replaceBytes` (port `BxUtility.ReplaceBytes`): cari seluruh kemunculan, jangan menimpa hasil penggantian di pass yang sama.

---

## 4. Frame Ping yang diterima panel

Addr 3, device `55 02`, `randomNumber = 0x1B`. Body Ping `01 A2 00 00 00`. CRC-16/ARC body = `1E 78`. XOR 26 byte sebelumnya = `25`. Tidak ada byte yang perlu di-escape, jadi frame = 8 + 32 + 2 = **42 byte**:

```text
A5 A5 A5 A5 A5 A5 A5 A5
03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 1B 00 00 00 00 00 00
05 00
1E 78
25
01 A2 00 00 00
5A 5A
```

| Potongan | Byte |
|---|---|
| Preamble | `A5` × 8 |
| Header | `03 00` addr, `00 00` src, `05` ver, `00` type, `55 02` device, `00` phy, `00` rsv, `0A 00` seq, `00` rsv, `90` frameLen, `96` enc, `1B` random, 6×`00` secret |
| BodyLen | `05 00` |
| CRC-16 body | `1E 78` |
| XOR | `25` |
| Body | `01 A2 00 00 00` |
| Trailer | `5A 5A` |

`randomNumber` dan XOR berubah tiap kiriman. Byte lain untuk Ping ke panel yang sama tetap.

---

## 5. File

| File | Peran |
|---|---|
| `Bx5MessageHeader.kt` | Layout 22 byte, `withAddress`, konstanta device |
| `Bx5ByteUtils.kt` | Escape/unescape 4 pola, `toHexString`, LE helpers |
| `BxMessage.kt` | Preamble, trailer, pemanggilan escape |
| `Bx5FrameBuilder.kt` | `buildFrame` → `BxMessage` |

Tes: `Bx5MessageHeaderTest` (10), `Bx5ByteUtilsTest` (31), `PingGoldenFrameTest` (1).

---

*Selanjutnya: [02-checksum.md](02-checksum.md)*
