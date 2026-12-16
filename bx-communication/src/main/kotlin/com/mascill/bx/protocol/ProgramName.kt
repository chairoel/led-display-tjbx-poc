package com.mascill.bx.protocol

/** Program file name on the controller: `P` plus a 3-digit index (`P000`, `P001`, ...). */
internal const val PROGRAM_NAME_PREFIX = "P"

/** Number of digits in the program index. */
private const val PROGRAM_INDEX_DIGITS = 3

/** Index of the first program. TJBX always writes `P000`. */
internal const val FIRST_PROGRAM_INDEX = 0

/**
 * Program file name for [index], zero-padded to [PROGRAM_INDEX_DIGITS].
 *
 * Index `0` becomes `P000`.
 */
internal fun programFileName(index: Int): String =
    "$PROGRAM_NAME_PREFIX${index.toString().padStart(PROGRAM_INDEX_DIGITS, '0')}"

/** Default program name, used when the caller does not supply one. */
internal val DEFAULT_PROGRAM_NAME: String = programFileName(FIRST_PROGRAM_INDEX)
