# 09 — Rencana Tes Hardware: Yang Belum Teruji

**Dibuat**: 14 Desember 2026
**Tujuan**: menutup celah "belum dites di hardware" dari [08-test-plan.md](08-test-plan.md) bagian 6.
**Panel uji**: BX-5U1, addr 3, 64×16 mono, 57600 8N1 (sudah terbukti Ping dan SendText, lihat [PROGRESS.md](PROGRESS.md)).

Dokumen ini hanya merencanakan tes. Belum ada hasil. Isi bagian "Hasil" setelah tes dijalankan.

---

## 0. Ringkasan

| ID | Tes | Risiko jika gagal | Butuh |
|----|-----|-------------------|-------|
| H1 | Baseline: Ping + SendText 333 B | — (pembanding) | Panel + Android |
| H2 | SwitchScreen off/on | Rendah | Panel + Android |
| H3 | ProgramLock unlock/lock + persistensi flash | **Sedang**: `disconnect()` memanggil lock | Panel + Android, bisa cabut daya panel |
| H4 | File multi-blok (> 512 B) | **Sedang**: `lastBlockFlag`, offset, ACK per blok | Panel + Android |
| H5 | Bandingkan SWF/WFB dengan Windows (TJBX) | Sedang | Sniffer RS-485 + PC Windows + TJBX |
| H6 | Simple Text (regression) | Rendah | Panel non-BX-5 (2400 baud) |

Urutan: **H1 → H2 → H3 → H4 → H5 → H6.** Alasan: H1 memastikan kondisi awal sehat. H3 butuh cabut daya panel, jadi dilakukan setelah tes yang tidak merusak keadaan. H4 setelah H3 agar panel dalam keadaan bersih. H5 dan H6 butuh peralatan lain, dikerjakan terakhir.

---

## 0b. Hasil eksekusi — 14 Des 2026, 14:36–14:46

Dijalankan lewat adb pada perangkat A10ST (Android 13) yang tersambung ke panel. Build: `f51e4b0` + perubahan belum-commit (UI Baud Rate Sweep), APK dipasang dengan `installDebug`. Tidak ada perubahan kode. Log di folder [`logs/`](logs/).

**Batasan:** bukti di bawah berasal dari log TX/RX dan Ping. **Tampilan fisik panel tidak bisa saya amati**, dan daya panel tidak bisa dicabut dari sini. Kolom "Perlu Anda" adalah yang harus dilihat langsung.

| ID | Hasil protokol | Perlu Anda (fisik) |
|----|----------------|--------------------|
| H1 | ✅ lulus | Teks `TJ| Menuju Depo` tampil di panel |
| H2 | ✅ lulus | ✅ dikonfirmasi pengguna (14:58): padam saat OFF, menyala saat ON |
| H3a | ✅ lulus (unlock dan lock ACK) | — |
| H3b | ✅ lulus (dilaporkan pengguna 14:50) | — |
| H3c | ✅ selesai (pengguna, 14:53): `NO SAVE` tampil dan bertahan tanpa lock | — |
| H4a | ✅ lulus (2 blok) | Teks 623 B belum dilihat di panel (opsional; batas 512 sudah tercakup H4b) |
| H4b | ✅ lulus (3 blok), **fisik ✅** | Teks 75 karakter (1348 B) tampil lengkap (pengguna, 15:05) |
| H5 | ✅ sniff TJBX dibandingkan: perintah dan header identik; beda hanya isi `P000` (2 area, 464 B). Android disesuaikan (commit menyusul); **fisik ✅** `1K|` diam + `Cibubur - Blok M` berjalan (pengguna, 15:21). Lihat bagian H5 di bawah | Lebar area statis memakai font Android, bisa beda 1–2 kolom dari TJBX; speed TJBX 2, Android 4 |
| H6 | ➖ dikeluarkan dari lingkup (keputusan pengguna 15:01: fokus BX-5) | — |

### Temuan penting

