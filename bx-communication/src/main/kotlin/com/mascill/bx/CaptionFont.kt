package com.mascill.bx

import android.content.Context
import com.mascill.bx.protocol.content.Bx5BitmapRenderer

/**
 * Loads both PT Sans faces used for caption bitmaps.
 *
 * The panel receives pixels. Each screen card picks [com.mascill.bx.model.CaptionFontStyle.Regular]
 * or [com.mascill.bx.model.CaptionFontStyle.Bold], and measurement uses that same face.
 * Call [install] once from [android.app.Application.onCreate], before any send.
 * The files are `assets/fonts/PTSans-Regular.ttf` and `assets/fonts/PTSans-Bold.ttf`
 * (ParaType, SIL Open Font License).
 */
object CaptionFont {
    fun install(context: Context) {
        Bx5BitmapRenderer.installCaptionFont(context.assets)
    }
}
