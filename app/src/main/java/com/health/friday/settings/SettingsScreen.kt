package com.health.friday.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.agentic.SystemController
import com.health.friday.ai.LocalLlmClient
import com.health.friday.alarms.AlarmRepository
import com.health.friday.bridge.NotificationIntelligenceStore
import com.health.friday.os.bridge.FridayAccessibilityService
import com.health.friday.proactive.ProactiveDao
import com.health.friday.protocols.ProtocolEngine
import com.health.friday.sovereign.SovereignMeshCoordinator
import com.health.friday.spotify.SpotifyAuth
import com.health.friday.ui.components.ScreenHeader
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import com.health.friday.ui.theme.FridayBackground
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayGreen
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayOrange
import com.health.friday.ui.theme.FridayPlaceholder
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.app.TimePickerDialog
import android.content.Intent
import com.health.friday.proactive.ProactiveSleepGuardWorker
import com.health.friday.sync.cloud.DriveSyncState
import com.health.friday.sync.cloud.DriveSyncStatusRepository
import com.health.friday.sync.drive.DriveConnectionActivity
import com.health.friday.ui.components.DriveSyncStatusChip
import java.text.SimpleDateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: SettingsRepository,
    alarmRepository: AlarmRepository,
    systemController: SystemController,
    modifier: Modifier = Modifier,
    proactiveDao: ProactiveDao? = null,
    protocolEngine: ProtocolEngine? = null,
    driveSyncStatusRepository: DriveSyncStatusRepository? = null,
    sovereignMeshCoordinator: SovereignMeshCoordinator? = null,
    spotifyAuth: SpotifyAuth? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var savedKey by remember { mutableStateOf(settings.getApiKey()) }
    var savedModel by remember { mutableStateOf(settings.getModel()) }
    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf(settings.getModel()) }
    var localLlmEnabled by remember { mutableStateOf(settings.isLocalLlmEnabled()) }

    var isImportingModel by remember { mutableStateOf(false) }
    var modelImportStatus by remember { mutableStateOf<String?>(null) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
    var modelFileRefreshTrigger by remember { mutableStateOf(0) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                isImportingModel = true
                modelImportStatus = "Importing model..."
                val importedFile = LocalLlmClient.importModelUri(context, uri)
                isImportingModel = false
                if (importedFile != null) {
                    modelImportStatus = "Imported ${importedFile.name} successfully!"
                    modelFileRefreshTrigger++
                } else {
                    modelImportStatus = "Failed to import model file."
                }
            }
        }
    }

    val modelFile = remember(localLlmEnabled, modelFileRefreshTrigger) { LocalLlmClient.getModelFile(context) }

    LaunchedEffect(localLlmEnabled, modelFile) {
        if (localLlmEnabled && modelFile == null && !settings.hasPromptedForLocalModel()) {
            settings.savePromptedForLocalModel(true)
            showModelPickerDialog = true
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .fridayGlassBackdrop(),
        contentPadding = PaddingValues(
            start = 18.dp,
            top = 18.dp,
            end = 18.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "Settings",
                subtitle = "App configuration, sync & automation"
            )
        }

        // Appearance & Motion Card with 14 Navigation Style Presets
        item {
            var currentNavStyle by remember { mutableStateOf(settings.getNavStyle()) }

            val navigationStyles = listOf(
                "dock" to "Classic Dock",
                "island" to "Focus Island",
                "rail" to "Signal Rail",
                "pods" to "Soft Pods",
                "split" to "Split Deck",
                "minimal" to "Minimal",
                "lift" to "Active Lift",
                "text" to "Text Line",
                "spotlight" to "Spotlight",
                "orbit" to "Orbit Nodes",
                "cluster" to "Bubble Cluster",
                "tier" to "Two-Level Deck",
                "shelf" to "Status Shelf",
                "prism" to "Prism Bar"
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FridayCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Appearance & Motion",
                        color = FridayCyan,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Navigation style lab",
                            color = FridayText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Select a style to transform the navigation bar across the entire app.",
                            color = FridayMuted,
                            fontSize = 12.sp
                        )
                    }

                    val royalBlueColor = FridayRoyalBlue
                    val textColor = FridayText
                    val surfaceHighlightColor = com.health.friday.ui.theme.FridaySurfaceHighlight

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = navigationStyles,
                            key = { it.first }
                        ) { (styleId, styleName) ->
                            val isSelected = currentNavStyle == styleId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) surfaceHighlightColor else FridayCardLight)
                                    .border(1.dp, if (isSelected) royalBlueColor else FridayBorder, RoundedCornerShape(16.dp))
                                    .clickable {
                                        currentNavStyle = styleId
                                        settings.saveNavStyle(styleId)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = styleName,
                                    color = if (isSelected) royalBlueColor else textColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Encrypted Google Drive Sync Card
        item {
            val context = LocalContext.current
            val driveStatus = driveSyncStatusRepository?.status?.collectAsState()?.value

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = FridayCard
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Encrypted Google Drive Sync",
                            color = FridayCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (driveStatus != null) {
                            DriveSyncStatusChip(driveStatus)
                        }
                    }

                    Text(
                        text = "Back up the encrypted recovery key, restore it on another device, and run a manual encrypted sync.",
                        color = FridayMuted,
                        fontSize = 13.sp
                    )

                    if (driveStatus != null && !driveStatus.accountEmail.isNullOrBlank()) {
                        Text(
                            text = "Connected account: ${driveStatus.accountEmail}",
                            color = FridayGreen,
                            fontSize = 13.sp
                        )
                    }

                    if (driveStatus != null && !driveStatus.errorMessage.isNullOrBlank() &&
                        (driveStatus.state == DriveSyncState.FAILED || driveStatus.state == DriveSyncState.AUTH_REQUIRED)
                    ) {
                        Text(
                            text = driveStatus.errorMessage,
                            color = FridayOrange,
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    context,
                                    DriveConnectionActivity::class.java
                                )
                            )
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayRoyalBlue,
                            contentColor = FridayPureWhite
                        )
                    ) {
                        Text("Configure encrypted Drive sync")
                    }
                }
            }
        }

        // OS Bridges, Notifications & Sovereign LAN Mesh Card
        item {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            var canPostPromoted by remember {
                mutableStateOf(systemController.canPostPromotedNotifications())
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        canPostPromoted = systemController.canPostPromotedNotifications()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val isAccessibilityConnected = FridayAccessibilityService.isConnected()
            val isNotifConnected by NotificationIntelligenceStore.isListenerConnected.collectAsState()
            val capturedNotifs by NotificationIntelligenceStore.notifications.collectAsState()
            val isMeshScanning = sovereignMeshCoordinator?.discoveryManager?.isScanning?.collectAsState()?.value ?: false
            val discoveredNodes = sovereignMeshCoordinator?.discoveryManager?.discoveredNodes?.collectAsState()?.value.orEmpty()
            val trustedNodes = remember(sovereignMeshCoordinator, isMeshScanning) {
                sovereignMeshCoordinator?.trustedNodeStore?.all().orEmpty()
            }
            val connectedHomeHub = sovereignMeshCoordinator?.connectedHomeHubHost?.collectAsState()?.value

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FridayCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "OS Bridges, Notifications & LAN Mesh",
                        color = FridayCyan,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Phone Live Updates (Status Bar Pill)",
                                color = FridayText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (canPostPromoted) {
                                    "Active • Status bar pill & lockscreen"
                                } else {
                                    "Enable in Android Live Updates settings"
                                },
                                color = if (canPostPromoted) FridayGreen else FridayOrange,
                                fontSize = 12.sp
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    val msg = "Live timer and progress alert active on your phone status bar and lockscreen."
                                    FridayLiveUpdateManager.postAiFocusLiveUpdate(
                                        context = context,
                                        title = "FRIDAY Live Pill",
                                        subtitle = "15m Focus Timer",
                                        message = msg,
                                        targetEpochMs = System.currentTimeMillis() + 15 * 60 * 1000L,
                                        progress = 260,
                                        nudgeType = "live_preview",
                                        speakText = msg
                                    )
                                }
                            ) {
                                Text("Preview Live", color = FridayCyan)
                            }
                            TextButton(onClick = { systemController.openPromotedNotificationSettings() }) {
                                Text(
                                    text = if (canPostPromoted) "Manage" else "Enable",
                                    color = FridayCyan
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accessibility / Ghost Finger",
                                color = FridayText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isAccessibilityConnected) "Connected & active" else "Disabled in Android Accessibility",
                                color = if (isAccessibilityConnected) FridayGreen else FridayOrange,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(onClick = { systemController.openAccessibilitySettings() }) {
                            Text(
                                text = if (isAccessibilityConnected) "Manage" else "Enable",
                                color = FridayCyan
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notification Intelligence",
                                color = FridayText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isNotifConnected) {
                                    "Connected • ${capturedNotifs.size} captured"
                                } else {
                                    "Disabled in Notification Access"
                                },
                                color = if (isNotifConnected) FridayGreen else FridayOrange,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(onClick = { systemController.openNotificationListenerSettings() }) {
                            Text(
                                text = if (isNotifConnected) "Manage" else "Enable",
                                color = FridayCyan
                            )
                        }
                    }

                    if (capturedNotifs.isNotEmpty()) {
                        val latest = capturedNotifs.first()
                        Text(
                            text = "Latest: [${latest.appLabel}/${latest.category.name}] ${latest.title}",
                            color = FridayMuted,
                            fontSize = 12.sp
                        )
                    }

                    if (sovereignMeshCoordinator != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sovereign LAN Mesh",
                                    color = FridayText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Discovered: ${discoveredNodes.size} • Trusted: ${trustedNodes.size}" +
                                        (connectedHomeHub?.let { " • Home: $it" } ?: ""),
                                    color = if (discoveredNodes.isNotEmpty() || trustedNodes.isNotEmpty()) FridayGreen else FridayMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Button(
                                onClick = {
                                    if (isMeshScanning) {
                                        sovereignMeshCoordinator.stopDiscovery()
                                    } else {
                                        sovereignMeshCoordinator.startDiscovery()
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FridayRoyalBlue,
                                    contentColor = FridayPureWhite
                                )
                            ) {
                                Text(if (isMeshScanning) "Stop Scan" else "Scan LAN")
                            }
                        }
                    }
                }
            }
        }

        // Spotify Integration Card
        if (spotifyAuth != null) {
            item {
                val coroutineScope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current
                var isSpotifyConnected by remember(spotifyAuth) { mutableStateOf(spotifyAuth.isConnected()) }
                var spotifyProfile by remember(spotifyAuth) { mutableStateOf(spotifyAuth.getCachedProfile()) }
                var isVerifyingProfile by remember { mutableStateOf(false) }
                var spotifyStatusMsg by remember { mutableStateOf<String?>(null) }

                DisposableEffect(lifecycleOwner, spotifyAuth) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isSpotifyConnected = spotifyAuth.isConnected()
                            spotifyProfile = spotifyAuth.getCachedProfile() ?: spotifyProfile
                            val loginErr = spotifyAuth.consumeLastLoginError()
                            if (loginErr != null) {
                                spotifyStatusMsg = loginErr
                            } else if (isSpotifyConnected) {
                                spotifyStatusMsg = null
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(isSpotifyConnected) {
                    if (isSpotifyConnected) {
                        isVerifyingProfile = true
                        val fetched = spotifyAuth.fetchProfile()
                        if (fetched != null) {
                            spotifyProfile = fetched
                        }
                        isVerifyingProfile = false
                    } else {
                        spotifyProfile = null
                        isVerifyingProfile = false
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = FridayCard)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Spotify Integration",
                            color = FridayCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        val statusText = when {
                            !isSpotifyConnected -> "Not connected. Connect Spotify for direct track & playlist playback."
                            spotifyProfile != null -> {
                                val tier = if (spotifyProfile!!.isPremium) "Premium" else "Free (playback control requires Premium)"
                                "Connected as ${spotifyProfile!!.name} ($tier)"
                            }
                            isVerifyingProfile -> "Connected (loading Spotify profile...)"
                            else -> "Connected (profile unavailable — tap Refresh or check Spotify Dashboard Users & Access)"
                        }
                        Text(
                            text = statusText,
                            color = if (isSpotifyConnected) FridayGreen else FridayMuted,
                            fontSize = 13.sp
                        )

                        if (!spotifyStatusMsg.isNullOrBlank()) {
                            Text(
                                text = spotifyStatusMsg!!,
                                color = FridayOrange,
                                fontSize = 12.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isSpotifyConnected) {
                                Button(
                                    onClick = {
                                        val started = spotifyAuth.startLogin()
                                        if (!started) {
                                            spotifyStatusMsg = "Could not open Spotify login. Check browser & SpotifyConfig."
                                        } else {
                                            spotifyStatusMsg = null
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FridayRoyalBlue,
                                        contentColor = FridayPureWhite
                                    )
                                ) {
                                    Text("Connect Spotify")
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            isSpotifyConnected = spotifyAuth.isConnected()
                                            isVerifyingProfile = true
                                            val fetched = spotifyAuth.fetchProfile()
                                            if (fetched != null) {
                                                spotifyProfile = fetched
                                                spotifyStatusMsg = null
                                            } else {
                                                spotifyStatusMsg = "Could not load Spotify profile. Check internet or Spotify Dashboard Users & Access."
                                            }
                                            isVerifyingProfile = false
                                        }
                                    }
                                ) {
                                    Text("Refresh", color = FridayCyan)
                                }
                                TextButton(
                                    onClick = {
                                        spotifyAuth.disconnect()
                                        isSpotifyConnected = false
                                        spotifyProfile = null
                                        spotifyStatusMsg = "Disconnected from Spotify."
                                    }
                                ) {
                                    Text("Disconnect", color = FridayOrange)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Smart Morning Wake Guard Card
        item {
            val context = LocalContext.current
            var sleepGuardEnabled by remember { mutableStateOf(settings.isSleepGuardEnabled()) }
            var sleepGuardHour by remember { mutableStateOf(settings.getSleepGuardHour()) }
            var sleepGuardMinute by remember { mutableStateOf(settings.getSleepGuardMinute()) }
            val formattedTime = remember(sleepGuardHour, sleepGuardMinute) {
                LocalTime.of(sleepGuardHour, sleepGuardMinute)
                    .format(DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault()))
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FridayCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Smart Morning Wake Guard",
                                color = FridayCyan,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Target wake time: $formattedTime",
                                color = FridayText,
                                fontSize = 14.sp
                            )
                        }
                        Switch(
                            checked = sleepGuardEnabled,
                            onCheckedChange = { checked ->
                                settings.saveSleepGuardEnabled(checked)
                                sleepGuardEnabled = checked
                                ProactiveSleepGuardWorker.scheduleExactAlarm(context)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FridayPureWhite,
                                checkedTrackColor = FridayRoyalBlue,
                                uncheckedThumbColor = FridayMuted,
                                uncheckedTrackColor = FridayBackground
                            )
                        )
                    }

                    Text(
                        text = "Only rings if you have no alarm within 45 min, haven't logged waking up in Health Connect, have <40 steps, and aren't actively using your phone.",
                        color = FridayMuted,
                        fontSize = 12.sp
                    )

                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    settings.saveSleepGuardTime(h, m)
                                    sleepGuardHour = h
                                    sleepGuardMinute = m
                                    ProactiveSleepGuardWorker.scheduleExactAlarm(context)
                                },
                                sleepGuardHour,
                                sleepGuardMinute,
                                false
                            ).show()
                        },
                        enabled = sleepGuardEnabled
                    ) {
                        Text(
                            text = "Change target wake time ($formattedTime)",
                            color = if (sleepGuardEnabled) FridayCyan else FridayMuted
                        )
                    }
                }
            }
        }

        // Scheduled Alarms Card
        item {
            val alarms by alarmRepository.getAlarms().collectAsState(initial = emptyList())
            val coroutineScope = rememberCoroutineScope()
            val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FridayCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Scheduled Alarms (${alarms.size})",
                            color = FridayCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (alarms.isEmpty()) {
                        Text(
                            text = "No alarms configured. Ask FRIDAY to set an alarm for you anytime!",
                            color = FridayMuted,
                            fontSize = 13.sp
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            alarms.forEach { alarm ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alarm.title,
                                            color = FridayText,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${timeFormatter.format(Date(alarm.timeMillis))} • ${if (alarm.repeatDaily) "Repeats daily" else "One-time"}",
                                            color = FridayMuted,
                                            fontSize = 13.sp
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Switch(
                                            checked = alarm.enabled,
                                            onCheckedChange = { isChecked ->
                                                coroutineScope.launch {
                                                    if (isChecked) {
                                                        alarmRepository.enableAlarm(alarm)
                                                    } else {
                                                        alarmRepository.disableAlarm(alarm)
                                                    }
                                                }
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = FridayPureWhite,
                                                checkedTrackColor = FridayRoyalBlue,
                                                uncheckedThumbColor = FridayMuted,
                                                uncheckedTrackColor = FridayBackground
                                            )
                                        )

                                        TextButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    alarmRepository.deleteAlarm(alarm)
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = "Delete",
                                                color = FridayOrange,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Automation Protocols Card
        if (proactiveDao != null) {
            item {
                val protocols by proactiveDao.observeAllProtocols().collectAsState(initial = emptyList())
                val coroutineScope = rememberCoroutineScope()
                var protocolStatus by remember { mutableStateOf<String?>(null) }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = FridayCard)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Automation Protocols (${protocols.size})",
                                color = FridayCyan,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (protocols.isEmpty() && protocolEngine != null) {
                                TextButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            protocolEngine.seedDefaultsIfEmpty()
                                            protocolStatus = "Seeded default Late Night Lock Down protocol."
                                        }
                                    }
                                ) {
                                    Text("Add Default", color = FridayCyan, fontSize = 13.sp)
                                }
                            }
                        }

                        if (protocols.isEmpty()) {
                            Text(
                                text = "No automation rules yet. Tell FRIDAY things like: \"Create a protocol to turn on focus mode after 10 PM if screen time > 120 minutes.\"",
                                color = FridayMuted,
                                fontSize = 13.sp
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                protocols.forEach { protocol ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = protocol.title,
                                                    color = FridayText,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "IF ${ProtocolEngine.describeCondition(protocol.triggerConditionJson)} → ${protocol.actionTool} (${protocol.autonomyLevel})",
                                                    color = FridayMuted,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Switch(
                                                checked = protocol.isEnabled,
                                                onCheckedChange = { checked ->
                                                    coroutineScope.launch {
                                                        proactiveDao.updateProtocol(protocol.copy(isEnabled = checked))
                                                    }
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = FridayPureWhite,
                                                    checkedTrackColor = FridayRoyalBlue,
                                                    uncheckedThumbColor = FridayMuted,
                                                    uncheckedTrackColor = FridayBackground
                                                )
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (protocolEngine != null) {
                                                TextButton(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            val ok = protocolEngine.runProtocolById(protocol.id)
                                                            protocolStatus = if (ok) {
                                                                "Executed '${protocol.title}'."
                                                            } else {
                                                                "Failed to execute '${protocol.title}'."
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Text("Run now", color = FridayCyan, fontSize = 12.sp)
                                                }
                                            }
                                            TextButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        proactiveDao.deleteProtocol(protocol)
                                                    }
                                                }
                                            ) {
                                                Text("Delete", color = FridayOrange, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!protocolStatus.isNullOrBlank()) {
                            Text(
                                text = protocolStatus!!,
                                color = FridayGreen,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // AI Engine / Gemini Model Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, FridayBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FridayCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "AI Engine (Gemini & Local LLM)",
                        color = FridayCyan,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run AI offline (Local LLM)",
                                color = FridayText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Bypasses Gemini. No internet required.",
                                color = FridayMuted,
                                fontSize = 13.sp
                            )
                        }
                        Switch(
                            checked = localLlmEnabled,
                            onCheckedChange = { isChecked ->
                                settings.saveLocalLlmEnabled(isChecked)
                                localLlmEnabled = isChecked
                                if (isChecked && modelFile == null) {
                                    showModelPickerDialog = true
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FridayPureWhite,
                                checkedTrackColor = FridayRoyalBlue,
                                uncheckedThumbColor = FridayMuted,
                                uncheckedTrackColor = FridayBackground
                            )
                        )
                    }

                    if (localLlmEnabled) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = FridayBackground),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (modelFile != null) {
                                        Text(
                                            text = "Local Model Found:",
                                            color = FridayGreen,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${modelFile.name} (${modelFile.length() / (1024 * 1024)} MB)",
                                            color = FridayPureWhite,
                                            fontSize = 13.sp
                                        )
                                    } else {
                                        Text(
                                            text = "Model Missing! Recommended small model:",
                                            color = FridayOrange,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Qwen2.5-0.5B-Instruct.task (~300 MB)",
                                            color = FridayPureWhite,
                                            fontSize = 13.sp
                                        )
                                    }
                                    if (modelImportStatus != null) {
                                        Text(
                                            text = modelImportStatus!!,
                                            color = if (modelImportStatus!!.contains("successfully")) FridayGreen else FridayOrange,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                OutlinedButton(
                                    onClick = {
                                        modelPickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    enabled = !isImportingModel,
                                    border = BorderStroke(1.dp, FridayCyan),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (isImportingModel) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            color = FridayCyan,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = if (modelFile != null) "Change File" else "Select File",
                                            color = FridayCyan,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = if (savedKey.isEmpty()) {
                            "Cloud mode disabled. No Gemini key set."
                        } else {
                            "Gemini on. Key ending ${savedKey.takeLast(4)}. Model: $savedModel"
                        },
                        color = if (savedKey.isEmpty()) FridayOrange else FridayGreen,
                        fontSize = 14.sp
                    )

                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        label = { Text("Gemini API key") },
                        placeholder = { Text("Paste a new key", color = FridayPlaceholder) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FridayCyan,
                            unfocusedBorderColor = FridayBorder,
                            focusedTextColor = FridayText,
                            unfocusedTextColor = FridayText,
                            focusedContainerColor = FridayCardLight,
                            unfocusedContainerColor = FridayCardLight,
                            cursorColor = FridayCyan
                        )
                    )

                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        label = { Text("Model") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FridayCyan,
                            unfocusedBorderColor = FridayBorder,
                            focusedTextColor = FridayText,
                            unfocusedTextColor = FridayText,
                            focusedContainerColor = FridayCardLight,
                            unfocusedContainerColor = FridayCardLight,
                            cursorColor = FridayCyan
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (keyInput.isNotBlank()) {
                                    settings.saveApiKey(keyInput)
                                    savedKey = settings.getApiKey()
                                    keyInput = ""
                                }
                                settings.saveModel(modelInput)
                                savedModel = settings.getModel()
                                modelInput = savedModel
                            },
                            enabled = keyInput.isNotBlank() || modelInput.trim() != savedModel,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayRoyalBlue,
                                contentColor = FridayPureWhite
                            )
                        ) {
                            Text("Save")
                        }

                        if (savedKey.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    settings.saveApiKey("")
                                    savedKey = ""
                                }
                            ) {
                                Text(text = "Remove key", color = FridayMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModelPickerDialog) {
        AlertDialog(
            onDismissRequest = { showModelPickerDialog = false },
            title = {
                Text("Select Local LLM Model", color = FridayPureWhite, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        "FRIDAY On-Device AI requires a converted MediaPipe model file (.task or .bin, e.g. Qwen2.5-0.5B-Instruct.task).\n\nPlease select your downloaded model file to enable offline AI features.",
                        color = FridayText,
                        fontSize = 14.sp
                    )
                    if (isImportingModel) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(color = FridayCyan, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importing model file...", color = FridayCyan, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showModelPickerDialog = false
                        modelPickerLauncher.launch(arrayOf("*/*"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FridayCyan)
                ) {
                    Text("Select Model File", color = FridayBackground)
                }
            },
            dismissButton = {
                TextButton(onClick = { showModelPickerDialog = false }) {
                    Text("Later", color = FridayMuted)
                }
            },
            containerColor = FridayCard
        )
    }
}
