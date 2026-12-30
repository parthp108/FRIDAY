package com.health.friday.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.ui.dynamicisland.DynamicIslandEvent
import com.health.friday.ui.dynamicisland.DynamicIslandManager
import com.health.friday.ui.dynamicisland.DynamicIslandType
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridaySurfaceHighlight
import com.health.friday.ui.theme.FridayText
import com.health.friday.ui.theme.LocalDarkTheme
import kotlin.math.roundToInt

@Composable
fun FridayDynamicIsland(
    modifier: Modifier = Modifier
) {
    val event by DynamicIslandManager.currentEvent.collectAsState()
    val isExpanded by DynamicIslandManager.isExpanded.collectAsState()
    val queuedCount by DynamicIslandManager.queuedCount.collectAsState()
    val isDark = LocalDarkTheme.current

    AnimatedVisibility(
        visible = event != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
        ) + fadeIn(tween(220)) + scaleIn(initialScale = 0.86f),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
        modifier = modifier
    ) {
        event?.let { activeEvent ->
            DynamicIslandContent(
                event = activeEvent,
                isExpanded = isExpanded,
                queuedCount = queuedCount,
                isDark = isDark,
                onToggleExpand = {
                    if (isExpanded) DynamicIslandManager.collapse()
                    else DynamicIslandManager.expand()
                },
                onDismiss = { DynamicIslandManager.dismiss() }
            )
        }
    }
}

@Composable
private fun DynamicIslandContent(
    event: DynamicIslandEvent,
    isExpanded: Boolean,
    queuedCount: Int,
    isDark: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var dragOffsetY by remember(event.id) { mutableFloatStateOf(0f) }

    val (accentColor, secondaryAccent, icon) = when (event.type) {
        DynamicIslandType.WATER -> Triple(FridayBlue, FridaySky, Icons.Rounded.WaterDrop)
        DynamicIslandType.REMINDER -> Triple(FridayRoyalBlue, FridayIce, Icons.Rounded.Alarm)
        DynamicIslandType.AI_NUDGE -> Triple(FridayRoyalBlue, FridaySky, Icons.Rounded.AutoAwesome)
        DynamicIslandType.NOTIFICATION -> Triple(FridayCyan, FridaySky, Icons.Rounded.NotificationsActive)
        DynamicIslandType.SYSTEM_ALERT -> Triple(
            if (isDark) FridayCyan else Color(0xFF1E40AF),
            FridayRoyalBlue,
            Icons.Rounded.NotificationsActive
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "island_glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = if (isDark) 0.42f else 0.30f,
        targetValue = if (isDark) 0.82f else 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "island_glow_alpha"
    )

    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded) 28.dp else 50.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "island_corner"
    )

    val islandBackground = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xF50B162C),
                Color(0xF210203E)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFAFFFFFF),
                Color(0xF7F2F7FF)
            )
        )
    }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = glowAlpha),
            if (isDark) FridayBorderBright.copy(alpha = 0.72f) else FridayBorderBright.copy(alpha = 0.85f),
            secondaryAccent.copy(alpha = glowAlpha * 0.75f)
        )
    )

    val sizeModifier = if (isExpanded) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .widthIn(max = 420.dp)
    } else {
        Modifier
            .widthIn(min = 176.dp, max = 236.dp)
    }

    Surface(
        modifier = sizeModifier
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .shadow(
                elevation = if (isExpanded) 22.dp else 14.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = accentColor.copy(alpha = if (isDark) 0.38f else 0.24f),
                spotColor = FridayRoyalBlue.copy(alpha = if (isDark) 0.42f else 0.24f)
            )
            .pointerInput(event.id) {
                detectVerticalDragGestures(
                    onDragStart = {
                        DynamicIslandManager.pauseTimers()
                    },
                    onDragEnd = {
                        if (dragOffsetY < -48f) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss()
                        } else {
                            dragOffsetY = 0f
                            DynamicIslandManager.resumeTimers()
                        }
                    },
                    onDragCancel = {
                        dragOffsetY = 0f
                        DynamicIslandManager.resumeTimers()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (dragOffsetY + dragAmount).coerceIn(-120f, 18f)
                        dragOffsetY = next
                    }
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleExpand()
            },
        shape = RoundedCornerShape(cornerRadius),
        color = Color.Transparent,
        border = BorderStroke(1.25.dp, borderBrush)
    ) {
        Box(
            modifier = Modifier
                .background(islandBackground)
                .padding(
                    horizontal = if (isExpanded) 16.dp else 12.dp,
                    vertical = if (isExpanded) 14.dp else 8.dp
                )
        ) {
            AnimatedContent(
                targetState = isExpanded,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "island_body_transition"
            ) { expanded ->
                if (!expanded) {
                    CompactIslandPill(
                        event = event,
                        icon = icon,
                        accentColor = accentColor,
                        secondaryAccent = secondaryAccent,
                        queuedCount = queuedCount,
                        isDark = isDark
                    )
                } else {
                    ExpandedIslandCard(
                        event = event,
                        icon = icon,
                        accentColor = accentColor,
                        secondaryAccent = secondaryAccent,
                        queuedCount = queuedCount,
                        isDark = isDark,
                        onCollapse = onToggleExpand,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactIslandPill(
    event: DynamicIslandEvent,
    icon: ImageVector,
    accentColor: Color,
    secondaryAccent: Color,
    queuedCount: Int,
    isDark: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(accentColor, secondaryAccent)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = event.title,
                tint = FridayPureWhite,
                modifier = Modifier.size(14.dp)
            )
        }

        Text(
            text = event.badgeText ?: event.title,
            color = FridayText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        if (queuedCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(FridaySurfaceHighlight)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "+$queuedCount",
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isDark) secondaryAccent else accentColor)
            )
        }
    }
}

