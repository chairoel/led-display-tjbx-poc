# Protokol ONBON BX-5 — Frame, CRC, Command Set

> **Bukan rujukan byte di kabel.** Draf November ini masih memakai CRC MODBUS dan header yang panel tolak. Byte yang berjalan ada di [05-protokol-frame.md](../../05-protokol-frame.md).

> Protokol binary yang digunakan TJBX.exe untuk berkomunikasi dengan hardware LED display.
> Berdasarkan class `BxMessage`, `BxMessageHeader`, `FrameBuilder`, `Checksum`.

## Frame Structure

```mermaid
graph LR
    subgraph Frame["BX-5 Protocol Frame"]
        direction LR
        H["Header<br/>(BxMessageHeader)"]
        B["Body<br/>(Command Data)"]
        C["CRC-16<br/>(2 bytes)"]
    end

    ESC["Escape()<br/>Byte stuffing"]

    H --> ESC
    B --> ESC
    C --> ESC
    ESC --> TX["Serial TX<br/>(BTPort @ 57600 baud)"]
```

## Header Structure — BxMessageHeader

```
┌─────────┬─────────┬─────────────┬──────────────┬────────────┐
│ DstAddr │ SrcAddr │ ProtocolVer │ ProtocolType │ DeviceType │
│ 1 byte  │ 1 byte  │ 1 byte      │ 1 byte       │ 1 byte     │
├─────────┴─────────┴─────────────┴──────────────┴────────────┤
│ PhyType │ FrmRsved1 │ MsgSeq    │ FrmRsved2 │ FrameLenMax  │
│ 1 byte  │ reserved  │ 2 bytes   │ reserved  │ 2 bytes      │
├─────────┴───────────┴───────────┴───────────┴──────────────┤
│ EncryptionType │ RandomNumber │ Secret (variable)           │
│ 1 byte         │ 1 byte       │ variable                    │
└────────────────┴──────────────┴─────────────────────────────┘
```

### Field Values

| Field | Keterangan | Nilai yang ditemukan |
|---|---|---|
| `DstAddr` | Alamat tujuan (LED controller) | Dari config `ControllerAddress` |
| `SrcAddr` | Alamat pengirim (host) | Biasanya `0xFE` |
| `ProtocolVer` | Versi protokol | `PROTOCOL_3G`, `PROTOCOL_4G`, `PROTOCOL_5G` |
| `DeviceType` | Tipe controller | `0x52,0x05` (R5) atau `0x55,0x02` (U2) |
| `PhyType` | Physical layer | `RS232` atau `GPRS` |
| `FrameLenMax` | Max frame length | Dari config atau default |
| `EncryptionType` | Tipe enkripsi | `DEFAULT` atau `CUSTOM` |

### Baud Rate

| Jalur Serial | Baud Rate | Ditemukan di |
|---|---|---|
| **BTPort → LED Controller** (BX-5 protocol) | **57600** | IL offset 16374: `set_BaudRate(57600)` |
| RTPort ← AUTORUN (simple text protocol) | 2400 | IL offset 14271: `set_BaudRate(2400)` |

### DeviceType Decoding

| Base64 di Config | Decoded Bytes | Arti |
|---|---|---|
| `UgU=` | `0x52, 0x05` | **BX-5 series controller** (R5) |
| `VQI=` | `0x55, 0x02` | **BX-U2 series controller** |

## Escape / Unescape (Byte Stuffing)

Frame BX-5 menggunakan byte stuffing untuk menghindari konflik dengan delimiter:

```
Escape:
  0xA5 → 0xA6 0x02
  0xA6 → 0xA6 0x01
  (atau sebaliknya, tergantung implementasi)

Unescape:
  0xA6 0x02 → 0xA5
  0xA6 0x01 → 0xA6
```

## CRC-16 Checksum

- Dihitung dari seluruh frame (header + body) **sebelum** escape
- Menggunakan lookup table `crc_16` (1024 bytes, ditemukan di `$$method0x6000142-1`)
- Polynomial: CRC-16/MODBUS (standard untuk ONBON)
- Result appended sebagai 2 bytes (little-endian) di akhir frame

## CRC-32

- Digunakan untuk file integrity check (`FILE_CRC16` error type, tapi juga ada CRC-32)
- Lookup table `crc_32` (dari `$$method0x6000142-2`)
- Digunakan di `TABLES_CRC32` untuk validasi font/firmware files

## Command Set — LED Commands

```mermaid
graph TB
    subgraph LED["LED Commands (led.*)"]
        PING["led.Ping<br/>→ ReturnPingStatus"]
        LOCK["led.ProgramLock<br/>(LOCK/UNLOCK/SAVE)"]
        SWITCH["led.SwitchOnOffScreen<br/>(TurnOn/TurnOff)"]
    end

    subgraph OFS["OFS Commands (ofs.*)<br/>Onbon File System"]
        SRD["ofs.StartReadDir"]
        RDB["ofs.ReadDirBlock<br/>→ ReturnDirBlock"]
        RDS["→ ReturnDirSize"]
        GMV["ofs.GetMemVolume<br/>→ ReturnMemVolume"]
        SFT["ofs.StartFileTransf"]
        SWF["ofs.StartWriteFile"]
        WFB["ofs.WriteFileBlock"]
        EFT["ofs.EndFileTransf"]
        FDL["ofs.FileDelete"]
    end
```

