package com.mascill.serialport.constant

import android.content.Context
import android.widget.ArrayAdapter

/**
 * Parity options for the spinner, and their JNI parity codes:
 * 0=none, 1=even, 2=odd, 3=mark, 4=space
 */
object ParityOptions {
    /** Label shown in the UI */
    val names: List<String> = listOf("none", "even", "odd", "mark", "space")

    /** Int value sent to native code (matches SerialPort.c) */
    val values: IntArray = intArrayOf(0, 1, 2, 3, 4)

    /** Index default (none) */
    val defaultIndex: Int = 0

    /** Parity value for a spinner index, falling back to the default */
    fun valueAt(index: Int): Int = values.getOrElse(index) { values[defaultIndex] }

    /** Spinner index for a parity value, used when restoring a selection */
    fun indexOfValue(value: Int): Int = values.indexOf(value).let { if (it >= 0) it else defaultIndex }

    /** Ready-to-use adapter for a Spinner */
    fun adapter(ctx: Context): ArrayAdapter<String> =
        ArrayAdapter(ctx, android.R.layout.simple_spinner_item, names).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
}
