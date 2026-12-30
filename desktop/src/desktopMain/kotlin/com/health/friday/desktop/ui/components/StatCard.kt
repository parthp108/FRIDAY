package com.health.friday.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette

@Composable
fun StatCard(
    label: String,
    value: String,
    detail: String,
    accent: Color = FridayBluePalette.SkyBlue,
    progress: Float = 0f,
    modifier: Modifier = Modifier
) {
    Surface(
        color = FridayBluePalette.BgElevated2,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = label,
                color = FridayBluePalette.IceBlue,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = FridayBluePalette.PureWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                color = FridayBluePalette.MutedBlue,
                fontSize = 12.sp
            )
            if (progress > 0f) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = accent,
                    trackColor = FridayBluePalette.BgElevated1
                )
            }
        }
    }
}
