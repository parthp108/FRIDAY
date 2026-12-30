package com.health.friday.assistant

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.health.friday.ai.AiMessage
import com.health.friday.ai.AiOrchestrator
import com.health.friday.ui.components.FridayOrb
import com.health.friday.ui.components.OrbState
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayDeepNavy
import com.health.friday.ui.theme.FridayFrost
import com.health.friday.ui.theme.FridayGreen
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayOrange
import com.health.friday.ui.theme.FridayPlaceholder
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRed
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridayText
import com.health.friday.vision.VisionScreen
import com.health.friday.voice.FridaySpeechRecognizer
import com.health.friday.voice.FridayTtsEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun launchPowerButtonGestureSettings(context: Context) {
    val intentsToTry = listOf(
        Intent("com.oneplus.settings.POWER_BUTTON_SETTINGS"),
        Intent("com.oplus.settings.POWER_BUTTON_SETTINGS"),
        Intent("android.settings.GESTURE_SETTINGS"),
        Intent("com.oneplus.setupwizard.ONEPLUS_GESTURE_SETTINGS"),
        Intent("android.settings.POWER_MENU_SETTINGS"),
        Intent("com.samsung.android.settings.SIDE_KEY_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS)
    )

    for (intent in intentsToTry) {
        if (intent.resolveActivity(context.packageManager) != null) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
    }
    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
}

private fun launchVoiceInputSettings(context: Context) {
    val intentsToTry = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent("android.settings.VOICE_INPUT_SETTINGS"),
        Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
        Intent("com.oneplus.settings.DEFAULT_APP_SETTINGS"),
        Intent("com.oplus.settings.DEFAULT_APP_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS)
    )

    for (intent in intentsToTry) {
        if (intent.resolveActivity(context.packageManager) != null) {
            val launched = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
    }
    runCatching {
        val fallback = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }
}

private fun launchBatterySettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        runCatching {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

private fun launchAppPermissionSettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

@Composable
fun AssistantScreen(
    orchestrator: AiOrchestrator,
    speechRecognizer: FridaySpeechRecognizer,
    ttsEngine: FridayTtsEngine,
    initialMessages: List<AiMessage> = emptyList(),
    autoStartLiveChat: Boolean = false,
    onMessagesChanged: (List<AiMessage>) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showVision by remember { mutableStateOf(false) }
    var showLiveChat by remember(autoStartLiveChat) { mutableStateOf(autoStartLiveChat) }
    var showPowerKeySetupDialog by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ -> }

    val messages = remember(initialMessages) {
        mutableStateListOf(
            *if (initialMessages.isNotEmpty()) {
                initialMessages.toTypedArray()
            } else {
                arrayOf(
                    AiMessage(
                        role = "assistant",
                        content = "FRIDAY online. What do you need?"
                    )
                )
            }
        )
    }

    var input by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }

    val isListening by speechRecognizer.isListening.collectAsState()
    val partialResults by speechRecognizer.partialResults.collectAsState()
    val rmsDb by speechRecognizer.rmsDb.collectAsState()
    val isSpeaking by ttsEngine.isSpeaking.collectAsState()

    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            showLiveChat = true
        } else {
            messages.add(AiMessage(role = "assistant", content = "Microphone permission required for Live Voice Chat."))
        }
    }

    LaunchedEffect(Unit) {
        onMessagesChanged(messages.toList())
    }

    LaunchedEffect(messages.size, isThinking) {
        onMessagesChanged(messages.toList())
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val orbState = when {
        isSpeaking -> OrbState.SPEAKING
        isThinking -> OrbState.THINKING
        isListening -> OrbState.LISTENING
        else -> OrbState.IDLE
    }

    if (showLiveChat) {
        LiveVoiceChatScreen(
            orchestrator = orchestrator,
            speechRecognizer = speechRecognizer,
            ttsEngine = ttsEngine,
            messages = messages,
            onClose = {
                speechRecognizer.stopListening()
                ttsEngine.stop()
                showLiveChat = false
            },
            modifier = modifier
        )
    } else if (showVision) {
        VisionScreen(
            orchestrator = orchestrator,
            onBack = { showVision = false },
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .fridayGlassBackdrop()
                .navigationBarsPadding()
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FridayOrb(
                        state = orbState,
                        audioLevel = rmsDb,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FRIDAY",
                            color = FridayText,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(FridayCyan)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Online • AI Assistant",
                                color = FridayCyan,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    TextButton(onClick = { showPowerKeySetupDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Setup",
                            tint = FridayCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Setup", color = FridayCyan)
                    }

                    TextButton(onClick = onOpenHistory) {
                        Text(text = "History", color = FridayCyan)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Your personal assistant across health, tasks, and notes",
                    color = FridayMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Conversation
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)
            ) {
                items(messages) { message ->
                    MessageBubble(message = message)
                }

                if (isListening && partialResults.isNotBlank()) {
                    item {
                        Text(
                            text = "Listening: $partialResults...",
                            color = FridayMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                }
            }

            // Message input & Controls
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(28.dp),
                color = FridayCard,
                border = BorderStroke(1.dp, FridayBorder),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Live Voice Chat Button
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                showLiveChat = true
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayRoyalBlue,
                            contentColor = FridayPureWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Live", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Vision / Camera Button
                    Button(
                        onClick = { showVision = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayCardLight,
                            contentColor = FridayCyan
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "Vision",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(text = "Ask FRIDAY...", color = FridayPlaceholder) },
                        enabled = !isThinking && !isListening,
                        maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = FridayCardLight,
                            unfocusedContainerColor = FridayCardLight,
                            disabledContainerColor = FridayCardLight,
                            focusedTextColor = FridayText,
                            unfocusedTextColor = FridayText,
                            disabledTextColor = FridayMuted,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = FridayCyan
                        )
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Send Button
                    Button(
                        onClick = {
                            val message = input.trim()
                            if (message.isEmpty()) return@Button

                            ttsEngine.stop()
                            messages.add(AiMessage(role = "user", content = message))
                            input = ""
                            isThinking = true

                            val assistantIndex = messages.size
                            messages.add(AiMessage(role = "assistant", content = "▋"))

                            scope.launch {
                                try {
                                    val response = orchestrator.sendMessage(
                                        message = message,
                                        section = "global",
                                        onPartialResponse = { partial ->
                                            if (partial.isNotBlank()) {
                                                messages[assistantIndex] = AiMessage(
                                                    role = "assistant",
                                                    content = partial
                                                )
                                            }
                                        }
                                    )
                                    messages[assistantIndex] = AiMessage(
                                        role = "assistant",
                                        content = response
                                    )
                                    ttsEngine.speak(response)
                                } catch (_: Exception) {
                                    messages[assistantIndex] = AiMessage(
                                        role = "assistant",
                                        content = "I couldn't complete that request."
                                    )
                                } finally {
                                    isThinking = false
                                }
                            }
                        },
                        enabled = input.isNotBlank() && !isThinking && !isListening,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayRoyalBlue,
                            contentColor = FridayPureWhite,
                            disabledContainerColor = FridayCardLight,
                            disabledContentColor = FridayMuted
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Send",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = "FRIDAY can make mistakes. Verify important information.",
                    color = FridayMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                }
            }
        }
    }

    if (showPowerKeySetupDialog) {
        val isRoleHeld = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
            } else {
                true
            }
        }

        AlertDialog(
            onDismissRequest = { showPowerKeySetupDialog = false },
            shape = RoundedCornerShape(26.dp),
            title = {
                Text("Power Button Assistant Setup", color = FridayText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "To trigger Live FRIDAY when long-pressing your Power Button, complete these steps:",
                        color = FridayText,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = FridayCardLight)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isRoleHeld) "✓ Default Assistant: Active" else "Default Assistant: Not Set",
                                color = if (isRoleHeld) FridayGreen else FridayOrange,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Step 1: Set FRIDAY as your Default Digital Assistant in Android settings.",
                                color = FridayText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = FridayCardLight)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Device Checklist:",
                                color = FridayCyan,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "• Step 1: Set FRIDAY as Default Assistant\n• Step 2: Set FRIDAY Battery to 'Unrestricted'\n• Step 3: Allow Microphone permission\n• Step 4: Set Power Button Gesture to 'Voice Assistant'",
                                color = FridayText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { launchVoiceInputSettings(context) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = FridayRoyalBlue, contentColor = FridayPureWhite),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("1. Set Default Assistant", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = { launchBatterySettings(context) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FridayBorderBright),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("2. Battery → Unrestricted", color = FridayCyan)
                    }

                    OutlinedButton(
                        onClick = { launchAppPermissionSettings(context) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FridayBorderBright),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("3. App Permissions → Microphone", color = FridayCyan)
                    }

                    OutlinedButton(
                        onClick = { launchPowerButtonGestureSettings(context) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FridayBorderBright),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("4. Open Gesture Settings", color = FridayCyan)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPowerKeySetupDialog = false }) {
                    Text("Close", color = FridayMuted)
                }
            },
            containerColor = FridayCard
        )
    }
}