1. **Port yang benar `ttysWK2`, bukan `ttysWK4`.** `ttysWK4` (disebut di `bx5-debugging-session-2026-12-08.md`) tidak membalas apa pun: ProgramLock dan Ping masing-masing timeout 3000 ms. Dengan `ttysWK2` semuanya normal.
2. **Bug UX: `connect()` melaporkan "Connected" walau panel tidak menjawab.** Di `ttysWK4`, ProgramLock dan Ping timeout, tetapi status aplikasi tetap hijau "Connected — ttysWK4 @ 57600 (BX-5)" dan log menulis `Ping OK:` dengan field kosong. Hasil ProgramLock dan Ping di `connect()` tidak menggagalkan koneksi. Tidak diubah (di luar lingkup tes), tetapi mudah menyesatkan saat memilih port.
3. **Byte sampah di depan respons tertangani.** Pada WFB blok 2 (H4a) tiba 1 byte `75` pada 14:41:28.876, lalu respons 47 B pada 29.456 (total 48 B). Parser tetap lolos. Ini bukti nyata untuk perbaikan `stripWrapper` di `d16c96e`. Selisih 46 → 47/48 B pada ACK berasal dari escape (`A6 01` di dalam respons) dan byte sampah itu, bukan dari data tambahan.
4. **Rumus ukuran file terbukti**: `43 + 145 × page`. 333 (2 page), 623 (4), 768 (5), 1348 (9). Satu page ≈ 10 karakter font 12 pada panel 64 px (≈ 6,2 px per karakter), bukan 8 px seperti perkiraan awal.
5. **Log level debug tidak muncul di logcat** pada perangkat ini (hanya `I`/`W`/`E`). Hex TX/RX lengkap hanya ada di tab **Log** aplikasi. `Log.d` seperti `WFB block ...: first8=` tidak terbaca lewat adb.
6. **Section Side terisi `TJ` secara default.** Teks yang dikirim adalah gabungan semua section yang aktif (`Indoor`, `Side`, `Front/Rear`), jadi nonaktifkan section yang tidak dipakai agar ukuran file sesuai rencana.

### H1 — Baseline ✅ (protokol)

- CONNECT `ttysWK2`: ProgramLock unlock → `ACK+1B` (46 B), Ping → `type=0x0255 fw=16110305 addr=3 baud=2 64x16 color=1 bright=16 on=1`.
- SendText `TJ| Menuju Depo`: file **333 B**, `crc=B0D370B4`. SFT, SRD, RDB, GMV, SWF, WFB, EFT semuanya ACK. Selesai 1914 ms.
- Sama dengan hasil 11:13 (ukuran file dan CRC identik).
- Log: `h1-connect.log` (WK4, gagal), `h1-connect-wk2.log`, `h1-sendtext.log`.

### H2 — SwitchScreen ✅ (protokol)

- Off, On, Off, On: keempatnya `ACK+1B`, tanpa NACK.
- Ping setelah Off → `on=0`. Ping setelah On → `on=1`. Jadi panel mengubah status layar, bukan sekadar membalas ACK.
- **Fisik ✅ (pengguna, 14:58):** tombol OFF di tab Config mematikan panel, tombol ON menyalakannya kembali. Teks yang tampil setelah ON sama dengan sebelum OFF (pengguna, 15:01). Log: `h2-switchscreen.log`, `h2-onoff-ping.log`.

### H3a — ProgramLock ✅

- Unlock saat connect → `ACK+1B`.
- Lock saat DISCONNECT lewat tombol (setelah SendText `PERSIST TEST`, 333 B) → `ACK+1B`. Log: `h3a-disconnect-lock.log`.
- **H3b ✅ (14:50, pengamatan pengguna):** setelah DISCONNECT lewat tombol dan daya panel dimatikan lalu dinyalakan, panel menampilkan `PERSIST TEST`. Program tersimpan di flash.

### H3c — kontrol negatif ✅

Disiapkan 14:51: CONNECT (unlock ACK, Ping `on=1`), SendText `NO SAVE` (188 B, 1 page, semua ACK, 1792 ms), lalu aplikasi dimatikan dengan `am force-stop`. Log menunjukkan **tidak ada ProgramLock** setelah transfer (`h3c-send-kill.log`). 
**Hasil (pengguna, 14:53):** setelah SendText panel menampilkan `NO SAVE`; setelah daya dicabut lalu dinyalakan lagi, `NO SAVE` **tetap tampil**. Baris tabel "`NO SAVE`" di bawah berlaku.

