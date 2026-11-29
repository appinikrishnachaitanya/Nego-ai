package com.nego.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NegoDarkScheme = darkColorScheme(
    primary = NegoViolet,
    onPrimary = Color(0xFF1A1033),
    secondary = NegoGold,
    onSecondary = Color(0xFF241A05),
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
 * Nego is a dark-first, premium "personal agent" app — the theme intentionally
 * ignores system light mode: every demo and screenshot should look the same.
 */
@Composable
fun NegoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NegoDarkScheme,
        typography = NegoTypography,
        content = content,
    )
}
