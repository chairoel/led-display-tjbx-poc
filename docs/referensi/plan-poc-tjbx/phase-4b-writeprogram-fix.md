# Phase 4B: WriteProgram Flow Fix — Berdasarkan Log Hardware Real

> **Estimasi**: 0.5 hari
> **Prasyarat**: Phase 3B selesai
> **Output**: WriteProgram flow yang sesuai dengan log TJBX.exe di hardware real
> **Bukti**: Screenshot console Liliput OBU (Windows CE) — 4 Nov 2026

---

## Latar Belakang

Pada 4 Nov 2026, ditemukan **screenshot log console TJBX.exe** yang berjalan
di OBU Liliput (Windows CE). Log menunjukkan WriteProgram flow yang **berbeda**
dari yang kita implementasikan berdasarkan decompile flowchart.

### Log Asli dari Hardware

```
$000~MOHON MAAF, TIDAK MELAYANI PE...
Screen 2: SFT.
Screen 2: RDB.
Screen 2: GMV.
Screen 2: SWF.
Screen 2: WFB.
Screen 2: EFT.
Screen 2: write program success.
$100~MAAF TIDAK MELAYANI PNP
Screen 1: SFT.
Screen 1: RDB.
Screen 1: GMV.
Screen 1: SWF.
Screen 1: WFB.
Screen 1: EFT.
Screen 1: write program success.
Screen 3: SFT.
Screen 3: RDB.
Screen 3: GMV.
Screen 3: SWF.
Screen 3: WFB.
Screen 3: EFT.
Screen 3: write program success.
Screen 4: SFT.
Screen 4: RDB.
Screen 4: GMV.
Screen 4: SWF.
Screen 4: WFB.
Screen 4: EFT.
Screen 4: write program success.
```

### Mapping Log → Command

| Log | Command | Deskripsi |
|-----|---------|-----------|
| `SFT` | `StartFileTransf` | Mulai sesi file transfer |
| `RDB` | `ReadDirBlock` | Baca daftar file di controller |
| `GMV` | `GetMemVolume` | Cek memori tersedia |
| `SWF` | `StartWriteFile` | **Mulai menulis file** ← BELUM ADA DI POC |
| `WFB` | `WriteFileBlock` | Kirim data per block |
| `EFT` | `EndFileTransf` | Selesai transfer |

### Temuan Kritis

| # | Temuan | Dampak |
|---|--------|--------|
| 1 | **`StartWriteFile` (SWF) tidak ada di POC** | Command ini terpisah dari `StartFileTransf`. POC langsung dari SFT ke WFB, skip SWF |
| 2 | **`ReadDirBlock` (RDB) dipanggil per-screen** | POC tidak melakukan RDB sebelum write. TJBX.exe cek directory dulu |
| 3 | **`ProgramLock` & `Ping` tidak muncul di log** | Mungkin dilakukan sekali saat boot, bukan per-screen write |
| 4 | **`FileDelete` tidak muncul di log** | POC menghapus file sebelum write, tapi TJBX.exe tidak (mungkin overwrite) |
| 5 | **Urutan SFT → RDB → GMV beda dari POC** | POC: GMV → Delete → SFT. Real: SFT → RDB → GMV |

---

## Flow Comparison

### POC Saat Ini (SALAH)

```
ProgramLock(UNLOCK)     ← tidak di log real
Ping                    ← tidak di log real
GetMemVolume (GMV)
FileDelete              ← tidak di log real
StartFileTransf (SFT)
WriteFileBlock (WFB)    ← langsung, skip SWF!
EndFileTransf (EFT)
ProgramLock(SAVE)       ← tidak di log real
```

### TJBX.exe Real (BENAR — dari foto)

```
StartFileTransf (SFT)   ← PERTAMA, bukan di tengah
ReadDirBlock (RDB)       ← cek file existing
GetMemVolume (GMV)       ← cek memori
StartWriteFile (SWF)     ← COMMAND BARU, mulai actual write
WriteFileBlock (WFB)     ← kirim data
EndFileTransf (EFT)      ← selesai
→ write program success
```

### Target Flow (Diperbaiki)

