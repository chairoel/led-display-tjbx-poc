package com.mascill.serialport.constant

import android.content.Context
import android.widget.ArrayAdapter

object BaudRates {
    // Labels shown in the spinner
    val names: List<String> = listOf(
        "50","75","110","134","150","200","300","600",
        "1200","1800","2400","4800","9600","19200","38400",
        "57600","115200","230400","460800","921600"
    )

    // Integer values used to set the baud rate
    val values: IntArray = intArrayOf(
        50,  75, 110, 134, 150, 200, 300, 600,
        1200,1800,2400,4800,9600,19200,38400,
        57600,115200,230400,460800,921600
    )

    // Default to 115200 when that rate is in the list
    val defaultIndex: Int = values.indexOf(115200).let { if (it >= 0) it else 0 }
    fun valueAt(index: Int): Int = values.getOrElse(index) { values[defaultIndex] }

    fun adapter(context: Context): ArrayAdapter<String> =
        ArrayAdapter(context, android.R.layout.simple_spinner_item, names).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
}