package com.health.friday.desktop.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
//  FRIDAY BLUE & WHITE SPECTRUM PALETTE
//  Strictly unified Midnight Sapphire -> Royal Blue -> Frost White.
// ─────────────────────────────────────────────────────────────

object FridayBluePalette {
    val BgRoot          = Color(0xFF061024)
    val BgPrimary       = Color(0xFF091632)
    val BgElevated1     = Color(0xFF0F2147)
    val BgElevated2     = Color(0xFF152C5C)
    val BgElevated3     = Color(0xFF1D3A75)
    val BgHover         = Color(0xFF254990)

    val RoyalBlue       = Color(0xFF2563EB)
    val AzureBlue       = Color(0xFF3B82F6)
    val SkyBlue         = Color(0xFF60A5FA)
    val IceBlue         = Color(0xFF93C5FD)
    val FrostBlue       = Color(0xFFBFDBFE)
    val CloudWhiteBlue  = Color(0xFFDBEAFE)

    val GlowRoyal       = Color(0x402563EB)
    val GlowSky         = Color(0x4060A5FA)
    val GlowIce         = Color(0x4093C5FD)
    val GlowFrost       = Color(0x40BFDBFE)
    val GlowCloud       = Color(0x40DBEAFE)

    val Glass40         = Color(0x880F2147)
    val Glass25         = Color(0x55152C5C)
    val Glass10         = Color(0x1F60A5FA)

    val EdgeBright      = Color(0x33DBEAFE)
    val EdgeSoft        = Color(0x1ADBEAFE)
    val EdgeDim         = Color(0x0DDBEAFE)

    val PureWhite       = Color(0xFFFFFFFF)
    val SnowWhite       = Color(0xFFF8FAFF)
    val MutedBlue       = Color(0xFF8BA8D9)
    val PlaceholderBlue = Color(0xFF5D7DB3)
}

@Immutable
data class FridayColors(
    // ── Identity ──────────────────────────────────────────────
    val accent: Color,
    val accentMuted: Color,
    val onAccent: Color,

    // ── Glow Colors ───────────────────────────────────────────
    val glowActive: Color,
    val glowAlert: Color,
    val glowError: Color,
    val glowAi: Color,
    val glowSuccess: Color,

    // ── Backgrounds ───────────────────────────────────────────
    val bgRoot: Color,
    val bgPrimary: Color,
    val bgElevated1: Color,
    val bgElevated2: Color,
    val bgElevated3: Color,
    val bgHover: Color,

    // ── Glass Surfaces ────────────────────────────────────────
    val glassFill: Color,
    val glassFillLight: Color,
    val glassFillGhost: Color,
    val glassEdgeBright: Color,
    val glassEdgeSoft: Color,
    val glassEdgeDim: Color,

    // ── Text ──────────────────────────────────────────────────
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textPlaceholder: Color,
    val textOnAccent: Color,

    // ── Status Semantic Colors (All proportional Blue/White) ──
    val statusActive: Color,
    val statusWarning: Color,
    val statusError: Color,
    val statusAi: Color,
    val statusSuccess: Color,
    val statusIdle: Color,
)

val FridayDarkColors = FridayColors(
    accent              = FridayBluePalette.SkyBlue,
    accentMuted         = FridayBluePalette.RoyalBlue,
    onAccent            = FridayBluePalette.PureWhite,

    glowActive          = FridayBluePalette.GlowSky,
    glowAlert           = FridayBluePalette.GlowFrost,
    glowError           = FridayBluePalette.GlowCloud,
    glowAi              = FridayBluePalette.GlowRoyal,
    glowSuccess         = FridayBluePalette.GlowIce,

    bgRoot              = FridayBluePalette.BgRoot,
    bgPrimary           = FridayBluePalette.BgPrimary,
    bgElevated1         = FridayBluePalette.BgElevated1,
    bgElevated2         = FridayBluePalette.BgElevated2,
    bgElevated3         = FridayBluePalette.BgElevated3,
    bgHover             = FridayBluePalette.BgHover,

    glassFill           = FridayBluePalette.Glass40,
    glassFillLight      = FridayBluePalette.Glass25,
    glassFillGhost      = FridayBluePalette.Glass10,
    glassEdgeBright     = FridayBluePalette.EdgeBright,
    glassEdgeSoft       = FridayBluePalette.EdgeSoft,
    glassEdgeDim        = FridayBluePalette.EdgeDim,

    textPrimary         = FridayBluePalette.SnowWhite,
    textSecondary       = FridayBluePalette.CloudWhiteBlue,
    textMuted           = FridayBluePalette.MutedBlue,
    textPlaceholder     = FridayBluePalette.PlaceholderBlue,
    textOnAccent        = FridayBluePalette.PureWhite,

    statusActive        = FridayBluePalette.SkyBlue,
    statusWarning       = FridayBluePalette.FrostBlue,
    statusError         = FridayBluePalette.CloudWhiteBlue,
    statusAi            = FridayBluePalette.AzureBlue,
    statusSuccess       = FridayBluePalette.IceBlue,
    statusIdle          = FridayBluePalette.MutedBlue,
)

val LocalFridayColors = staticCompositionLocalOf { FridayDarkColors }