**Kesimpulan H3b + H3c:** program tersimpan ke flash sejak transfer selesai (EFT). ProgramLock `Locked=1` saat DISCONNECT tidak menentukan persistensi. Mematikan aplikasi tanpa DISCONNECT tidak menghilangkan teks. Lock di `disconnect()` tetap berjalan dan ACK, jadi tidak berbahaya; tidak perlu diubah. Efek lain dari `Locked` (misalnya mencegah penimpaan oleh sumber lain) tidak diuji.

Tafsir hasil:

| Panel setelah daya hidup | Arti |
|---|---|
| `PERSIST TEST` | Lock di `disconnect()` yang menyimpan; transfer tanpa lock tidak bertahan. Perilaku saat ini benar, tetapi keluar aplikasi tanpa DISCONNECT kehilangan teks baru |
| `NO SAVE` | Flash tersimpan sejak EFT. Lock tidak menentukan persistensi (tidak berbahaya) |
| kosong / bawaan | Perhatikan: simpan log, jangan lanjut |

### H4 — File multi-blok ✅ (protokol)

| Run | Teks | File | Blok | Hasil |
|-----|------|------|------|-------|
| H4a | `TransJakarta Menuju Depo Pulogad` (32 karakter) | **623 B**, bitmap 256×16, `crc=BC3FCEC6` | 512 + 111 | Semua ACK, EFT ACK, 2059 ms |
| H4a' | 52 karakter | 768 B, `crc=F243307A` | 512 + 256 | Semua ACK, 2049 ms |
| H4b | 75 karakter | **1348 B**, bitmap 576×16, `crc=821658B3` | 512 + 512 + 324 | Semua ACK, EFT ACK, 2336 ms |

Dibaca langsung dari hex di tab Log (H4a):
- **SWF**: `01 A1 02 0E 00 | 50 30 30 30 | 00 | 6F 02 00 00 | 01 | BC 3F CE C6` → file `P000`, type 0, len 0x026F = 623, overwrite 1, CRC `BC3FCEC6`.
- **WFB blok 1**: `01 A1 03 09 02 | P000 | lastBlockFlag 00 | offset 00 00 00 00 | 512 B data` (DataLen 0x0209 = 521 = 4 + 1 + 4 + 512 ✓).
- **WFB blok 2**: `01 A1 03 78 00 | P000 | lastBlockFlag 01 | offset 00 02 00 00 | 111 B data` (DataLen 0x78 = 120 ✓).
- Ekor file blok 2 = `BC 3F CE C6` = CRC yang dikirim di SWF ✓.

Screenshot: `h4a-swf-hex.png`, `h4a-wfb-block1-hex.png`, `h4a-wfb-block2-hex.png`.
**Fisik ✅ (pengguna, 15:05):** teks `TransJakarta Menuju Depo Pulogadung Via Halte Cawang Blok M Ragunan Kampung Rambutan` dikirim dari aplikasi dan tampil lengkap di panel. Log perangkat mengonfirmasi kiriman itu: `Program file: P000 (1348 B) bitmap=576x16`, blok 1/3 offset 0 size 512, blok 3/3 offset 1024 size 324, `TRANSFER COMPLETE` 2319 ms (15:03:49–51), tanpa NACK. File 1348 B melewati batas 512 dan 1024, jadi kedua sambungan blok terbukti menghasilkan tampilan utuh.

Belum diverifikasi: hex `lastBlockFlag` dan offset blok 2 dan 3 dari H4b (hanya hex H4a yang dibaca; tampilan utuh menjadi bukti tidak langsung). File 623 B belum dilihat di panel.

### Yang perlu Anda lakukan

1. ~~H3b~~ dan ~~H3c~~ selesai.
2. Beri tahu apa yang Anda lihat di panel untuk H1, H2, dan H4 (teks utuh? urutan benar? tidak ada potongan/sampah?). Saat ini panel menampilkan `PERSIST TEST`; saya bisa mengirim ulang teks H4 jika perlu dilihat.
3. **H5** dan **H6** butuh peralatan di luar jangkauan saya (sniffer + TJBX di Windows, panel non-BX-5).

