package com.mascill.bx.protocol

/*
 * Konstanta protokol BX-5 yang dipakai lebih dari satu file.
 * Konstanta yang hanya dipakai satu file tetap private di file itu.
 */

// ─────────────────────────────────────────────────────────────────────────────
// Ukuran dasar
// ─────────────────────────────────────────────────────────────────────────────

/** Topeng untuk membaca `Byte` sebagai nilai tak bertanda (0..255). */
internal const val BYTE_MASK = 0xFF

/** Jumlah bit dalam satu byte. */
internal const val BITS_PER_BYTE = 8

/** Ukuran field 1 byte. */
internal const val SIZE_BYTE = 1

/** Ukuran field 2 byte (Int16, little-endian). */
internal const val SIZE_INT16 = 2

/** Ukuran field 4 byte (Int32, little-endian). */
internal const val SIZE_INT32 = 4

/** Pengali hash code untuk `hashCode()` manual. */
internal const val HASH_PRIME = 31

/** Nilai flag protokol: aktif (lock, on, last block, overwrite, nonvolatile). */
internal const val FLAG_SET = 1

/** Nilai flag protokol: tidak aktif. */
internal const val FLAG_CLEAR = 0

// ─────────────────────────────────────────────────────────────────────────────
// Pembungkus frame di kabel: [A5 x 8] + payload ter-escape + [5A 5A]
// ─────────────────────────────────────────────────────────────────────────────

/** Byte preamble frame. */
internal const val PREAMBLE_BYTE: Byte = 0xA5.toByte()

/** Jumlah byte preamble pada frame yang dikirim. */
internal const val PREAMBLE_LENGTH = 8

/** Byte trailer frame. */
internal const val TRAILER_BYTE: Byte = 0x5A

/** Jumlah byte trailer. */
internal const val TRAILER_LENGTH = 2

// ─────────────────────────────────────────────────────────────────────────────
// Perintah: grup dan ID (dipakai pembuat perintah dan parser jawaban)
// ─────────────────────────────────────────────────────────────────────────────

/** Grup perintah LED: Ping, ProgramLock, SwitchOnOffScreen. */
internal const val CMD_GROUP_LED = 0xA2

/** Grup perintah OFS (file system). */
internal const val CMD_GROUP_OFS = 0xA1

internal const val CMD_PING = 0x00
internal const val CMD_PROGRAM_LOCK = 0x0E
internal const val CMD_SWITCH_SCREEN = 0x05

internal const val CMD_FILE_DELETE = 0x01
internal const val CMD_START_WRITE_FILE = 0x02
internal const val CMD_WRITE_FILE_BLOCK = 0x03
internal const val CMD_START_READ_DIR = 0x06
internal const val CMD_READ_DIR_BLOCK = 0x07
internal const val CMD_START_FILE_TRANSF = 0x08
internal const val CMD_END_FILE_TRANSF = 0x09
internal const val CMD_GET_MEM_VOLUME = 0x12

// ─────────────────────────────────────────────────────────────────────────────
// File program
// ─────────────────────────────────────────────────────────────────────────────

/** Panjang nama file di controller (ASCII, di-pad nol). */
internal const val FILE_NAME_SIZE = 4

/** Panjang CRC-32 (di akhir program file, di SWF, dan di entri direktori). */
internal const val CRC32_SIZE = 4

/**
 * Display mode seperti yang dikirim TJBX ke `BxTextCaptionArea`:
 * `4` untuk teks tunggal / area yang bergerak, `1` untuk label kiri pada layout dua teks.
 * Arti byte-nya belum terverifikasi di firmware; nilai diambil apa adanya dari `Program.cs`.
 */
internal const val DISPLAY_MODE_STATIC = 1
internal const val DISPLAY_MODE_SCROLL_LEFT = 4

/** Kecepatan gulir bawaan area teks dan konfigurasi screen. */
internal const val DEFAULT_SCROLL_SPEED = 4

// ─────────────────────────────────────────────────────────────────────────────
// Tipe warna layar
// ─────────────────────────────────────────────────────────────────────────────

internal const val COLOR_TYPE_MONO = 1
internal const val COLOR_TYPE_RG = 2
internal const val COLOR_TYPE_RGB565 = 3

/** Alpha 0xFF pada ARGB. Sekaligus hitam penuh bila RGB = 0. */
internal const val ARGB_OPAQUE_BLACK = 0xFF000000.toInt()

// ─────────────────────────────────────────────────────────────────────────────
// Controller dan serial
// ─────────────────────────────────────────────────────────────────────────────

/** Alamat controller panel uji BX-5U1. */
internal const val DEFAULT_CONTROLLER_ADDRESS = 3

internal const val BAUD_RATE_9600 = 9_600
internal const val BAUD_RATE_19200 = 19_200
internal const val BAUD_RATE_38400 = 38_400
internal const val BAUD_RATE_57600 = 57_600
internal const val BAUD_RATE_115200 = 115_200
