package com.health.friday.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky

// The core states of FRIDAY's consciousness
enum class OrbState {
    IDLE, LISTENING, THINKING, SPEAKING
}

@Composable
fun FridayOrb(
    state: OrbState,
    modifier: Modifier = Modifier,
    audioLevel: Float = 0f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "friday_orb_transition")

    val rotationCw by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation_cw"
    )

    val rotationCcw by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation_ccw"
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )

    val audioReactiveLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(90, easing = LinearEasing),
        label = "audio_level_reactive"
    )

    val primaryGlow = when (state) {
        OrbState.LISTENING -> FridaySky
        OrbState.THINKING -> FridayIce
        OrbState.SPEAKING -> FridayPureWhite
        OrbState.IDLE -> FridayBlue
    }

    val secondaryGlow = when (state) {
        OrbState.LISTENING -> FridayRoyalBlue
        OrbState.THINKING -> FridayRoyalBlue
        OrbState.SPEAKING -> FridaySky
        OrbState.IDLE -> FridayRoyalBlue
    }

    val pureWhiteColor = FridayPureWhite

    Canvas(modifier = modifier.size(120.dp)) {
        val centerOffset = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension / 2f * 0.88f

        // 1. Soft atmospheric radial aura
        val auraRadius = maxRadius * (if (state == OrbState.LISTENING) 0.78f + audioReactiveLevel * 0.28f else 0.82f * breathScale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = pulseAlpha * 0.36f),
                    secondaryGlow.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = centerOffset,
                radius = auraRadius
            ),
            radius = auraRadius,
            center = centerOffset
        )

        // 2. Smooth outer halo ring
        drawCircle(
            color = secondaryGlow.copy(alpha = 0.32f),
            radius = maxRadius * breathScale,
            center = centerOffset,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 3. Fluid flowing wave arcs (rounded caps, no harsh dashes or crosshairs)
        val speedMultiplier = when (state) {
            OrbState.THINKING -> 2.2f
            OrbState.SPEAKING -> 1.6f
            OrbState.LISTENING -> 1.4f
            else -> 1f
        }

        rotate(degrees = rotationCw * speedMultiplier, pivot = centerOffset) {
            val arcRadius = maxRadius * 0.78f
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            val arcTopLeft = Offset(centerOffset.x - arcRadius, centerOffset.y - arcRadius)

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryGlow.copy(alpha = 0.85f),
                        pureWhiteColor.copy(alpha = 0.9f),
                        Color.Transparent
                    ),
                    center = centerOffset
                ),
                startAngle = 0f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        rotate(degrees = rotationCcw * speedMultiplier, pivot = centerOffset) {
            val innerArcRadius = maxRadius * 0.56f
            val arcSize = Size(innerArcRadius * 2f, innerArcRadius * 2f)
            val arcTopLeft = Offset(centerOffset.x - innerArcRadius, centerOffset.y - innerArcRadius)

            drawArc(
                color = secondaryGlow.copy(alpha = 0.7f),
                startAngle = 180f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 4. Luminous liquid core
        val coreRadius = maxRadius * (0.28f + audioReactiveLevel * 0.14f) * breathScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    pureWhiteColor.copy(alpha = 0.95f),
                    primaryGlow.copy(alpha = 0.8f),
                    secondaryGlow.copy(alpha = 0.15f)
                ),
                center = centerOffset,
                radius = coreRadius
            ),
            radius = coreRadius,
            center = centerOffset
        )
    }
}