---

## 1. Prasyarat umum

- [ ] Build dari commit `f51e4b0` atau yang lebih baru. **Catat** apakah ada perubahan belum-commit (saat ini ada di `MainScreen.kt`, `ConfigScreen.kt`, `MainViewModel.kt`: tombol Baud Rate Sweep, tidak menyentuh protokol).
- [ ] `./gradlew :app:testDebugUnitTest` lulus (199 tes) sebelum install.
- [ ] Config: baud 57600, controller addr 3, device type `55 02` (default), layar 64×16, color type mono.
- [ ] Log dikumpulkan dua cara: tab **Log** di aplikasi, dan logcat:
  ```bash
  # kutip tiap filter (zsh mengembangkan tanda *)
  adb logcat -d -v time 'Bx5Debug:*' 'Bx5Frame:*' 'Bx5RxParse:*' 'LedSend:*' 'Bx5ProgFile:*' '*:S'
  ```
  Simpan ke file per tes, contoh `logs/h3-programlock.txt`. Level `D` tidak muncul di perangkat uji; hex TX/RX lengkap hanya ada di tab **Log** aplikasi.
- [ ] **Port serial: `ttysWK2`** (bukan `ttysWK4`). Daftar port di dropdown perlu di-scroll.
- [ ] Section Side berisi `TJ` secara default; nonaktifkan section yang tidak dipakai (teks dikirim = gabungan semua section aktif).
- [ ] Jangan ubah kode selama sesi tes. Jika perlu perbaikan, catat gejalanya, hentikan sesi, perbaiki, ulang dari H1.
- [ ] **Jangan** mengubah ukuran blok 512, CRC SWF, atau format program file agar "lebih mirip" C# (lihat `PROGRESS.md`, instruksi untuk agent).

### Cara membaca hasil di log

| Yang dicari | Pola log |
|---|---|
| Command terkirim | `sendCommand(<nama>) →` |
| Respons diurai | `parsed: ...` dan `RX <nama> · ...` |
| Sukses | `→ OK (<nama>)` |
| NACK | `→ NACK: <ErrorType>` dengan kode error body offset 5–6 |
| Tanpa respons | `Tidak ada respons dalam ...ms` |

Penting: hasil `ProgramLock` pada `connect()` dan `disconnect()` **tidak ditampilkan di UI** (hasilnya hanya dicatat di log). Untuk H3, log adalah satu-satunya bukti.

---

## H1 — Baseline

**Tujuan**: pastikan kondisi awal sama dengan hasil 11:13, supaya kegagalan di tes berikutnya bisa dikaitkan ke perubahan, bukan ke kondisi panel.

Langkah:
1. Power-on panel, hubungkan adapter.
2. CONNECT, lalu PING.
3. SendText Side: `TJ| Menuju Depo` (font 12, speed 4).
4. Catat ukuran file di status `Program file: P000 (N B)`.

Lulus jika:
- Ping: firmware `16110305`, 64×16, addr 3.
- File = **333 B**, SWF ACK, WFB ACK, EFT ACK.
- Teks tampil di panel.

Jika gagal: berhenti. Periksa wiring, baud, dan bandingkan TX Ping dengan `PingGoldenFrameTest`.

---

## H2 — SwitchScreen (Screen Off / On)

**Kode**: `Bx5Commands.buildSwitchScreen(turnOn)` → `A2:05`, DataLen 1, `ScreenStatus` 0/1. UI: tab Config → tombol Screen On / Screen Off (harus CONNECT dulu).

Langkah:
1. Setelah H1 (teks tampil), tekan **Screen Off**.
2. Amati panel dan log.
3. Tekan **Screen On**.
4. Ulangi off → on sekali lagi.

Lulus jika:
- Screen Off: panel padam, log `→ OK (SwitchScreen)` (atau nama command di `commandName`).
- Screen On: teks sebelumnya tampil lagi tanpa mengirim ulang.
- Tidak ada NACK.

Catat: apakah teks hilang setelah off/on (jika ya, SwitchScreen mungkin menghapus tampilan, bukan hanya backlight).

Diagnosis:

