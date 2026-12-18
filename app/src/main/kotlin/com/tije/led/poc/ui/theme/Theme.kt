package com.tije.led.poc.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Transjakarta Blue
private val Primary = Color(0xFF1565C0)
private val PrimaryVariant = Color(0xFF0D47A1)
private val Secondary = Color(0xFF00BCD4)

// LED Colors
val LedYellow = Color(0xFFFFC107)
val LedRed = Color(0xFFF44336)
val LedGreen = Color(0xFF4CAF50)

// Log Colors
val LogTxColor = Color(0xFF00BCD4)   // Cyan
val LogRxColor = Color(0xFFCDDC39)   // Lime
val LogErrorColor = Color(0xFFF44336) // Red

private val DarkColorScheme = darkColorScheme(
    primary = Primary,
    secondary = Secondary,
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    error = LedRed,
)

private val LightColorScheme = lightColorScheme(
    primary = Primary,
    secondary = Secondary,
    background = Color(0xFFFAFAFA),
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color.Black,
    onSurface = Color.Black,
    error = LedRed,
)

@Composable
fun LedDisplayPocTheme(
    darkTheme: Boolean = true, // Dark theme is the default for IoT and hardware testing
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
