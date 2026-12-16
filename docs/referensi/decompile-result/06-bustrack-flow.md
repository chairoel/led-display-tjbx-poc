# AUTORUN.EXE (BUSTRACK) — Flow Ringkasan

> Flow utama BUSTRACK app dari boot hingga kirim running text.
> Hanya ringkasan flow, detail ada di dokumen lain.

## Info Binary

| Properti | Detail |
|---|---|
| Product | Integrated BRT System V.2.3-RG - Build 72 |
| PDB | `D:\SOURCECODE\CSWEB_SMARTDEV\BUSWAYTRACK_LAST\SmartDeviceProject1\obj\Release\BUSTRACK.pdb` |
| Namespace | `BUSTRACK` |
| Main Class | `Form1` (Windows Forms) |
| Entry | `Program.Main()` |

## Boot Flow

```mermaid
flowchart TD
    A["🔌 Liliput Power On"] --> B["AUTORUN.EXE start"]
    B --> C["Tampilkan:<br/>'Booting, mohon tunggu...'"]
    C --> D["PlaySound('welcome.wav')"]
    D --> E["Baca BUSTRACKINI.txt<br/>(GPS port, GSM port, device ID, dll)"]
    E --> F["Baca PISDATA.txt<br/>(waypoint geofence)"]
    F --> G["Baca ROUTELIST.txt<br/>(daftar rute)"]
    G --> H["Init Serial Ports"]

    H --> I["Open _spGPS (COM2, 4800)"]
    H --> J["Open _spGSM (COM8, 115200)"]
    H --> K["Open _spReader (COM1, 9600)"]
    H --> L["Open _spRT (VSP0, 2400)<br/>Running Text port"]

    I --> M["Start timer loops"]
    J --> M
    K --> M
    L --> M

    M --> N["_tmrInit_Tick:<br/>Init GSM modem"]
    N --> O["AT+CFUN, AT+CMGF,<br/>AT+CPMS, AT^SYSCFG"]
    O --> P["Open GPRS:<br/>AT^IPINIT(APN),<br/>AT^IPOPEN(TCP)"]
    P --> Q["✅ System Ready"]

    style A fill:#2196F3,color:#fff
    style Q fill:#4CAF50,color:#fff
```

## Main Loop — GPS → Geofence → Running Text

```mermaid
flowchart TD
    A["_spGPS_DataReceived()"] --> B{"NMEA sentence?"}
    B -->|$GPRMC| C["Parse: lat, lon,<br/>speed, heading,<br/>datetime"]
    B -->|$GPGGA| D["Parse: altitude,<br/>fix quality"]
    B -->|$GPGSA| E["Parse: fix type<br/>(No Fix/2D/3D)"]

    C --> F["Update UI labels:<br/>gpslat, gpslon,<br/>heading, speed"]

    F --> G["timer1_Tick / timer2_Tick<br/>(periodic loop)"]

    G --> H["Cek mode operasi:<br/>JALAN NORMAL /<br/>JALAN PELAN /<br/>MAX 5 KMH / STOP"]

    H --> I{"Rute terpilih?<br/>(routenumber != '~')"}
    I -->|Tidak| J["Display: PILIH RUTE"]
    I -->|Ya| K["Loop PISDATA entries<br/>yang match routenumber"]

    K --> L["Hitung distance =<br/>haversine(gpslat, gpslon,<br/>waypoint.lat, waypoint.lon)"]
    L --> M["Hitung angledifference =<br/>abs(heading - waypoint.heading)"]

    M --> N{"distance ≤ distol (80m)<br/>AND<br/>angledifference ≤ headtol (40°)"}
    N -->|Ya ✅| O["GEOFENCE MATCH!"]
    N -->|Tidak| P["Lanjut ke<br/>waypoint berikutnya"]
    P --> K

    O --> Q["Set halte = waypoint.name"]
    Q --> R["Set pesanrtindoor =<br/>'Menuju {halte}'<br/>atau waypoint.displayText"]
    R --> S["Set pesanrtsamping =<br/>staticleft + pesanrtindoor"]
    S --> T["Call sendrunningtext()"]

    T --> U["Kirim ke _spRT:<br/>$000~{pesanrtindoor}%<br/>$100~{staticleft}{pesanrtsamping}%"]

    O --> V["Play voice:<br/>PlaySound(waypoint.audioFile,<br/>SND_FILENAME | SND_ASYNC)"]

    style O fill:#4CAF50,color:#fff
    style U fill:#ff6b35,color:#fff
```