| Gejala | Dugaan |
|---|---|
| ACK tapi panel tidak berubah | Byte `ScreenStatus` terbalik atau panel butuh ProgramLock dulu |
| NACK `BUSY` (3) | Program sedang terkunci/ditulis; ulangi setelah unlock |
| Tanpa respons | Bukan masalah protokol baru; cek ulang H1 |

---

## H3 — ProgramLock dan persistensi flash

**Kode**:
- `connect()`: `buildProgramLock(locked = false)` setelah serial terbuka, sebelum Ping.
- `disconnect()`: `buildProgramLock(locked = true)` ("save program to flash").
- Body: `RtnReq`, `A2`, `0E`, DataLen 10, `Nonvolatile=1`, `Locked`, nama `P000`, `LockDuration=0`.

Dua pertanyaan yang harus dijawab:
1. Apakah panel membalas ACK pada unlock dan lock? (Saat ini hasilnya diabaikan oleh adapter.)
2. Apakah program tersimpan di flash setelah `disconnect()`, sehingga bertahan setelah daya dicabut?

### H3a — Respons ProgramLock

1. Mulai log. CONNECT.
2. Cari `sendCommand(ProgramLock)` → `parsed:` di log. Catat status dan error.
3. SendText (misal `TJ| Menuju Depo`).
4. DISCONNECT. Cari `sendCommand(ProgramLock)` kedua dan `parsed:`.

Lulus jika kedua respons `Ack` (status bit0 = 0).
Jika NACK, catat `ErrorType` (kode di body offset 5–6) dan hentikan H3b sampai dipahami.

### H3b — Persistensi

1. SendText teks yang mudah dikenali, misal `PERSIST TEST`. Pastikan tampil.
2. **DISCONNECT lewat tombol aplikasi** (bukan cabut kabel). Pastikan log lock `OK`.
3. Matikan daya panel ≥ 10 detik, nyalakan lagi **tanpa** membuka aplikasi.
4. Amati panel.

Lulus jika `PERSIST TEST` tampil setelah daya hidup lagi.

### H3c — Kontrol negatif (membedakan penyebab)

1. SendText `NO SAVE`.
2. **Jangan** DISCONNECT. Matikan aplikasi paksa atau cabut adapter.
3. Matikan daya panel, nyalakan lagi.
4. Amati panel.

Hasil ini menjawab apakah `Locked=1` memang yang menyimpan program, atau flash selalu tersimpan setelah EFT.

| H3b | H3c | Arti |
|---|---|---|
| tampil | tidak tampil | Lock di `disconnect()` memang perlu. Perilaku saat ini benar |
| tampil | tampil | Flash tersimpan sejak EFT. Lock tidak menentukan persistensi (tidak berbahaya) |
| tidak tampil | — | **Masalah.** Simpan log, jangan lanjut, periksa body ProgramLock vs sniff Windows (H5) |

Catatan: keluar aplikasi lewat jalan lain (crash, app dimatikan) tidak memanggil `disconnect()`. Jika H3c tidak tampil, ini perlu dicatat sebagai batasan operasional.

---

## H4 — File multi-blok (> 512 B)

**Tujuan**: memastikan alur WFB benar untuk lebih dari satu blok: offset per blok, `lastBlockFlag`, ACK tiap blok, dan EFT.

### Merancang ukuran file

Satu area, layar 64×16 mono: **file = 43 + 145 × jumlah page** (bukti: 2 page = 333 B ✓, 1 page = 188 B seperti Windows ✓). Jumlah page = ceil(lebar teks / 64 px).

| Page | Ukuran file | Blok (512) | Isi blok |
|---|---|---|---|
| 2 | 333 | 1 | 333 (baseline) |
| 3 | 478 | 1 | 478 (masih satu blok, batas bawah) |
| **4** | **623** | **2** | 512 + 111 |
| **7** | **1058** | **3** | 512 + 512 + 34 |
| 8 | 1203 | 3 | 512 + 512 + 179 |

