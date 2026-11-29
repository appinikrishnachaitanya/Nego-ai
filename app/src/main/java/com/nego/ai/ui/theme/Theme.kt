package com.nego.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NegoLightScheme = lightColorScheme(
    primary = NegoViolet,
    onPrimary = Color.White,
    secondary = NegoGold,
    onSecondary = Color.White,
    background = NegoInk,
    onBackground = NegoTextPrimary,
    surface = NegoSurface,
    onSurface = NegoTextPrimary,
    surfaceVariant = NegoSurfaceRaised,
    onSurfaceVariant = NegoTextSecondary,
    outline = NegoBorder,
    error = NegoRose,
)

/**
 * Nego is a light-first, premium consumer shopping app — the theme
 * intentionally ignores system dark mode: every demo and screenshot should
 * look the same, and a light background reads as "shopping app" rather than
 * "developer tool" to the people actually using it.
 */
@Composable
fun NegoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NegoLightScheme,
        typography = NegoTypography,
        content = content,
    )
}
