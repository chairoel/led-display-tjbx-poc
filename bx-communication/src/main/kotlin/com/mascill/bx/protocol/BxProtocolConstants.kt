/**
 * BX-5 protocol constants shared by more than one file.
 *
 * A constant used by only one file stays private in that file.
 */
package com.mascill.bx.protocol

// ─────────────────────────────────────────────────────────────────────────────
// Basic sizes
// ─────────────────────────────────────────────────────────────────────────────

/** Mask for reading a `Byte` as an unsigned value (0..255). */
internal const val BYTE_MASK = 0xFF

/** Number of bits in one byte. */
internal const val BITS_PER_BYTE = 8

/** Size of a 1-byte field. */
internal const val SIZE_BYTE = 1

/** Size of a 2-byte field (Int16, little-endian). */
internal const val SIZE_INT16 = 2

/** Size of a 4-byte field (Int32, little-endian). */
internal const val SIZE_INT32 = 4

/** Multiplier used by a hand-written `hashCode()`. */
internal const val HASH_PRIME = 31

/** Protocol flag: set. Used for lock, on, last block, overwrite, and nonvolatile. */
internal const val FLAG_SET = 1

/** Protocol flag: clear. */
internal const val FLAG_CLEAR = 0

// ─────────────────────────────────────────────────────────────────────────────
// On-wire frame wrapper: [A5 x 8] + escaped payload + [5A 5A]
// ─────────────────────────────────────────────────────────────────────────────

/** Frame preamble byte. */
internal const val PREAMBLE_BYTE: Byte = 0xA5.toByte()

/** Number of preamble bytes on a frame that is sent. */
internal const val PREAMBLE_LENGTH = 8

/** Frame trailer byte. */
internal const val TRAILER_BYTE: Byte = 0x5A

/** Number of trailer bytes. */
internal const val TRAILER_LENGTH = 2

// ─────────────────────────────────────────────────────────────────────────────
// Commands: group and id, shared by the command builder and the response parser
// ─────────────────────────────────────────────────────────────────────────────

/** LED command group: Ping, ProgramLock, SwitchOnOffScreen. */
internal const val CMD_GROUP_LED = 0xA2

/** OFS (on-controller file system) command group. */
internal const val CMD_GROUP_OFS = 0xA1

/** LED command id: Ping. */
internal const val CMD_PING = 0x00

/** LED command id: ProgramLock. */
internal const val CMD_PROGRAM_LOCK = 0x0E

/** LED command id: SwitchOnOffScreen. */
internal const val CMD_SWITCH_SCREEN = 0x05

/** OFS command id: FileDelete. */
internal const val CMD_FILE_DELETE = 0x01

/** OFS command id: StartWriteFile (SWF). */
internal const val CMD_START_WRITE_FILE = 0x02

/** OFS command id: WriteFileBlock (WFB). */
internal const val CMD_WRITE_FILE_BLOCK = 0x03

/** OFS command id: StartReadDir (SRD). */
internal const val CMD_START_READ_DIR = 0x06

/** OFS command id: ReadDirBlock (RDB). */
internal const val CMD_READ_DIR_BLOCK = 0x07

/** OFS command id: StartFileTransf (SFT). */
internal const val CMD_START_FILE_TRANSF = 0x08

/** OFS command id: EndFileTransf (EFT). */
internal const val CMD_END_FILE_TRANSF = 0x09

/** OFS command id: GetMemVolume (GMV). */
internal const val CMD_GET_MEM_VOLUME = 0x12

// ─────────────────────────────────────────────────────────────────────────────
// Program file
// ─────────────────────────────────────────────────────────────────────────────

/** Length of a file name on the controller (ASCII, zero-padded). */
internal const val FILE_NAME_SIZE = 4

/** Length of a CRC-32, at the end of a program file, in SWF, and in a directory entry. */
internal const val CRC32_SIZE = 4

/**
 * Display mode TJBX sends for the left label in a two-text layout.
 *
 * The firmware meaning of this byte is not verified. The value is taken as-is
 * from `Program.cs`.
 */
internal const val DISPLAY_MODE_STATIC = 1

/**
 * Display mode TJBX sends for a single text or for a scrolling area.
 *
 * The firmware meaning of this byte is not verified. The value is taken as-is
 * from `Program.cs`.
 */
internal const val DISPLAY_MODE_SCROLL_LEFT = 4

/** Default scroll speed for a text area and for screen configuration. */
internal const val DEFAULT_SCROLL_SPEED = 4

// ─────────────────────────────────────────────────────────────────────────────
// Screen color type
// ─────────────────────────────────────────────────────────────────────────────

/** Screen color type: monochrome. */
internal const val COLOR_TYPE_MONO = 1

/** Screen color type: red and green. */
internal const val COLOR_TYPE_RG = 2

/** Screen color type: RGB565. */
internal const val COLOR_TYPE_RGB565 = 3

/** Alpha `0xFF` in ARGB. This is also solid black when the RGB channels are 0. */
internal const val ARGB_OPAQUE_BLACK = 0xFF000000.toInt()

// ─────────────────────────────────────────────────────────────────────────────
// Controller and serial port
// ─────────────────────────────────────────────────────────────────────────────

/** Controller address of the BX-5U1 test panel. */
internal const val DEFAULT_CONTROLLER_ADDRESS = 3

/** Serial baud rate 9600. */
internal const val BAUD_RATE_9600 = 9_600

/** Serial baud rate 19200. */
internal const val BAUD_RATE_19200 = 19_200

/** Serial baud rate 38400. */
internal const val BAUD_RATE_38400 = 38_400

/** Serial baud rate 57600. BX-5 and TJBX.exe use this rate. */
internal const val BAUD_RATE_57600 = 57_600

/** Serial baud rate 115200. */
internal const val BAUD_RATE_115200 = 115_200