Perkiraan panjang teks font 12 (dikoreksi setelah tes): ≈ **6,2 px per karakter**, jadi 1 page ≈ 10 karakter. Terukur: 32 karakter = 4 page (623 B), 52 karakter = 5 page (768 B), 75 karakter = 9 page (1348 B). Untuk 3 blok cukup file > 1024 B (≥ 7 page, ≥ 63 karakter). Sesuaikan sampai status `Program file: P000 (N B)` menunjukkan ukuran yang diinginkan.

### Langkah

1. **H4a — 2 blok (623 B).** Kirim teks ~32 karakter (Side). Pastikan status `Program file` = 623 B (atau 478 B < N ≤ ~1000, yang memberi 2 blok).
2. Di log, cek `Step 5/6: WFB` → `WFB block 1/2: offset=0 size=512` lalu `WFB block 2/2: offset=512 size=111`.
3. Cek `lastBlockFlag`: blok terakhir `1`, blok sebelumnya `0`. Flag ini **tidak ditulis di log adapter**; baca dari hex TX WFB di log serial. Body WFB: `RtnReq`(1) `A1`(1) `03`(1) DataLen(2) `fileName`(4) **`lastBlockFlag`**(1) offset ... Dalam frame terkirim, body dimulai setelah 8×`A5` + 27 byte header/envelope (bila tidak ada byte yang di-escape sebelum itu).
4. Cek semua respons WFB `→ OK`, lalu EFT `→ OK`.
5. Cek panel: **seluruh teks** berjalan, awal dan akhir benar, tidak ada potongan kosong atau sampah di sambungan page.
6. **H4b — 3 blok (1058 B).** Ulangi dengan ~60 karakter. Cek `block 1/3 .. 3/3`, offset 0, 512, 1024.

### Lulus jika

- Semua WFB ACK, EFT ACK.
- Offset dan ukuran per blok sesuai tabel.
- Panel menampilkan teks lengkap.

### Diagnosis

| Gejala | Dugaan |
|---|---|
| NACK `FILE_DOWNLOAD` (8) di blok terakhir | CRC file salah. Cek ekor file = CRC yang dikirim di SWF |
| NACK di blok ke-2 saja | Offset blok salah atau panel menolak `lastBlockFlag` |
| Timeout di blok 1 | Blok 512 + overhead terlalu besar untuk buffer RS-485 (risiko "block size"). Catat, **jangan ubah ke 1024**; coba kecilkan, bukan besarkan |
| ACK semua, teks terpotong/rusak di sambungan | Pemotongan page di `BxTextCaptionArea` atau bitmap kolom `targetX % 8` |
| Respons "too short" | Pengumpul respons berhenti dini; cek `hasFrameStart` dan idle 200 ms |

Catatan: sampai sekarang hanya satu area (`areas.first()`) yang dikirim; multi-area tidak termasuk tes ini.

---

## H5 — Bandingkan SWF/WFB dengan Windows (TJBX)

**Tujuan**: membandingkan TX Android dan TX Windows untuk operasi yang sama, byte per byte setelah unescape. Ini menutup perbedaan tersembunyi yang tidak terlihat jika panel hanya "menerima".

### Peralatan

- Sniffer RS-485 pada jalur yang sama, atau log TX/RX TJBX dari Windows (seperti sniff 11:00).
- Log Android dengan RX sampai 1200 byte (sudah di `d16c96e`).

### Skenario

Pakai teks yang menghasilkan **jumlah page sama** di kedua aplikasi (font berbeda, jadi pilih teks pendek yang pasti 1 page, misal `TJ`). Target: file Android = 188 B, seperti Windows.

1. Kirim teks dari TJBX (Windows), simpan sniff.
2. Kirim teks yang sama dari Android, simpan log TX.
3. Unescape kedua TX (urutan kebalikan: `A6 02→A5`, `A6 01→A6`, `5B 02→5A`, `5B 01→5B`).
4. Bandingkan per command.

### Tabel perbandingan

