# Decompile Result — Liliput TJ-BX (LED Display Controller)

> Hasil reverse-engineering dari binary `.NET` pada project Liliput Transjakarta Bus.
> Fokus: **LED Display Controller** (`TJBX.exe`) dan flow pengiriman running text.

## Binary yang Dianalisis

| File | Tipe | Ukuran | Tanggal | Keterangan |
|---|---|---|---|---|
| `TJBX.exe` | .NET Framework 2.0 (PE32) | 49 KB | 20 Jun 2017 | **LED Display Controller** — adapter ke ONBON BX-5 |
| `AUTORUN.EXE` | .NET Framework 2.0 (PE32) | 211 KB | 13 Nov 2016 | Main BUSTRACK app — GPS, PIS, GSM, running text generator |
| `vspd.dll` | Windows CE ARM Thumb | 26 KB | 20 Jun 2017 | Virtual Serial Port Driver |
| `FLEXCAN.EXE` | Windows CE ARM Thumb | 168 KB | 4 Jul 2016 | CAN bus communication (native) |
| `TJBX.txt` | XML Config | - | - | Konfigurasi display per screen |
| `BUSTRACKINI.txt` | INI Config | - | - | Konfigurasi GPS, GSM, device identity |

## Daftar Dokumen

| No | File | Isi |
|---|---|---|
| 1 | [01-overview.md](./01-overview.md) | Dokumen ini — overview & daftar file |
| 2 | [02-architecture-flow.md](./02-architecture-flow.md) | Arsitektur sistem & flow end-to-end |
| 3 | [03-tjbx-led-controller.md](./03-tjbx-led-controller.md) | Detail class map TJBX.exe — LED Display Controller |
| 4 | [04-bx-protocol.md](./04-bx-protocol.md) | Protokol ONBON BX-5 — frame, CRC, command set |
| 5 | [05-running-text-format.md](./05-running-text-format.md) | Format running text (simple text protocol) |
| 6 | [06-bustrack-flow.md](./06-bustrack-flow.md) | Flow AUTORUN.EXE — dari GPS sampai kirim teks |
| 7 | [07-config-reference.md](./07-config-reference.md) | Referensi konfigurasi TJBX.txt & BUSTRACKINI.txt |
| 8 | [08-sample-data.md](./08-sample-data.md) | Contoh data running text (raw bytes, hex dump, visualisasi) |

## Metadata Build

- **TJBX.exe** PDB path: `D:\Projects\Visual Studio 2008\TJBX\TJBX\obj\Debug\TJBX.pdb`
- **AUTORUN.EXE** PDB path: `D:\SOURCECODE\CSWEB_SMARTDEV\BUSWAYTRACK_LAST\SmartDeviceProject1\obj\Release\BUSTRACK.pdb`
- **TJBX** build label: `TJBX 20170429`
- **AUTORUN** product name: `Integrated BRT System V.2.3-RG - Build 72`
