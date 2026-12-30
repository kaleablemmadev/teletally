package com.teletally.telebirrlitenertest.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

enum class ThemeMode { SYSTEM, LIGHT, DARK }

val LocalPalette = staticCompositionLocalOf { LightPalette }

@Composable
fun TeleTallyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) DarkPalette else LightPalette

    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.buttonStart,
            onPrimary = palette.onGreen,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            error = palette.warningPrimary,
            onError = palette.onGreen,
        )
    } else {
        lightColorScheme(
            primary = palette.buttonStart,
            onPrimary = palette.onGreen,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            error = palette.warningPrimary,
            onError = palette.onGreen,
        )
    }

    val d = LocalDensity.current
    val clamped = Density(density = d.density, fontScale = d.fontScale.coerceAtMost(1.3f))

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalDensity provides clamped,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}