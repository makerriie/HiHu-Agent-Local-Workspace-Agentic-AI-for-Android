package com.local.hihuagent.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Palet aktif; dibaca komponen lewat [HiHuTheme.colors]. */
val LocalHiHuColors = staticCompositionLocalOf { HiHuDarkColors }

object HiHuTheme {
    val colors: HiHuColors
        @Composable
        @ReadOnlyComposable
        get() = LocalHiHuColors.current
}

/** Mode tema yang dipersist di DataStore. */
enum class ThemeMode(val wire: String) {
    DARK("dark"),
    LIGHT("light");

    val isDark: Boolean get() = this == DARK

    companion object {
        fun fromWire(value: String?): ThemeMode =
            if (value?.equals("light", ignoreCase = true) == true) LIGHT else DARK
    }
}

private fun schemeOf(colors: HiHuColors, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = colors.accentSolid,
        onPrimary = colors.accentOnSolid,
        primaryContainer = colors.elevated,
        onPrimaryContainer = colors.textPrimary,
        inversePrimary = colors.textSecondary,
        secondary = colors.accentSolid,
        onSecondary = colors.accentOnSolid,
        secondaryContainer = colors.elevated,
        onSecondaryContainer = colors.textPrimary,
        tertiary = colors.accentSolid,
        onTertiary = colors.accentOnSolid,
        tertiaryContainer = colors.elevated,
        onTertiaryContainer = colors.textPrimary,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.elevated,
        onSurfaceVariant = colors.textSecondary,
        surfaceTint = Color.Transparent,
        surfaceBright = colors.elevated,
        surfaceDim = colors.background,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.elevated,
        surfaceContainerHighest = colors.elevated,
        surfaceContainerLow = colors.background,
        surfaceContainerLowest = colors.viewport,
        inverseSurface = colors.textPrimary,
        inverseOnSurface = colors.background,
        error = colors.textPrimary,
        onError = colors.background,
        errorContainer = colors.elevated,
        onErrorContainer = colors.textPrimary,
        outline = colors.border,
        outlineVariant = colors.border,
        scrim = colors.scrim,
    )
} else {
    lightColorScheme(
        primary = colors.accentSolid,
        onPrimary = colors.accentOnSolid,
        primaryContainer = colors.elevated,
        onPrimaryContainer = colors.textPrimary,
        inversePrimary = colors.textSecondary,
        secondary = colors.accentSolid,
        onSecondary = colors.accentOnSolid,
        secondaryContainer = colors.elevated,
        onSecondaryContainer = colors.textPrimary,
        tertiary = colors.accentSolid,
        onTertiary = colors.accentOnSolid,
        tertiaryContainer = colors.elevated,
        onTertiaryContainer = colors.textPrimary,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.elevated,
        onSurfaceVariant = colors.textSecondary,
        surfaceTint = Color.Transparent,
        surfaceBright = colors.surface,
        surfaceDim = colors.background,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.elevated,
        surfaceContainerHighest = colors.elevated,
        surfaceContainerLow = colors.background,
        surfaceContainerLowest = colors.viewport,
        inverseSurface = colors.textPrimary,
        inverseOnSurface = colors.background,
        error = colors.textPrimary,
        onError = colors.background,
        errorContainer = colors.elevated,
        onErrorContainer = colors.textPrimary,
        outline = colors.border,
        outlineVariant = colors.border,
        scrim = colors.scrim,
    )
}

/**
 * Tema tunggal HiHu Agent: monokrom, dua mode (gelap/terang).
 * Ikon status bar & navigation bar ikut menyesuaikan agar tidak ada
 * teks putih di atas latar terang.
 */
@Composable
fun HiHuAgentTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) HiHuDarkColors else HiHuLightColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            val window = activity?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalHiHuColors provides colors) {
        MaterialTheme(
            colorScheme = schemeOf(colors, darkTheme),
            typography = HiHuTypography,
            content = content,
        )
    }
}