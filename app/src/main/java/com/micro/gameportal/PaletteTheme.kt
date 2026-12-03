package com.micro.gameportal

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Maps a user-selectable [Palette] onto a Material 3 color scheme. */
fun Palette.toColorScheme(): ColorScheme {
    val scheme = if (isLight) lightColorScheme() else darkColorScheme()
    return scheme.copy(
        primary = Color(primary),
        onPrimary = Color(background),
        background = Color(background),
        onBackground = Color(text),
        surface = Color(background),
        onSurface = Color(text),
        surfaceVariant = Color(surfaceDim),
        onSurfaceVariant = Color(textDim),
        secondary = Color(accent),
        onSecondary = Color(background),
    )
}

/**
 * Material You palette for API 31+ when "Follow system colors" is enabled.
 * The dynamic scheme is projected onto the same [Palette] fields every screen
 * already reads, so the whole app follows the wallpaper seed.
 */
fun dynamicPalette(context: Context): Palette? {
    if (Build.VERSION.SDK_INT < 31) return null
    if (!GameSettings(context).dynamicColor) return null
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val scheme = try {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } catch (_: Exception) {
        return null
    }
    return Palette(
        name = "Dynamic",
        background = scheme.background.toArgb(),
        surface = scheme.surfaceContainerHigh.toArgb(),
        surfaceDim = scheme.surfaceContainer.toArgb(),
        primary = scheme.primaryContainer.toArgb(),
        text = scheme.onBackground.toArgb(),
        textDim = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.tertiary.toArgb(),
    )
}
