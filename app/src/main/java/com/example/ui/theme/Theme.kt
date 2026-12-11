package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.AccentPalette
import com.example.domain.model.AppThemeMode

private fun accentTriplet(palette: AccentPalette): Triple<Color, Color, Color> = when (palette) {
    AccentPalette.CRIMSON -> Triple(CrimsonPrimary, CrimsonSecondary, CrimsonTertiary)
    AccentPalette.COBALT -> Triple(CobaltPrimary, CobaltSecondary, CobaltTertiary)
    AccentPalette.EMERALD -> Triple(EmeraldPrimary, EmeraldSecondary, EmeraldTertiary)
    AccentPalette.AMBER -> Triple(AmberPrimary, AmberSecondary, AmberTertiary)
}

private fun buildDarkScheme(palette: AccentPalette, amoled: Boolean): ColorScheme {
    val (p, s, t) = accentTriplet(palette)
    return darkColorScheme(
        primary = p,
        onPrimary = Color.White,
        primaryContainer = p.copy(alpha = 0.20f),
        onPrimaryContainer = Color.White,
        secondary = s,
        tertiary = t,
        background = if (amoled) AmoledBlack else DarkBg,
        onBackground = Color(0xFFF2F2F7),
        surface = if (amoled) AmoledSurface else DarkSurface,
        onSurface = Color(0xFFF2F2F7),
        surfaceVariant = if (amoled) AmoledSurfaceElevated else DarkSurfaceElevated,
        onSurfaceVariant = Color(0xFFAEAEB8),
        surfaceContainer = if (amoled) AmoledSurface else DarkSurface,
        surfaceContainerHigh = if (amoled) AmoledSurfaceElevated else DarkSurfaceElevated,
        outlineVariant = Color(0xFF2C2C36),
    )
}

private fun buildLightScheme(palette: AccentPalette): ColorScheme {
    val (p, s, t) = accentTriplet(palette)
    return lightColorScheme(
        primary = p,
        onPrimary = Color.White,
        primaryContainer = p.copy(alpha = 0.14f),
        onPrimaryContainer = Color(0xFF1A1A22),
        secondary = s,
        tertiary = t,
        background = LightBg,
        onBackground = Color(0xFF14141A),
        surface = LightSurface,
        onSurface = Color(0xFF14141A),
        surfaceVariant = LightSurfaceElevated,
        onSurfaceVariant = Color(0xFF555562),
        surfaceContainer = LightSurface,
        surfaceContainerHigh = LightSurfaceElevated,
    )
}

@Composable
fun TubeTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = true,
    accentPalette: AccentPalette = AccentPalette.CRIMSON,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED_BLACK -> true
    }
    val amoled = themeMode == AppThemeMode.AMOLED_BLACK

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val base = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (amoled) {
                base.copy(
                    background = AmoledBlack,
                    surface = AmoledSurface,
                    surfaceContainer = AmoledSurface,
                    surfaceContainerHigh = AmoledSurfaceElevated,
                )
            } else {
                base
            }
        }
        useDark -> buildDarkScheme(accentPalette, amoled)
        else -> buildLightScheme(accentPalette)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TubeTypography,
        content = content,
    )
}
