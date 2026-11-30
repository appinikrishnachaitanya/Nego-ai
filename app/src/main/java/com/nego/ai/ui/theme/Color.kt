package com.nego.ai.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// Nego brand palette, switchable between two presets at runtime (see
// [NegoThemeMode] / [setNegoThemeMode]) — every screen references these
// named top-level properties rather than literal colors, and because each
// one is backed by Compose state, flipping the active preset recomposes
// the whole app automatically without touching a single screen file.

enum class NegoThemeMode { LIGHT, MIDNIGHT }

private data class Palette(
    val ink: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val border: Color,
    val violet: Color,
    val violetDeep: Color,
    val violetGlow: Color,
    val mint: Color,
    val mintDim: Color,
    val azure: Color,
    val azureDim: Color,
    val gold: Color,
    val goldDim: Color,
    val rose: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
)

private val LightPalette = Palette(
    ink = Color(0xFFF6F7F2),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFEEF2E8),
    border = Color(0xFFD9E1D1),
    violet = Color(0xFF265448),
    violetDeep = Color(0xFF143B32),
    violetGlow = Color(0xFFDDEBDD),
    mint = Color(0xFF15803D),
    mintDim = Color(0xFFDCFCE7),
    azure = Color(0xFF0369A1),
    azureDim = Color(0xFFDFF1FE),
    gold = Color(0xFFB45309),
    goldDim = Color(0xFFFEF0DB),
    rose = Color(0xFFE11D48),
    textPrimary = Color(0xFF1A2520),
    textSecondary = Color(0xFF4D5D54),
    textMuted = Color(0xFF627269),
)

private val MidnightPalette = Palette(
    ink = Color(0xFF0B0B14),
    surface = Color(0xFF15151F),
    surfaceRaised = Color(0xFF1C1C29),
    border = Color(0xFF2A2A3A),
    violet = Color(0xFF8B7CF6),
    violetDeep = Color(0xFF6C5CE7),
    violetGlow = Color(0xFFB8AEFF),
    mint = Color(0xFF4ADE80),
    mintDim = Color(0xFF1F3B2C),
    azure = Color(0xFF5EB1FF),
    azureDim = Color(0xFF1B2E42),
    gold = Color(0xFFFFC857),
    goldDim = Color(0xFF3A2F17),
    rose = Color(0xFFFF6B81),
    textPrimary = Color(0xFFF4F3FA),
    textSecondary = Color(0xFFA6A4B8),
    textMuted = Color(0xFF6E6C82),
)

private var activePalette by mutableStateOf(LightPalette)

var negoThemeMode by mutableStateOf(NegoThemeMode.LIGHT)
    private set

fun applyNegoThemeMode(mode: NegoThemeMode) {
    negoThemeMode = mode
    activePalette = if (mode == NegoThemeMode.LIGHT) LightPalette else MidnightPalette
}

val NegoInk: Color get() = activePalette.ink
val NegoSurface: Color get() = activePalette.surface
val NegoSurfaceRaised: Color get() = activePalette.surfaceRaised
val NegoBorder: Color get() = activePalette.border

val NegoViolet: Color get() = activePalette.violet
val NegoVioletDeep: Color get() = activePalette.violetDeep
val NegoVioletGlow: Color get() = activePalette.violetGlow

val NegoMint: Color get() = activePalette.mint
val NegoMintDim: Color get() = activePalette.mintDim

val NegoAzure: Color get() = activePalette.azure
val NegoAzureDim: Color get() = activePalette.azureDim

val NegoGold: Color get() = activePalette.gold
val NegoGoldDim: Color get() = activePalette.goldDim

val NegoRose: Color get() = activePalette.rose
val NegoTextPrimary: Color get() = activePalette.textPrimary
val NegoTextSecondary: Color get() = activePalette.textSecondary
val NegoTextMuted: Color get() = activePalette.textMuted