```
[Optional: ProgramLock(UNLOCK) — mungkin hanya sekali saat connect]
[Optional: Ping — mungkin hanya sekali saat connect]
Per screen:
  1. StartFileTransf (SFT)  — declare file to transfer
  2. ReadDirBlock (RDB)     — check existing files
  3. GetMemVolume (GMV)     — verify memory available
  4. StartWriteFile (SWF)   — begin actual write ← BARU
  5. WriteFileBlock (WFB)   — transfer data blocks
  6. EndFileTransf (EFT)    — complete transfer
[Optional: ProgramLock(SAVE) — mungkin hanya sekali di akhir]
```

---

## Step 4B.1 — Tambah Command `StartWriteFile`

### File: `Bx5Commands.kt`

`StartWriteFile` (SWF) adalah OFS command yang **terpisah** dari `StartFileTransf`.
Berdasarkan posisinya di OFS command set, kemungkinan command ID-nya:

```
CMD_START_FILE_TRANSF = 0x10  (SFT)
CMD_WRITE_FILE_BLOCK  = 0x11  (WFB)
CMD_END_FILE_TRANSF   = 0x12  (EFT)
CMD_START_WRITE_FILE  = 0x13  (SWF) ← kemungkinan besar
```

> **CATATAN**: Command ID `0x13` untuk SWF adalah **best guess** berdasarkan
> sequential numbering. Jika controller reject (NACK), coba:
> - `0x14` (offset 1)
> - `0x20` (next group)
> - Atau capture traffic dari TJBX.exe untuk dapatkan byte exact

### Implementasi

```kotlin
// Di Bx5Commands.kt — tambahkan:
private const val CMD_START_WRITE_FILE: Byte = 0x13

/**
 * Build StartWriteFile command.
 * Dipanggil setelah StartFileTransf dan sebelum WriteFileBlock.
 *
 * Berdasarkan log TJBX.exe: SFT → RDB → GMV → SWF → WFB → EFT
 * SWF kemungkinan menandai bahwa data siap ditulis ke flash
 * setelah directory dan memory sudah diverifikasi.
 *
 * @param fileName File name yang akan ditulis
 * @param fileLen Total file length in bytes
 */
fun buildStartWriteFile(
    fileName: String,
    fileLen: Int,
): ByteArray {
    val data = mutableListOf<Byte>()

    // File name (16 bytes, null-padded)
    data.addAll(Bx5ByteUtils.fixedLengthString(fileName, 16).toList())

    // File length (4 bytes LE)
    data.addAll(Bx5ByteUtils.toIntLE(fileLen).toList())

    return buildCommand(
        rtnReq = 0x01,
        cmdGroup = CMD_GROUP_OFS,
        cmd = CMD_START_WRITE_FILE,
        data = data.toByteArray(),
    )
}
```

---

## Step 4B.2 — Perbaiki WriteProgram Flow di `Bx5Adapter`

### File: `Bx5Adapter.kt`

Ubah `sendText()` agar urutan command sesuai log hardware real.

### Perubahan Flow

```kotlin
override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
    val builder = frameBuilder
        ?: return Result.failure(IllegalStateException("Not connected"))

    return try {
        // Generate program file from payload
        emitStatus("Generating program file...")
        val areas = buildTextCaptionAreas(payload)
        if (areas.isEmpty()) {
            return Result.failure(IllegalArgumentException("No text areas to send"))
        }

        val programFile = Bx5ProgramFile.generateProgramFile(
            areaConfig = areas.first(),
            screenWidth = screenConfig.width,
            screenHeight = screenConfig.height,
            colorType = screenConfig.colorType,
        )

        // Execute WriteProgram flow (sesuai log TJBX.exe real)
        transferProgramFile(builder, programFile)
            .onFailure { return Result.failure(it) }

        emitStatus("Program sent successfully!")
        Result.success(Unit)
    } catch (e: Exception) {
        emitError("SendText failed: ${e.message}")
        Result.failure(e)
    }
}
```

### Perubahan `transferProgramFile`

