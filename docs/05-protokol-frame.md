# Protokol frame BX-5

Dokumen ini adalah rujukan byte untuk semua kasus BX-5. Contoh utuh yang sudah diterima panel ada di [02-case-bx5-sambung-dan-ping.md](02-case-bx5-sambung-dan-ping.md). Urutan pemakaian perintah saat menulis teks ada di [03-case-bx5-tulis-program.md](03-case-bx5-tulis-program.md).

Sumber di kode: `Bx5MessageHeader`, `BxMessage`, `Bx5FrameBuilder`, `Bx5Commands`, `Bx5Checksum`, `Bx5ByteUtils`, `Bx5ResponseParser`. Port dari proyek Windows [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx), folder [`TJBX/Protocol`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Protocol) dan [`TJBX/Commands`](https://github.com/chairoel/rebuild-tjbx/tree/master/TJBX/Commands).

## Bentuk di kabel

```mermaid
flowchart LR
    H["Header 22 byte"] --> E["+ panjang body 2<br/>+ CRC-16 body 2<br/>+ XOR 1"]
    E --> B["+ body perintah"]
    B --> X["Escape 4 pola"]
    X --> W["A5 kali 8 di depan<br/>5A 5A di belakang"]
```

```
[A5 × 8] [ escape( header 22 + BodyLen 2 + CRC16(body) 2 + XOR 1 + body ) ] [5A 5A]
```

Sebelum escape, 27 byte pertama adalah amplop. Body mulai di offset 27.

## Header 22 byte

| Offset | Ukuran | Field | Nilai yang dikirim |
|---|---|---|---|
| 0 | 2 | DstAddr LE | Alamat controller. Panel uji `03 00` |
| 2 | 2 | SrcAddr LE | `00 00` |
| 4 | 1 | ProtocolVer | `05` |
| 5 | 1 | ProtocolType | `00` |
| 6 | 2 | DeviceType | `55 02` lewat `withAddress`. `52 05` membuat Ping diam |
| 8 | 1 | PhyType | `00` RS-232 |
| 9 | 1 | Reserved | `00` |
| 10 | 2 | MsgSeq LE | Selalu `0A 00` (10). Tidak naik per perintah |
| 12 | 1 | Reserved | `00` |
| 13 | 1 | FrameLenMax | `90` karena 400 disimpan satu byte |
| 14 | 1 | EncryptionType | `96` (150, tanpa enkripsi) |
| 15 | 1 | RandomNumber | 1–127. Tiap header baru bisa berbeda |
| 16 | 6 | Secret | Nol |

`randomNumber` mengubah byte 15 dan karena itu mengubah XOR. CRC body tidak berubah bila body sama. Frame Ping di tes emas mengunci `randomNumber = 0x1B` supaya 42 byte identik dengan tangkapan 09:57.

## Checksum

**CRC-16/ARC**, init 0, atas **body saja**, disimpan little-endian di offset 24–25. Bukan CRC-16/MODBUS. Vektor `"123456789"` menghasilkan `0xBB3D`. MODBUS pada vektor yang sama adalah `0x4B37`; frame dengan nilai itu ditolak panel.

**XOR** satu byte atas 26 byte pertama amplop (header + panjang + CRC), ditaruh di offset 26.

**CRC-32** init 0 dipakai di ekor file program, bukan di amplop perintah. Lihat [06-layar-bitmap-dan-warna.md](06-layar-bitmap-dan-warna.md).

## Escape

Urutan wajib, karena pola saling berisi:

| Arah | Urutan |
|---|---|
| Escape (TX) | `5B→5B 01`, lalu `5A→5B 02`, lalu `A6→A6 01`, lalu `A5→A6 02` |
| Unescape (RX) | `A6 02→A5`, lalu `A6 01→A6`, lalu `5B 02→5A`, lalu `5B 01→5B` |

Pembuka `A5` dan penutup `5A` ditambahkan **sesudah** escape, jadi delapan `A5` dan `5A 5A` tidak ikut diubah. Byte spesial di dalam header atau body yang lolos escape akan memanjangkan frame. Ping contoh tidak kena, maka 42 byte = 8 + 27 + 5 + 2.

## Body perintah

Minimal 5 byte:

| Offset | Ukuran | Isi |
|---|---|---|
| 0 | 1 | `RtnReq = 01`. Host meminta balasan |
| 1 | 1 | Grup: `A2` LED, `A1` OFS (sistem file Onbon) |
| 2 | 1 | ID perintah |
| 3 | 2 | Panjang data sesudahnya, bukan panjang body |
| 5 | N | Data |

| Perintah | Grup:Cmd | Data | Pemakai |
|---|---|---|---|
| Ping | `A2:00` | 0 | CONNECT, sweep, diagnostic |
| SwitchScreen | `A2:05` | 1 | ON / OFF |
| ProgramLock | `A2:0E` | 10 | Buka saat kirim, kunci saat putus |
| FileDelete | `A1:01` | 2 + 4×jumlah nama | API saja, alur kirim tidak memanggil |
| StartWriteFile | `A1:02` | 14 | Tulis program langkah 4 |
| WriteFileBlock | `A1:03` | 9 + blok | Langkah 5, blok 512 |
| StartReadDir | `A1:06` | 2 | Langkah 2 |
| ReadDirBlock | `A1:07` | 2 | Langkah 2b |
| StartFileTransf | `A1:08` | 0 | Langkah 1 |
| EndFileTransf | `A1:09` | 0 | Langkah 6 |
| GetMemVolume | `A1:12` | 0 | Langkah 3 |

ID lama di draf November (`grup 01/02`, SWF `13`, WFB `11`) tidak dikirim.

## Jawaban

Di kabel, jawaban bentuknya sama: pembuka, payload ter-escape, penutup. Setelah `stripWrapper` + unescape:

```
Header 22 | BodyLen 2 | CRC16 2 | XOR 1 | prefix body 9 | data
```

Prefix body 9 byte, mulai offset 27:

| Offset di body | Field | Catatan hardware |
|---|---|---|
| 0 | Flag | |
| 1 | CmdGroup | `A2` atau `A1` |
| 2 | Cmd | Sering di-OR `0x80`. Ping `00` kembali sebagai `80`. Parser memotong bit 7 |
| 3 | Status | Bit 0 = NACK. Bit 1 (`02`) = online, bukan error |
| 5 | Error LE 2 byte | Kode `ErrorType`. Contoh WFB gagal: `08 00` = `FILE_DOWNLOAD` |
| 7 | DataLen LE | |

Data khusus perintah mulai di **offset 36** dari pesan yang sudah di-unescape (27 + 9). Itu sama dengan `SubArray(36)` di C#.

| Perintah | Data setelah offset 36 |
|---|---|
| Ping | 31 byte: type 2, firmware 8 ASCII, lalu address, kode baud, width, height, color, brightness, on/off. Tabel lengkap di dokumen Ping |
| GetMemVolume | total 4 LE, available 4 LE |
| StartReadDir | jumlah entri 2 LE |
| ReadDirBlock | flag blok terakhir 1, offset 2, skip 2, lalu tiap file 13 byte: nama 4, tipe 1, panjang 4, CRC 4 |
| Lainnya tanpa data | ACK |
| Ada data tetapi perintah tidak dikenal | ACK beserta data |

`isCompleteFrame` membaca `BodyLen` di offset 22 pesan yang sudah di-unescape. Frame utuh bila ukuran ≥ 27 + BodyLen. Pengumpul serial memakai ini agar chunk yang terbelah tidak di-parse setengah. Lihat [07-serial-dan-rx.md](07-serial-dan-rx.md).

Kode error yang sudah terlihat atau disebut alur:

| Kode | Nama | Arti di aplikasi |
|---|---|---|
| 2 | `NO_CMD` | Perintah tidak dikenal. Dulu muncul saat ID masih tebakan |
| 5 | `CHECKSUM` | CRC amplop atau file tidak cocok |
| 6 | `FILE_NOT_EXIST` | Dianggap sukses di `sendCommand` |
| 8 | `FILE_DOWNLOAD` | CRC SWF salah, atau unduhan file gagal |
| 4 | `MEMORY_VOLUME` | Masalah memori di controller |

Bit 0 status yang mati dengan data Ping tetap sukses, walaupun status byte-nya `02`.
