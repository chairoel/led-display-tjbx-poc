# 06 — Response Parser

> **Status: ✅ as-built (14 Des 2026).** Sumber: `Bx5ResponseParser.kt`, pemanggilan di `Bx5Adapter.sendCommand` / `ping`, pengumpulan byte di `SerialPortManager`. Draf lama (skip 15 byte, error 1 byte di offset 5, data mulai di body[6]) **salah** dan tidak dipakai.

---

## 1. Dari kabel sampai objek

```
SerialPortManager.collectResponse
  timeout perintah = 3000 ms (exchange). Idle 200 ms hanya setelah hasFrameStart
  (dua 0xA5 berturut-turut). Byte sebelum itu, misalnya DF, tidak mengakhiri tunggu.

Bx5ResponseParser.isCompleteFrame(raw)
  stripWrapper + unescape, BodyLen di offset 22–23, panjang >= 27 + BodyLen

Bx5Adapter
  stripWrapper(raw) → Bx5ByteUtils.unescape → parseResponse(pesan)
```

`stripWrapper`:

1. Buang byte sebelum `A5` pertama (noise saat arah RS-485 berbalik).
2. Bila `A5` di depan ≥ 2: buang semuanya, dan buang `5A 5A` di ekor bila ada. Preamble respons Ping hardware = **9×** `A5`, bukan 8.
3. Bila hanya satu `A5`: format lama, buang SOF + 2 byte DataLen. Tidak dipakai panel uji.

`parseResponse` menerima pesan yang **sudah** di-unescape: header 27 + body. Bukan buffer mentah dari serial.

`verifyEnvelope` membandingkan XOR byte 0..25 dengan byte 26, dan CRC-16/ARC body dengan byte 24–25. Hasilnya hanya log. Respons tidak menjadi `CrcError` dari sini. `ParsedResponse.CrcError` ada di sealed class tetapi parser saat ini tidak mengembalikannya.

---

## 2. Prefix body 9 byte

Body mulai di offset 27. Data perintah mulai di offset **36** (= 27 + 9), sama dengan `SubArray(36, …)` di C#.

```
body+0      1   Flag          Ping hardware: 00
body+1      1   CmdGroup      echo permintaan; NACK umum memakai A0, bukan A1/A2
body+2      1   Cmd           echo, sering dengan bit 7. Parser memakai cmd & 0x7F
body+3      2   Status LE     bit0 = NACK, bit1 = controller online
body+5      2   Error LE      Response.ErrorTypes. 0 = tidak ada error
body+7      2   DataLen LE
body+9      N   Data
```

Contoh prefix Ping yang benar (bukan NACK):

```text
00 A2 80  02 00  00 00  1F 00
flag grp cmd | status | error | dataLen
```

`cmd` mentah `0x80` → Ping `0x00`. Status `0x0002` = ACK dan online. Bukan kode error.

Contoh NACK WriteFileBlock (10:58), 9 byte:

```text
00 A0 01  03 00  08 00  00 00
```

Status `0x0003` = NACK + online. Error `0x0008` = `FILE_DOWNLOAD`. Jangan membaca kode error dari byte status: `0x03` di sini bukan `BUSY`. `BUSY` adalah error **3** di byte 5–6.

NACK bila `(status & 1) != 0`. Hasilnya `ParsedResponse.Nack(ErrorType.fromCode(error))`. Bila body lebih pendek dari 7 byte, kode error dianggap 0.

---

## 3. Dispatch

Setelah lolos NACK, `data = body[9:]`. Pilihan berdasarkan CmdGroup dan `cmd & 0x7F`:

| Group | Cmd | Tipe | Layout data |
|---|---|---|---|
| `A2` | `00` | `PingStatus` | lihat bawah. Data pendek diisi 0 / string kosong, tetap PingStatus |
| `A1` | `12` | `MemVolume` | Total 4 LE, Available 4 LE. Kurang dari 8 byte → `Error` |
| `A1` | `06` | `DirSize` | DirNum 2 LE. Kurang dari 2 byte → `dirNum = 0` |
| `A1` | `07` | `DirBlock` | LastBlock 1, DirOffset 2 LE, skip 2, lalu entri 13 byte |
| lain | | `Ack` bila data kosong, selain itu `AckWithData` | |
| body < 4 byte | | `Ack` | |

`DirBlock` tiap file: nama 4 ASCII, FileType 1, FileLen 4 LE, CRC 4. Properti lama: `fileNames`, `hasMore = !lastBlock`.

