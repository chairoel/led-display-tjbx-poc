# Format Running Text (Simple Text Protocol)

> Protokol teks sederhana yang dikirim AUTORUN.EXE ke TJBX.exe via serial.
> Ini adalah format **intermediate** antara BUSTRACK dan LED controller.

## Format Frame

```
$<BTID><color_escape><static_text><color_escape><dynamic_text>%
```

### Komponen

| Komponen | Keterangan | Contoh |
|---|---|---|
| `$` | Start marker (bagian dari BTID) | `$` |
| `BTID` | Board Target ID (3 digit) | `000`, `100`, `200` |
| Color Escape | Karakter warna | `~`, `{`, `}` |
| Static Text | Teks statis (kode rute) | `1K\|` |
| Color Escape | Warna untuk dynamic text | `~` |
| Dynamic Text | Teks bergerak (nama halte) | `Menuju Blok M` |
| `%` | End/terminator frame | `%` |

### BTID Mapping

| BTID | Target Display | Posisi di Bus |
|---|---|---|
| `$000` | **Indoor** | Dalam bus (untuk penumpang) |
| `$100` | **Side** | Samping bus (luar) |
| `$200` | **Front/Rear** | Depan dan belakang bus |
| `$300` | **Rear Route Code** | Khusus kode rute di belakang (LOW_ENTRY) |
| `$400` | **Other LOW_ENTRY** | Frame tambahan LOW_ENTRY |

### Color Escape Characters

| Char | Warna | Keterangan |
|---|---|---|
| `~` | **Kuning** (Yellow) | Default — campuran R+G pada LED dual-color |
| `{` | **Merah** (Red) | Hanya Red LED |
| `}` | **Hijau** (Green) | Hanya Green LED |

### Karakter Khusus

| Char | Fungsi |
|---|---|
| `*` | Wildcard (ditemukan di `*~{}` string) |
| `\|` | Separator antara static text dan dynamic text |

## Contoh Frame

### Single Frame (Indoor saja)

```
$000~Menuju Blok M%
```

Breakdown:
- `$000` → target: indoor display
- `~` → warna kuning
- `Menuju Blok M` → teks yang ditampilkan
- `%` → end frame

### Multi Frame (Indoor + Side + Front)

```
$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
```

Breakdown:
```
Frame 1: $000~Menuju Blok M%
  → Indoor: "Menuju Blok M" (kuning)

Frame 2: $100~1K|~Cibubur - Blok M%
  → Side: "1K|" (kuning, statis) + "Cibubur - Blok M" (kuning, scroll)

Frame 3: $200~1K|~Cibubur - Blok M%
  → Front: "1K|" (kuning, statis) + "Cibubur - Blok M" (kuning, scroll)
```

### Dengan Warna Berbeda

```
$000{PERHATIAN!}Menuju Halte Berikutnya%$100~1K|{Cibubur - Blok M%
```

Breakdown:
```
Frame 1: $000{PERHATIAN!}Menuju Halte Berikutnya%
  → Indoor: "PERHATIAN!" (merah) + "Menuju Halte Berikutnya" (hijau)

Frame 2: $100~1K|{Cibubur - Blok M%
  → Side: "1K|" (kuning, statis) + "Cibubur - Blok M" (merah, scroll)
```

## Flow Parsing di TJBX.exe

```mermaid
flowchart TD
    A["Receive serial data<br/>dari RTPort"] --> B["Buffer incoming bytes"]
    B --> C{"Cari '$' marker"}
    C -->|Found| D["Parse BTID<br/>(3 chars setelah $)"]
    D --> E{"Cari '%' terminator"}
    E -->|Found| F["Extract frame content<br/>(antara BTID dan %)"]
    F --> G["Parse color escapes<br/>(~, {, })"]
    G --> H{"Static text ada?<br/>(ada '|' separator)"}
    H -->|Ya| I["Split static + dynamic"]
    H -->|Tidak| J["Semua = dynamic text"]
    I --> K["Match BTID ke Screen config"]
    J --> K
    K --> L{"Screen ditemukan?"}
    L -->|Ya| M["WriteProgram()<br/>ke screen tersebut"]
    L -->|Tidak| N["Skip / ignore"]
    C -->|Not found| B

    style A fill:#2196F3,color:#fff
    style M fill:#4CAF50,color:#fff
```

## Mapping BTID ke Screen Config

Dari `TJBX.txt` aktual di project ini:

| Screen ID | BTID | Dimensi | Font | Speed | Posisi |
|---|---|---|---|---|---|
| 1 | `$100` | 128 × 32 | 28 | 2 | Depan bus (besar) |
| 2 | `$000` | 96 × 16 | 12 | 4 | Dalam bus |
| 3 | `$100` | 96 × 16 | 12 | 4 | Samping 1 |
| 4 | `$100` | 96 × 16 | 12 | 4 | Samping 2 |

> **Catatan:** Screen 1, 3, dan 4 berbagi BTID `$100`. Artinya ketika frame
> `$100~text%` dikirim, **ketiga screen** akan menampilkan konten yang sama.
> Tapi karena dimensi Screen 1 berbeda (128×32 vs 96×16), rendering bitmap
> dilakukan per-screen sesuai konfigurasi masing-masing.

## Perbandingan dengan OBU Android

| Aspek | Liliput (AUTORUN → TJBX) | OBU Android |
|---|---|---|
| Format | `$000~text%$100~text%$200~text%` | **Identik** |
| Color codes | `~` `{` `}` | **Identik** |
| Terminator | `%` | **Identik** |
| BTID | `$000` indoor, `$100` side, `$200` front | **Identik** |
| Separator static\|dynamic | `\|` | **Identik** |
| Bus type support | Hanya STANDARD (1 send) | STANDARD, ARTICULATED, LOW_ENTRY |
| Baud rate (simple text) | **2400 baud** (AUTORUN → TJBX) | **2400 baud** (OBU → LED) |
| Baud rate (ke hardware) | **57600 baud** (TJBX → BX-5 LED) | 2400 baud (direct to LED) |
| Transport | Serial → TJBX adapter → BX-5 | Serial direct / USB |
