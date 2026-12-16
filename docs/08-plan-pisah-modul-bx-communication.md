# Plan: pisahkan kode BX ke modul `bx-communication`

Status: **selesai** di branch `refactor/bx-communication` (16 Desember 2026). Build, commit, dan uji jalan di perangkat (langkah 6) sudah dikonfirmasi.

> **Pembaruan (16 Desember 2026):** duplikasi tipe sudah dihapus dan serial dikembalikan ke `app`. Modul BX tidak lagi bergantung ke `serial-port`. `Bx5Adapter` menerima `BxTransport` (interface di modul BX) yang diimplementasikan `SerialPortManager` di `app`. `LogEntry`, `LEDAdapter`, `SerialPortManager`, dan `BidirectionalSerialController` ada di `app`. `RunningTextPayload`, `TextColor`, dan `DisplayTarget` hanya ada di modul BX. `Bx5AdapterBridge` ada lagi, tapi hanya meneruskan panggilan tanpa pemetaan tipe. Bagian "Disalin", "Jembatan di `app`", dan langkah 3 sampai 5 di bawah menggambarkan keadaan sebelum perubahan itu.
>
> `Bx5Adapter` (1.049 baris) juga sudah dipecah. Ia tetap menjadi pintu masuk dengan API publik yang sama, dan kerjanya dibagi ke `Bx5CommandExecutor`, `Bx5FileTransfer`, `Bx5TextWriter`, dan `Bx5Diagnostics` (semua `internal`). Isi fungsi dipindah apa adanya.
>
> **Pembaruan paket (16 Desember 2026):** API sesi ada di root `com.mascill.bx` (`Bx5Adapter`, `BxTransport`, `BtidSections`, `Bx5ProtocolException`). Tipe data ada di `com.mascill.bx.model`. Implementasi sesi ada di `com.mascill.bx.internal`. `protocol` tetap `internal`. Tabel pemetaan di bawah ini adalah rencana pemisahan awal, bukan tata letak kode sekarang.

## Tujuan

Semua kode yang berhubungan dengan ONBON BX-5 keluar dari modul `app` ke modul baru `bx-communication`. `app` tinggal UI, ViewModel, Simple Text, dan orkestrasi (memilih Simple Text atau BX-5).

