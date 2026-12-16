# Celah yang masih perlu dicek

**Dicatat**: 14 Desember 2026, 16:03. **Koreksi BTID**: 14 Desember 2026, 16:15.
**HEAD `led-display-poc`**: `c0eb765` (`test: lock the BX-5 ping frame the panel accepted`), di atas `9560aef` (filter BTID) dan `0d300e9` (dua area statis + berjalan). Pemetaan screen 1 → `$200` ada di kerjaan lokal, belum di-commit.
**Panel uji**: BX-5U1, alamat controller 3 (= screen 3), 64×16 mono, port Android `ttysWK2`, 57600 8N1.
**Sumber aturan screen**: [`TJBX.txt`](../../konfigurasi/TJBX.txt). Yang dipakai hanya `id` → `BTID`. Width, Height, FontSize, Speed, ColorType, dan DeviceType tetap **tidak** dipakai sebagai parameter kirim (keputusan 14 Des 15:43). `$100` untuk screen 3 dan 4. `$200` untuk screen 1 (lebar 128). `$000` untuk screen 2.

Dokumen ini mencatat apa yang belum tertutup setelah H1–H5 di [09-hardware-test-belum-teruji.md](09-hardware-test-belum-teruji.md). Bukan daftar pekerjaan baru.

---

## Ringkas

✅ sudah selesai atau sudah diputuskan (tidak perlu diubah). ❌ belum. Semua jam di kolom Waktu adalah 14 Desember 2026.

| | # | Hal | Status | Perlu tindakan? | Waktu |
|---|---|---|---|---|---|
| ✅ | 1 | Filter BTID screen 3 hanya `$100` | Dikonfirmasi di screen 3. `$000` dan `$200` tidak mengubah panel | Tidak. Jangan diubah | Kode 15:49. Panel 16:20 |
| ✅ | 2 | Font Android ≠ Tahoma GDI+; default kode 14 px, TJBX.txt 12 px | Untuk saat ini ikut kode: **14 px** di `Bx5ScreenConfig`. Tidak disamakan ke 12 atau ke Tahoma GDI+ | Tidak. Jangan diubah | 16:22 |
| ✅ | 3 | Gagal RDB / GMV hanya peringatan, alur lanjut | **Diperbaiki di kode**: SRD/RDB/GMV tanpa balasan (timeout) membatalkan kiriman. NACK tetap peringatan. **Jalur sukses dites 16:41 di `ttysWK2`: SFT → SRD → RDB → GMV → SWF → WFB → EFT semua ACK, 1912 ms.** Cabang timeout RDB/GMV belum terpicu di panel | Kirim teks berbeda untuk lihat mata. Tes memori penuh tetap belum bisa | Kode 14 Des sore. Tes 16:41 |
| ✅ | 4 | Blok tulis 512 vs 1024 di C# | **Tertutup.** Panel menerima 512; file 1348 B tampil utuh | Tidak. Jangan diubah | 15:05 |
| ✅ | 5 | `$100` = screen 3 dan 4. `$200` = screen 1 (lebar 128) | Dikonfirmasi. `TJBX.txt` salah hanya di screen 1 | Tidak untuk panel uji | 16:15 |
| ✅ | 6 | TJBX menulis `$100` ke screen 3 dan 4 sekaligus, `$200` hanya ke screen 1; Android hanya ke satu alamat | Diputuskan ditunda. Tidak dicek sampai ada lebih dari satu panel | Tidak, sampai kabelnya membawa lebih dari satu panel | Ditunda 16:03. Pemetaan dikoreksi 16:15 |
| ✅ | 7 | `connect()` melaporkan Connected walau Ping timeout | **Diperbaiki di kode**: Ping timeout/I/O error = `connect()` gagal dan port ditutup. **Port salah `ttysWK4` dites 16:36: gagal dengan benar.** Port benar `ttysWK2` dites 16:41: connect hijau dan kirim teks sukses | Tidak ada, kecuali lihat mata dengan teks berbeda (poin 3) | Ditemukan 14:36. Kode 14 Des sore. Tes 16:36 dan 16:41 |
| ✅ | 8 | Kartu BX-5 Screen Config masih teks (Phase 3c) | **Dikerjakan**: width, height, font, alamat, color type, speed bisa diedit; terkunci selagi terhubung. Kompilasi dan tes batas nilai lolos; belum dilihat di perangkat | Lihat di perangkat, lalu commit (bersama Baud Rate Sweep di file yang sama atau terpisah) | Kode 14 Des sore |
| ✅ | 9 | Dokumen plan ada yang basi | `08` dan `PROGRESS` dirapikan. Tabel draf di `00` dibiarkan | Tidak. Jangan ubah kolom 1024 di `00` menjadi perintah kode | Dicatat 16:03. Dirapikan 16:24 |
| ❌ | 10 | Baud Rate Sweep belum di-commit | Di luar protokol kirim | Commit terpisah kalau mau disimpan | Keputusan commit terpisah 16:03. Belum di-commit |