@Composable
private fun ExpandedIslandCard(
    event: DynamicIslandEvent,
    icon: ImageVector,
    accentColor: Color,
    secondaryAccent: Color,
    queuedCount: Int,
    isDark: Boolean,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // Header Row: Luminous Icon + Title & Subtitle + Collapse & Dismiss Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = CircleShape,
                            ambientColor = accentColor.copy(alpha = 0.35f),
                            spotColor = accentColor.copy(alpha = 0.35f)
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(accentColor, secondaryAccent)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = event.title,
                        tint = FridayPureWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = event.title,
                            color = FridayText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (queuedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(FridaySurfaceHighlight)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "+$queuedCount",
                                    color = accentColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (!event.subtitle.isNullOrBlank()) {
                        Text(
                            text = event.subtitle,
                            color = if (isDark) secondaryAccent else accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IslandIconAction(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Collapse",
                    isDark = isDark,
                    onClick = onCollapse
                )
                IslandIconAction(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    isDark = isDark,
                    onClick = onDismiss
                )
            }
        }

        // Message Copy
        Text(
            text = event.message,
            color = FridayText.copy(alpha = 0.92f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        // Optional Hydration Progress Meter
        if (event.type == DynamicIslandType.WATER &&
            event.currentProgress != null &&
            event.targetProgress != null &&
            event.targetProgress > 0
        ) {
            val rawRatio = (event.currentProgress.toFloat() / event.targetProgress.toFloat()).coerceIn(0f, 1f)
            val animatedRatio by animateFloatAsState(
                targetValue = rawRatio,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                label = "island_water_progress"
            )

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${event.currentProgress} / ${event.targetProgress} ml",
                        color = FridayMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(rawRatio * 100).toInt()}%",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(if (isDark) FridayCardLight else FridaySurfaceHighlight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedRatio.coerceAtLeast(0.03f))
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(accentColor, secondaryAccent)
                                )
                            )
                    )
                }
            }
        }

        // Action Pills Row
        if (event.primaryActionLabel != null || event.secondaryActionLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (event.secondaryActionLabel != null) {
                    val secondaryIcon = when (event.type) {
                        DynamicIslandType.WATER -> Icons.Rounded.WaterDrop
                        DynamicIslandType.REMINDER -> Icons.Rounded.Snooze
                        else -> null
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                event.onSecondaryAction?.invoke()
                                if (event.dismissOnSecondaryAction) {
                                    onDismiss()
                                }
                            },
                        shape = RoundedCornerShape(50),
                        color = if (isDark) FridayCardLight else FridaySurfaceHighlight.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, FridayBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (secondaryIcon != null) {
                                Icon(
                                    imageVector = secondaryIcon,
                                    contentDescription = null,
                                    tint = FridayText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = event.secondaryActionLabel,
                                color = FridayText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                if (event.primaryActionLabel != null) {
                    val primaryIcon = when (event.type) {
                        DynamicIslandType.WATER -> Icons.Rounded.WaterDrop
                        DynamicIslandType.REMINDER -> Icons.Rounded.Check
                        DynamicIslandType.AI_NUDGE -> Icons.Rounded.Mic
                        else -> null
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .shadow(
                                elevation = 6.dp,
                                shape = RoundedCornerShape(50),
                                ambientColor = accentColor.copy(alpha = 0.35f),
                                spotColor = accentColor.copy(alpha = 0.35f)
                            )
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(accentColor, secondaryAccent)
                                )
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                event.onPrimaryAction?.invoke()
                                if (event.dismissOnPrimaryAction) {
                                    onDismiss()
                                }
                            }
                            .padding(horizontal = 15.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (primaryIcon != null) {
                                Icon(
                                    imageVector = primaryIcon,
                                    contentDescription = null,
                                    tint = FridayPureWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = event.primaryActionLabel,
                                color = FridayPureWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandIconAction(
    icon: ImageVector,
    contentDescription: String,
    isDark: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (isDark) FridayCardLight else FridaySurfaceHighlight.copy(alpha = 0.7f))
            .border(1.dp, FridayBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = FridayMuted,
            modifier = Modifier.size(15.dp)
        )
    }
}