| Command | Field | Diharapkan sama? |
|---|---|---|
| Semua | Header 22 B | Sama, kecuali `randomNumber` (offset 15) |
| Semua | XOR (offset 26) | Beda jika `randomNumber` beda |
| SFT, SRD, RDB, GMV, EFT | Body | **Sama** |
| SWF | `fileName`, `fileType`, `overwrite` | **Sama** |
| SWF | `fileLen`, CRC | Sama jika bitmap sama; beda jika font menghasilkan bitmap beda |
| WFB | `fileName`, `lastBlockFlag`, `offset` | **Sama** |
| WFB | data blok | Struktur (header 23 B, area 12 B, page header 13 B) **sama**; bitmap boleh beda karena font |
| Urutan | SFT → SRD → RDB → GMV → SWF → WFB → EFT | **Sama** |
| Tambahan | Windows mengirim SFT ke alamat 4 setelah EFT | Catat; Android tidak melakukannya |

Bagian program file yang sudah dicek terhadap C# (header 23 B, area, CRC di ekor) harus identik; selisih di sini berarti bug, bukan font.

### Lulus jika

Semua baris "Sama" benar-benar sama. Catat selisih lain di `PROGRESS.md`, jangan langsung "dikoreksi".

Juga cek: Windows menunggu balasan WFB ± 650 ms. Bandingkan dengan Android (timeout default 3000 ms, jeda antar command 50 ms).

---

## H6 — Regression Simple Text

**Kode tidak diubah** oleh pekerjaan ini, tapi build berubah.

Langkah:
1. Panel non-BX-5, baud 2400.
2. Pilih adapter Simple Text, CONNECT.
3. Kirim pesan.
4. Lalu kembali ke BX-5 dan ulangi H1 (cek bahwa pindah adapter tidak merusak state).

Lulus jika teks tampil di panel Simple Text dan H1 tetap lulus setelahnya.

---

## 2. Template hasil

Salin per tes:

```markdown
### H? — <nama>
- Tanggal / jam:
- Build / commit:
- Hasil: ✅ lulus / ❌ gagal / ⚠️ lulus dengan catatan
- Log: logs/<file>
- Temuan:
- Tindak lanjut:
```

## 3. Setelah semua tes

- [ ] Update [08-test-plan.md](08-test-plan.md) bagian 6: coret celah yang tertutup.
- [ ] Update `PROGRESS.md`: hasil H1–H6 dan perubahan kode (jika ada) dengan commit.
- [ ] Jika ada temuan yang mengubah kode: satu perubahan, satu tes, sesuai prinsip di `PROGRESS.md`.
- [ ] Jika blok 512 terbukti bermasalah di H4, catat gejala dan data di sini sebelum mengubahnya.

### Hasil H5 (14 Des 2026, sniff TJBX, teks `1K| Cibubur - Blok M`, panel 64×16)

- **Perintah dan header:** SFT, SRD, RDB, GMV, SWF, WFB, EFT sama dengan Android (urutan, CmdGroup/Cmd, header).
- **Beda satu-satunya:** isi `P000`. TJBX mengirim 464 B berisi dua area:

| Area | X | Lebar | Page | Mode | Speed | Ukuran |
|---|---|---|---|---|---|---|
| 0 `1K\|` | 0 | 32 | 1 | 1 (statis) | 2 | 93 B |
| 1 `Cibubur - Blok M` | 32 | 32 | 4 | 4 (berjalan) | 2 | 336 B |

- Total = 23 + (4+93) + (4+336) + 4 = 464 B. Cocok dengan [`Program.cs`](https://github.com/chairoel/rebuild-tjbx/blob/master/TJBX/Program.cs): dua segmen → area statis selebar `8*ceil(lebarTeks/8)` + area berjalan di sisa layar.
- **Sebelum:** Android menggabungkan semua teks menjadi satu area berjalan, sehingga `1K|` ikut bergerak.
- **Perbaikan:** `Bx5TextSegments` (statis+dinamis → 2 area; satu jenis saja → 1 area berjalan; statis terlalu lebar → gabung), `Bx5ProgramFile.layoutAreas/generateProgramFile(areas)`, `Bx5BitmapRenderer.measureCaptionWidth`.
- **Tes:** `Bx5TwoAreaProgramTest` (struktur byte dan 464 B dari sniff), `Bx5TextSegmentsTest`. Total unit test 213, 0 gagal.
- **Fisik:** `1K|` diam, `Cibubur - Blok M` berjalan (pengguna, 15:21).
- **Sisa:** speed (TJBX 2 vs Android 4) dan lebar statis berbasis font Android.
