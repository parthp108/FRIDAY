package com.health.friday.desktop.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ─────────────────────────────────────────────────────────────
//  FRIDAY SHAPE TOKENS (Smooth, non-edgy geometry)
// ─────────────────────────────────────────────────────────────

@Immutable
data class FridayShapes(
    /** 8dp — tags, compact chips */
    val radiusXs: Dp,
    /** 14dp — small controls, tooltips */
    val radiusSm: Dp,
    /** 18dp — input fields, nested cards */
    val radiusMd: Dp,
    /** 24dp — standard GlassCard, widget containers */
    val radiusLg: Dp,
    /** 28dp — large modals, expanded panels */
    val radiusXl: Dp,
    /** 50dp — pill buttons, badges, floating orb */
    val radiusPill: Dp,
    /** 999dp — perfect circle */
    val radiusCircle: Dp,

    val shapeXs: RoundedCornerShape,
    val shapeSm: RoundedCornerShape,
    val shapeMd: RoundedCornerShape,
    val shapeLg: RoundedCornerShape,
    val shapeXl: RoundedCornerShape,
    val shapePill: RoundedCornerShape,
)

@Immutable
data class FridaySpacing(
    val xs:   Dp,
    val sm:   Dp,
    val md:   Dp,
    val lg:   Dp,
    val xl:   Dp,
    val xxl:  Dp,
    val xxxl: Dp,
    val huge: Dp,
)

@Immutable
data class FridayGlow(
    val hairline: Dp,
    val border: Dp,
    val halo: Dp,
    val focus: Dp,
    val orb: Dp,
    val ambient: Dp,
)

val FridayDefaultShapes = FridayShapes(
    radiusXs     = 8.dp,
    radiusSm     = 14.dp,
    radiusMd     = 18.dp,
    radiusLg     = 24.dp,
    radiusXl     = 28.dp,
    radiusPill   = 50.dp,
    radiusCircle = 999.dp,

    shapeXs      = RoundedCornerShape(8.dp),
    shapeSm      = RoundedCornerShape(14.dp),
    shapeMd      = RoundedCornerShape(18.dp),
    shapeLg      = RoundedCornerShape(24.dp),
    shapeXl      = RoundedCornerShape(28.dp),
    shapePill    = RoundedCornerShape(50),
)

val FridayDefaultSpacing = FridaySpacing(
    xs    = 4.dp,
    sm    = 8.dp,
    md    = 12.dp,
    lg    = 16.dp,
    xl    = 24.dp,
    xxl   = 32.dp,
    xxxl  = 48.dp,
    huge  = 64.dp,
)

val FridayDefaultGlow = FridayGlow(
    hairline = 1.dp,
    border   = 2.dp,
    halo     = 4.dp,
    focus    = 8.dp,
    orb      = 16.dp,
    ambient  = 32.dp,
)

val LocalFridayShapes  = staticCompositionLocalOf { FridayDefaultShapes }
val LocalFridaySpacing = staticCompositionLocalOf { FridayDefaultSpacing }
val LocalFridayGlow    = staticCompositionLocalOf { FridayDefaultGlow }
