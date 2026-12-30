package com.health.friday.desktop.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun FridayTheme(
    colors:  FridayColors  = FridayDarkColors,
    motion:  FridayMotion  = FridayDefaultMotion,
    shapes:  FridayShapes  = FridayDefaultShapes,
    spacing: FridaySpacing = FridayDefaultSpacing,
    glow:    FridayGlow    = FridayDefaultGlow,
    content: @Composable () -> Unit,
) {
    val m3Colors = darkColorScheme(
        primary          = FridayBluePalette.RoyalBlue,
        onPrimary        = FridayBluePalette.PureWhite,
        primaryContainer = FridayBluePalette.BgElevated3,
        onPrimaryContainer = FridayBluePalette.CloudWhiteBlue,
        secondary        = colors.accent,
        onSecondary      = FridayBluePalette.PureWhite,
        background       = colors.bgPrimary,
        onBackground     = colors.textPrimary,
        surface          = colors.bgElevated1,
        onSurface        = colors.textPrimary,
        surfaceVariant   = colors.bgElevated2,
        onSurfaceVariant = colors.textSecondary,
        error            = colors.statusError,
        onError          = FridayBluePalette.BgRoot,
        outline          = colors.glassEdgeSoft,
    )

    val m3Shapes = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small      = shapes.shapeSm,
        medium     = shapes.shapeMd,
        large      = shapes.shapeLg,
        extraLarge = shapes.shapeXl,
    )

    CompositionLocalProvider(
        LocalFridayColors  provides colors,
        LocalFridayMotion  provides motion,
        LocalFridayShapes  provides shapes,
        LocalFridaySpacing provides spacing,
        LocalFridayGlow    provides glow,
    ) {
        MaterialTheme(
            colorScheme = m3Colors,
            shapes      = m3Shapes,
            content     = content,
        )
    }
}

object FridayTheme {
    val colors: FridayColors
        @Composable @ReadOnlyComposable
        get() = LocalFridayColors.current

    val motion: FridayMotion
        @Composable @ReadOnlyComposable
        get() = LocalFridayMotion.current

    val shapes: FridayShapes
        @Composable @ReadOnlyComposable
        get() = LocalFridayShapes.current

    val spacing: FridaySpacing
        @Composable @ReadOnlyComposable
        get() = LocalFridaySpacing.current

    val glow: FridayGlow
        @Composable @ReadOnlyComposable
        get() = LocalFridayGlow.current
}
