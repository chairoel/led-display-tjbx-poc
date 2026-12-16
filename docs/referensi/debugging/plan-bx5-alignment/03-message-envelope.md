# 03 — Message Envelope

> **Status: ✅ as-built (14 Des 2026).** Sumber: `BxMessage.kt`, `FrameBuilder.kt`, `Bx5FrameBuilder.kt`. Jalur terima di adapter **bukan** `BxMessage.unescape`; lihat bagian 4.

Satu perintah, sebelum escape:

```
header pesan 22
+ BodyLen 2 LE          = body.size
+ CRC-16/ARC(body) 2 LE
+ XOR(26 byte di atas) 1
+ body N
= 27 + N
```

Konstanta: `BxMessage.ENVELOPE_OVERHEAD = 5`, `FULL_HEADER_SIZE = 27`.

```
┌── 27 byte ─────────────────────────────────────────┐
│ DstAddr..Secret (22)                               │
│ BodyLength (2)   CRC-16 body (2)   XOR (1)         │
├── body ────────────────────────────────────────────┤
│ RtnReq(1) CmdGroup(1) Cmd(1) DataLen(2) Data(M)    │
└────────────────────────────────────────────────────┘
        │ BxMessage.escape
        ▼
[A5 × 8] [escape 4 pola] [5A 5A]
```

---

## 1. `BxMessage`

```kotlin
class BxMessage(private val msgHeader: Bx5MessageHeader, val body: ByteArray) {
    val header: ByteArray   // 27 byte, dihitung ulang tiap akses
    fun serialize(): ByteArray  // header + body
}
```

`header` memakai `FrameBuilder`: `serialize()` header 22, `appendInt(body.size, 2)`, `crc16Bytes(body)`, lalu `xorChecksum` atas buffer yang sudah ada (26 byte).

Companion:

| Fungsi | Perilaku |
|---|---|
| `escape(bytes)` | `Bx5ByteUtils.escape`, lalu preamble 8×`A5` dan trailer `5A 5A` |
| `unescape(bytes)` | Unescape dulu, hitung `A5` di depan, kembalikan `copyOfRange(preambleCount, preambleCount + (size - 10))` |

`unescape` menyalin C#: `SubArray(preambleCount, length)` dengan length = `size - 10` (8 preamble + 2 trailer). Dipakai tes (`BxMessageTest`), **bukan** jalur serial adapter.

Batasan yang sama dengan C#: bila byte pertama pesan yang sudah di-unescape adalah `A5`, byte itu menyatu dengan preamble dan hilang. Pesan sungguhan diawali DstAddr (`03 00` atau `FE FF`), jadi ini tidak terjadi pada Ping dan tulis file.

---

## 2. `FrameBuilder`

`protocol/bx5/FrameBuilder.kt` (bukan `BxFrameBuilder.kt`). Buffer `MutableList<Byte>`.

| Method | Isi |
|---|---|
| `appendByte` | 1 byte |
| `appendBytes` | array |
| `appendInt(value, size)` | little-endian, `size` byte (1, 2, atau 4) |
| `appendString(str, length)` | US-ASCII, dipotong atau di-pad `0` |
| `buffer` / `size` | snapshot / panjang |

`Bx5MessageHeader.serialize()` tidak memakai kelas ini; ia menulis `MutableList` sendiri dengan layout yang sama.

---

## 3. Jalur kirim

`Bx5FrameBuilder.buildFrame(commandBody)`:

```kotlin
val message = BxMessage(baseHeader, commandBody)
val frame = BxMessage.escape(message.serialize())
```

`Bx5Adapter.exchange` mengirim `frame` lewat `serialPortManager.sendAndReceive`, timeout **3000 ms**, selesai bila `Bx5ResponseParser.isCompleteFrame`.

---

## 4. Jalur terima

Adapter tidak memanggil `BxMessage.unescape`. Urutannya:

```
raw serial
  → stripWrapper     buang byte sebelum A5 pertama; buang A5 depan dan 5A5A belakang
  → Bx5ByteUtils.unescape
  → parseResponse    pesan utuh: header 27 + body
```

`isCompleteFrame` melakukan strip + unescape, membaca BodyLen di offset 22–23, lalu `size >= 27 + bodyLen`.

Alasan jalur ini terpisah dari `BxMessage.unescape`: preamble respons bisa 9×`A5` (bukan 8), dan byte sampah (contoh `DF`) bisa datang sebelum preamble saat bus RS-485 berbalik arah. `stripWrapper` menangani keduanya. `BxMessage.unescape` menganggap overhead frame selalu 10 byte setelah unescape.

Detail field respons: [06-response-parser.md](06-response-parser.md).

---

## 5. Tes

| Kelas | Tes | Yang dikunci |
|---|---|---|
| `BxMessageTest` | 24 | header 27 byte, CRC atas body, XOR, escape, unescape, roundtrip |
| `FrameBuilderTest` | 11 | append byte / int LE / string |
| `Bx5FrameBuilderTest` | 15 | preamble, trailer, BodyLen, alamat |
| `PingGoldenFrameTest` | 1 | 42 byte Ping hardware yang dibalas panel |

---

*Selanjutnya: [04-commands.md](04-commands.md)*
