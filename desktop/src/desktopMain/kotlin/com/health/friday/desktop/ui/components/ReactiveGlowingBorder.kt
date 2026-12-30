package com.health.friday.desktop.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.theme.FridayTheme

enum class GlowState { Active, Alert, Ai, Idle }

fun Modifier.reactiveGlow(
    state: GlowState,
    shape: Shape,
): Modifier = composed {
    val colors = FridayTheme.colors
    val motion = FridayTheme.motion
    val glow   = FridayTheme.glow

    val infiniteTransition = rememberInfiniteTransition(label = "glow_rotation")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue  = 360f,
        animationSpec = infiniteRepeatable(
            animation  = tween(motion.durationSweep, easing = motion.easingLinear),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rotation_anim",
    )

    val (leadColor, trailColor) = when (state) {
        GlowState.Active -> FridayBluePalette.SkyBlue to FridayBluePalette.RoyalBlue.copy(alpha = 0.35f)
        GlowState.Alert  -> FridayBluePalette.CloudWhiteBlue to Color.Transparent
        GlowState.Ai     -> FridayBluePalette.IceBlue to FridayBluePalette.AzureBlue.copy(alpha = 0.35f)
        GlowState.Idle   -> colors.glassEdgeSoft to Color.Transparent
    }

    val animatedLead  by animateColorAsState(
        targetValue  = leadColor,
        animationSpec = tween(motion.durationNormal),
        label = "lead_color",
    )
    val animatedTrail by animateColorAsState(
        targetValue  = trailColor,
        animationSpec = tween(motion.durationNormal),
        label = "trail_color",
    )

    this
        .padding(glow.border)
        .drawWithCache {
            val brush = Brush.sweepGradient(
                colors = listOf(animatedLead, animatedTrail, animatedLead),
            )
            onDrawWithContent {
                drawContent()
                rotate(rotation) {
                    drawOutline(
                        outline    = shape.createOutline(size, layoutDirection, this),
                        brush      = brush,
                        style      = Stroke(width = glow.border.toPx()),
                        blendMode  = BlendMode.Screen,
                    )
                }
            }
        }
}

fun Modifier.reactiveGlow(
    isActive: Boolean,
    shape: Shape,
): Modifier = reactiveGlow(
    state = if (isActive) GlowState.Active else GlowState.Idle,
    shape = shape,
)
