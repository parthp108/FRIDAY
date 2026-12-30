package com.health.friday.desktop.features.command

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.features.sensory.SensoryEngine
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.GlassCard
import com.health.friday.desktop.ui.spatial.glassAssembleEntrance
import org.koin.core.context.GlobalContext

@Composable
fun CommandSurfaceOverlay(
    isVisible: Boolean,
    onClose: () -> Unit,
    onSubmitQuery: (String) -> Unit = {},
    onActionSelected: (String) -> Unit
) {
    val engine = remember { GlobalContext.get().get<CommandSurfaceEngine>() }
    val sensoryEngine = remember { runCatching { GlobalContext.get().get<SensoryEngine>() }.getOrNull() }
    val suggestions by engine.contextualSuggestions.collectAsState(emptyList())
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            sensoryEngine?.playCommandOpen()
        }
    }

    fun submitInput() {
        val clean = inputText.trim()
        if (clean.isEmpty()) return
        inputText = ""
        onSubmitQuery(clean)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isVisible) FridayBluePalette.BgRoot.copy(alpha = 0.72f) else Color.Transparent)
            .clickable { onClose() }
            .padding(top = 150.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        GlassCard(
            cornerRadius = 28.dp,
            modifier = Modifier
                .width(720.dp)
                .clickable(enabled = false) {}
                .glassAssembleEntrance(isVisible)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = FridayBluePalette.PureWhite, fontSize = 22.sp),
                        cursorBrush = SolidColor(FridayBluePalette.SkyBlue),
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown) {
                                    when (ev.key) {
                                        Key.Enter -> {
                                            submitInput()
                                            true
                                        }
                                        Key.Escape -> {
                                            onClose()
                                            true
                                        }
                                        else -> false
                                    }
                                } else false
                            },
                        decorationBox = { innerTextField ->
                            if (inputText.isEmpty()) {
                                Text(
                                    "Ask FRIDAY, /task ..., /remind ..., /water 250 ...",
                                    color = FridayBluePalette.MutedBlue.copy(alpha = 0.65f),
                                    fontSize = 20.sp
                                )
                            }
                            innerTextField()
                        }
                    )

                    IconButton(onClick = { submitInput() }) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Execute Command", tint = FridayBluePalette.SkyBlue)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    suggestions.forEach { action ->
                        val chipColor = if (action.isPrimary) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated2
                        val textColor = if (action.isPrimary) FridayBluePalette.PureWhite else FridayBluePalette.CloudWhiteBlue

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(chipColor, RoundedCornerShape(50))
                                .clickable { onActionSelected(action.id) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(action.title, color = textColor, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
