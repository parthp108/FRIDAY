package com.health.friday.desktop.ui.components

import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import com.health.friday.desktop.theme.FridayBluePalette

@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.hoverMicroGlow(glowColor: Color = FridayBluePalette.GlowSky): Modifier = composed {
    var isHovered by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f)
    )

    this
        .onPointerEvent(PointerEventType.Enter) { isHovered = true }
        .onPointerEvent(PointerEventType.Exit) { isHovered = false }
        .drawWithCache {
            val radialBrush = Brush.radialGradient(
                colors = listOf(glowColor, Color.Transparent),
                center = Offset(size.width / 2, size.height / 2),
                radius = size.width.coerceAtLeast(size.height)
            )
            onDrawBehind {
                drawRect(brush = radialBrush, alpha = alpha, blendMode = BlendMode.Screen)
            }
        }
}

fun Modifier.shimmerSkeleton(): Modifier = composed {
    val transition = rememberInfiniteTransition()
    val translateAnim by transition.animateFloat(
        initialValue = -1000f, targetValue = 2000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    this.drawWithCache {
        val shimmerBrush = Brush.linearGradient(
            colors = listOf(
                FridayBluePalette.EdgeSoft,
                FridayBluePalette.EdgeBright,
                FridayBluePalette.EdgeSoft
            ),
            start = Offset(translateAnim, translateAnim),
            end = Offset(translateAnim + 400f, translateAnim + 400f)
        )
        onDrawWithContent {
            drawRect(brush = shimmerBrush)
        }
    }
}
