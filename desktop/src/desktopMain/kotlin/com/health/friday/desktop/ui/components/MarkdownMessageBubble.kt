package com.health.friday.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.ChatRole

@Composable
fun MarkdownMessageBubble(message: ChatMessageDto) {
    val isUser = message.sender == ChatRole.USER
    val bubbleColor = if (isUser) FridayBluePalette.RoyalBlue.copy(alpha = 0.28f) else FridayBluePalette.BgElevated2
    val alignment = if (isUser) Arrangement.End else Arrangement.Start
    val clipboardManager = LocalClipboardManager.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = alignment
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (isUser) 22.dp else 8.dp,
                bottomEnd = if (isUser) 8.dp else 22.dp
            ),
            border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
            modifier = Modifier.widthIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "You" else "FRIDAY",
                        color = if (isUser) FridayBluePalette.CloudWhiteBlue else FridayBluePalette.IceBlue,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                    IconButton(
                        onClick = { clipboardManager.setText(AnnotatedString(message.text)) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy text",
                            tint = if (isUser) FridayBluePalette.FrostBlue else FridayBluePalette.MutedBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                val chunks = message.text.split("```")

                SelectionContainer {
                    Column {
                        chunks.forEachIndexed { index, content ->
                            if (content.isBlank()) return@forEachIndexed

                            if (index % 2 == 0) {
                                AnimatedStreamingText(
                                    fullText = content.trim(),
                                    isStreaming = message.isStreaming && (index == chunks.lastIndex)
                                )
                            } else {
                                val lines = content.lines()
                                val language = lines.firstOrNull()?.trim() ?: ""
                                val codeBody = if (lines.size > 1) lines.drop(1).joinToString("\n") else content

                                AnimatedCodeBlock(code = codeBody, language = language)
                            }
                        }
                    }
                }
            }
        }
    }
}