## Variabel Kunci — Running Text

| Variabel | Tipe | Fungsi |
|---|---|---|
| `pesanrtindoor` | String | Pesan untuk indoor display (`$000`) |
| `pesanrtsamping` | String | Pesan untuk side display (`$100`) |
| `pesanrtindoorm1` | String | Pesan indoor sebelumnya (untuk cek perubahan) |
| `pesanrtsampingm1` | String | Pesan side sebelumnya |
| `staticleft` | String | Teks statis kiri (kode rute, misal "1K\|") |
| `runningtexttype` | String | Tipe format running text |
| `sendrunningtext` | Method | Fungsi yang menulis ke serial `_spRT` |

## Variabel Kunci — Geofence

| Variabel | Tipe | Fungsi |
|---|---|---|
| `pisdata` | Array | Data waypoint dari PISDATA.txt |
| `posisi` | Int | Index posisi/waypoint saat ini |
| `posisim1` | Int | Index posisi sebelumnya |
| `halte` | String | Nama halte/stop saat ini |
| `distance` | Double | Jarak ke waypoint (meter) |
| `distol` | Int | Tolerance jarak (dari DIST_TOL config, default 80m) |
| `headtol` | Int | Tolerance heading (dari HEAD_TOL config, default 40°) |
| `angledifference` | Method | Hitung selisih sudut heading |
| `deg2rad` / `rad2deg` | Method | Konversi derajat ↔ radian |

## Variabel Kunci — GPS & Server

| Variabel | Tipe | Fungsi |
|---|---|---|
| `gpslat`, `gpslon` | Double | Koordinat GPS saat ini |
| `heading` | Double | Arah heading (derajat) |
| `speed` | Double | Kecepatan (km/h) |
| `altitude` | Double | Ketinggian (meter) |
| `gpsdatetime` | DateTime | Waktu dari GPS |
| `deviceid` | String | ID device (dari config) |
| `vec_code` | String | Kode kendaraan |
| `regno` | String | Nomor polisi |
| `server_ip` | String | IP server tracking |
| `server_port` | Int | Port server |
| `datagps` | String | Data GPS mentah untuk dikirim |
| `cmdsenddata` | Method | Kirim data ke server via GPRS |

## Status Messages

```mermaid
graph TD
    subgraph Normal["Operasi Normal"]
        A["JALAN NORMAL"]
        B["JALAN PELAN"]
        C["MAX 5 KMH / STOP"]
    end

    subgraph Special["Status Khusus"]
        D["PENGISIAN BAHAN BAKAR"]
        E["ISI BBM/BBG"]
        F["GANGGUAN-TIDAK MELAYANI PENUMPANG"]
        G["MOHON MAAF, TIDAK MELAYANI PENUMPANG"]
        H["MAAF TIDAK MELAYANI PNP"]
        I["TIDAK MELAYANI PNP"]
    end

    subgraph System["Sistem"]
        J["Booting, mohon tunggu..."]
        K["SYSTEM TEST"]
        L["SLMT DATANG"]
        M["PILIH RUTE"]
        N["CEK KEAKTIFAN SIMCARD!"]
        O["SIMCARD ERROR"]
    end
```

## Button Map (Form1 UI)

| Button | Label | Fungsi |
|---|---|---|
| `button1` | `PERGI/PULANG` | Toggle arah perjalanan |
| `button2` | `ISI BBM/BBG` | Set status isi bahan bakar |
| `button3` | `OPERASI` | Set status operasi |
| `button4` | `PILIH RUTE` | Buka pemilihan rute |
| `button5` - `button7` | (di panel route) | Navigasi pemilihan rute |
| `button8` | `SYSTEM TEST` | Test LED display |
| `button9` | `SLMT DATANG` | Kirim pesan selamat datang |
| `button10` | (blink toggle) | Toggle blink/warna |
| `button11` | `WARNA` | Toggle warna display |
| `button12` | (di panel) | Aksi lain |
| `button18` | `PANIC BUTTON` | Tombol darurat |