```kotlin
private suspend fun transferProgramFile(
    builder: Bx5FrameBuilder,
    programFile: ProgramFileData,
): Result<Unit> {
    val fileName = programFile.fileName
    val fileData = programFile.data
    val fileLen = fileData.size

    // Step 1: SFT — StartFileTransf
    emitStatus("SFT: Starting file transfer: $fileName ($fileLen bytes)")
    sendCommand(
        builder,
        Bx5Commands.buildStartFileTransf(fileName, fileLen, overwrite = true),
    ).onFailure { return Result.failure(it) }
    delay(interCommandDelayMs)

    // Step 2: RDB — ReadDirBlock (check existing files)
    emitStatus("RDB: Reading directory...")
    sendCommand(builder, Bx5Commands.buildStartReadDir(FileType.PROGRAM))
    // Ignore result — informational only
    delay(interCommandDelayMs)

    // Step 3: GMV — GetMemVolume
    emitStatus("GMV: Checking memory...")
    val memResult = getMemoryVolume(builder)
    memResult.fold(
        onSuccess = { memVolume ->
            if (memVolume.availableBytes < fileLen) {
                return Result.failure(
                    Bx5ProtocolException(
                        "MEM not enough: need $fileLen bytes, " +
                        "available ${memVolume.availableBytes}"
                    )
                )
            }
            emitStatus("GMV: Memory OK (${memVolume.availableBytes} available)")
        },
        onFailure = {
            emitStatus("GMV: Warning — could not check memory, continuing...")
        },
    )
    delay(interCommandDelayMs)

    // Step 4: SWF — StartWriteFile ← BARU!
    emitStatus("SWF: Starting write...")
    sendCommand(
        builder,
        Bx5Commands.buildStartWriteFile(fileName, fileLen),
    ).onFailure {
        // Jika SWF gagal, coba tanpa SWF (fallback untuk controller yang tidak support)
        emitStatus("SWF: Command failed, trying direct write...")
    }
    delay(interCommandDelayMs)

    // Step 5: WFB — WriteFileBlock (loop)
    var offset = 0
    var blockNum = 0
    while (offset < fileLen) {
        val remaining = fileLen - offset
        val blockSize = minOf(remaining, fileBlockSize)
        val blockData = fileData.copyOfRange(offset, offset + blockSize)

        blockNum++
        emitStatus("WFB: Block $blockNum (offset=$offset, size=$blockSize)")

        sendCommand(builder, Bx5Commands.buildWriteFileBlock(offset, blockData))
            .onFailure { return Result.failure(it) }

        offset += blockSize
        delay(interCommandDelayMs)
    }

    // Step 6: EFT — EndFileTransf
    emitStatus("EFT: Ending transfer...")
    sendCommand(builder, Bx5Commands.buildEndFileTransf())
        .onFailure { return Result.failure(it) }

    return Result.success(Unit)
}
```

---

## Step 4B.3 — Pindahkan ProgramLock & Ping ke Connect/Disconnect

### Alasan

Log hardware menunjukkan ProgramLock dan Ping **tidak dipanggil per-write**.
Kemungkinan besar dipanggil:
- **ProgramLock(UNLOCK)**: sekali saat connect / awal sesi
- **Ping**: sekali saat connect untuk verifikasi
- **ProgramLock(SAVE_NO_POWER)**: sekali saat disconnect / akhir sesi

### Perubahan di `connect()`

```kotlin
override suspend fun connect(
    portName: String,
    baudRate: Int,
    screenConfig: Bx5ScreenConfig?,
): Result<Unit> {
    // ... existing setup code ...

    // Connect serial port
    val result = serialPortManager.connect(portName, baudRate)
    if (result.isFailure) return result

    // Post-connect: Unlock + Ping (sekali saja)
    emitStatus("Unlocking program...")
    sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.UNLOCK))
    delay(interCommandDelayMs)

    emitStatus("Pinging controller...")
    val pingResult = ping()
    // Log ping result tapi jangan fail connect

    return Result.success(Unit)
}
```

### Perubahan di `disconnect()`

```kotlin
override suspend fun disconnect() {
    // Save sebelum disconnect
    frameBuilder?.let { builder ->
        emitStatus("Saving program to flash...")
        sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.SAVE_NO_POWER))
    }

    frameBuilder?.resetSequence()
    frameBuilder = null
    serialPortManager.disconnect()
}
```

---

## Step 4B.4 — Tambah Log Format Sesuai TJBX.exe

### Tujuan