### Command Flow: WriteProgram (Menulis Teks ke Display)

```mermaid
flowchart TD
    A[Start WriteProgram] --> B[ProgramLock UNLOCK]
    B --> C{Ping OK?}
    C -->|Yes| D[GetMemVolume]
    C -->|No| Z[Failed: CONN_BROKEN]
    D --> E{Memory cukup?}
    E -->|No| Z2[Failed: MEM not enough]
    E -->|Yes| F[DeletePrograms - hapus program lama]
    F --> G[GenerateBxProgramFile dari BxTextCaptionArea]
    G --> H[StartFileTransf - mulai transfer]
    H --> I[Loop: WriteFileBlock - kirim data per block]
    I --> J{Semua block terkirim?}
    J -->|No| I
    J -->|Yes| K[EndFileTransf - selesai transfer]
    K --> L[ProgramLock SAVE_NO_POWER]
    L --> M[Success ✅]

    style A fill:#4CAF50,color:#fff
    style M fill:#4CAF50,color:#fff
    style Z fill:#f44336,color:#fff
    style Z2 fill:#f44336,color:#fff
```

### Command Flow: Ping (Check Connection)

```mermaid
flowchart LR
    A[CanPing] --> B["Send Ping frame"]
    B --> C["Wait response<br/>(AutoResetEvent)"]
    C --> D["Parse ReturnPingStatus"]
    D --> E{IsConnected?}
    E -->|Yes| F["Return: ControllerType,<br/>FirmwareVersion,<br/>ScreenWidth × ScreenHeight,<br/>Color, Brightness,<br/>OnOff status"]
    E -->|No| G["Return: false"]
```

## File Transfer Protocol

```mermaid
sequenceDiagram
    participant HOST as TJBX.exe
    participant CTRL as LED Controller

    HOST->>CTRL: StartFileTransf(fileName, fileLen, overwrite)
    CTRL-->>HOST: ACK

    loop Setiap block (frameSize ≤ FrameLenMax)
        HOST->>CTRL: WriteFileBlock(fileOffset, data[])
        CTRL-->>HOST: ACK
    end

    HOST->>CTRL: EndFileTransf()
    CTRL-->>HOST: ACK
```

### File Types pada Controller

| FileType Enum | Keterangan |
|---|---|
| `PROGRAM` | File program display (teks/animasi) |
| `CONTROL_CONFIG` | Konfigurasi controller |
| `SCAN_CONFIG` | Konfigurasi scan (LED multiplexing) |
| `PLAYING_LIST` | Playlist program |
| `FIRMWARE` | Firmware controller |
| `FONT_LIBRARY` | Library font |
| `LOG_FILE` | Log file |
| `INFO_LIBRARY` | Info library |
| `CUSTOMIZE` | Custom file |

## Color Encoding

### EncodeColorR (Monochrome — ColorType=1)

```
Untuk setiap pixel di bitmap:
  - Jika pixel aktif (non-black): bit = 1
  - Jika pixel tidak aktif: bit = 0
  
8 pixel horizontal = 1 byte
Scan order: left-to-right, top-to-bottom
```

### EncodeColorRG (Dual-Color Red-Green — ColorType=2)

```
Dua layer bitmap:
  Layer R (Red):   bit = 1 jika pixel.R > threshold
  Layer G (Green): bit = 1 jika pixel.G > threshold

Gabungan:
  R=1, G=0 → Merah
  R=0, G=1 → Hijau
  R=1, G=1 → Kuning (campuran)
  R=0, G=0 → Mati

Data format: [Red layer bytes][Green layer bytes]
```

### EncodeColor565 (Full Color — ColorType=3)

```
Setiap pixel = 2 bytes (16-bit RGB565):
  Bits 15-11: Red   (5 bits)
  Bits 10-5:  Green (6 bits)
  Bits 4-0:   Blue  (5 bits)

Formula: (R >> 3) << 11 | (G >> 2) << 5 | (B >> 3)
```

## Text Rendering Pipeline

```mermaid
flowchart LR
    A["Input text<br/>'Menuju Halte X'"] --> B["FontMetrics<br/>Font: Tahoma<br/>Size: dari config"]
    B --> C["Measure string width<br/>stringWidth()"]
    C --> D["Create Bitmap<br/>(width × height)"]
    D --> E["Graphics.DrawString()<br/>text onto bitmap"]
    E --> F{"ColorType?"}
    F -->|1| G["EncodeColorR()"]
    F -->|2| H["EncodeColorRG()"]
    F -->|3| I["EncodeColor565()"]
    G --> J["byte[] encoded"]
    H --> J
    I --> J
    J --> K["Wrap in BxProgramFile"]
    K --> L["WriteProgram()"]
```
