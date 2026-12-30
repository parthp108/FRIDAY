package com.health.friday.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class FridayColorScheme(
    val background: Color,
    val backgroundBottom: Color,
    val navy: Color,
    val deepNavy: Color,
    val card: Color,
    val cardGlass: Color,
    val cardLight: Color,
    val surfaceHighlight: Color,
    val royalBlue: Color,
    val blue: Color,
    val cyan: Color,
    val sky: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val ice: Color,
    val frost: Color,
    val text: Color,
    val pureWhite: Color,
    val muted: Color,
    val placeholder: Color,
    val border: Color,
    val borderBright: Color
)

val LightFridayColorScheme = FridayColorScheme(
    background = Color(0xFFF2F7FF),
    backgroundBottom = Color(0xFFE1EEFF),
    navy = Color(0xFFE7F0FF),
    deepNavy = Color(0xFF0A1D42),
    card = Color(0xFFFFFFFF),
    cardGlass = Color(0xEBFFFFFF),
    cardLight = Color(0xFFF0F6FF),
    surfaceHighlight = Color(0xFFDBEAFE),
    royalBlue = Color(0xFF2563EB),
    blue = Color(0xFF3B82F6),
    cyan = Color(0xFF1D4ED8),
    sky = Color(0xFF60A5FA),
    green = Color(0xFF0284C7),
    orange = Color(0xFF2563EB),
    red = Color(0xFF1E40AF),
    ice = Color(0xFF93C5FD),
    frost = Color(0xFFBFDBFE),
    text = Color(0xFF0B1E42),
    pureWhite = Color(0xFFFFFFFF),
    muted = Color(0xFF5371A0),
    placeholder = Color(0xFF8AA4CC),
    border = Color(0xFFD6E6FF),
    borderBright = Color(0xFF93C5FD)
)

val DarkFridayColorScheme = FridayColorScheme(
    background = Color(0xFF070E1B),       // Rich Midnight Obsidian
    backgroundBottom = Color(0xFF0D172A), // Deep Slate Wash
    navy = Color(0xFF13223B),             // Recessed Dark Well
    deepNavy = Color(0xFF050B16),         // Pure Sapphire Void
    card = Color(0xFF111E36),             // Frosted Dark Sapphire Card Surface
    cardGlass = Color(0xF0111E36),        // Translucent Dark Glass Surface
    cardLight = Color(0xFF182846),        // Nested Dark Ice Surface
    surfaceHighlight = Color(0xFF1E375F), // Active Dark Sky Capsule Wash
    royalBlue = Color(0xFF3B82F6),        // Vibrant Action Blue
    blue = Color(0xFF60A5FA),             // Azure Sky
    cyan = Color(0xFF38BDF8),             // Electric Luminous Cyan
    sky = Color(0xFF93C5FD),              // Sky Blue Highlights
    green = Color(0xFF38BDF8),
    orange = Color(0xFF60A5FA),
    red = Color(0xFFF87171),
    ice = Color(0xFF60A5FA),
    frost = Color(0xFF3B82F6),
    text = Color(0xFFF1F5F9),             // Luminous Diamond Text
    pureWhite = Color(0xFFFFFFFF),
    muted = Color(0xFF94A3B8),            // Slate Mist Gray
    placeholder = Color(0xFF64748B),      // Slate Ice Placeholder
    border = Color(0xFF1E3252),           // Dark Rim Border
    borderBright = Color(0xFF2D4B78)      // Highlighted Rim Border
)

val LocalFridayColors = staticCompositionLocalOf { LightFridayColorScheme }
val LocalDarkTheme = compositionLocalOf { false }

// Dynamic theme-aware color properties
val FridayBackground: Color @Composable get() = LocalFridayColors.current.background
val FridayBackgroundBottom: Color @Composable get() = LocalFridayColors.current.backgroundBottom
val FridayNavy: Color @Composable get() = LocalFridayColors.current.navy
val FridayDeepNavy: Color @Composable get() = LocalFridayColors.current.deepNavy

val FridayCard: Color @Composable get() = LocalFridayColors.current.card
val FridayCardGlass: Color @Composable get() = LocalFridayColors.current.cardGlass
val FridayCardLight: Color @Composable get() = LocalFridayColors.current.cardLight
val FridaySurfaceHighlight: Color @Composable get() = LocalFridayColors.current.surfaceHighlight

val FridayRoyalBlue: Color @Composable get() = LocalFridayColors.current.royalBlue
val FridayBlue: Color @Composable get() = LocalFridayColors.current.blue
val FridayCyan: Color @Composable get() = LocalFridayColors.current.cyan
val FridaySky: Color @Composable get() = LocalFridayColors.current.sky
val FridayGreen: Color @Composable get() = LocalFridayColors.current.green
val FridayOrange: Color @Composable get() = LocalFridayColors.current.orange
val FridayRed: Color @Composable get() = LocalFridayColors.current.red
val FridayIce: Color @Composable get() = LocalFridayColors.current.ice
val FridayFrost: Color @Composable get() = LocalFridayColors.current.frost

val FridayText: Color @Composable get() = LocalFridayColors.current.text
val FridayPureWhite: Color @Composable get() = LocalFridayColors.current.pureWhite
val FridayMuted: Color @Composable get() = LocalFridayColors.current.muted
val FridayPlaceholder: Color @Composable get() = LocalFridayColors.current.placeholder

val FridayBorder: Color @Composable get() = LocalFridayColors.current.border
val FridayBorderBright: Color @Composable get() = LocalFridayColors.current.borderBright