@Composable
private fun LiveVoiceChatScreen(
    orchestrator: AiOrchestrator,
    speechRecognizer: FridaySpeechRecognizer,
    ttsEngine: FridayTtsEngine,
    messages: SnapshotStateList<AiMessage>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var isThinking by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var currentAiResponse by remember { mutableStateOf("") }
    var currentUserText by remember { mutableStateOf("") }

    val isListening by speechRecognizer.isListening.collectAsState()
    val partialResults by speechRecognizer.partialResults.collectAsState()
    val rmsDb by speechRecognizer.rmsDb.collectAsState()
    val isSpeaking by ttsEngine.isSpeaking.collectAsState()

    var wasSpeaking by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(isListening, isSpeaking, isThinking, partialResults) {
        lastInteractionTime = System.currentTimeMillis()
        while (true) {
            delay(1000)
            val elapsedSec = (System.currentTimeMillis() - lastInteractionTime) / 1000
            if (elapsedSec >= 30 && !isSpeaking && !isThinking) {
                speechRecognizer.stopListening()
                ttsEngine.stop()
                onClose()
                break
            }
        }
    }

    fun processTurn(userQuery: String) {
        if (userQuery.isBlank()) return
        currentUserText = userQuery
        currentAiResponse = ""
        isThinking = true

        messages.add(AiMessage(role = "user", content = userQuery))
        val assistantIndex = messages.size
        messages.add(AiMessage(role = "assistant", content = "▋"))

        scope.launch {
            try {
                val response = orchestrator.sendMessage(
                    message = userQuery,
                    section = "live_voice_chat",
                    onPartialResponse = { partial ->
                        if (partial.isNotBlank()) {
                            currentAiResponse = partial
                            messages[assistantIndex] = AiMessage(
                                role = "assistant",
                                content = partial
                            )
                        }
                    }
                )
                currentAiResponse = response
                messages[assistantIndex] = AiMessage(
                    role = "assistant",
                    content = response
                )
                ttsEngine.speak(response)
            } catch (_: Exception) {
                messages[assistantIndex] = AiMessage(
                    role = "assistant",
                    content = "I couldn't process that request."
                )
            } finally {
                isThinking = false
            }
        }
    }

    fun startListeningTurn() {
        if (isMuted || isThinking || isSpeaking) return
        speechRecognizer.startListening(
            onResult = { finalResult ->
                if (finalResult.isNotBlank()) {
                    processTurn(finalResult)
                } else if (!isMuted && !isThinking) {
                    scope.launch {
                        delay(200)
                        startListeningTurn()
                    }
                }
            },
            onError = { _ ->
                if (!isMuted && !isThinking && !isSpeaking) {
                    scope.launch {
                        delay(500)
                        startListeningTurn()
                    }
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        startListeningTurn()
    }

    LaunchedEffect(isSpeaking) {
        if (wasSpeaking && !isSpeaking && !isMuted && !isThinking) {
            delay(400)
            startListeningTurn()
        }
        wasSpeaking = isSpeaking
    }

    val orbState = when {
        isSpeaking -> OrbState.SPEAKING
        isThinking -> OrbState.THINKING
        isListening -> OrbState.LISTENING
        else -> OrbState.IDLE
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FridayDeepNavy,
                        Color(0xFF102A63),
                        FridayDeepNavy
                    )
                )
            )
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) FridayIce else FridaySky)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isMuted) "Live chat paused" else "FRIDAY Live",
                    color = FridayPureWhite,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = onClose,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1A3A7A),
                    contentColor = FridayPureWhite
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("End Chat", fontSize = 13.sp)
            }
        }

        // Center Orb & Status
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            FridayOrb(
                state = orbState,
                audioLevel = rmsDb,
                modifier = Modifier.size(188.dp)
            )

            val statusText = when {
                isMuted -> "Muted. Tap mic to resume."
                isSpeaking -> "FRIDAY is speaking..."
                isThinking -> "FRIDAY is thinking..."
                isListening && partialResults.isNotBlank() -> partialResults
                isListening -> "Listening... speak now"
                else -> "Ready for voice chat"
            }

            Text(
                text = statusText,
                color = FridaySky,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }

        // Live Transcript Surface
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp, max = 160.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF132D63),
            border = BorderStroke(1.dp, FridaySky.copy(alpha = 0.28f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentUserText.isNotBlank()) {
                    Text(
                        text = "You: $currentUserText",
                        color = FridayIce,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (currentAiResponse.isNotBlank()) {
                    Text(
                        text = "FRIDAY: $currentAiResponse",
                        color = FridayPureWhite,
                        style = MaterialTheme.typography.bodyLarge
                    )
                } else if (currentUserText.isBlank() && !isListening) {
                    Text(
                        text = "Speak naturally with FRIDAY in real time.",
                        color = FridayFrost.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mute / Resume Button
            Button(
                onClick = {
                    isMuted = !isMuted
                    if (isMuted) {
                        speechRecognizer.stopListening()
                        ttsEngine.stop()
                    } else {
                        startListeningTurn()
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMuted) FridayCardLight else FridayRoyalBlue,
                    contentColor = FridayPureWhite
                ),
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    modifier = Modifier.size(26.dp)
                )
            }

            // Stop Speaking Button
            Button(
                onClick = {
                    ttsEngine.stop()
                    if (!isMuted) {
                        startListeningTurn()
                    }
                },
                enabled = isSpeaking || isThinking,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FridayCardLight,
                    contentColor = FridayPureWhite,
                    disabledContainerColor = FridayCard,
                    disabledContentColor = FridayMuted
                ),
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Stop speaking",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(message: AiMessage) {
    val isUser = message.role == "user"
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val bubbleShape = RoundedCornerShape(
        topStart = 22.dp,
        topEnd = 22.dp,
        bottomStart = if (isUser) 22.dp else 6.dp,
        bottomEnd = if (isUser) 6.dp else 22.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.86f else 0.92f)
                .clip(bubbleShape)
                .background(if (isUser) FridayRoyalBlue else FridayCard)
                .border(
                    1.dp,
                    if (isUser) FridayRoyalBlue else FridayBorder,
                    bubbleShape
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = if (isUser) "You" else "FRIDAY",
                color = if (isUser) FridayFrost else FridayCyan,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = message.content,
                color = if (isUser) FridayPureWhite else FridayText,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = timeFormat.format(Date(message.createdAt)),
                color = if (isUser) FridayFrost.copy(alpha = 0.8f) else FridayMuted,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
