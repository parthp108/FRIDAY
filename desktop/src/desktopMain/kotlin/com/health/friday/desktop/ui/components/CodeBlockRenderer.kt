package com.health.friday.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun CodeBlockRenderer(rawContent: String) {
    val lines = rawContent.lines()
    val language = lines.firstOrNull()?.trim() ?: ""
    val code = if (lines.size > 1) lines.drop(1).joinToString("\n") else rawContent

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
            color = FridayBluePalette.SnowWhite,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            modifier = Modifier.padding(14.dp)
        )
    }
}
