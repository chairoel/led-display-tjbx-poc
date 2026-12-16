# 02 — Checksum

> **Status: ✅ as-built (14 Des 2026).** Sumber: `Bx5Checksum.kt`, port [`Checksum.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Protocol/Checksum.cs). `verifyCrc()` (CRC-16/MODBUS di ekor frame) **tidak ada**.

Tiga checksum. Tabel lookup ada di sumber Kotlin (256 entri, sama dengan C#); dokumen ini tidak menyalinnya.

| Fungsi | Algoritma | Dipakai untuk |
|---|---|---|
| `crc16` / `crc16Bytes` | CRC-16/ARC, init **0** | Envelope: CRC atas **body saja**, 2 byte LE |
| `crc32` / `crc32Bytes` | CRC-32, init **0**, tanpa XorOut | 4 byte di ekor file `P000` |
| `xorChecksum` | XOR semua byte | 1 byte di envelope, atas 26 byte sebelumnya |

`Bx5ByteUtils.xorChecksum` menghitung hal yang sama. Envelope memakai `Bx5Checksum.xorChecksum`.

---

## 1. CRC-16/ARC

```kotlin
var crc = 0
for (b in data) {
    crc = (crc ushr 8) xor CRC16_TABLE[(crc xor (b.toInt() and 0xFF)) and 0xFF]
}
return crc and 0xFFFF
```

| Parameter | Nilai |
|---|---|
| Polinomial | `0x8005` (reflected, lewat tabel) |
| Initial | `0x0000` |
| RefIn / RefOut | true |
| XorOut | `0x0000` |
| `"123456789"` (ASCII) | **`0xBB3D`**, byte LE `3D BB` |
| Array kosong | `0` |
| CRC-16/MODBUS pada string yang sama | `0x4B37` — tes menolak nilai ini |

Tabelnya sama dengan MODBUS. Yang membedakan hanya initial `0`, bukan `0xFFFF`.

Body Ping `01 A2 00 00 00` → `crc16Bytes` = `1E 78` (nilai `0x781E`). Ini bagian frame yang dikunci `PingGoldenFrameTest`. CRC tidak bergantung pada alamat atau device type, karena dihitung hanya atas body.

---

## 2. CRC-32

Init 0, satu byte per langkah, tabel `CRC32_TABLE`, tanpa XOR akhir. Bukan CRC-32/ISO-HDLC: jangan mengharapkan `"123456789"` → `0xCBF43926`.

| Input | Hasil di kode |
|---|---|
| kosong atau satu byte `0x00` | `0` |
| satu byte `0x01` | `1996959894` |

`Bx5ProgramFile.build` menempel `crc32Bytes` atas semua byte **sebelum** CRC. Empat byte itu yang dikirim sebagai `StartWriteFile.CRC` (`fileData` empat byte terakhir). Jangan memanggil `crc32` atas file utuh: polinomial ini tidak punya XorOut, jadi `crc32(data + crc32(data))` selalu **0**. Panel membalas NACK `FILE_DOWNLOAD` (kode 8) bila CRC di SWF nol. Kejadian itu tercatat 10:58; setelah CRC diambil dari ekor file, SendText berjalan.

---

## 3. XOR

```kotlin
var result = 0
for (b in data) result = result xor (b.toInt() and 0xFF)
return result.toByte()
```

Di envelope, inputnya adalah 26 byte pertama header penuh: header pesan 22 + BodyLen 2 + CRC-16 2. Hasilnya disimpan di byte ke-27 (offset 26).

Pada frame Ping hardware (`randomNumber = 0x1B`) XOR = `0x25`.

---

## 4. Posisi di dalam pesan (sebelum escape)

```
[Header 22][BodyLen 2][CRC-16 body 2][XOR 1][Body N]
                       ↑              ↑
                       init 0         XOR byte 0..25
                       atas body saja
```

CRC-32 tidak masuk ke pesan perintah. Ia hanya di ekor file program, lalu disalin ke data `StartWriteFile`.

Verifikasi respons (`verifyEnvelope` di parser) memakai rumus yang sama dan **hanya menulis log**. Respons tidak ditolak bila CRC atau XOR tidak cocok.

---

## 5. Tes

`Bx5ChecksumTest` (17): vektor ARC `0xBB3D`, penolakan MODBUS `0x4B37`, CRC-16 kosong, byte LE, CRC-32 kosong / `0x01` / deterministik, XOR.

---

*Selanjutnya: [03-message-envelope.md](03-message-envelope.md)*
