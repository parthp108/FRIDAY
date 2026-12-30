package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.MarkdownMessageBubble
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.ChatSessionDto

fun parseMarkdownToAnnotatedString(text: String): AnnotatedString {
    return buildAnnotatedString {
        val boldRegex = Regex("""\*\*(.*?)\*\*""")
        var lastIndex = 0
        for (match in boldRegex.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start > lastIndex) {
                append(text.substring(lastIndex, start))
            }
            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                append(match.groupValues[1])
            }
            lastIndex = end
        }
        if (lastIndex < text.length) {
            append(text.substring(lastIndex))
        }
    }
}

private fun formatRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "Current"
    val diffMs = System.currentTimeMillis() - timestamp
    val mins = diffMs / (1000 * 60)
    val hours = mins / 60
    val days = hours / 24

    return when {
        mins < 2 -> "Just now"
        mins < 60 -> "${mins}m"
        hours < 24 -> "${hours}h"
        else -> "${days}d"
    }
}

@Composable
fun DesktopAssistantScreen(
    messages: List<ChatMessageDto>,
    sessions: List<ChatSessionDto> = emptyList(),
    currentSessionId: String = "",
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit = {},
    onSelectSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {},
    onClearHistory: () -> Unit = {}
) {
    var inputText by remember { mutableStateOf("") }
    var isDropdownOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val currentSession = sessions.firstOrNull { it.id == currentSessionId }
    val currentTitle = currentSession?.title ?: "Current Chat"

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onNewChat,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Chat", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("New Chat", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Box {
                    Surface(
                        color = FridayBluePalette.BgElevated2,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                        modifier = Modifier
                            .clickable { isDropdownOpen = !isDropdownOpen }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Forum, contentDescription = "Recent Chats", tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = currentTitle,
                                color = FridayBluePalette.PureWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 240.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = FridayBluePalette.MutedBlue, modifier = Modifier.size(18.dp))
                        }
                    }

                    DropdownMenu(
                        expanded = isDropdownOpen,
                        onDismissRequest = { isDropdownOpen = false },
                        modifier = Modifier.width(360.dp).background(FridayBluePalette.BgElevated1)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Recent Chats (${sessions.size})",
                                color = FridayBluePalette.IceBlue,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                            )

                            if (sessions.isEmpty()) {
                                Text("No recent chats", color = FridayBluePalette.MutedBlue, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    sessions.forEach { s ->
                                        val isCurrent = s.id == currentSessionId
                                        Surface(
                                            color = if (isCurrent) FridayBluePalette.BgElevated2 else Color.Transparent,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelectSession(s.id)
                                                    isDropdownOpen = false
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Icon(
                                                        imageVector = Icons.Default.SmartToy,
                                                        contentDescription = null,
                                                        tint = if (isCurrent) FridayBluePalette.SkyBlue else FridayBluePalette.MutedBlue,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = s.title.ifBlank { "Untitled Chat" },
                                                        color = if (isCurrent) FridayBluePalette.PureWhite else FridayBluePalette.CloudWhiteBlue,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (isCurrent) {
                                                        Surface(color = FridayBluePalette.RoyalBlue, shape = RoundedCornerShape(50)) {
                                                            Text("Current", color = FridayBluePalette.PureWhite, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                                        }
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                    } else {
                                                        Text(formatRelativeTime(s.timestamp), color = FridayBluePalette.MutedBlue, fontSize = 11.sp)
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                    }

                                                    IconButton(
                                                        onClick = { onDeleteSession(s.id) },
                                                        modifier = Modifier.size(20.dp)
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Delete session", tint = FridayBluePalette.FrostBlue, modifier = Modifier.size(13.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TextButton(
                onClick = onClearHistory,
                colors = ButtonDefaults.textButtonColors(contentColor = FridayBluePalette.FrostBlue)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear All Chats", fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages) { msg ->
                MarkdownMessageBubble(msg)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ask FRIDAY or type command... (Enter to send, Shift+Enter for newline)", color = FridayBluePalette.PlaceholderBlue) },
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Enter) {
                            if (keyEvent.isShiftPressed) {
                                false
                            } else {
                                if (inputText.isNotBlank()) {
                                    onSendMessage(inputText)
                                    inputText = ""
                                }
                                true
                            }
                        } else {
                            false
                        }
                    },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = FridayBluePalette.PureWhite,
                    unfocusedTextColor = FridayBluePalette.PureWhite,
                    focusedBorderColor = FridayBluePalette.SkyBlue,
                    unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                    focusedContainerColor = FridayBluePalette.BgElevated2,
                    unfocusedContainerColor = FridayBluePalette.BgElevated2
                ),
                shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank()) {
                        onSendMessage(inputText)
                        inputText = ""
                    }
                })
            )
            Spacer(modifier = Modifier.width(10.dp))
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onSendMessage(inputText)
                        inputText = ""
                    }
                },
                modifier = Modifier.size(50.dp).background(FridayBluePalette.RoyalBlue, CircleShape)
            ) {
                Icon(imageVector = Icons.Default.Send, contentDescription = "Send", tint = FridayBluePalette.PureWhite)
            }
        }
    }
}
