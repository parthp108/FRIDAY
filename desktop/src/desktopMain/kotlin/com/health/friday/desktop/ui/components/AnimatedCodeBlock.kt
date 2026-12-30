package com.health.friday.desktop.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.theme.FridayTypography
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun AnimatedCodeBlock(code: String, language: String) {
    var scanProgress by remember { mutableStateOf(0f) }
    LaunchedEffect(code.length) {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
        ) { value, _ -> scanProgress = value }
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(shape)
            .background(FridayBluePalette.BgRoot, shape)
            .border(1.dp, FridayBluePalette.EdgeSoft, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FridayBluePalette.BgElevated1, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = language.uppercase(), color = FridayBluePalette.MutedBlue, fontSize = 10.sp)

            IconButton(
                onClick = {
                    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
                    clipboard.setContents(StringSelection(code), null)
                },
                modifier = Modifier.size(28.dp)
            ) {
                Text("Copy", color = FridayBluePalette.SkyBlue, fontSize = 10.sp)
            }
        }

        Text(
            text = code,
            style = FridayTypography.CodeTechnical,
            color = FridayBluePalette.SnowWhite,
            modifier = Modifier
                .padding(14.dp)
                .graphicsLayer { alpha = 0.99f }
                .drawWithContent {
                    drawContent()
                    val width = size.width
                    val revealX = width * scanProgress

                    val sweepBrush = Brush.horizontalGradient(
                        0.0f to Color.White,
                        revealX / width to Color.White,
                        ((revealX + 50f) / width).coerceAtMost(1.0f) to Color.Transparent,
                        1.0f to Color.Transparent,
                        startX = 0f,
                        endX = width
                    )

                    drawRect(
                        brush = sweepBrush,
                        blendMode = BlendMode.DstIn
                    )
                }
        )
    }
}
