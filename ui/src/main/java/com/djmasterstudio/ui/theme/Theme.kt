package com.djmasterstudio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DjDarkColorScheme = darkColorScheme(
    primary = DjRedNeon,
    onPrimary = DjTextPrimary,
    primaryContainer = DjRedNeonDark,
    onPrimaryContainer = DjTextPrimary,
    secondary = DeckBAccent,
    onSecondary = DjBlack,
    background = DjBlack,
    onBackground = DjTextPrimary,
    surface = DjSurfaceDark,
    onSurface = DjTextPrimary,
    surfaceVariant = DjPanelMetal,
    onSurfaceVariant = DjTextSecondary,
    outline = DjBorderSubtle,
    error = DjRedNeonBright,
    onError = DjBlack
)

@Composable
fun DjMasterStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DjDarkColorScheme,
        typography = DjTypography,
        content = content
    )
}