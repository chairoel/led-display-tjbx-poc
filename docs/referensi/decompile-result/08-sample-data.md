# Sample Data — Running Text yang Dikirim ke LED Display

> Contoh data real berdasarkan konfigurasi aktual di project ini
> (BUSTRACKINI.txt, TJBX.txt, PISDATA.txt, ROUTELIST.txt).

## Konfigurasi Aktif

```
Device  : B586 (TJ 0586)
LED     : RG (dual-color)
Screens : 4 unit (1 front, 1 indoor, 2 side)
Route   : 1K (Cibubur - Blok M)
Baud    : 2400 (AUTORUN → TJBX via VSP0/COM5)
          57600 (TJBX → LED hardware via BTPort)
```

## Skenario: Bus Rute 1K Mendekati Halte

Bus sedang di rute **1K (Cibubur - Blok M)**, GPS mendeteksi posisi
mendekati waypoint "Menuju Blok M" (jarak < 80m, heading cocok).

---

### 1. Raw Serial Data (AUTORUN → TJBX via VSP0)

Data yang dikirim AUTORUN.EXE melalui serial port VSP0 sebagai **satu string**:

```
$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
```

#### Hex dump dari string di atas

```
24 30 30 30 7E 4D 65 6E 75 6A 75 20 42 6C 6F 6B   $000~Menuju Blok
20 4D 25 24 31 30 30 7E 31 4B 7C 7E 43 69 62 75    M%$100~1K|~Cibu
62 75 72 20 2D 20 42 6C 6F 6B 20 4D 25 24 32 30   bur - Blok M%$20
30 7E 31 4B 7C 7E 43 69 62 75 72 20 2D 20 42 6C   0~1K|~Cibubur - Bl
6F 6B 20 4D 25                                      ok M%
```

**Total: 69 bytes**

---

### 2. Parsing per Frame

TJBX.exe membaca serial, split berdasarkan `$` (start) dan `%` (end):

#### Frame 1 — Indoor Display

```
Raw   : $000~Menuju Blok M%
BTID  : $000  → target: Indoor (Screen 2)
Color : ~ (0x7E) → Kuning (Yellow)
Static: (kosong)
Dynamic: Menuju Blok M
```

| Byte | Hex | Char | Keterangan |
|------|-----|------|------------|
| 0 | `24` | `$` | Start marker |
| 1 | `30` | `0` | BTID digit 1 |
| 2 | `30` | `0` | BTID digit 2 |
| 3 | `30` | `0` | BTID digit 3 |
| 4 | `7E` | `~` | Color escape: Yellow |
| 5-17 | `4D 65 6E...` | `Menuju Blok M` | Dynamic text (13 chars) |
| 18 | `25` | `%` | End terminator |

Ditampilkan di **Screen 2** (96 x 16 px, font 12, speed 4):

```
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│                           M e n u j u   B l o k   M  →→→                                     │
│                          (kuning, scrolling ke kiri)                                           │
└────────────────────────────────────────────────────────────────────────────────────────────────┘
  96 pixel wide × 16 pixel high
```

#### Frame 2 — Side Display

```
Raw   : $100~1K|~Cibubur - Blok M%
BTID  : $100  → target: Side (Screen 1, 3, 4)
Color1: ~ (0x7E) → Kuning
Static: 1K|
Color2: ~ (0x7E) → Kuning
Dynamic: Cibubur - Blok M
```

| Byte | Hex | Char | Keterangan |
|------|-----|------|------------|
| 0 | `24` | `$` | Start marker |
| 1-3 | `31 30 30` | `100` | BTID: Side |
| 4 | `7E` | `~` | Color: Yellow (static) |
| 5 | `31` | `1` | Static text |
| 6 | `4B` | `K` | Static text |
| 7 | `7C` | `\|` | Separator static/dynamic |
| 8 | `7E` | `~` | Color: Yellow (dynamic) |
| 9-24 | `43 69 62...` | `Cibubur - Blok M` | Dynamic text (16 chars) |
| 25 | `25` | `%` | End terminator |

Ditampilkan di **Screen 1** (128 x 32 px, font 28, speed 2):

```
┌────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
│  1K │   C i b u b u r   -   B l o k   M  →→→                                                                                     │
│     │  (kuning, scrolling ke kiri, font besar)                                                                                     │
│(fix)│                                                                                                                              │
└────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
  128 pixel wide × 32 pixel high
```

Dan juga di **Screen 3 dan 4** (96 x 16 px, font 12, speed 4):

```
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│ 1K │  C i b u b u r   -   B l o k   M  →→→                                                   │
│(fix)  (kuning, scrolling, font kecil)                                                          │
└────────────────────────────────────────────────────────────────────────────────────────────────┘
  96 pixel wide × 16 pixel high
```

#### Frame 3 — Front/Rear Display

```
Raw   : $200~1K|~Cibubur - Blok M%
BTID  : $200  → target: Front/Rear
Color1: ~ (0x7E) → Kuning
Static: 1K|
Color2: ~ (0x7E) → Kuning
Dynamic: Cibubur - Blok M
```

> Catatan: Dalam konfigurasi TJBX.txt project ini, **tidak ada screen dengan
> BTID $200**. Frame ini akan di-skip/ignore oleh TJBX.exe. Kemungkinan
> display depan/belakang tidak terpasang pada bus B586 ini.

---

### 3. Variasi Skenario Lain

#### Skenario A — Rute PIK (1A), mendekati Shelter NICE

```
$000~Menuju NICE%$100~1A|~PIK 2 - PIK Avenue via Nice%$200~1A|~PIK 2 - PIK Avenue via Nice%
```

