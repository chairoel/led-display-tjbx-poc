# Kasus: Simple Text

Jalur ini untuk papan LED yang parser-nya sudah ada di hardware, sama seperti OBU Mikrotrans. Aplikasi mengirim satu string ASCII lalu selesai. Controller tidak membalas, dan adapter tidak menunggu balasan.

Baud default **2400**. Ganti adapter di Config mengisi baud ini otomatis; pengguna masih bisa mengubahnya. Banner di Config hijau bila baud sama dengan default adapter.

## Kapan dipakai

Pilih **Simple Text Protocol** di tab Config, pilih port, tekan CONNECT, isi teks, tekan kirim.

CONNECT hanya membuka `/dev/tty…`. Ping di mode ini tidak mengirim frame: ia hanya memeriksa apakah port masih terbuka, lalu mengembalikan `controllerType = "Simple Text (one-way)"`.

## Alur

```mermaid
sequenceDiagram
    participant UI as Send Text
    participant VM as MainViewModel
    participant AD as SimpleTextAdapter
    participant FB as SimpleTextFrameBuilder
    participant SP as SerialPortManager
    participant LED as Papan LED

    UI->>VM: CONNECT
    VM->>AD: connect(port, baud)
    AD->>SP: buka port
    SP-->>VM: port terbuka

    UI->>VM: KIRIM
    VM->>AD: sendText(payload)
    AD->>FB: buildMultiFrame
    FB-->>AD: "$000~…%$100~…%$200~…%"
    AD->>SP: send(UTF-8)
    SP->>LED: byte string, tanpa tunggu
    AD-->>VM: sukses
```

Fungsi yang berjalan: `MainViewModel.sendText` → `SimpleTextAdapter.sendText` → `SimpleTextFrameBuilder.buildMultiFrame` → `SerialPortManager.send`. Method `sendAndReceive` tidak dipanggil.

## Bentuk string

Satu bagian:

```
$<BTID><warna><teks statis><warna><teks dinamis>%
```

| Potongan | Arti |
|---|---|
| `$000` | Indoor |
| `$100` | Side |
| `$200` | Front/Rear |
| `~` | Kuning |
| `{` | Merah |
| `}` | Hijau |
| `%` | Akhir bagian |

Bagian yang dimatikan, atau statis dan dinamisnya sama-sama kosong, tidak ikut. Tiga bagian yang ada digabung berurutan: Indoor, lalu Side, lalu Front/Rear. Karakter `|` **bukan** sisipan builder. Preset menaruhnya di dalam field statis (`1K|`) supaya string yang sampai ke TJBX tetap punya pemisah yang parser WinCE kenali.

Warna hanya ditulis bila field-nya tidak kosong. Contoh darurat, Indoor: statis merah lalu dinamis hijau menjadi `$000{PERHATIAN!}Menuju Halte Berikutnya%`. Tidak ada `|` di bagian itu karena field statisnya `PERHATIAN!`. Field Side preset yang sama tetap `1K|`.

## Contoh yang dikirim

Preset **Rute 1K — Blok M**:

| Bagian | Statis | Dinamis |
|---|---|---|
| Indoor `$000` | kosong | `Menuju Blok M` kuning |
| Side `$100` | `1K\|` kuning | `Cibubur - Blok M` kuning |
| Front `$200` | `1K\|` kuning | `Cibubur - Blok M` kuning |

String di kabel, UTF-8:

```
$000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
```

Preset lain di `SampleDataPresets`:

| Nama | String |
|---|---|
| Rute 1A — PIK NICE | `$000~Menuju NICE%$100~1A\|~PIK 2 - PIK Avenue via Nice%$200~1A\|~PIK 2 - PIK Avenue via Nice%` |
| Menuju Depo | `$000~Menuju Depo%$100~TJ\|~Menuju Depo%` |
| Persiapan Layanan | `$000~Persiapan Layanan%$100~TJ\|~Persiapan Layanan%` |
| Rute B13 | `$000~Menuju Halte Cipinang%$100~B13\|~Bekasi Barat - Blok M%$200~B13\|~Bekasi Barat - Blok M%` |
| Darurat | `$000{PERHATIAN!}Menuju Halte Berikutnya%$100~1K\|{DARURAT%` |
| Selamat Datang | `$000~Selamat Datang di Bus Transjakarta%$100~TJ\|~Selamat Datang%` |

Di tab Send Text, panel pratinjau menampilkan string yang sama sebelum dikirim. Log TX menampilkan ASCII bila mayoritas byte bisa dicetak. Tag Logcat: `LedSend`.

## Kenapa RX tidak dipakai

Papan OBU mengurai `$…%` sendiri dan tidak mengirim ACK. Menunggu RX akan selalu timeout dan menggagalkan kiriman yang sebenarnya sudah sampai.

Lapisan serial tetap memasang `ReadThread`. Kalau hardware kebetulan mengirim byte, byte itu masuk log RX dan antrian `incoming`. Adapter Simple Text tidak membacanya dan tidak mengubah keputusan kirim karenanya.

Batasan praktis: tidak ada cara protokol untuk tahu teks benar-benar tampil. Satu-satunya pemeriksaan adalah port terbuka, plus mata di papan.

## Kegagalan

| Keadaan | Yang terjadi |
|---|---|
| Semua bagian kosong atau dimatikan | `IllegalArgumentException("No text to send")`, tidak ada TX |
| Port belum dipilih | Config menolak CONNECT |
| Port gagal dibuka | Status error, pesan dari modul serial |
| Kirim saat port sudah tertutup | `Port serial belum terbuka` |
| Baud salah | Byte tetap keluar. Papan diam. Tidak ada RX yang memberitahu |

Karakter `$`, `%`, `~`, `{`, `}` di dalam teks ikut apa adanya. Di jalur ini mereka juga kode protokol, jadi teks pengguna yang mengandung karakter itu bisa memecah frame. Jalur BX-5 tidak punya masalah ini karena teks menjadi piksel, bukan string protokol.
