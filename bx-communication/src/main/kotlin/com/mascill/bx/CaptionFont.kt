package com.mascill.bx

import android.content.Context
import com.mascill.bx.protocol.content.Bx5BitmapRenderer

/**
 * PT Sans Regular, drawn into caption bitmaps before they are sent to the panel.
 *
 * The panel receives pixels, so this is the face that appears on the LED.
 * Call [install] once from [android.app.Application.onCreate], before any send.
 * The file is `assets/fonts/PTSans-Regular.ttf` (ParaType, SIL Open Font License).
 */
object CaptionFont {
    fun install(context: Context) {
        Bx5BitmapRenderer.installCaptionFont(context.assets)
    }
}