Parser tidak mem-parsing ProgramLock, SwitchScreen, SFT, SWF, WFB, EFT secara khusus. Balasan suksesnya jatuh ke `Ack` atau `AckWithData`, dan `sendCommand` menganggap keduanya berhasil.

---

## 4. Ping (`ReturnPingStatus`, 31 byte data)

| Offset data | Size | Field | Panel uji 09:57 |
|---|---|---|---|
| 0 | 2 | ControllerType | `55 02` → BX-5U1 |
| 2 | 8 | Firmware ASCII | `16110305` |
| 10 | 1 | ScreenParaStatus | `01` |
| 11 | 2 | Address | `03 00` |
| 13 | 1 | Baudrate | `02` → 57600 lewat `decodeBaudRate` di adapter |
| 14 | 2 | Width | `40 00` = 64 |
| 16 | 2 | Height | `10 00` = 16 |
| 18 | 1 | Color | `01` mono |
| 19 | 1 | Brightness | |
| 20 | 1 | OnOff | `isOn` bila `== 0x01` |
| 21 | 2 | ScanConfNumber | dibaca C#, tidak disimpan Android |
| 23 | 1 | RowsPerChanel | tidak disimpan |
| 24 | 1 | GrayFlag | tidak disimpan |
| 25 | 2 | UnitWidth | tidak disimpan |
| 27 | 1 | CascadeMode | tidak disimpan |
| 28 | 1 | HostFlag | tidak disimpan |
| 29 | 1 | PackageMode | tidak disimpan |
| 30 | 1 | Backup | tidak disimpan |

Field yang disimpan berhenti di `isOn` (offset 20). Byte sesudahnya diabaikan. UI menampilkan `firmwareVersion` apa adanya (`16110305`), bukan `0.0.0.31`. Angka `12337×12339` adalah bug lama: firmware ASCII terbaca sebagai lebar/tinggi karena skip hanya 27 byte.

---

## 5. `ErrorType`

Nilai = `Response.ErrorTypes` di C#. Kode 0 bukan anggota enum.

| Kode | Nama | Kode | Nama |
|---|---|---|---|
| 1 | `OUT_OF_GROUP` | 15 | `FILE_EXIST` |
| 2 | `NO_CMD` | 16 | `FILE_BLOCK_SUM` |
| 3 | `BUSY` | 17 | `CONTROLLER_TYPE` |
| 4 | `MEMORY_VOLUME` | 18 | `SCREEN_PARAM` |
| 5 | `CHECKSUM` | 19 | `CONTROLLER_ID` |
| 6 | `FILE_NOT_EXIST` | 20 | `USER_SECRET` |
| 7 | `FLASH` | 21 | `OLD_USER_SECRET` |
| 8 | `FILE_DOWNLOAD` | 22 | `PHY1_NO_SECRET` |
| 9 | `FILE_NAME` | 23 | `PHY1_USE_SECRET` |
| 10 | `FILE_TYPE` | 24 | `RTC` |
| 11 | `FILE_CRC16` | 25 | `CMD_PARAM` |
| 12 | `FONT_NOT_EXIST` | 26 | `CASCADE_COMM` |
| 13 | `FIRMWARE_TYPE` | 27 | `NO_BATTLE_AREA` |
| 14 | `DATE_TIME_FORMAT` | 28 | `NO_TIME_AREA` |

Bukan dari protokol: `TIMEOUT` −1, `CONN_BROKEN` −2, `UNKNOWN` −99. `fromCode` yang tidak ketemu → `UNKNOWN`. `fromByte` deprecated, setara `fromCode(byte & 0xFF)`.

`sendCommand`: `Nack(FILE_NOT_EXIST)` sukses; NACK lain gagal.

---

## 6. Serial

Yang berjalan, tanpa perubahan DTR/RTS:

| Pengaturan | Nilai |
|---|---|
| Baud perintah | 57600, 8N1, dari pemanggil `connect` |
| Timeout `exchange` | 3000 ms |
| Timeout ping/diagnostik | 2000 ms |
| Default `sendAndReceive` | 15000 ms, tidak dipakai adapter |
| Idle antar chunk | 200 ms, hanya setelah dua `A5` |
| Log RX | sampai 1200 byte |

---

## 7. Tes

`Bx5ResponseParserTest` (42): Ping (tipe 2 byte, firmware 8 ASCII, ukuran 64×16), MemVolume, DirSize, DirBlock, NACK `FILE_DOWNLOAD` dari byte hardware, error tidak diambil dari status, `stripWrapper` termasuk 9×`A5` dan byte `DF` di depan, `isCompleteFrame`, `ErrorType.fromCode`.

---

*Selanjutnya: [07-file-mapping.md](07-file-mapping.md)*
