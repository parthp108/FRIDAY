package com.health.friday.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.ui.theme.FridayBackground
import com.health.friday.ui.theme.FridayBackgroundBottom
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayCardGlass
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayFrost
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridaySurfaceHighlight
import com.health.friday.ui.theme.FridayText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

import com.health.friday.ui.theme.LocalDarkTheme

@Composable
fun Modifier.fridayGlassBackdrop(): Modifier {
    val isDark = LocalDarkTheme.current
    val colors = if (isDark) {
        listOf(
            Color(0xFF060B14),
            FridayBackground,
            FridayBackgroundBottom
        )
    } else {
        listOf(
            Color(0xFFF8FBFF),
            FridayBackground,
            FridayBackgroundBottom
        )
    }
    return this.background(
        brush = Brush.verticalGradient(colors = colors)
    )
}

@Composable
fun FridayAtmosphereBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val iceColor = FridayIce
    val frostColor = FridayFrost
    val skyColor = FridaySky

    Box(modifier = modifier.fridayGlassBackdrop()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        iceColor.copy(alpha = if (isDark) 0.14f else 0.24f),
                        frostColor.copy(alpha = if (isDark) 0.06f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.08f),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.88f, size.height * 0.08f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        skyColor.copy(alpha = if (isDark) 0.09f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.45f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.12f, size.height * 0.45f)
            )
        }
        content()
    }
}

@Composable
fun FridayGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    containerColor: Color = FridayCardGlass,
    borderColor: Color = FridayBorder,
    elevation: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalDarkTheme.current
    val shape = RoundedCornerShape(cornerRadius)
    val shadowModifier = modifier.shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = if (isDark) Color(0xFF020612).copy(alpha = 0.65f) else FridayBlue.copy(alpha = 0.16f),
        spotColor = if (isDark) Color(0xFF020612).copy(alpha = 0.65f) else FridayRoyalBlue.copy(alpha = 0.14f)
    )

    val border = BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                if (isDark) com.health.friday.ui.theme.FridayBorderBright.copy(alpha = 0.68f)
                else FridayPureWhite.copy(alpha = 0.95f),
                borderColor
            )
        )
    )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = shadowModifier,
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = shadowModifier,
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun FridayRadialGauge(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp,
    accentStart: Color = FridayRoyalBlue,
    accentEnd: Color = FridaySky,
    trackColor: Color = FridaySurfaceHighlight
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "radial_gauge_progress"
    )

    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        val topLeft = Offset(inset, inset)
        val startAngle = 140f
        val maxSweep = 260f

        drawArc(
            color = trackColor.copy(alpha = 0.72f),
            startAngle = startAngle,
            sweepAngle = maxSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )

        val sweep = maxSweep * animatedProgress
        if (sweep > 1f) {
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(accentStart, accentEnd)
                ),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        // Subtle luminous indicator dot at progress tip (or start notch if 0)
        val tipAngleRad = ((startAngle + sweep) * PI / 180.0)
        val radius = arcSize.width / 2f
        val cx = size.width / 2f + (radius * cos(tipAngleRad)).toFloat()
        val cy = size.height / 2f + (radius * sin(tipAngleRad)).toFloat()
        drawCircle(
            color = Color.White,
            radius = strokePx * 0.34f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = accentStart,
            radius = strokePx * 0.2f,
            center = Offset(cx, cy)
        )
    }
}

