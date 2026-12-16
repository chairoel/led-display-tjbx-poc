# Salinan sumber di luar repo

`led-display-poc` berdiri sebagai repository sendiri. Folder ini menyimpan salinan berkas yang dokumen dan kode PoC butuhkan, tetapi aslinya ada di workspace Liliput (induk folder ini). Aslinya tidak diubah.

Byte yang benar-benar dikirim tetap di [dokumen kasus](../README.md) dan di kode `app/`. Jika salinan di sini bertentangan dengan kode, **kode yang berlaku**.

## Isi

| Folder | Isi | Dipakai untuk |
|---|---|---|
| [konfigurasi](konfigurasi/) | `TJBX.txt`, `BUSTRACKINI.txt`, `PISDATA.txt`, `ROUTELIST.txt` | Screen, baud, dan contoh teks bus |
| [debugging](debugging/) | Catatan penyelarasan 14 Desember 2026, log, dan tangkapan hex | Uji panel BX-5U1. Mulai dari [00-overview.md](debugging/plan-bx5-alignment/00-overview.md) |
| [rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx) | Proyek Windows C# yang sudah rampung | Asal port `protocol/bx5`. Bukan salinan di repo ini |
| [decompile-result](decompile-result/01-overview.md) | Catatan reverse-engineering November | Preset contoh dan baud. Bukan spec kabel |
| [plan-poc-tjbx](plan-poc-tjbx/01-overview.md) | Rencana implementasi November | Phase 6–7 yang belum dibuat. Bukan spec kabel |

## Yang jangan dipakai untuk byte di kabel

Draf November masih menulis CRC-16/MODBUS, header pendek, dan ID perintah yang panel tolak:

- [decompile-result/04-bx-protocol.md](decompile-result/04-bx-protocol.md)
- [plan-poc-tjbx/03-protocol-detail.md](plan-poc-tjbx/03-protocol-detail.md)
- [plan-poc-tjbx/phase-3-bx5-protocol.md](plan-poc-tjbx/phase-3-bx5-protocol.md)

Rujukan byte yang panel terima: [05-protokol-frame.md](../05-protokol-frame.md).

## Nama path di teks lama

Catatan yang disalin masih menyebut path lama. Di repo ini padanannya:

| Sebutan lama | Padanan |
|---|---|
| `TJBX.txt` di root | [konfigurasi/TJBX.txt](konfigurasi/TJBX.txt) |
| `debugging/plan-bx5-alignment/` | [debugging/plan-bx5-alignment/](debugging/plan-bx5-alignment/) |
| `decompile-result/` | [decompile-result/](decompile-result/) |
| `plan-poc-tjbx/` | [plan-poc-tjbx/](plan-poc-tjbx/) |
| `decompiled-tjbx/TJBX/` atau `rebuild-tjbx` | [chairoel/rebuild-tjbx](https://github.com/chairoel/rebuild-tjbx), branch `master` |

Sumber C# yang berlaku ada di repositori itu, dengan folder `TJBX/Protocol/`, `TJBX/Commands/`, dan `TJBX/Screen/`. Contoh: [Program.cs](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs), [BxScreen.cs](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxScreen.cs).
