package com.health.friday.desktop.features.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.WidgetContainer
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.ChatRole

@Composable
fun MiniAssistantWidget(
    messages: List<ChatMessageDto>,
    onSendMessage: (String) -> Unit,
    config: WidgetConfig? = null,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }

    fun submit() {
        val clean = input.trim()
        if (clean.isEmpty()) return
        onSendMessage(clean)
        input = ""
    }

    WidgetContainer(title = "Mini Assistant", config = config, widgetType = WidgetType.MINI_ASSISTANT, modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages.takeLast(6), key = { it.id }) { msg ->
                    val isUser = msg.sender == ChatRole.USER
                    Surface(
                        color = if (isUser) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated2,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${if (isUser) "You" else "FRIDAY"}: ${msg.text}",
                            color = FridayBluePalette.PureWhite,
                            fontSize = 11.sp,
                            maxLines = 3,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask or /task ...", color = FridayBluePalette.PlaceholderBlue, fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = FridayBluePalette.PureWhite,
                        unfocusedTextColor = FridayBluePalette.PureWhite,
                        focusedBorderColor = FridayBluePalette.SkyBlue,
                        unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                        focusedContainerColor = FridayBluePalette.BgElevated2,
                        unfocusedContainerColor = FridayBluePalette.BgElevated2
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                submit()
                                true
                            } else false
                        }
                )
                IconButton(
                    onClick = { submit() },
                    modifier = Modifier.size(38.dp).background(FridayBluePalette.RoyalBlue, CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = FridayBluePalette.PureWhite, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
