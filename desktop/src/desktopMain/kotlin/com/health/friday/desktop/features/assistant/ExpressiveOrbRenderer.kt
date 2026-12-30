package com.health.friday.desktop.features.assistant

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.health.friday.desktop.theme.FridayBluePalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ExpressiveOrbRenderer(
    context: OrbContext,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition()
    val time by transition.animateFloat(
        initialValue = 0f, targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(if (context.emotion == OrbEmotion.THINKING) 1400 else 4200, easing = LinearEasing))
    )

    val targetColor = when (context.emotion) {
        OrbEmotion.IDLE -> FridayBluePalette.SkyBlue.copy(alpha = 0.72f)
        OrbEmotion.LISTENING -> FridayBluePalette.IceBlue
        OrbEmotion.THINKING -> FridayBluePalette.RoyalBlue
        OrbEmotion.SPEAKING -> FridayBluePalette.CloudWhiteBlue
        OrbEmotion.ALERT -> FridayBluePalette.PureWhite
    }
    val orbColor by animateColorAsState(targetColor, tween(500))

    Canvas(modifier = modifier.fillMaxSize()) {
        val baseCenter = Offset(size.width / 2, size.height / 2)
        val center = baseCenter + context.lookVector
        val baseRadius = size.minDimension / 4

        // Soft glowing blue-white core
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    FridayBluePalette.PureWhite.copy(alpha = 0.85f),
                    orbColor.copy(alpha = 0.65f),
                    Color.Transparent
                ),
                center,
                baseRadius * 1.65f
            ),
            radius = baseRadius * 1.65f,
            center = center,
            blendMode = BlendMode.SrcOver
        )

        when (context.emotion) {
            OrbEmotion.IDLE -> {
                val breath = sin(time) * 4f
                for (i in 1..3) {
                    drawCircle(
                        color = orbColor.copy(alpha = 0.42f / i),
                        radius = baseRadius + (i * 14f) + breath,
                        center = center,
                        style = Stroke(width = 2.2f)
                    )
                }
            }
            OrbEmotion.THINKING -> {
                rotate(degrees = (time * 180f / PI.toFloat())) {
                    val spiralPath = Path().apply {
                        for (i in 0..360 step 8) {
                            val rad = (i * PI / 180).toFloat()
                            val r = baseRadius * 1.75f * (1f - (i / 400f))
                            val x = center.x + cos(rad) * r
                            val y = center.y + sin(rad) * r
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    drawPath(
                        spiralPath,
                        orbColor.copy(alpha = 0.85f),
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                    )
                }
            }
            OrbEmotion.SPEAKING, OrbEmotion.LISTENING -> {
                // Smooth organic harmonic wave ring (non-spiky)
                val wavePath = Path()
                val points = 72
                for (i in 0..points) {
                    val angle = (i * 2 * PI / points).toFloat()
                    val harmonic = (sin(angle * 3 + time * 3) + cos(angle * 2 - time * 2)) * context.amplitude * 12f
                    val r = baseRadius + 10f + harmonic
                    val x = center.x + cos(angle) * r
                    val y = center.y + sin(angle) * r
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                wavePath.close()
                drawPath(wavePath, orbColor, style = Stroke(width = 2.4f, cap = StrokeCap.Round), blendMode = BlendMode.SrcOver)
            }
            OrbEmotion.ALERT -> {
                // Smooth pulsing luminous frost rings (non-jagged)
                val pulse = (sin(time * 3f) * 0.5f + 0.5f) * 10f
                for (i in 1..3) {
                    drawCircle(
                        color = FridayBluePalette.CloudWhiteBlue.copy(alpha = 0.7f / i),
                        radius = baseRadius + (i * 11f) + pulse,
                        center = center,
                        style = Stroke(width = 2.6f)
                    )
                }
            }
        }
    }
}
