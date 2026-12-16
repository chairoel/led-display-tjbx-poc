# Referensi Konfigurasi

## BUSTRACKINI.txt

> Dibaca oleh: `AUTORUN.EXE`
> Path di device: `Flash Disk\BUSTRACKINI.txt`

```ini
GPSPORT=COM2
GPSBAUDRATE=4800
RTPORT=VSP0
GSMBAUDRATE=115200
GSMPORT=COM8
READERPORT=COM1
GPRS_APN=pttjm2m
GPRS_UNAME=
GPRS_PWD=
GPRS_SERVER=gps-tracking.transjakarta.co.id
GPRS_PORT=13002
DEVICEID=B586
REGNO=B 7684 TAA
VEC_CODE=TJ 0586
NET=2G
DIST_TOL=80
HEAD_TOL=40
LED=RG
ROUTENUMBER=~
ROUTETEXT=~
```

### Detail Field

| Field | Nilai | Keterangan |
|---|---|---|
| `GPSPORT` | `COM2` | Serial port GPS receiver |
| `GPSBAUDRATE` | `4800` | Baud rate GPS (NMEA standard) |
| **`RTPORT`** | **`VSP0`** | **Serial port untuk running text output (@ 2400 baud)** |
| `GSMBAUDRATE` | `115200` | Baud rate modem GSM |
| `GSMPORT` | `COM8` | Serial port modem GSM |
| `READERPORT` | `COM1` | Serial port card reader (@ 9600 baud) |
| `GPRS_APN` | `pttjm2m` | APN untuk M2M SIM card TJ |
| `GPRS_UNAME` | (kosong) | Username GPRS |
| `GPRS_PWD` | (kosong) | Password GPRS |
| `GPRS_SERVER` | `gps-tracking.transjakarta.co.id` | Server tracking |
| `GPRS_PORT` | `13002` | Port server tracking |
| `DEVICEID` | `B586` | ID unik device |
| `REGNO` | `B 7684 TAA` | Nomor polisi kendaraan |
| `VEC_CODE` | `TJ 0586` | Kode kendaraan Transjakarta |
| `NET` | `2G` | Tipe jaringan (2G/2G3G) |
| **`DIST_TOL`** | **`80`** | **Tolerance jarak geofence (meter)** |
| **`HEAD_TOL`** | **`40`** | **Tolerance heading geofence (derajat)** |
| **`LED`** | **`RG`** | **Tipe LED: R=Red only, RG=Red-Green dual** |
| `ROUTENUMBER` | `~` | Kode rute aktif (`~` = belum dipilih) |
| `ROUTETEXT` | `~` | Nama rute aktif (`~` = belum dipilih) |

---

## TJBX.txt

> Dibaca oleh: `TJBX.exe`
> Path di device: `\TJBX.txt` (root)

```xml
<?xml version="1.0" encoding="utf-8"?>
<Configuration>
  <BTPort>VSP1</BTPort>
  <RTPort>COM5</RTPort>
  <Screens>
    <Screen id="1">
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>128</Width>
      <Height>32</Height>
      <FontSize>28</FontSize>
      <Speed>2</Speed>
      <BTID>$100</BTID>
    </Screen>
    <Screen id="2">
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$000</BTID>
    </Screen>
    <Screen id="3">
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$100</BTID>
    </Screen>
    <Screen id="4">
      <DeviceType>UgU=</DeviceType>
      <ColorType>2</ColorType>
      <Width>96</Width>
      <Height>16</Height>
      <FontSize>12</FontSize>
      <Speed>4</Speed>
      <BTID>$100</BTID>
    </Screen>
  </Screens>
</Configuration>
```

### Detail Field per Element

#### Root Configuration

| Field | Nilai | Keterangan |
|---|---|---|
| **`BTPort`** | **`VSP1`** | **Serial port ke LED hardware** (BX-5 protocol, **@ 57600 baud**) |
| **`RTPort`** | **`COM5`** | **Serial port input** (menerima simple text dari AUTORUN, **@ 2400 baud**) |

#### Screen Fields

| Field | Keterangan | Nilai di Config | Default (embedded) |
|---|---|---|---|
| `DeviceType` | Tipe chip controller (Base64) | `UgU=` (R5 = BX-5) | `VQI=` (U2 = BX-U2) |
| `ColorType` | Tipe warna display | `2` (RG dual-color) | `1` (monochrome) |
| `Width` | Lebar display (pixel) | `128` / `96` | `64` |
| `Height` | Tinggi display (pixel) | `32` / `16` | `16` |
| `FontSize` | Ukuran font (pixel) | `28` / `12` | `12` |
| `Speed` | Kecepatan scroll | `2` / `4` | `2` |
| `BTID` | Board Target ID | `$100` / `$000` | `$000` |

#### ColorType Values

| Value | Tipe | Encoding Method | Keterangan |
|---|---|---|---|
| `1` | Monochrome | `EncodeColorR()` | Satu warna saja (merah) |
| `2` | Dual-color RG | `EncodeColorRG()` | Merah + Hijau (bisa kuning) |
| `3` | Full color | `EncodeColor565()` | RGB565 (16-bit per pixel) |