APK yang terpasang di A10ST (install 14 Des ~15:46) dibuat **sebelum** commit font 14 px. Perangkat itu masih menjalankan font **12 px** plus filter BTID. Commit `9560aef` dan `c0eb765` belum di-install ulang.

---

## ✅ 1. Filter BTID screen 3 hanya `$100` — dikonfirmasi 16:20

### Aturan

TJBX mengambil 4 karakter pertama pesan (`$000`, `$100`, `$200`) lalu hanya menulis program ke screen yang `BTID`-nya sama. Sumber: [Program.cs L236–L266](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs#L236-L266).

```csharp
foreach (KeyValuePair<int, BxScreen> screen in _screens)
{
    if (screen.Value.BTID == text2)
    {
        // bangun program, lalu
        screen.Value.Connect();
        try
        {
            screen.Value.WriteProgram(list2);
        }
        // ...
        screen.Value.Disconnect();
    }
}
```

Alamat RS-485 screen sama dengan `id` di XML (2 byte little-endian). Sumber: [Configuration.cs L74–L76](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Configuration.cs#L74-L76).

```csharp
FrameBuilder frameBuilder = new FrameBuilder();
frameBuilder.AppendInt(id, 2);
bxScreen.ControllerAddress = frameBuilder.Buffer;
```

Pasangan yang berlaku:

| Screen id = alamat | Lebar | BTID | Bagian UI Android |
|---|---|---|---|
| 1 | 128 | `$200` | Front/Rear |
| 2 | 96 | `$000` | Indoor |
| 3 | 96 | `$100` | Side |
| 4 | 96 | `$100` | Side |

`$100` memang untuk screen 3 dan 4. Kedua baris itu di `TJBX.txt` sudah benar dan tidak diubah. Yang keliru hanya screen 1: file sempat menulis `$100`, padahal layar lebar 128 memakai `$200`. Catatan lama di [decompile-result](../../decompile-result/) dan [plan-poc-tjbx](../../plan-poc-tjbx/) masih menyalin `$100` untuk screen 1.

Panel uji adalah screen 3. Hanya teks bagian **Side (`$100`)** yang boleh mengubahnya. Screen 4 memakai BTID yang sama, tetapi tidak ada di jalur uji ini.

### Kenapa sebelumnya semua awalan mengubah panel

Sebelum `9560aef`, `Bx5TextSegments` menggabungkan setiap section yang aktif (Indoor + Side + Front/Rear) menjadi satu program, lalu `Bx5Adapter.sendText` selalu mengirimnya ke `controllerAddress` (default 3). Awalan `$000` / `$100` / `$200` hanya label di UI, bukan filter tujuan.

### Kode sekarang

```12:30:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/model/TjbxScreens.kt
object TjbxScreens {

    private val btidById = mapOf(
        1 to DisplayTarget.FRONT_REAR.prefix,  // $200, layar lebar 128
        2 to DisplayTarget.INDOOR.prefix,      // $000
        3 to DisplayTarget.SIDE.prefix,        // $100
        4 to DisplayTarget.SIDE.prefix,        // $100
    )

    fun btidOf(screenId: Int): String? = btidById[screenId]

    fun section(payload: RunningTextPayload, btid: String): SectionPayload? = when (btid) {
        DisplayTarget.INDOOR.prefix -> payload.indoor
        DisplayTarget.SIDE.prefix -> payload.side
        DisplayTarget.FRONT_REAR.prefix -> payload.frontRear
        else -> null
    }
}
```

Awalan UI:

```3:7:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/model/DisplayTarget.kt
enum class DisplayTarget(val prefix: String, val label: String) {
    INDOOR("\$000", "Indoor"),
    SIDE("\$100", "Side"),
    FRONT_REAR("\$200", "Front/Rear"),
}
```

Saat kirim, adapter mencari BTID screen, lalu hanya bagian itu yang dijadikan area. Kalau kosong, **tidak ada frame tulis** dan panel dibiarkan:

```242:273:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
            val screenId = screenConfig.controllerAddress
            val btid = TjbxScreens.btidOf(screenId)
                ?: return Result.failure(
                    IllegalArgumentException("Screen $screenId tidak ada di TJBX.txt"),
                )
            Log.i(TAG, "Screen $screenId listens to $btid; other prefixes are ignored")
            emitStatus("Screen $screenId hanya menerima $btid")
            val areas = Bx5TextSegments.fromPayload(
                payload = payload,
                btid = btid,
                // ...
            )
            if (areas.isEmpty()) {
                Log.w(TAG, "Screen $screenId ($btid) has no matching text; panel left unchanged")
                return Result.failure(
                    IllegalArgumentException(
                        "Screen $screenId hanya menerima $btid. Teks itu kosong, panel tidak diubah.",
                    ),
                )
            }
```

```35:35:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5TextSegments.kt
        val section = TjbxScreens.section(payload, btid)?.takeIf { it.enabled } ?: return emptyList()
```

Tes yang mengunci perilaku ini: `TjbxScreensTest`, `Bx5TextSegmentsTest` (`screen 3 keeps only the dollar 100 section`, `screen 3 btid skips indoor and front when side is empty`).

### Cara cek di panel

Panel yang terpasang adalah screen 3. `$100` juga milik screen 4, tetapi screen 4 tidak ada di jalur ini. `$200` milik screen 1 (lebar 128), jadi di alamat 3 bagian Front/Rear harus diabaikan.

- [x] Aturan BTID, 16:15: `$100` untuk screen 3 dan 4, `$200` untuk screen 1, `$000` untuk screen 2.
- [x] Dikonfirmasi pengguna di screen 3, 16:20. Hanya `$100` yang mengubah panel. `$000` dan `$200` tidak.
- [x] Screen 4 (`$100`) dan screen 1 (`$200`) tidak ikut cek kabel ini. Ditunda 16:03; pemetaan dikoreksi 16:15. Lihat bagian 6.

---

## ✅ 2. Font Android — untuk saat ini ikut kode 14 px

### Apa yang beda

TJBX mengukur dan menggambar dengan GDI+. Sumber: [Program.cs L252–L257](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs#L252-L257).

```csharp
FontMetrics fontMetrics = new FontMetrics(new Font("Tahoma", screen.Value.FontSize, FontStyle.Regular));
int num3 = fontMetrics.stringWidth(list[0].Text);
int num5 = 8 * Convert.ToInt32(Math.Ceiling((double)num3 / 8.0));
BxTextCaptionArea item = new BxTextCaptionArea(0, 0, num5, screen.Value.Height, screen.Value.ColorType, list[0].Color, screen.Value.FontSize, list[0].Text, 1, screen.Value.Speed);
BxTextCaptionArea item3 = new BxTextCaptionArea(num5, 0, screen.Value.Width - num5, screen.Value.Height, screen.Value.ColorType, list[1].Color, screen.Value.FontSize, list[1].Text, 4, screen.Value.Speed);
```

Android memakai nama `"Tahoma"`. Di perangkat yang tidak memasang font itu, `Typeface.create` jatuh ke font bawaan. Lebar teks lalu dibulatkan ke atas ke kelipatan **8 piksel**. "8 px" di sini adalah langkah pembulatan lebar area statis, **bukan** ukuran font.

```155:164:led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5ProgramFile.kt
    fun layoutAreas(textWidths: List<Int>, screenWidth: Int): List<AreaLayout> {
        return when (textWidths.size) {
            1 -> listOf(AreaLayout(0, screenWidth))
            2 -> {
                val staticWidth = 8 * Math.ceil(textWidths[0] / 8.0).toInt()
                require(staticWidth in 1 until screenWidth) {
                    "Static area width $staticWidth does not fit screen width $screenWidth"
                }
                listOf(AreaLayout(0, staticWidth), AreaLayout(staticWidth, screenWidth - staticWidth))
            }
```

```171:182:led-display-poc/app/src/main/kotlin/com/tije/led/poc/protocol/bx5/Bx5BitmapRenderer.kt
    fun measureCaptionWidth(
        text: String,
        fontSize: Int,
        fontName: String = DEFAULT_CAPTION_FONT,
    ): Int {
        val cleaned = text.replace("\n", "").replace("\r", "")
        val paint = TextPaint().apply {
            this.textSize = fontSize.toFloat()
            this.typeface = Typeface.create(fontName, Typeface.NORMAL)
            this.isAntiAlias = false
        }
        return paint.measureText(cleaned).toInt()
    }
```

`DEFAULT_CAPTION_FONT = "Tahoma"` (baris 24 file yang sama). Glyph yang digambar memakai paint yang sama di `renderCaptionPages`.

Akibat praktis: untuk teks yang sama, lebar area statis Android bisa 24 px sementara TJBX 32 px (atau sebaliknya), selisih satu atau dua kolom 8 px. Hurufnya sendiri juga bisa beda bentuk.

### Ukuran font yang dipakai sekarang

| Sumber | Font size |
|---|---|
| `TJBX.txt` screen 3 dan 4 | **12** |
| Default Android sebelum 14 Des sore | 12 |
| `Bx5ScreenConfig` di commit `9560aef` | **14** |
| APK yang terpasang ~15:46 | 12 (di-build sebelum nilai 14 masuk) |

```3:9:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/model/Bx5ScreenConfig.kt
data class Bx5ScreenConfig(
    val width: Int = 64,
    val height: Int = 16,
    val fontSize: Int = 14,
    val colorType: Int = 1,
    val controllerAddress: Int = 3,
    val scrollSpeed: Int = 4,
)
```

14 px ikut ter-commit bersama filter BTID di `9560aef`. `TJBX.txt` untuk screen 3 dan 4 masih 12.

**Keputusan 16:22:** untuk saat ini cukup seperti kode terakhir. `fontSize` tetap **14**. Jangan diturunkan ke 12, dan glyph tidak disamakan dengan Tahoma GDI+. APK yang terpasang ~15:46 masih 12 karena di-build sebelum nilai 14 masuk; itu urusan pemasangan ulang, bukan celah font yang masih terbuka.

Speed **bukan** celah terhadap `TJBX.txt` saat ini: screen 3 `<Speed>4</Speed>`, dan `scrollSpeed` Android juga 4. Sniff `1K|` / `Cibubur - Blok M` memakai speed 2 karena konfigurasi Windows saat sniff itu berbeda (default decompile `Configuration.Init` juga speed 2).

Perbandingan lebar area dan bentuk huruf dengan TJBX tidak dikerjakan sekarang. Tidak ada tes bitmap yang mengunci glyph. Tes layout yang ada memakai lebar sintetis (`panjang teks * 6`), bukan `measureCaptionWidth`.

---

## ✅ 3. Gagal RDB dan GMV hanya peringatan — diperbaiki, jalur sukses dites 16:41

> **Perbaikan (14 Des sore):** bagian "Android melanjutkan" di bawah menggambarkan kode **sebelum** perbaikan. Lihat "Sesudah perbaikan" sebelum "Akibat yang belum teruji".

### TJBX membatalkan tulis kalau langkah ini gagal atau memori tidak cukup

[`WriteProgram`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxScreen.cs#L320-L428) membatalkan tulis bila jawaban SFT, StartReadDir, ReadDirBlock, atau GMV kosong, dan bila program baru tidak muat di memori tersisa ditambah ukuran file lama. SWF, WFB, dan EFT memanggil `Send` tanpa memeriksa balasan.

```csharp
if (num >= returnMemVolume.AvailableMemVolume + num2)
{
    throw new Exception("MEM not enough.");
}
```

`num` = jumlah byte program baru. `num2` = jumlah byte file yang sudah ada di direktori. `AvailableMemVolume` dari GMV.

### Android melanjutkan

SRD gagal: dicatat, lalu RDB tetap dikirim.

```708:712:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
        val rdbResult = sendCommand(builder, Bx5Commands.buildStartReadDir())
        rdbResult.fold(
            onSuccess = { Log.i(TAG, "✓ SRD OK: ${describe(it)}") },
            onFailure = { Log.w(TAG, "⚠ SRD failed (ignored): ${it.message}") },
        )
```

RDB gagal: loop berhenti, transfer **tetap lanjut** ke GMV.

```720:724:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
            val block = sendCommand(builder, Bx5Commands.buildReadDirBlock(dirOffset))
                .getOrElse {
                    Log.w(TAG, "⚠ RDB failed (ignored): ${it.message}")
                    null
                }
```

GMV gagal: peringatan, lalu SWF/WFB tetap jalan. GMV **berhasil** tetapi `availableBytes < fileLen` tetap membatalkan kiriman. Itu lebih ketat dari C# pada satu titik: C# mengizinkan tulis bila `need < available + ukuranFileLama` (file lama akan ditimpa). Android tidak menjumlahkan ukuran file lama, karena daftar direktori tidak dipakai untuk hitungan itu.

```735:753:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
        memResult.fold(
            onSuccess = { memVolume ->
                if (memVolume.availableBytes < fileLen) {
                    return Result.failure(
                        Bx5ProtocolException(
                            "MEM not enough: need $fileLen bytes, " +
                            "available ${memVolume.availableBytes}",
                        ),
                    )
                }
            },
            onFailure = {
                Log.w(TAG, "⚠ GMV failed (continuing): ${it.message}")
                emitStatus("GMV: Warning — could not check memory, continuing...")
            },
        )
```

Loop RDB dibatasi `MAX_DIR_BLOCKS = 32` (baris 859). C# mengulang sampai `LastBlockFlag == 1` tanpa batas itu.

### Sesudah perbaikan

`Bx5Adapter.transferProgramFile` sekarang membedakan dua jenis kegagalan lewat `Throwable.isNoResponse()` (= `TimeoutException`, setara `Send()` C# yang mengembalikan array kosong):

| Langkah | Tanpa balasan (timeout) | NACK / CRC / parse error |
|---|---|---|
| SFT | gagal (sudah dari awal) | gagal (sudah dari awal) |
| SRD | **gagal, transfer dibatalkan** | peringatan, lanjut |
| RDB | **gagal, transfer dibatalkan** | peringatan, keluar loop, lanjut ke GMV |
| GMV | **gagal, transfer dibatalkan** | peringatan, lanjut |

NACK sengaja tidak dibatalkan: controller masih menjawab, dan C# tidak punya perilaku yang jelas untuk kasus itu. Cek memori `availableBytes < fileLen` tidak diubah. Perbedaan dengan C# (tidak menjumlahkan ukuran file lama) masih ada.

### Hasil tes 16:41 (port `ttysWK2`, alamat 3, teks `1K|` + `Cibubur - Blok M`, 415 B)

Jalur sukses sesudah perubahan, semua ACK, total **1912 ms**:

| Langkah | Hasil |
|---|---|
| SFT | ACK, 34 ms |
| SRD | `Dir 1 files`, 29 ms |
| RDB | `P000 (type=0 len=415)`, `last=true`, 46 ms |
| GMV | total 1.482.752 B, tersedia 1.478.656 B (sama seperti tes pagi), 35 ms |
| SWF | ACK, **606 ms** (controller menyiapkan flash) |
| WFB | 1 blok 415 B, ACK, **754 ms** |
| EFT | ACK, 39 ms |

Yang terbaca dari log:

- Cabang timeout baru tidak terpicu, karena semua langkah dijawab. Cabang itu hanya terbukti lewat tes port salah (poin 7), bukan lewat tes RDB/GMV timeout langsung.
- Isi direktori panel sudah berisi `P000` dengan `len=415` dan CRC `9B E9 4B 2F`. Itu **sama** dengan CRC file yang baru dikirim (`crc32=9BE94B2F`). Jadi tes ini menimpa file identik, dan panel secara visual tidak akan terlihat berubah. Untuk membuktikan penulisan benar-benar berpengaruh, kirim teks yang berbeda.
- SWF dan WFB memakan 0,6–0,75 detik, jauh di bawah timeout 3000 ms. Margin masih aman.
- Total dikurangi tersedia = 4096 B, bukan 415 B. Kemungkinan controller mengalokasikan per blok 4 KB untuk satu file (dugaan dari angka; belum dikonfirmasi). Kalau benar, "tersedia ≥ ukuran file" tetap cukup, dan perbedaan dengan C# (menjumlahkan ukuran file lama) hanya terasa saat memori hampir penuh.

### Akibat yang belum teruji

Kalau memori panel penuh dan GMV kebetulan timeout, Android tetap mengirim SWF/WFB. Penolakan baru muncul sebagai NACK di SWF atau di blok WFB terakhir. Skenario "memori benar-benar penuh" belum pernah dijalankan. Pada panel uji, GMV selama ini berhasil (total 1.482.752 B, tersedia 1.478.656 B saat tes 14 Des pagi), jadi cabang peringatan tidak kepakai.

---

## ✅ 4. Ukuran blok 512 vs 1024 — sudah terbukti, jangan diubah

C# memotong file per **1024** byte ([BxScreen.cs L390](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Screen/BxScreen.cs#L390)):

```csharp
int num3 = 1024;
```

Android memakai **512**:

```61:61:app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
    private val fileBlockSize = 512
```

Hasil hardware 14 Des (lihat [09](09-hardware-test-belum-teruji.md)):

- 623 B = 2 blok, semua ACK, flag/offset/CRC cocok.
- 1348 B = 3 blok, teks 75 karakter tampil lengkap di panel (pengguna, 15:05).

[00-overview.md](00-overview.md) sudah mencatat ini di tabel "draf lama yang jangan dikembalikan": kolom kiri "Blok tulis 1024", kolom kanan "**512**". Angka 1024 di dokumen itu adalah draf yang ditolak, bukan ukuran yang dipakai kode.

[08-test-plan.md](08-test-plan.md) bagian 8 sudah mengikuti bagian 6: blok multi-file tertutup (15:05), font tetap 14 px (16:22). Opsional dan tidak memblokir: file 623 B (H4a) belum dilihat mata di panel; batas bloknya sudah tercakup oleh file 1348 B.

---

## ✅ 5. `$100` untuk screen 3 dan 4, `$200` untuk screen 1

`$100` dipakai screen 3 dan 4 (Side). `$000` dipakai screen 2 (Indoor). `$200` dipakai screen 1, layar lebar **128** (tinggi 32, Front/Rear).

`TJBX.txt` salah hanya pada screen 1: sempat menulis `<BTID>$100</BTID>`. Screen 3 dan 4 di file itu sudah `$100` dan tidak diubah.

File sudah dikoreksi. `TjbxScreens.btidOf(1)` mengembalikan `$200`, jadi kiriman ke alamat 1 hanya memakai bagian Front/Rear.

Panel uji adalah screen 3. Mengisi Front/Rear di sana tetap gagal dan panel tidak berubah, sama seperti bagian 1, karena screen 3 memakai `$100`.

---

## ✅ 6. Satu alamat vs semua screen yang BTIDnya cocok — ditunda

`Program.cs` mengulang **semua** screen. Pesan `$100` menulis ke screen 3 dan 4, karena keduanya `BTID=$100`. Pesan `$200` hanya menulis ke screen 1. Setiap screen punya `Connect` / `WriteProgram` / `Disconnect` sendiri, ke alamatnya masing-masing.

Android hanya punya satu `controllerAddress` (default 3) per koneksi. `sendText` menulis ke alamat itu saja. Screen lain di jalur RS-485 yang sama **tidak** ikut diperbarui.

Ini baru perlu dicek jika nanti ada lebih dari satu panel pada kabel yang sama. Untuk panel uji tunggal (screen 3) perilakunya sudah benar: hanya alamat 3 yang dituju, dan hanya jika BTIDnya `$100`.

---

## ✅ 7. `connect()` tetap Connected walau Ping timeout — diperbaiki, port salah dites 16:36

> **Perbaikan (14 Des sore):** uraian tiga lapisan di bawah menggambarkan kode **sebelum** perbaikan. Ringkasan perbaikan ada di akhir bagian ini.
>
> Catatan: C# `BxScreen.Connect()` hanya `_client.Open()` dan mengembalikan `bool`; `Program.cs` tidak memeriksanya. Unlock + Ping di `connect()` Android berasal dari log TJBX.exe asli, jadi ini keputusan desain Android, bukan celah paritas dengan decompile.

Terlihat saat percobaan port salah (`ttysWK4`): serial port terbuka, ProgramLock dan Ping tidak dibalas, status UI tetap hijau "Connected", dan teks status sempat "Ping OK" dengan field kosong.

Tiga lapisan yang menyebabkan itu.

**ProgramLock tidak dicek.** Hasil `sendCommand` dibuang:

```116:119:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
        emitStatus("Unlocking program...")
        Log.d(TAG, "Sending ProgramLock(UNLOCK)...")
        sendCommand(builder, Bx5Commands.buildProgramLock(locked = false))
        delay(interCommandDelayMs)
```

**Timeout Ping diubah menjadi sukses.** `exchange` gagal, tetapi `ping()` mengembalikan `Result.success` dengan `isConnected = false`. `PingResult` yang kosong memakai default `controllerType = ""`:

```207:209:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
                onFailure = {
                    Result.success(PingResult(isConnected = false))
                },
```

`connect()` lalu masuk cabang `onSuccess` dan menulis "Ping OK: " (tipe controller kosong), lalu **tetap** `Result.success(Unit)`:

```123:142:led-display-poc/app/src/main/kotlin/com/tije/led/poc/domain/adapter/Bx5Adapter.kt
        val pingResult = ping()
        pingResult.fold(
            onSuccess = { info ->
                emitStatus("Ping OK: ${info.controllerType}")
                // ...
            },
            onFailure = {
                emitStatus("Ping warning: ${it.message}")
                Log.w(TAG, "Ping failed: ${it.message}")
            },
        )
        return Result.success(Unit)
```

Cabang `onFailure` di atas hampir tidak kepakai untuk timeout, karena timeout sudah dibungkus menjadi sukses di `ping()`.

**ViewModel percaya hasil itu:**

```87:94:led-display-poc/app/src/main/kotlin/com/tije/led/poc/viewmodel/MainViewModel.kt
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            connectionError = "",
                        )
                    }
                },
```

### Perbaikan yang diterapkan

- `ping()`: kegagalan `exchange` (timeout, I/O) dikembalikan sebagai `Result.failure`, bukan `Result.success(isConnected=false)`. Tombol Ping di UI otomatis menampilkan "Ping Failed" lewat cabang `onFailure` di `MainViewModel.ping`.
- `connect()`: bila Ping gagal dengan exception selain `Bx5ProtocolException` (timeout / I/O), status diberi tahu lewat `emitError`, `frameBuilder` direset, **port serial ditutup** (`serialPortManager.disconnect()`), lalu `Result.failure`. `MainViewModel` memetakannya ke `ConnectionStatus.ERROR` dengan pesan "Controller tidak menjawab Ping (...)".
- Ping yang dijawab tetapi NACK / CRC error / tak terduga (`Bx5ProtocolException`) tetap peringatan, karena controller jelas hidup.
- ProgramLock(UNLOCK): hasil tetap tidak menggagalkan koneksi (sama seperti TJBX.exe), tetapi kini dicatat `Log.w`. Ping yang menentukan.

Port yang benar untuk panel ini tetap `ttysWK2`.

### Hasil tes 16:36 (port salah `ttysWK4`, 57600, alamat 3)

Log perangkat, urutannya:

1. Serial terbuka ("Connected to ttysWK4 @ 57600").
2. `ProgramLock(UNLOCK)` seq=10: tanpa balasan 3000 ms → `⚠ ProgramLock(UNLOCK) failed (ignored)`.
3. `Ping` seq=10: tanpa balasan 3000 ms → `Ping failed`, lalu `Controller tidak menjawab Ping`.
4. `Disconnected` (port ditutup oleh `connect()` sendiri).

Hasil: `connect()` gagal setelah sekitar 6 detik (dua timeout 3 detik) dan port tertutup. Ini yang diharapkan; sebelum perbaikan status akan hijau "Connected". Yang belum diuji ulang: port benar `ttysWK2` + kirim teks, supaya jalur SFT → SRD → RDB → GMV → SWF → WFB → EFT terlihat masih sukses sesudah perubahan poin 3.

Catatan kecil: karena UNLOCK dan Ping sama-sama timeout 3 detik, gagal-connect butuh sekitar 6 detik. Kalau terasa lambat, UNLOCK bisa dilewati saat Ping gagal, tetapi itu tidak diubah.

---

## ✅ 8. Konfigurasi layar di UI (Phase 3c) — dikerjakan, belum dilihat di perangkat

> **Dikerjakan 14 Des sore.** Uraian "sebelum" di bawah menggambarkan kartu lama. Ringkasan hasilnya ada di bagian "Yang dibuat".

### Yang dibuat

Kartu "BX-5 Screen Config" di `ConfigScreen.kt` sekarang bisa diedit:

| Kontrol | Jenis | Batas |
|---|---|---|
| Width (px) | dropdown, kelipatan 16 | 16, 32, …, 512 |
| Height (px) | dropdown, kelipatan 16 | 16, 32, 48, 64 |
| Font (px) | isian angka | 8–32 |
| Controller address | isian angka | 1–65534 |
| Color type | dropdown | 1 Mono, 2 Dual (RG), 3 Full (RGB565) |
| Scroll speed | dropdown | 1–8 |
| Reset | tombol | kembali ke default panel uji (64×16, font 14, mono, alamat 3, speed 4) |

Aturan perilaku:

- **Terkunci selagi CONNECTING / CONNECTED.** Config dibaca adapter hanya pada `connect()` (header frame memakai alamat controller). Mengubahnya sesudah terhubung tidak berpengaruh sampai connect ulang, jadi kontrolnya dimatikan dengan keterangan "DISCONNECT dulu".
- **Hanya nilai valid yang masuk ke ViewModel.** Isian angka boleh sementara kosong atau di luar batas saat diketik, tetapi `setBx5Config` hanya dipanggil bila nilainya di dalam batas. Teks bantu menampilkan rentang dan nilai yang masih dipakai ("Dipakai: N").
- Batas disimpan di `Bx5ScreenConfig.Limits` (`WIDTHS`, `HEIGHTS`, `FONT_SIZE`, `CONTROLLER_ADDRESS`, `SCROLL_SPEED`, `COLOR_TYPES`, `parseInRange`). Tes: `Bx5ScreenConfigTest` (5 tes, lolos).
- Satu callback `onBx5ConfigChange = viewModel::setBx5Config`. Setter per-field di `MainViewModel` (`setBx5Width`, dst.) tetap ada dan tidak dipakai UI.

Batas width/height/font/address adalah pilihan UI, bukan batas protokol. Protokol hanya mensyaratkan lebar area statis `1 until screenWidth` (`Bx5ProgramFile.kt`). Kalau panel sungguhan butuh nilai di luar rentang di atas, ubah konstanta di `Bx5ScreenConfig.Limits`.

Keputusan lama tidak berubah: atribut `TJBX.txt` **tidak** dipakai otomatis, dan default tetap panel uji. Pengguna harus mengetik nilainya sendiri.

Belum diuji: tampilan di perangkat (tata letak, keyboard angka, perilaku saat connect/disconnect). Hanya kompilasi dan tes unit untuk batas nilai yang lolos.

### Sebelum (kartu lama)

Kartu "BX-5 Screen Config" hanya menampilkan nilai. Tidak ada kontrol untuk mengubahnya. Tulisannya masih "Configuration will be available in Phase 3".

```215:224:led-display-poc/app/src/main/kotlin/com/tije/led/poc/ui/screen/ConfigScreen.kt
            Text(
                text = "Configuration will be available in Phase 3",
                // ...
            )
            Text(
                text = "Current: ${uiState.bx5Config.width}×${uiState.bx5Config.height} px, " +
                    "Font ${uiState.bx5Config.fontSize}px, " +
                    "ColorType ${uiState.bx5Config.colorType}",
```

`MainViewModel` sudah punya `setBx5Width`, `setBx5Height`, `setBx5FontSize`, `setBx5ColorType`, `setBx5ControllerAddress`, dan `setBx5ScrollSpeed` (sekitar baris 300–322). Tidak ada pemanggil di UI. Mengubah font atau alamat screen saat ini berarti mengubah default di `Bx5ScreenConfig.kt` lalu memasang ulang APK.

Atribut di `TJBX.txt` (screen 3: 96×16, color type 2, font 12, speed 4, device type `UgU=`) belum diterapkan. Panel uji tetap 64×16, color type 1, alamat 3. Itu keputusan yang masih berlaku.

---

## ✅ 9. Dokumen plan yang basi — dirapikan 16:24

| Tempat | Yang sempat tertulis | Sekarang |
|---|---|---|
| `08-test-plan.md` bagian 8, "Ukuran blok / file multi-blok" | ⚠️ Terbuka (celah 4) | ✅ Tertutup 15:05 |
| `08-test-plan.md` bagian 8, "Font beda" | ⚠️ Terbuka (celah 5) | ✅ Tetap 14 px, keputusan 16:22 |
| `08-test-plan.md` metode sniff | Isi SWF/WFB Windows belum terbaca | Sniff sore 464 B, dua area, sudah dibandingkan |
| `PROGRESS.md` daftar yang belum dikerjakan | Masih menyebut sniff, multi-blok, dan font sebagai terbuka | Daftar itu sudah diganti. `connect()` tetap tertulis belum diperbaiki (bagian 7) |
| `00-overview.md` tabel draf lama | "Blok tulis 1024" di kolom kiri | Dibiarkan. Kolom kanan sudah **512**. Jangan mengubah kode menjadi 1024 |

`PingGoldenFrameTest.kt` sempat tercatat belum di-commit. Itu sudah masuk `c0eb765`. Yang belum di-commit hanya Baud Rate Sweep (bagian 10).

Folder `debugging/` tidak berada di repo `led-display-poc`, jadi pembaruan dokumen plan tidak ikut commit Kotlin.

---

## ❌ 10. Baud Rate Sweep belum di-commit

Perubahan ada di tiga file, belum di-stage pada saat dokumen ini ditulis:

- `app/src/main/kotlin/com/tije/led/poc/ui/MainScreen.kt` — meneruskan `onDiagnosticBaudRateSweep`
- `app/src/main/kotlin/com/tije/led/poc/ui/screen/ConfigScreen.kt` — tombol "BAUD RATE SWEEP (9600→115200)"
- `app/src/main/kotlin/com/tije/led/poc/viewmodel/MainViewModel.kt` — `diagnosticBaudRateSweep()`

Tombol itu tidak mengubah frame BX-5, ukuran blok, atau filter BTID. Commit-nya sebaiknya terpisah dari perbaikan protokol.

---

## Urutan cek yang masuk akal

- [x] Di alamat 3 (screen 3, BTID `$100`) filter sudah dikonfirmasi pengguna, 16:20. Hanya `$100` yang mengubah panel. `$000` dan `$200` tidak. Screen 4 memakai `$100` yang sama, tetapi tidak ada di jalur uji.
- [x] Font untuk saat ini ikut kode terakhir: 14 px. Diputuskan 16:22. Tidak disamakan ke 12 px di `TJBX.txt` atau ke Tahoma GDI+.
- [x] Biarkan blok 512. Diputuskan 15:05.
- [x] Dokumen plan yang basi dirapikan 16:24. Tabel draf di `00` (1024 di kolom kiri) dibiarkan.
- [x] `connect()` palsu dan RDB/GMV tanpa balasan sudah diperbaiki di kode (bagian 3 dan 7). Belum dites di panel.
- [x] Port salah `ttysWK4` berakhir gagal, bukan hijau (dites 16:36).
- [x] Port `ttysWK2` + kirim teks: SFT → SRD → RDB → GMV → SWF → WFB → EFT sukses sesudah perubahan RDB/GMV (dites 16:41, 1912 ms, lihat di bawah poin 3).
- [ ] Lihat mata: kirim teks **berbeda** (bukan `1K|` / `Cibubur - Blok M` lagi) dan konfirmasi panel berubah. Tes 16:41 mengirim file yang CRC-nya sudah ada di panel.
- [x] Phase 3c: kartu Screen Config bisa diedit (kode selesai, belum dilihat di perangkat).
- [ ] Cabang NACK / memori penuh menunggu panel yang memorinya bisa dibuat penuh.
- [x] Screen 1 (`$200`) dan screen 4 (`$100`) tidak dicek di kabel ini. Ditunda 16:03; pemetaan dikoreksi 16:15.