Hex:
```
24 30 30 30 7E 4D 65 6E 75 6A 75 20 4E 49 43 45   $000~Menuju NICE
25 24 31 30 30 7E 31 41 7C 7E 50 49 4B 20 32 20   %$100~1A|~PIK 2
2D 20 50 49 4B 20 41 76 65 6E 75 65 20 76 69 61   - PIK Avenue via
20 4E 69 63 65 25 24 32 30 30 7E 31 41 7C 7E 50    Nice%$200~1A|~P
49 4B 20 32 20 2D 20 50 49 4B 20 41 76 65 6E 75   IK 2 - PIK Avenu
65 20 76 69 61 20 4E 69 63 65 25                   e via Nice%
```

**Total: 91 bytes**

#### Skenario B — Pesan darurat dengan warna merah

```
$000{PERHATIAN!}Menuju Halte Berikutnya%$100~1K|{DARURAT%
```

Hex:
```
24 30 30 30 7B 50 45 52 48 41 54 49 41 4E 21 7D   $000{PERHATIAN!}
4D 65 6E 75 6A 75 20 48 61 6C 74 65 20 42 65 72   Menuju Halte Ber
69 6B 75 74 6E 79 61 25 24 31 30 30 7E 31 4B 7C   ikutnya%$100~1K|
7B 44 41 52 55 52 41 54 25                         {DARURAT%
```

**Total: 57 bytes**

Tampilan:

```
Indoor (Screen 2):
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│  PERHATIAN!  Menuju Halte Berikutnya  →→→                                                     │
│  (MERAH)     (HIJAU, scrolling)                                                                │
└────────────────────────────────────────────────────────────────────────────────────────────────┘

Side (Screen 1, 3, 4):
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│ 1K │  D A R U R A T  →→→                                                                      │
│(kng)  (MERAH, scrolling)                                                                       │
└────────────────────────────────────────────────────────────────────────────────────────────────┘
```

#### Skenario C — Status non-rute (Menuju Depo)

```
$000~Menuju Depo%$100~TJ|~Menuju Depo%
```

Hex:
```
24 30 30 30 7E 4D 65 6E 75 6A 75 20 44 65 70 6F   $000~Menuju Depo
25 24 31 30 30 7E 54 4A 7C 7E 4D 65 6E 75 6A 75   %$100~TJ|~Menuju
20 44 65 70 6F 25                                    Depo%
```

**Total: 38 bytes**

#### Skenario D — Rute panjang (Bekasi - Blok M)

```
$000~Menuju Halte Cipinang%$100~B13|~Bekasi Barat - Blok M%$200~B13|~Bekasi Barat - Blok M%
```

**Total: 91 bytes**

#### Skenario E — Persiapan layanan (tidak ada info halte)

```
$000~Persiapan Layanan%$100~TJ|~Persiapan Layanan%
```

**Total: 50 bytes**

---

### 4. Mapping Frame ke Screen Config

```mermaid
flowchart TB
    subgraph INPUT["Serial Input dari AUTORUN"]
        F1["Frame 1<br/>$000~Menuju Blok M%"]
        F2["Frame 2<br/>$100~1K|~Cibubur - Blok M%"]
        F3["Frame 3<br/>$200~1K|~Cibubur - Blok M%"]
    end

    subgraph TJBX["TJBX.exe Parse dan Route"]
        P1["BTID $000<br/>match Screen 2"]
        P2["BTID $100<br/>match Screen 1, 3, 4"]
        P3["BTID $200<br/>no match - skip"]
    end

    subgraph LED["LED Displays"]
        S2["Screen 2 Indoor<br/>96x16 px, font 12<br/>WriteProgram"]
        S1["Screen 1 Front<br/>128x32 px, font 28<br/>WriteProgram"]
        S3["Screen 3 Side-1<br/>96x16 px, font 12<br/>WriteProgram"]
        S4["Screen 4 Side-2<br/>96x16 px, font 12<br/>WriteProgram"]
        SKIP["Discarded"]
    end

    F1 --> P1 --> S2
    F2 --> P2
    P2 --> S1
    P2 --> S3
    P2 --> S4
    F3 --> P3 --> SKIP

    style F1 fill:#2196F3,color:#fff
    style F2 fill:#FF9800,color:#fff
    style F3 fill:#9E9E9E,color:#fff
    style SKIP fill:#9E9E9E,color:#fff
    style S2 fill:#4CAF50,color:#fff
    style S1 fill:#4CAF50,color:#fff
    style S3 fill:#4CAF50,color:#fff
    style S4 fill:#4CAF50,color:#fff
```

---

### 5. Tabel Referensi Karakter Khusus

| Char | Hex | Nama | Fungsi dalam protokol |
|------|-----|------|-----------------------|
| `$` | `0x24` | Dollar sign | Start marker frame |
| `%` | `0x25` | Percent | End terminator frame |
| `~` | `0x7E` | Tilde | Color escape: Yellow |
| `{` | `0x7B` | Left brace | Color escape: Red |
| `}` | `0x7D` | Right brace | Color escape: Green |
| `\|` | `0x7C` | Pipe | Separator static/dynamic text |
| `0`-`9` | `0x30`-`0x39` | Digits | BTID encoding |

### 6. Tabel BTID Lengkap

| BTID | Hex bytes | Target |
|------|-----------|--------|
| `$000` | `24 30 30 30` | Indoor |
| `$100` | `24 31 30 30` | Side |
| `$200` | `24 32 30 30` | Front/Rear |
| `$300` | `24 33 30 30` | Rear route code (LOW_ENTRY) |
| `$400` | `24 34 30 30` | Other LOW_ENTRY |
