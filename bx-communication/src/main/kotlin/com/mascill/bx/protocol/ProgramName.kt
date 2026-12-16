package com.mascill.bx.protocol

/** Nama file program di controller: `P` + indeks 3 digit (`P000`, `P001`, ...). */
internal const val PROGRAM_NAME_PREFIX = "P"

/** Jumlah digit indeks pada nama program. */
private const val PROGRAM_INDEX_DIGITS = 3

/** Indeks program pertama. TJBX selalu menulis `P000`. */
internal const val FIRST_PROGRAM_INDEX = 0

internal fun programFileName(index: Int): String =
    "$PROGRAM_NAME_PREFIX${index.toString().padStart(PROGRAM_INDEX_DIGITS, '0')}"

/** Nama program bawaan, dipakai bila pemanggil tidak memberi nama. */
internal val DEFAULT_PROGRAM_NAME: String = programFileName(FIRST_PROGRAM_INDEX)
