package com.health.friday.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FridayPullStringSwitch(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val restLengthDp = 30.dp
    val pullThresholdDp = 52.dp
    val maxPullDp = 110.dp

    val restLengthPx = with(density) { restLengthDp.toPx() }
    val pullThresholdPx = with(density) { pullThresholdDp.toPx() }
    val maxPullPx = with(density) { maxPullDp.toPx() }

    val pullAnim = remember { Animatable(0f) }
    val flashAnim = remember { Animatable(0f) }

    var isToggledInCurrentDrag by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "pull_string_idle_glow")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pull_string_pulse"
    )

    fun triggerToggleWithFeedback() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onToggleTheme()
        scope.launch {
            flashAnim.snapTo(1f)
            flashAnim.animateTo(0f, animationSpec = tween(500, easing = LinearEasing))
        }
    }

    fun releasePull() {
        scope.launch {
            if (pullAnim.value >= pullThresholdPx && !isToggledInCurrentDrag) {
                triggerToggleWithFeedback()
            }
            isToggledInCurrentDrag = false
            pullAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
    }

    fun performQuickTapPull() {
        scope.launch {
            pullAnim.animateTo(
                targetValue = pullThresholdPx * 1.1f,
                animationSpec = tween(140, easing = FastOutSlowInEasing)
            )
            triggerToggleWithFeedback()
            pullAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
    }

    val currentPullPx = pullAnim.value
    val currentTotalLengthPx = restLengthPx + currentPullPx
    val currentTotalLengthDp = with(density) { currentTotalLengthPx.toDp() }

    Box(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.TopEnd
    ) {
        // Radial Flash Wave effect across screen when string is pulled
        if (flashAnim.value > 0f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val flashCenter = Offset(size.width - with(density) { 24.dp.toPx() }, with(density) { 44.dp.toPx() })
                val maxRadius = size.maxDimension * 1.2f
                val radius = maxRadius * (1f - flashAnim.value)
                val flashColor = if (isDarkTheme) Color(0xFF0F172A) else Color(0xFFE0F2FE)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            flashColor.copy(alpha = 0.50f * flashAnim.value),
                            flashColor.copy(alpha = 0.18f * flashAnim.value),
                            Color.Transparent
                        ),
                        center = flashCenter,
                        radius = maxOf(10f, radius)
                    ),
                    radius = maxOf(10f, radius),
                    center = flashCenter
                )
            }
        }

        // Hanging Pull-String Assembly on the right side
        Box(
            modifier = Modifier
                .padding(end = 8.dp)
                .width(42.dp)
                .height(currentTotalLengthDp + 44.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            // Top Ceiling Mount Base Cap
            Box(
                modifier = Modifier
                    .size(width = 24.dp, height = 8.dp)
                    .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDarkTheme) listOf(FridayCyan, FridayRoyalBlue)
                            else listOf(FridaySky, FridayBlue)
                        )
                    )
            )

            val cordColor = if (isDarkTheme) Color(0xFF64748B) else Color(0xFF94A3B8)
            val cordGlow = if (isDarkTheme) FridayCyan else FridaySky
            val beadColor = if (isDarkTheme) FridayIce else FridayRoyalBlue

            // Cord Drawing Canvas
            Canvas(
                modifier = Modifier
                    .width(56.dp)
                    .height(currentTotalLengthDp)
            ) {
                val startX = size.width / 2f
                val startY = 4.dp.toPx()
                val endY = size.height

                // Outer subtle glow
                drawLine(
                    color = cordGlow.copy(alpha = 0.35f),
                    start = Offset(startX, startY),
                    end = Offset(startX, endY),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Main cord line
                drawLine(
                    color = cordColor,
                    start = Offset(startX, startY),
                    end = Offset(startX, endY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Cord bead knots every 14dp along string
                val beadSpacingPx = 14.dp.toPx()
                var y = startY + beadSpacingPx
                while (y < endY - 6.dp.toPx()) {
                    drawCircle(
                        color = beadColor,
                        radius = 1.8f.dp.toPx(),
                        center = Offset(startX, y)
                    )
                    y += beadSpacingPx
                }
            }

            // Interactive Bottom Bulb Handle / Pull Knob
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, currentTotalLengthPx.roundToInt()) }
                    .size(46.dp)
                    .scale(if (currentPullPx > 5f) 1.05f else pulseScale)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { isToggledInCurrentDrag = false },
                            onDragEnd = { releasePull() },
                            onDragCancel = { releasePull() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    val nextRaw = (pullAnim.value + dragAmount).coerceIn(0f, maxPullPx)
                                    val dampened = if (nextRaw > pullThresholdPx) {
                                        pullThresholdPx + (nextRaw - pullThresholdPx) * 0.35f
                                    } else nextRaw

                                    if (dampened >= pullThresholdPx && !isToggledInCurrentDrag) {
                                        isToggledInCurrentDrag = true
                                        triggerToggleWithFeedback()
                                    }
                                    pullAnim.snapTo(dampened)
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        performQuickTapPull()
                    },
                contentAlignment = Alignment.Center
            ) {
                // Outer Luminous Aura Ring
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (isDarkTheme) listOf(
                                    FridayCyan.copy(alpha = 0.45f),
                                    FridayRoyalBlue.copy(alpha = 0.20f),
                                    Color.Transparent
                                ) else listOf(
                                    FridaySky.copy(alpha = 0.45f),
                                    FridayIce.copy(alpha = 0.22f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Main Handle Body (Blue-White Spectrum Teardrop Pull)
                Surface(
                    modifier = Modifier
                        .size(36.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            ambientColor = if (isDarkTheme) FridayCyan else FridayRoyalBlue,
                            spotColor = if (isDarkTheme) FridayRoyalBlue else FridayBlue
                        ),
                    shape = CircleShape,
                    color = if (isDarkTheme) Color(0xFF1E293B) else FridayPureWhite,
                    border = androidx.compose.foundation.BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            colors = if (isDarkTheme) listOf(FridayCyan, FridayRoyalBlue)
                            else listOf(FridaySky, FridayRoyalBlue)
                        )
                    )
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.Bedtime else Icons.Rounded.WbSunny,
                            contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                            tint = if (isDarkTheme) FridayCyan else FridayRoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