@Composable
fun FridayWaveFill(
    progress: Float,
    modifier: Modifier = Modifier,
    primaryWaveColor: Color = FridaySky.copy(alpha = 0.32f),
    secondaryWaveColor: Color = FridayIce.copy(alpha = 0.24f)
) {
    val royalBlueColor = FridayRoyalBlue
    val blueColor = FridayBlue

    val animatedLevel by animateFloatAsState(
        targetValue = progress.coerceIn(0.10f, 0.92f),
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "wave_fill_level"
    )
    val transition = rememberInfiniteTransition(label = "wave_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase_float"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseY = h * (1f - animatedLevel)
        val amp = (h * 0.045f).coerceIn(5.dp.toPx(), 11.dp.toPx())

        val backPath = Path().apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            var x = 0f
            while (x <= w + 6f) {
                val norm = x / w.coerceAtLeast(1f)
                val y = baseY + sin(norm * 2f * PI.toFloat() - phase + 1.2f) * (amp * 0.85f)
                lineTo(x, y)
                x += 6f
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = backPath,
            brush = Brush.verticalGradient(
                colors = listOf(secondaryWaveColor, royalBlueColor.copy(alpha = 0.14f)),
                startY = baseY,
                endY = h
            )
        )

        val frontPath = Path().apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            var x = 0f
            while (x <= w + 6f) {
                val norm = x / w.coerceAtLeast(1f)
                val y = baseY + sin(norm * 2.2f * PI.toFloat() + phase) * amp
                lineTo(x, y)
                x += 6f
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = frontPath,
            brush = Brush.verticalGradient(
                colors = listOf(primaryWaveColor, blueColor.copy(alpha = 0.22f)),
                startY = baseY,
                endY = h
            )
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FridayText,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.7).sp
            )

            Text(
                text = subtitle,
                color = FridayMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier,
    progress: Float? = null
) {
    FridayGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 122.dp)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(accent, FridaySky)
                            )
                        )
                )
                Text(
                    text = label.lowercase().replaceFirstChar { it.uppercase() },
                    color = FridayMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = value,
                color = FridayText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = detail,
                color = FridayMuted,
                fontSize = 12.sp
            )

            if (progress != null) {
                val p = progress.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(FridayCardLight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(p)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(accent, FridaySky)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun InfoCard(
    title: String,
    body: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    FridayGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = body,
                color = FridayText,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
fun FridayBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FridayCyan
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(FridaySurfaceHighlight.copy(alpha = 0.72f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(50))
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ReadinessScoreArc(
    score: Int,
    modifier: Modifier = Modifier,
    maxScore: Int = 100
) {
    val progress = (score.coerceIn(0, maxScore).toFloat() / maxScore).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "ReadinessArcProgress"
    )

    Box(
        modifier = modifier.size(150.dp),
        contentAlignment = Alignment.Center
    ) {
        val royal = FridayRoyalBlue
        val blue = FridayBlue
        val sky = FridaySky
        val isDark = LocalDarkTheme.current
        val trackColor = if (isDark) Color(0xFF1E3252) else Color(0xFFD6E6FF)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 14.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val radius = diameter / 2f
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

            // Background track
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Value arc with gradient
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to royal,
                    0.5f to blue,
                    1.0f to sky
                ),
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                color = FridayText,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "READINESS",
                color = FridayMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = if (score >= 80) "Strong" else if (score >= 60) "Moderate" else "Rest Needed",
                color = FridayCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun MicroSparklineChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    barColor: Color = FridayCyan
) {
    val max = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        values.take(7).forEach { value ->
            val heightRatio = (value / max).coerceIn(0.12f, 1.0f)
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(24.dp * heightRatio)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                barColor,
                                barColor.copy(alpha = 0.4f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
fun PrimaryAreaChart(
    modifier: Modifier = Modifier,
    lineColor: Color = FridayCyan
) {
    val isDark = LocalDarkTheme.current
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        val path = Path().apply {
            moveTo(0f, height * 0.78f)
            cubicTo(width * 0.15f, height * 0.7f, width * 0.25f, height * 0.28f, width * 0.35f, height * 0.45f)
            cubicTo(width * 0.45f, height * 0.6f, width * 0.55f, height * 0.85f, width * 0.65f, height * 0.38f)
            cubicTo(width * 0.75f, height * 0.2f, width * 0.85f, height * 0.45f, width, height * 0.22f)
        }

        val fillPath = Path().apply {
            addPath(path)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = if (isDark) 0.35f else 0.25f),
                    Color.Transparent
                )
            )
        )

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        drawCircle(
            color = lineColor,
            radius = 5.dp.toPx(),
            center = Offset(width, height * 0.22f)
        )
    }
}

@Composable
fun DynamicNavigationBar(
    navStyle: String,
    selectedScreen: Int,
    onSelectScreen: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val screens = listOf("Home", "Loom", "Health", "Nutrition", "Tasks", "Settings")
    val icons = listOf(
        Icons.Rounded.Home,
        Icons.Rounded.Timeline,
        Icons.Rounded.Favorite,
        Icons.Rounded.Restaurant,
        Icons.Rounded.CheckCircle,
        Icons.Rounded.Settings
    )

    val isDark = LocalDarkTheme.current

    when (navStyle) {
        "island" -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth(0.9f)
                    .height(64.dp)
                    .shadow(16.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                color = FridayCardGlass,
                border = BorderStroke(1.dp, FridayBorderBright.copy(alpha = 0.8f))
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    screens.forEachIndexed { index, name ->
                        val isSelected = index == selectedScreen
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSelectScreen(index) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) FridaySurfaceHighlight else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (isSelected) 12.dp else 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = icons[index],
                                    contentDescription = name,
                                    tint = if (isSelected) FridayRoyalBlue else FridayMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (isSelected) {
                                    Text(
                                        text = name,
                                        color = FridayRoyalBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        "pods" -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                screens.forEachIndexed { index, name ->
                    val isSelected = index == selectedScreen
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .shadow(8.dp, RoundedCornerShape(21.dp))
                            .clip(RoundedCornerShape(21.dp))
                            .clickable { onSelectScreen(index) },
                        shape = RoundedCornerShape(21.dp),
                        color = if (isSelected) FridayRoyalBlue else FridayCardGlass,
                        border = BorderStroke(1.dp, if (isSelected) FridayRoyalBlue else FridayBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = icons[index],
                                contentDescription = name,
                                tint = if (isSelected) FridayPureWhite else FridayMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        "minimal" -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth(0.86f)
                    .height(57.dp)
                    .shadow(12.dp, RoundedCornerShape(19.dp)),
                shape = RoundedCornerShape(19.dp),
                color = FridayCardGlass.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, FridayBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    screens.forEachIndexed { index, name ->
                        val isSelected = index == selectedScreen
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSelectScreen(index) }
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = icons[index],
                                contentDescription = name,
                                tint = if (isSelected) FridayCyan else FridayMuted,
                                modifier = Modifier.size(if (isSelected) 24.dp else 20.dp)
                            )
                        }
                    }
                }
            }
        }

        "lift" -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .shadow(16.dp, RoundedCornerShape(22.dp)),
                shape = RoundedCornerShape(22.dp),
                color = FridayCardGlass,
                border = BorderStroke(1.dp, FridayBorderBright.copy(alpha = 0.8f))
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    screens.forEachIndexed { index, name ->
                        val isSelected = index == selectedScreen
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .shadow(10.dp, CircleShape, spotColor = FridayRoyalBlue)
                                    .clip(CircleShape)
                                    .background(FridayRoyalBlue)
                                    .clickable { onSelectScreen(index) },
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = icons[index],
                                    contentDescription = name,
                                    tint = FridayPureWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onSelectScreen(index) }
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = icons[index],
                                    contentDescription = name,
                                    tint = FridayMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        else -> {
            // Default Classic Dock
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(34.dp),
                        ambientColor = if (isDark) Color(0xFF020612).copy(alpha = 0.65f) else FridayBlue.copy(alpha = 0.2f),
                        spotColor = if (isDark) Color(0xFF020612).copy(alpha = 0.65f) else FridayRoyalBlue.copy(alpha = 0.18f)
                    ),
                shape = RoundedCornerShape(34.dp),
                color = FridayCardGlass,
                border = BorderStroke(1.dp, FridayBorderBright.copy(alpha = 0.8f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    screens.forEachIndexed { index, name ->
                        val isSelected = index == selectedScreen
                        val itemBg = if (isSelected) FridaySurfaceHighlight else Color.Transparent
                        val itemColor = if (isSelected) FridayRoyalBlue else FridayMuted

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(26.dp))
                                .background(itemBg)
                                .clickable { onSelectScreen(index) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = icons[index],
                                    contentDescription = name,
                                    tint = itemColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = name,
                                    color = itemColor,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


