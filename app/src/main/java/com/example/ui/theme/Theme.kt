package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalIdePalette = staticCompositionLocalOf { DarkModernPalette }

object IdeTheme {
    val palette: IdePalette
        @Composable
        @ReadOnlyComposable
        get() = LocalIdePalette.current
}

@Composable
fun CodeMobileTheme(
    themeId: EditorThemeId = EditorThemeId.DARK_MODERN,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeId)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.info,
            onSecondary = palette.onAccent,
            background = palette.editorBg,
            onBackground = palette.textPrimary,
            surface = palette.sidebarBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.inputBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = palette.onAccent
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.info,
            onSecondary = palette.onAccent,
            background = palette.editorBg,
            onBackground = palette.textPrimary,
            surface = palette.sidebarBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.inputBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = palette.onAccent
        )
    }

    CompositionLocalProvider(LocalIdePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
