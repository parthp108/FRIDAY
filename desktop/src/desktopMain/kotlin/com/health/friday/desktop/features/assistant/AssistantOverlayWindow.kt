package com.health.friday.desktop.features.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.health.friday.desktop.features.sensory.SensoryEngine
import com.health.friday.desktop.features.windows.WindowManager
import com.health.friday.desktop.repository.DesktopRepository
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.shared.models.ChatRole
import org.koin.core.context.GlobalContext
import java.awt.Toolkit

@Composable
fun AssistantOverlayWindow(onClose: () -> Unit) {
    var isExpanded by remember { mutableStateOf(false) }
    var lookVector by remember { mutableStateOf(Offset.Zero) }
    var promptInput by remember { mutableStateOf("") }

    val sensoryEngine = remember { runCatching { GlobalContext.get().get<SensoryEngine>() }.getOrNull() }
    val repository = remember { runCatching { GlobalContext.get().get<DesktopRepository>() }.getOrNull() }
    val windowManager = remember { runCatching { GlobalContext.get().get<WindowManager>() }.getOrNull() }

    val messages by repository?.messages?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val dueReminder by repository?.dueReminderAlert?.collectAsState() ?: remember { mutableStateOf(null) }

    val isThinking = remember(messages) {
        val last = messages.lastOrNull()
        last != null && last.sender == ChatRole.ASSISTANT && (last.text.startsWith("⚡") || last.text.startsWith("🌐"))
    }

    val emotion = when {
        dueReminder != null -> OrbEmotion.ALERT
        isThinking -> OrbEmotion.THINKING
        isExpanded -> OrbEmotion.LISTENING
        else -> OrbEmotion.IDLE
    }

    val orbContext = OrbContext(
        emotion = emotion,
        amplitude = if (isThinking || isExpanded) 0.55f else 0.25f,
        lookVector = if (isExpanded) Offset.Zero else lookVector
    )

    val windowState = rememberWindowState(
        width = 148.dp,
        height = 148.dp,
        position = WindowPosition(Alignment.BottomEnd)
    )

    LaunchedEffect(isExpanded) {
        windowState.size = if (isExpanded) DpSize(420.dp, 600.dp) else DpSize(148.dp, 148.dp)
    }

    LaunchedEffect(emotion) {
        if (emotion == OrbEmotion.THINKING) {
            val screenWidth = runCatching {
                Toolkit.getDefaultToolkit().screenSize.width.toFloat()
            }.getOrDefault(1920f)
            val currentX = windowState.position.x.value
            sensoryEngine?.playOrbProcessing(
                orbScreenPositionX = currentX,
                screenWidth = screenWidth
            )
        }
    }

    fun submitPrompt() {
        val clean = promptInput.trim()
        if (clean.isEmpty()) return
        repository?.sendMessage(clean)
        promptInput = ""
    }

    Window(
        onCloseRequest = onClose,
        state = windowState,
        transparent = true,
        undecorated = true,
        alwaysOnTop = true,
        title = "FRIDAY Floating Orb"
    ) {
        val containerShape = if (isExpanded) RoundedCornerShape(26.dp) else CircleShape
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .clip(containerShape)
                .background(if (isExpanded) FridayBluePalette.BgPrimary.copy(alpha = 0.96f) else FridayBluePalette.BgElevated1.copy(alpha = 0.2f))
                .then(
                    if (isExpanded) {
                        Modifier.border(1.dp, FridayBluePalette.EdgeBright, containerShape)
                    } else {
                        Modifier
                    }
                )
                .trackProximity(Offset(64f, 64f)) { vector ->
                    if (!isExpanded) lookVector = vector
                }
        ) {
            if (!isExpanded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                windowState.position = WindowPosition(
                                    x = windowState.position.x + drag.x.dp,
                                    y = windowState.position.y + drag.y.dp
                                )
                            }
                        }
                        .clickable { isExpanded = true }
                ) {
                    ExpressiveOrbRenderer(
                        context = orbContext,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(messages.size) {
                    if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.lastIndex)
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FridayBluePalette.BgElevated1)
                            .pointerInput(Unit) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    windowState.position = WindowPosition(
                                        x = windowState.position.x + drag.x.dp,
                                        y = windowState.position.y + drag.y.dp
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpressiveOrbRenderer(
                                context = orbContext,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("FRIDAY", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    text = if (dueReminder != null) "Reminder Due" else if (isThinking) "Thinking..." else "Online",
                                    color = if (dueReminder != null) FridayBluePalette.CloudWhiteBlue else FridayBluePalette.IceBlue,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { windowManager?.setMainWindowVisible(true) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.OpenInFull, contentDescription = "Open Dashboard", tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { isExpanded = false },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Collapse Orb", tint = FridayBluePalette.PureWhite, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Hide Orb", tint = FridayBluePalette.FrostBlue, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    dueReminder?.let { reminder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(FridayBluePalette.BgElevated3)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(reminder.message, color = FridayBluePalette.PureWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { repository?.dismissDueReminderAlert() }) {
                                Text("Dismiss", color = FridayBluePalette.IceBlue, fontSize = 11.sp)
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages.takeLast(20), key = { it.id }) { msg ->
                            val isUser = msg.sender == ChatRole.USER
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Surface(
                                    color = if (isUser) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated2,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.widthIn(max = 310.dp)
                                ) {
                                    Text(
                                        text = msg.text,
                                        color = FridayBluePalette.PureWhite,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FridayBluePalette.BgElevated1)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = { Text("Ask FRIDAY or /task ...", color = FridayBluePalette.PlaceholderBlue, fontSize = 12.sp) },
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
                                        submitPrompt()
                                        true
                                    } else false
                                }
                        )
                        IconButton(
                            onClick = { submitPrompt() },
                            modifier = Modifier
                                .size(42.dp)
                                .background(FridayBluePalette.RoyalBlue, CircleShape)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = FridayBluePalette.PureWhite, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
