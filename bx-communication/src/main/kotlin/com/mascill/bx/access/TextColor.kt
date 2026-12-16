package com.mascill.bx.access

enum class TextColor(val escape: String, val label: String, val argb: Int) {
    YELLOW("~", "Yellow", 0xFFFFFF00.toInt()),
    RED("{", "Red", 0xFFFF0000.toInt()),
    GREEN("}", "Green", 0xFF00FF00.toInt()),
}