Tujuan akhirnya modul ini menjadi library yang dipakai OBU production. Plan ini hanya **tahap pertama: pisah modul**. Merapikan isinya ada di bagian [Di luar cakupan](#di-luar-cakupan).

```
app  ──►  bx-communication  ──►  serial-port
```

`app` tetap bergantung langsung ke `serial-port` karena `App.kt` membuat `SerialModuleAccess`. Modul BX tidak boleh melihat `app`.

## Keputusan

| Topik | Keputusan |
|---|---|
| Nama modul | `bx-communication` (Android library) |
| Package | `com.mascill.bx` (mengikuti `com.mascill.serialport`) |
| Simple Text | Tetap di `app`: `SimpleTextAdapter`, `SimpleTextFrameBuilder` |
| `Bx5Adapter` | Dipindah **apa adanya**. Hanya `package` dan `import` yang berubah |
| Kode yang dipakai dua sisi | **Disalin**, dua versi hidup berdampingan untuk sementara (opsi A) |
| `BidirectionalSerialController` | Ikut pindah. `app` tetap butuh satu karena `SerialPortManager`-nya membuat controller itu, jadi disalin |
| Visibilitas | Semua tetap `public`. Pengetatan ke `internal` ditunda |
| Publish JitPack | Ditunda |

## Pemetaan package

| Sekarang (`com.tije.led.poc`) | Di modul BX (`com.mascill.bx`) |
|---|---|
| `protocol.bx5` | `protocol.bx5` |
| `domain.adapter` | `adapter` |
| `domain.model` | `model` |
| `serial` | `serial` |

Lokasi source: `bx-communication/src/main/kotlin/com/mascill/bx/...` dan `bx-communication/src/test/kotlin/com/mascill/bx/...`.

## Peta file

### Dipindah (hilang dari `app`)

| File di `app` | Catatan |
|---|---|
| `protocol/bx5/*` (12 file: `Bx5ProgramFile`, `Bx5ByteUtils`, `Bx5ResponseParser`, `Bx5Commands`, `Bx5Checksum`, `FrameBuilder`, `BxMessage`, `Bx5MessageHeader`, `Bx5FrameBuilder`, `Bx5ColorEncoder`, `BxTextCaptionArea`, `Bx5BitmapRenderer`) | Tidak mengimpor apa pun dari `domain/` atau `serial/`. Hanya `android.graphics` dan `android.util.Log` |
| `domain/adapter/Bx5Adapter.kt` | 1.053 baris, tidak diubah |
| `domain/adapter/Bx5TextSegments.kt` | |
| `domain/model/Bx5ScreenConfig.kt` | Murni tipe BX. `app` memakainya dari modul BX |
| `domain/model/TjbxScreens.kt` | Dipakai `Bx5Adapter` dan `Bx5TextSegments` |
| Semua test di `test/.../protocol/bx5/` (12 file), `Bx5TextSegmentsTest`, `Bx5ScreenConfigTest`, `TjbxScreensTest` | Setelah ini `app/src/test` kosong, lihat langkah 5 |

### Disalin (ada di dua modul)

| File | Salinan di `app` | Salinan di modul BX |
|---|---|---|
| `serial/SerialPortManager.kt` | tetap, dipakai Simple Text, daftar port, dan log | `com.mascill.bx.serial` |
| `serial/BidirectionalSerialController.kt` | tetap, dipakai `SerialPortManager` `app` | `com.mascill.bx.serial` |
| `domain/model/LogEntry.kt` | tetap | `com.mascill.bx.model` |
| `domain/model/RunningTextPayload.kt` (+ `SectionPayload`) | tetap | `com.mascill.bx.model` |
| `domain/model/TextColor.kt` | tetap | `com.mascill.bx.model` |
| `domain/model/DisplayTarget.kt` | tetap, dipakai `SimpleTextFrameBuilder` dan UI | `com.mascill.bx.model` (dibutuhkan `Bx5ScreenConfig` dan `TjbxScreens`) |
| `domain/adapter/LEDAdapter.kt` | tetap | `com.mascill.bx.adapter` (dibutuhkan `Bx5Adapter`) |

### Tidak diduplikasi: `PingResult`

`PingResult` hanya hidup di modul BX (`com.mascill.bx.adapter`). `app` mengimpornya dari sana: `LEDAdapter` `app`, `SimpleTextAdapter`, `MainUiState`, `ConfigScreen`, `MainViewModel`. Alasannya, ia hasil balasan ping BX (baud, firmware, tipe controller). Menduplikasinya hanya menambah pemetaan di `MainUiState` dan `ConfigScreen` tanpa manfaat. Ubah keputusan ini bila Anda ingin semua tipe duplikat dulu.

### Tetap di `app`

`ui/`, `viewmodel/`, `MainActivity`, `App`, `SimpleTextAdapter`, `SimpleTextFrameBuilder`, `AdapterType`, `ConnectionConfig`, `SampleData`, dan semua salinan di atas.

### Baru di `app`

`Bx5AdapterBridge`, yaitu class yang mengimplementasikan `LEDAdapter` milik `app` dan membungkus `Bx5Adapter` dari modul BX.

## Jembatan di `app`

`Bx5Adapter` bicara dengan tipe modul BX (`RunningTextPayload`, `LogEntry`, `LEDAdapter`). Sisanya `app` bicara dengan tipe `app`. Jembatan menerjemahkan di tengah:

```
MainViewModel ── LEDAdapter (app) ──► Bx5AdapterBridge ──► Bx5Adapter (bx) ──► SerialPortManager (bx)
```

- `connect`, `ping`, `disconnect`: diteruskan. `Bx5ScreenConfig` dan `PingResult` adalah tipe BX, jadi tidak perlu diterjemahkan.
- `sendText(payload)`: payload `app` diubah ke payload BX. Pemetaan mudah: field sama, `TextColor` dipetakan lewat nama enum.
- `logFlow`: `LogEntry` BX diubah ke `LogEntry` `app` (pemetaan `direction`, `rawData`, `message`, `timestamp`).
- Jembatan membuka `val delegate: Bx5Adapter` untuk fitur khusus BX.

`App.kt` mendapat satu `SerialPortManager` tambahan dari modul BX (memakai `serialModuleAccess` yang sama) dan `createAdapter(BX_5)` mengembalikan jembatan.

`MainViewModel` memakai `delegate` untuk fitur khusus BX. Sekarang ada sekitar 11 tempat `as Bx5Adapter` / `as? Bx5Adapter`. Semuanya berubah menjadi `(x as? Bx5AdapterBridge)?.delegate`, perubahan mekanis tanpa logika baru. Selain itu ViewModel mengumpulkan **dua** `logFlow`: milik `app` dan milik `SerialPortManager` BX (sudah dipetakan). Tanpa ini log BX hilang dari tab Log.

## Langkah

Satu commit per langkah (conventional commits). Setiap langkah harus lolos `./gradlew :app:assembleDebug` sebelum lanjut.

### Langkah 0. Persiapan

1. Di repo ada perubahan belum di-commit di `MainScreen.kt`, `ConfigScreen.kt`, dan `MainViewModel.kt`. Commit atau stash dulu supaya pemindahan tidak tercampur.
2. Buat branch, misalnya `refactor/bx-communication`.
3. Catat baseline: `./gradlew :app:testDebugUnitTest :app:assembleDebug` harus hijau.
4. Cek apakah `LEDAdapter.logFlow` dipakai selain di `Bx5Adapter` dan `SimpleTextAdapter`. Dari kode, `MainViewModel` mengumpulkan `app.serialPortManager.logFlow`, bukan `adapter.logFlow`. Pastikan dengan `rg`.
5. Pastikan `.gitignore` sudah menutup `bx-communication/build` dan `.cxx`.

Commit: `chore: baseline sebelum pisah modul BX` (bila ada yang di-commit).

### Langkah 1. Modul kosong

1. `settings.gradle.kts`: tambah `include(":bx-communication")`.
2. `build.gradle.kts` (root): sudah punya alias `android.library`, tidak perlu diubah.
3. Buat `bx-communication/build.gradle.kts`:
   - plugin `android.library` dan `kotlin.android`
   - `namespace = "com.mascill.bx"`, `compileSdk = 36`, `minSdk = 24`, Java 17, `jvmTarget = "17"`
   - `testOptions { unitTests.isReturnDefaultValues = true }`, karena kode BX memakai `Log` dan `Bitmap`
   - `api(project(":serial-port"))` (tipe `SerialModuleAccess` muncul di konstruktor `SerialPortManager`)
   - `api(libs.coroutines.core)` (`SharedFlow` di API publik)
   - `testImplementation(libs.junit)` dan `testImplementation(libs.coroutines.test)`
   - tanpa Compose
4. Buat `bx-communication/src/main/AndroidManifest.xml` kosong bila AGP memintanya.
5. `app/build.gradle.kts`: tambah `implementation(project(":bx-communication"))`. `implementation(project(":serial-port"))` tetap.

Verifikasi: sync Gradle dan `:app:assembleDebug` hijau.

Commit: `chore: add bx-communication module skeleton`

### Langkah 2. Pindahkan protokol (`protocol/bx5`)

1. `git mv` 12 file `protocol/bx5/*` ke `bx-communication/src/main/kotlin/com/mascill/bx/protocol/bx5/`.
2. Ganti hanya baris `package`. File ini tidak mengimpor tipe `app`, jadi tidak ada `import` yang berubah.
3. `git mv` 12 test `protocol/bx5` ke `bx-communication/src/test/kotlin/com/mascill/bx/protocol/bx5/` dan ganti `package` serta `import`.
4. Di `app`, perbaiki import yang menunjuk ke `protocol.bx5` (nanti diselesaikan di langkah 4 karena pemakainya `Bx5Adapter`).

Verifikasi: `./gradlew :bx-communication:testDebugUnitTest` hijau. `PingGoldenFrameTest` dan test frame lain menjaga byte di kabel tetap identik.

Catatan: di langkah ini `app` belum compile karena `Bx5Adapter` di `app` masih mengimpor package lama. Kerjakan langkah 2 sampai 4 dalam satu rangkaian, atau tahan commit sampai langkah 4. Jangan commit keadaan yang tidak compile.

### Langkah 3. Model dan serial untuk modul BX

1. `git mv` `Bx5ScreenConfig.kt` dan `TjbxScreens.kt` ke `.../bx/model/`. Pindahkan juga `Bx5ScreenConfigTest` dan `TjbxScreensTest`.
2. Salin ke `.../bx/model/` (tetap ada di `app`): `DisplayTarget`, `TextColor`, `RunningTextPayload` (dengan `SectionPayload`), `LogEntry`.
3. Salin ke `.../bx/serial/` (tetap ada di `app`): `SerialPortManager`, `BidirectionalSerialController`. Impor `LogEntry` mengarah ke `com.mascill.bx.model`.
4. Perbaiki `import` di file yang baru dipindah atau disalin.

Verifikasi: `:bx-communication:compileDebugKotlin` hijau.

### Langkah 4. Pindahkan adapter

1. `git mv` `Bx5Adapter.kt` dan `Bx5TextSegments.kt` ke `.../bx/adapter/`, termasuk `Bx5TextSegmentsTest`.
2. Salin `LEDAdapter.kt` (berisi `PingResult`) ke `.../bx/adapter/`.
3. Di `app`, `LEDAdapter.kt` kehilangan definisi `PingResult` dan mengimpornya dari `com.mascill.bx.adapter`. Sisa interface `app` tetap.
4. `Bx5Adapter` tidak diubah selain `package` dan `import`.

Verifikasi: `./gradlew :bx-communication:testDebugUnitTest` hijau. Cek bahwa diff file yang dipindah hanya baris `package`/`import`: `git diff -M --stat` dan baca diff-nya.

### Langkah 5. Sambungkan `app`

1. Buat `Bx5AdapterBridge` di `app` (lokasi: `domain/adapter/`).
2. Buat fungsi pemetaan payload dan `LogEntry` (satu file, misalnya `BxMappers.kt`).
3. `App.kt`:
   - tambah `bxSerialPortManager` (`com.mascill.bx.serial.SerialPortManager(serialModuleAccess)`)
   - `createAdapter(BX_5)` mengembalikan `Bx5AdapterBridge(Bx5Adapter(bxSerialPortManager))`
4. `SimpleTextAdapter`: ganti import `Bx5ScreenConfig` ke modul BX. Tidak ada perubahan logika.
5. `MainViewModel`:
   - ganti semua `as Bx5Adapter` ke `(x as? Bx5AdapterBridge)?.delegate`
   - kumpulkan `logFlow` kedua (log BX dipetakan ke `LogEntry` `app`)
   - ganti import `Bx5ScreenConfig` dan `PingResult`
6. `MainUiState`, `ConfigScreen`: ganti import `PingResult` dan `Bx5ScreenConfig`.
7. Tambah test kecil untuk pemetaan payload dan log (menggantikan `app/src/test` yang kosong).

Verifikasi: `./gradlew :app:assembleDebug :app:testDebugUnitTest :bx-communication:testDebugUnitTest`.

Commit: `refactor: move BX-5 protocol and adapter into bx-communication`

### Langkah 6. Uji di perangkat

Pasang APK di perangkat dengan port serial, lalu cek:

- [ ] Simple Text: CONNECT, kirim teks, TX muncul di tab Log
- [ ] BX-5: CONNECT, Ping semua screen, screen yang menjawab terdeteksi
- [ ] BX-5: kirim teks, panel menampilkan teks yang sama seperti sebelum refactor
- [ ] Tab Log menampilkan TX **dan** RX BX-5 (bukti dua `logFlow` sudah digabung)
- [ ] ON/OFF layar dan DIAGNOSTIC berjalan
- [ ] BAUD RATE SWEEP berjalan tanpa CONNECT
- [ ] Pindah adapter Simple Text ↔ BX-5 beberapa kali tanpa port macet
- [ ] Daftar port tetap muncul

### Langkah 7. Dokumentasi

- `README.md`, bagian **Modul**: tambahkan `bx-communication/`, ubah tabel paket, tambah `./gradlew :bx-communication:testDebugUnitTest`.
- `docs/00-konteks.md`: perbarui peta file ke lokasi baru.
- Catat di docs bahwa ada dua salinan `SerialPortManager`, `LogEntry`, `RunningTextPayload`, `TextColor`, `DisplayTarget`, dan `LEDAdapter`, supaya tidak ada yang mengubah satu sisi saja.

Commit: `docs: describe bx-communication module`

## Risiko

| Risiko | Mitigasi |
|---|---|
| Dua `SerialPortManager` memegang `SerialModuleAccess` yang sama | Pola sekarang sudah satu adapter aktif sekali waktu, dan ganti adapter selalu disconnect dulu. Cek di langkah 6 |
| Log BX hilang dari tab Log | `MainViewModel` mengumpulkan dua `logFlow`. Dicek di langkah 6 |
| Tipe bernama sama di dua package membingungkan (`LogEntry`, `RunningTextPayload`) | Catatan di docs (langkah 7). Di file yang memakai keduanya, pakai import alias |
| Pemetaan `TextColor` salah warna | Test pemetaan (langkah 5). Pemetaan lewat nama enum, bukan urutan |
| Logika BX berubah tanpa sengaja saat pindah | Diff file BX hanya `package`/`import`. `PingGoldenFrameTest` dan test frame menjaga byte |
| `app` tidak compile di tengah langkah 2 sampai 4 | Kerjakan sebagai satu rangkaian, commit saat sudah compile |
| Kode BX memakai `Bitmap`/`Log` dan test JVM gagal di modul baru | `unitTests.isReturnDefaultValues = true` seperti di `app` |

## Di luar cakupan

Ini dikerjakan setelah pemisahan selesai dan stabil:

1. Hilangkan duplikasi. Modul BX menyediakan interface transport dan log sendiri. `app` mengimplementasikannya di atas `SerialPortManager`-nya. Modul BX berhenti bergantung ke `serial-port` bila memungkinkan.
2. Ganti `LEDAdapter` di modul BX dengan API khusus BX. Jembatan di `app` ikut disederhanakan.
3. Pecah `Bx5Adapter` (koneksi, ping, kirim teks, kontrol, diagnostic).
4. Ketatkan visibilitas ke `internal`. Yang `public` hanya API library.
5. Kembalikan `TjbxScreens` ke `app` (preset Transjakarta, bukan protokol) dan kirim lewat parameter. **Selesai:** `TjbxScreens` di `app`, dikirim sebagai `BtidSections` ke `Bx5Adapter`. Daftar empat screen awal ikut pindah (`TjbxScreens.screens()`).
6. Setelah API stabil, atur publish ke JitPack seperti `serial-port`.

## Selesai bila

- `./gradlew :app:assembleDebug :app:testDebugUnitTest :bx-communication:testDebugUnitTest` hijau
- Tidak ada file `protocol/bx5`, `Bx5Adapter`, `Bx5TextSegments`, `Bx5ScreenConfig`, atau `TjbxScreens` di `app`
- Seluruh checklist langkah 6 lolos di perangkat
- Docs diperbarui