Agar log di POC mirip dengan log console TJBX.exe, memudahkan perbandingan
saat test hardware.

### Format Target

```
$000~Menuju Blok M%
Screen 1: SFT.
Screen 1: RDB.
Screen 1: GMV.
Screen 1: SWF.
Screen 1: WFB.
Screen 1: EFT.
Screen 1: write program success.
```

### Implementasi

Update `emitStatus()` calls di `transferProgramFile` agar format
log-nya match TJBX.exe (sudah di-cover di Step 4B.2 dengan prefix SFT/RDB/GMV/SWF/WFB/EFT).

---

## Ringkasan Perubahan

### File yang Diubah

| File | Perubahan |
|------|-----------|
| `protocol/bx5/Bx5Commands.kt` | Tambah `buildStartWriteFile()` (SWF, cmd 0x13) |
| `domain/adapter/Bx5Adapter.kt` | Perbaiki flow: SFT→RDB→GMV→SWF→WFB→EFT |
| `domain/adapter/Bx5Adapter.kt` | Pindah ProgramLock & Ping ke connect/disconnect |

### Tidak Ada File Baru

---

## Validasi Phase 4B — Checklist

### Flow Order
- [x] WriteProgram flow: SFT → RDB → GMV → SWF → WFB → EFT
- [x] Log format mirip TJBX.exe (SFT/RDB/GMV/SWF/WFB/EFT prefix)
- [x] ProgramLock(UNLOCK) dipanggil saat connect, bukan per-write
- [x] ProgramLock(SAVE) dipanggil saat disconnect, bukan per-write
- [x] Ping dipanggil saat connect, bukan per-write

### Command StartWriteFile (SWF)
- [x] `buildStartWriteFile()` ada di `Bx5Commands.kt`
- [x] SWF dipanggil setelah GMV dan sebelum WFB
- [x] Jika SWF di-NACK controller → fallback tanpa SWF (graceful)

### Memory Check
- [x] GMV cek available vs file size
- [x] Abort jika memory tidak cukup ("MEM not enough")

### Hardware Test
- [ ] Ping berhasil → controller merespons
- [ ] WriteProgram → teks muncul di LED
- [ ] Jika SWF cmd 0x13 gagal → coba cmd alternatif (0x14, 0x20)
- [ ] Log POC bisa dibandingkan side-by-side dengan log TJBX.exe

---

## Catatan untuk AI Agent

1. **Command ID `0x13` untuk SWF adalah educated guess.** Jika controller
   mengembalikan NACK `NO_CMD` (0x01), berarti command ID salah. Dalam hal
   ini, perlu capture serial traffic dari TJBX.exe untuk dapatkan byte exact.

2. **SWF mungkin memiliki parameter berbeda dari SFT.** Kita assume fileName +
   fileLen seperti SFT, tapi bisa jadi parameternya berbeda (misalnya hanya
   offset atau flag). Jika NACK, coba dengan parameter minimal: hanya
   `buildCommand(rtnReq=0x01, cmdGroup=OFS, cmd=0x13, data=byteArrayOf())`.

3. **Graceful fallback** — jika SWF tidak dikenali controller, jangan abort
   seluruh WriteProgram. Skip SWF dan lanjut ke WFB. Bisa jadi controller
   versi baru tidak butuh SWF.

4. **ProgramLock di connect/disconnect** — ini asumsi berdasarkan tidak adanya
   log ProgramLock di screenshot. Jika hardware test gagal tanpa ProgramLock
   per-write, kembalikan ke flow lama sebagai fallback.

5. **ReadDirBlock** — di flow real hanya dipanggil `StartReadDir` (yang memicu
   log "RDB"). Result-nya mungkin dipakai internal untuk cek apakah file perlu
   di-overwrite. POC bisa fire-and-forget (kirim command, terima response,
   tapi tidak perlu proses hasilnya untuk sekarang).

6. **Ideal scenario**: capture serial traffic (hex bytes) dari BTPort saat
   TJBX.exe kirim ke LED. Ini akan memberikan exact byte sequence termasuk
   command ID untuk SWF. Tools: serial port sniffer atau tee serial logger.

7. Setelah Phase 4B selesai dan **terverifikasi di hardware**, lanjut ke
   Phase 5 (Multi-Screen).
