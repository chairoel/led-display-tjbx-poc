# 04 — Perintah

> **Status: ✅ as-built (14 Des 2026).** Sumber: `Bx5Commands.kt`, alur di `Bx5Adapter.transferProgramFile`. Grup LED `0xA2`, OFS `0xA1`. Blok tulis **512** byte. CRC `StartWriteFile` = 4 byte terakhir file.

Setiap body, minimum 5 byte. Integer little-endian. `RtnReq` selalu `0x01`.

```
0      1   RtnReq
1      1   CmdGroup   0xA2 LED, 0xA1 OFS
2      1   Cmd
3–4    2   DataLen    panjang Data, bukan panjang body
5+     N   Data
```

`commandName(body)` membaca byte 1 dan 2 untuk label log (`Ping`, `SWF`, `WFB`, …).

---

## 1. ID yang dikirim

| Perintah | Group:Cmd | Data | Pemakai |
|---|---|---|---|
| Ping | `A2:00` | 0 | `connect` / `ping` |
| SwitchScreen | `A2:05` | 1 | `turnOn` / `turnOff` |
| ProgramLock | `A2:0E` | 10 | unlock saat connect, lock saat disconnect |
| FileDelete | `A1:01` | 2 + 4×n | ada di API, tidak dipanggil alur SendText |
| StartWriteFile | `A1:02` | 14 | transfer langkah 5 |
| WriteFileBlock | `A1:03` | 9 + blok | transfer langkah 6 |
| StartReadDir | `A1:06` | 2 | transfer langkah 2 |
| ReadDirBlock | `A1:07` | 2 | transfer langkah 3 |
| StartFileTransf | `A1:08` | 0 | transfer langkah 1 |
| EndFileTransf | `A1:09` | 0 | transfer langkah 7 |
| GetMemVolume | `A1:12` | 0 | transfer langkah 4 |

`FileType` enum ada (`PROGRAM = 0` … `CUSTOMIZE = 8`). StartReadDir dan StartWriteFile mengirim `fileType` sebagai `Int`, default 0, bukan enum itu.

---

## 2. LED (`0xA2`)

**Ping** — `01 A2 00 00 00`.

**SwitchScreen** — DataLen 1, Data = `01` nyala atau `00` mati.

**ProgramLock** — DataLen 10:

| Offset data | Size | Isi |
|---|---|---|
| 0 | 1 | Nonvolatile, selalu `01` (simpan ke flash) |
| 1 | 1 | `01` locked, `00` unlocked |
| 2 | 4 | nama, default `"P000"`, dipotong/pad |
| 6 | 4 | LockDuration, selalu 0 |

`connect()` memanggil `buildProgramLock(locked = false)`. `disconnect()` memanggil `buildProgramLock(locked = true)`.

---

## 3. OFS (`0xA1`)

**StartFileTransf / EndFileTransf / GetMemVolume** — DataLen 0, body 5 byte.

**StartReadDir** — default `fileType=0`, `dirSize=5`. Data: 1 byte tipe, 1 byte ukuran.

**ReadDirBlock** — `dirOffset` 2 byte LE. Adapter mulai dari 0, lalu memakai `DirBlock.dirOffset` sampai `lastBlock`, maksimal `MAX_DIR_BLOCKS = 32`. Kegagalan SRD/RDB hanya peringatan; transfer tetap lanjut.

**StartWriteFile** — DataLen 14:

| Offset data | Size | Isi di adapter |
|---|---|---|
| 0 | 4 | nama file, `"P000"` |
| 4 | 1 | `fileType = 0` |
| 5 | 4 | `fileLen` |
| 9 | 1 | `overwrite = 1` |
| 10 | 4 | **4 byte terakhir `fileData`**, yaitu CRC-32 yang sudah menempel di file |

**WriteFileBlock** — DataLen = `9 + data.size`:

| Offset data | Size | Isi |
|---|---|---|
| 0 | 4 | nama file |
| 4 | 1 | `lastBlockFlag` 1 hanya bila offset + ukuran blok menutup file |
| 5 | 4 | `fileOffset` |
| 9 | N | potongan file, paling besar **512** |

**FileDelete** — DataLen = `2 + 4×jumlah`. Data: FileNum 2 byte LE, lalu tiap nama 4 byte.

---

## 4. Write program

`sendText` membuat satu file lewat `Bx5ProgramFile.generateProgramFile` (area pertama yang tidak kosong), lalu `transferProgramFile`. Jeda antar perintah `interCommandDelayMs = 50`. Timeout tiap `exchange` = 3000 ms.

```
1. SFT
2. SRD          (timeout → batal; NACK → peringatan)
3. RDB loop     (timeout → batal; NACK → peringatan, keluar loop)
4. GMV          (timeout → batal; NACK → peringatan dan lanjut)
                (berhasil dan available < fileLen → batal)
5. SWF          (CRC = ekor file)
6. WFB          (512 byte, lastBlockFlag di blok terakhir)
7. EFT
```

C# memakai blok 1024. Panel menerima 512, termasuk file satu blok (uji 10:58 / 11:13, file 333 byte). Jangan mengganti 512 supaya “sama dengan C#”.

NACK `FILE_NOT_EXIST` pada perintah apa pun dianggap sukses di `sendCommand` (untuk hapus file). NACK lain menggagalkan langkah.

---

## 5. Tes

`Bx5CommandsTest` (26): byte Ping, ProgramLock, SwitchScreen, semua body OFS termasuk SWF 14 byte data dan WFB dengan nama + flag, `commandName`, serta cek bahwa setiap LED adalah `0xA2` dan setiap OFS adalah `0xA1`.

---

*Selanjutnya: [05-program-file.md](05-program-file.md)*