#### DeviceType Decoding

| Base64 | Decoded | Hex | Chip |
|---|---|---|---|
| `UgU=` | `R` + `0x05` | `52 05` | **ONBON BX-5 series** |
| `VQI=` | `U` + `0x02` | `55 02` | **ONBON BX-U2 series** |

### Screen Layout di Bus

```mermaid
graph TB
    subgraph Bus["🚌 Bus Transjakarta"]
        subgraph Front["Depan Bus"]
            S1["Screen 1<br/>BTID: $100<br/>128×32 px<br/>Font: 28<br/>Speed: 2 (lambat)"]
        end

        subgraph Inside["Dalam Bus"]
            S2["Screen 2<br/>BTID: $000<br/>96×16 px<br/>Font: 12<br/>Speed: 4 (cepat)"]
        end

        subgraph SideL["Samping Kiri"]
            S3["Screen 3<br/>BTID: $100<br/>96×16 px<br/>Font: 12<br/>Speed: 4"]
        end

        subgraph SideR["Samping Kanan"]
            S4["Screen 4<br/>BTID: $100<br/>96×16 px<br/>Font: 12<br/>Speed: 4"]
        end
    end

    style S1 fill:#ff6b35,color:#fff
    style S2 fill:#2196F3,color:#fff
    style S3 fill:#4CAF50,color:#fff
    style S4 fill:#4CAF50,color:#fff
```

---

## PISDATA.txt Format

> Dibaca oleh: `AUTORUN.EXE`
> Path di device: `Flash Disk\pisdata.txt`

### Format per Baris

```
ROUTE_CODE,LONGITUDE,LATITUDE,HEADING,DISPLAY_TEXT,AUDIO_FILE
```

| Field | Tipe | Contoh | Keterangan |
|---|---|---|---|
| `ROUTE_CODE` | String | `1K` | Kode rute (match dengan ROUTENUMBER) |
| `LONGITUDE` | Double | `106.895736` | Longitude waypoint |
| `LATITUDE` | Double | `-6.367360` | Latitude waypoint (negatif = selatan) |
| `HEADING` | Int | `173` | Arah heading (0-360 derajat) |
| `DISPLAY_TEXT` | String | `Menuju Buperta Cibubur` | Teks untuk running text display |
| `AUDIO_FILE` | String | `Menuju Buperta Cibubur.wav` | Nama file WAV di folder VOC/ |

### Contoh Data

```csv
1K,106.894173,-6.368105,21,Selamat Datang di Rute 1K,WELCOME.wav
1K,106.815874,-6.224912,320,Menuju Direktorat Jenderal Pajak,Menuju Direktorat Jenderal Pajak.wav
1K,106.799195,-6.24309,120,Tujuan Akhir Blok M,1K BLOK M.wav
```

---

## ROUTELIST.txt Format

> Dibaca oleh: `AUTORUN.EXE`
> Path di device: `Flash Disk\ROUTELIST.txt`

### Format per Baris

```
ROUTE_CODE,ROUTE_NAME
```

### Contoh Data

```csv
TJ,Menuju Depo
1A,PIK 2 - PIK Avenue via Nice
1K,Cibubur - Blok M
1T,Cibubur - Balai Kota
B13,Bekasi Barat - Blok M
FS,Airport Free Shuttle Bus
```

### Rute Spesial

| Kode | Nama | Keterangan |
|---|---|---|
| `TJ` | Menuju Depo / Persiapan Layanan / dll | Status non-operasional |
| `TGS` | PENUGASAN (ROMBONGAN) | Rombongan |
| `V1` | ROMBONGAN VIP | VIP |
| `V2` | ROMBONGAN VVIP | VVIP |
| `KA` | Khusus Pengguna Ancol | Khusus |

---

## Virtual Serial Port (vspd.dll)

> Driver virtual serial port untuk Windows CE
> Membuat pasangan port virtual yang terhubung

### Exported Functions

| Function | Keterangan |
|---|---|
| `VSP_Init` | Inisialisasi virtual serial port |
| `VSP_Open` | Buka virtual port |
| `VSP_Read` | Baca data dari virtual port |
| `VSP_Write` | Tulis data ke virtual port |
| `VSP_Close` | Tutup virtual port |
| `VSP_IOControl` | IO control |
| `VSP_Deinit` | Deinit driver |
| `COM_Init/Open/Read/Write/Close` | COM port interface |

### Port Bridge

```
VSP0 (AUTORUN writes @ 2400 baud) ←→ COM5 (TJBX reads @ 2400 baud)
```

Data yang ditulis AUTORUN ke VSP0 muncul di COM5 yang dibaca TJBX.

### Ringkasan Semua Baud Rate

| Port | Baud Rate | Aplikasi | Keterangan |
|---|---|---|---|
| COM2 (GPS) | **4800** | AUTORUN | NMEA standard |
| COM1 (Reader) | **9600** | AUTORUN | Card reader |
| VSP0 → COM5 | **2400** | AUTORUN → TJBX | Simple text protocol |
| BTPort (VSP1) | **57600** | TJBX → LED | BX-5 binary protocol |
| COM8 (GSM) | **115200** | AUTORUN | Modem AT commands |
