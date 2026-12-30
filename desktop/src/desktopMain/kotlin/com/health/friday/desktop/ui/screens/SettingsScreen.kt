package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.sync.cloud.DesktopDriveConnectOutcome
import com.health.friday.desktop.sync.cloud.DesktopDriveSyncResult
import com.health.friday.desktop.sync.cloud.DesktopSyncState
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.desktop.theme.FridayBluePalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun formatRelativeTime(ms: Long): String {
    if (ms <= 0L) return "Never"
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        else -> "${diff / 3_600_000}h ago"
    }
}

private enum class DesktopKeySetupMode { CHECKING, RESTORE, CREATE }

private fun chooseOAuthJsonFile(): File? {
    val dialog = java.awt.FileDialog(
        null as java.awt.Frame?,
        "Select Google Desktop OAuth JSON",
        java.awt.FileDialog.LOAD
    ).apply {
        file = "*.json"
        isVisible = true
    }
    return dialog.file?.let { File(dialog.directory, it) }
}

@Composable
fun DesktopSettingsScreen(
    apiKey: String,
    personaStyle: String,
    selectedLocalModel: String = "llama3.2:1b",
    isDriveConnected: Boolean = false,
    hasDriveAuthorization: Boolean = false,
    hasSavedDriveClientConfig: Boolean = false,
    pendingOutboxCount: Int = 0,
    lastSyncMs: Long = 0L,
    driveSyncStatus: DesktopSyncStatus = DesktopSyncStatus(),
    onUpdateSettings: (String, String, String) -> Unit,
    onDriveConnect: suspend (File?) -> DesktopDriveConnectOutcome = { error("Drive connection is not wired.") },
    onCheckRemoteBackup: suspend () -> Boolean = { false },
    onDriveCreateKeyAndSync: suspend (CharArray) -> DesktopDriveSyncResult = { error("Drive key setup is not wired.") },
    onDriveRestoreAndSync: suspend (CharArray) -> DesktopDriveSyncResult = { error("Drive key restore is not wired.") },
    onDriveDisconnect: () -> String = { error("Drive disconnect is not wired.") },
    onDriveResetKey: suspend () -> String = { error("Drive key reset is not wired.") },
    onDriveSync: suspend () -> DesktopDriveSyncResult = { error("Drive sync is not wired.") }
) {
    var keyInput by remember { mutableStateOf(apiKey) }
    var selectedPersona by remember { mutableStateOf(personaStyle) }
    var localModelName by remember { mutableStateOf(selectedLocalModel) }
    var localLlmEnabled by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()
    var actionRunning by remember { mutableStateOf(false) }
    var actionStatus by remember { mutableStateOf<String?>(null) }
    var keySetupMode by remember { mutableStateOf(DesktopKeySetupMode.CHECKING) }
    var passphraseInput by remember { mutableStateOf("") }
    var confirmPassphraseInput by remember { mutableStateOf("") }

    val isSyncing = actionRunning || driveSyncStatus.state == DesktopSyncState.SYNCING
    val effectiveLastSyncMs = driveSyncStatus.lastSyncMs.takeIf { it > 0L } ?: lastSyncMs
    val connectedEmail = driveSyncStatus.accountEmail?.takeIf { it.isNotBlank() }

    LaunchedEffect(hasDriveAuthorization, isDriveConnected, connectedEmail) {
        if (hasDriveAuthorization && !isDriveConnected) {
            keySetupMode = DesktopKeySetupMode.CHECKING
            val hasBackup = runCatching { onCheckRemoteBackup() }.getOrDefault(true)
            keySetupMode = if (hasBackup) DesktopKeySetupMode.RESTORE else DesktopKeySetupMode.CREATE
        }
    }

    fun launchConnect(forcePickJson: Boolean) {
        actionRunning = true
        actionStatus = null
        scope.launch {
            try {
                val chosenFile = if (forcePickJson || !hasSavedDriveClientConfig) {
                    withContext(Dispatchers.IO) { chooseOAuthJsonFile() }
                } else {
                    null
                }
                if ((forcePickJson || !hasSavedDriveClientConfig) && chosenFile == null) {
                    return@launch
                }
                val outcome = onDriveConnect(chosenFile)
                passphraseInput = ""
                confirmPassphraseInput = ""
                if (outcome.needsKeySetup) {
                    keySetupMode = if (outcome.hasRemoteBackup) {
                        DesktopKeySetupMode.RESTORE
                    } else {
                        DesktopKeySetupMode.CREATE
                    }
                    actionStatus = if (outcome.hasRemoteBackup) {
                        "Backup found on Google Drive. Enter your recovery passphrase to sync."
                    } else {
                        "Google account connected. Create an 8+ character recovery passphrase to start syncing."
                    }
                } else {
                    val res = outcome.syncResult
                    actionStatus = if (res != null) {
                        "Synced (${res.appliedOperations} remote applied, ${res.uploadedOperations} uploaded)"
                    } else {
                        "Connected & synced."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                actionStatus = e.message ?: "Google Drive connection failed."
            } finally {
                actionRunning = false
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = FridayBluePalette.PureWhite,
        unfocusedTextColor = FridayBluePalette.PureWhite,
        focusedBorderColor = FridayBluePalette.SkyBlue,
        unfocusedBorderColor = FridayBluePalette.EdgeSoft,
        focusedContainerColor = FridayBluePalette.BgElevated1,
        unfocusedContainerColor = FridayBluePalette.BgElevated1
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Google Drive Sync",
                                color = FridayBluePalette.PureWhite,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            Text(
                                when {
                                    isDriveConnected && connectedEmail != null -> "Signed in as $connectedEmail"
                                    hasDriveAuthorization && connectedEmail != null -> "Signed in as $connectedEmail"
                                    hasDriveAuthorization -> "Google Account connected"
                                    else -> "Keep phone & desktop data synced automatically through your private encrypted Drive vault."
                                },
                                color = FridayBluePalette.MutedBlue,
                                fontSize = 12.sp
                            )
                        }

                        if (isDriveConnected) {
                            Surface(
                                color = FridayBluePalette.RoyalBlue,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    "Active",
                                    color = FridayBluePalette.PureWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (isSyncing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = FridayBluePalette.SkyBlue
                            )
                            Text(
                                driveSyncStatus.progressMessage ?: "Syncing with Google Drive...",
                                color = FridayBluePalette.CloudWhiteBlue,
                                fontSize = 13.sp
                            )
                        }
                    } else if (!hasDriveAuthorization || driveSyncStatus.state == DesktopSyncState.AUTH_REQUIRED) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { launchConnect(forcePickJson = false) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FridayBluePalette.RoyalBlue,
                                    contentColor = FridayBluePalette.PureWhite
                                )
                            ) {
                                Text(if (hasSavedDriveClientConfig) "Connect with Google" else "Select OAuth JSON & Connect")
                            }
                            if (hasSavedDriveClientConfig) {
                                TextButton(onClick = { launchConnect(forcePickJson = true) }) {
                                    Text("Use different OAuth JSON", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                }
                            }
                        }
                    } else if (!isDriveConnected) {
                        when (keySetupMode) {
                            DesktopKeySetupMode.CHECKING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = FridayBluePalette.SkyBlue
                                    )
                                    Text(
                                        "Checking Google Drive for your FRIDAY backup...",
                                        color = FridayBluePalette.CloudWhiteBlue,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            DesktopKeySetupMode.RESTORE -> {
                                Text(
                                    "Restore FRIDAY Backup",
                                    color = FridayBluePalette.PureWhite,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Enter your 8+ character recovery passphrase (the same one used on your phone) to unlock and sync your data.",
                                    color = FridayBluePalette.MutedBlue,
                                    fontSize = 12.sp
                                )
                                OutlinedTextField(
                                    value = passphraseInput,
                                    onValueChange = { passphraseInput = it },
                                    label = { Text("Recovery passphrase") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = fieldColors
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        enabled = passphraseInput.length >= 8,
                                        shape = RoundedCornerShape(50),
                                        onClick = {
                                            val phrase = passphraseInput.toCharArray()
                                            actionRunning = true
                                            actionStatus = null
                                            scope.launch {
                                                val result = runCatching { onDriveRestoreAndSync(phrase) }
                                                actionStatus = result.fold(
                                                    onSuccess = { res ->
                                                        "Backup unlocked & synced (${res.appliedOperations} updates loaded)."
                                                    },
                                                    onFailure = { err ->
                                                        err.message ?: "Could not unlock backup. Check your passphrase."
                                                    }
                                                )
                                                passphraseInput = ""
                                                confirmPassphraseInput = ""
                                                actionRunning = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FridayBluePalette.RoyalBlue,
                                            contentColor = FridayBluePalette.PureWhite
                                        )
                                    ) {
                                        Text("Unlock & Sync Data")
                                    }
                                    TextButton(onClick = { launchConnect(forcePickJson = false) }) {
                                        Text("Switch Account", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        passphraseInput = ""
                                        confirmPassphraseInput = ""
                                        keySetupMode = DesktopKeySetupMode.CREATE
                                    }) {
                                        Text("Create new key", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                    }
                                }
                            }

                            DesktopKeySetupMode.CREATE -> {
                                Text(
                                    "Set up Google Drive Sync",
                                    color = FridayBluePalette.PureWhite,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Create an 8+ character recovery passphrase to encrypt your FRIDAY data before uploading it to Drive.",
                                    color = FridayBluePalette.MutedBlue,
                                    fontSize = 12.sp
                                )
                                OutlinedTextField(
                                    value = passphraseInput,
                                    onValueChange = { passphraseInput = it },
                                    label = { Text("Create recovery passphrase (8+ chars)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = fieldColors
                                )
                                OutlinedTextField(
                                    value = confirmPassphraseInput,
                                    onValueChange = { confirmPassphraseInput = it },
                                    label = { Text("Confirm recovery passphrase") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = fieldColors
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        enabled = passphraseInput.length >= 8 && passphraseInput == confirmPassphraseInput,
                                        shape = RoundedCornerShape(50),
                                        onClick = {
                                            val phrase = passphraseInput.toCharArray()
                                            actionRunning = true
                                            actionStatus = null
                                            scope.launch {
                                                val result = runCatching { onDriveCreateKeyAndSync(phrase) }
                                                actionStatus = result.fold(
                                                    onSuccess = { res ->
                                                        "Encryption key created & synced (${res.uploadedOperations} uploaded, ${res.appliedOperations} downloaded)."
                                                    },
                                                    onFailure = { err ->
                                                        err.message ?: "Key setup failed."
                                                    }
                                                )
                                                passphraseInput = ""
                                                confirmPassphraseInput = ""
                                                actionRunning = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FridayBluePalette.RoyalBlue,
                                            contentColor = FridayBluePalette.PureWhite
                                        )
                                    ) {
                                        Text("Encrypt & Sync")
                                    }
                                    TextButton(onClick = { launchConnect(forcePickJson = false) }) {
                                        Text("Switch Account", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        passphraseInput = ""
                                        confirmPassphraseInput = ""
                                        keySetupMode = DesktopKeySetupMode.RESTORE
                                    }) {
                                        Text("Restore existing backup", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "Last sync: ${formatRelativeTime(effectiveLastSyncMs)}" +
                                if (pendingOutboxCount > 0) " • $pendingOutboxCount pending upload(s)" else " • All changes synced",
                            color = FridayBluePalette.CloudWhiteBlue,
                            fontSize = 12.sp
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    actionRunning = true
                                    actionStatus = null
                                    scope.launch {
                                        val result = runCatching { onDriveSync() }
                                        actionStatus = result.fold(
                                            onSuccess = { res ->
                                                if (res.uploadedOperations == 0 && res.appliedOperations == 0) {
                                                    "Everything is up to date."
                                                } else {
                                                    "Synced: ${res.uploadedOperations} uploaded, ${res.appliedOperations} applied from Drive."
                                                }
                                            },
                                            onFailure = { err ->
                                                "Sync failed: ${err.message ?: err.javaClass.simpleName}"
                                            }
                                        )
                                        actionRunning = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FridayBluePalette.RoyalBlue,
                                    contentColor = FridayBluePalette.PureWhite
                                )
                            ) {
                                Text("Sync Now")
                            }

                            OutlinedButton(
                                onClick = { launchConnect(forcePickJson = false) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FridayBluePalette.CloudWhiteBlue)
                            ) {
                                Text("Switch Account")
                            }

                            OutlinedButton(
                                onClick = {
                                    actionRunning = true
                                    scope.launch {
                                        actionStatus = runCatching {
                                            withContext(Dispatchers.IO) { onDriveDisconnect() }
                                        }.fold(
                                            onSuccess = { it },
                                            onFailure = { "Disconnect failed: ${it.message ?: it}" }
                                        )
                                        actionRunning = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FridayBluePalette.CloudWhiteBlue)
                            ) {
                                Text("Disconnect")
                            }

                            OutlinedButton(
                                onClick = {
                                    actionRunning = true
                                    scope.launch {
                                        actionStatus = runCatching {
                                            withContext(Dispatchers.IO) { onDriveResetKey() }
                                        }.fold(
                                            onSuccess = {
                                                keySetupMode = DesktopKeySetupMode.CHECKING
                                                it
                                            },
                                            onFailure = { "Key reset failed: ${it.message ?: it}" }
                                        )
                                        actionRunning = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FridayBluePalette.FrostBlue)
                            ) {
                                Text("Reset Key")
                            }
                        }
                    }

                    val feedbackMessage = when {
                        isSyncing -> null
                        driveSyncStatus.state == DesktopSyncState.FAILED && !driveSyncStatus.errorMessage.isNullOrBlank() ->
                            driveSyncStatus.errorMessage
                        else -> actionStatus
                    }
                    if (!feedbackMessage.isNullOrBlank()) {
                        val isError = driveSyncStatus.state == DesktopSyncState.FAILED ||
                            feedbackMessage.contains("failed", ignoreCase = true) ||
                            feedbackMessage.contains("incorrect", ignoreCase = true) ||
                            feedbackMessage.contains("passphrase", ignoreCase = true) && !feedbackMessage.contains("Enter your", ignoreCase = true) && !feedbackMessage.contains("Create an", ignoreCase = true)
                        Text(
                            feedbackMessage,
                            color = if (isError) FridayBluePalette.CloudWhiteBlue else FridayBluePalette.MutedBlue,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("AI Engine Configuration", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Run Local PC AI Model (Ollama)", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text("Runs offline on PC GPU/CPU at http://localhost:11434.", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                        }
                        Switch(
                            checked = localLlmEnabled,
                            onCheckedChange = { localLlmEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FridayBluePalette.PureWhite,
                                checkedTrackColor = FridayBluePalette.RoyalBlue,
                                uncheckedThumbColor = FridayBluePalette.IceBlue,
                                uncheckedTrackColor = FridayBluePalette.BgElevated1
                            )
                        )
                    }

                    if (localLlmEnabled) {
                        Text("Active Local PC AI Model", color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("llama3.2:1b", "gemma:2b", "qwen2.5:1.5b").forEach { m ->
                                val isSel = m == localModelName
                                Button(
                                    onClick = { localModelName = m },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated1,
                                        contentColor = FridayBluePalette.PureWhite
                                    )
                                ) {
                                    Text(m, fontSize = 11.sp)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = localModelName,
                            onValueChange = { localModelName = it },
                            label = { Text("Local Model Identifier") },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                    }

                    HorizontalDivider(color = FridayBluePalette.EdgeDim)

                    Text("Gemini API Key (Cloud Fallback)", color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp)
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        placeholder = { Text("Paste your Gemini API key", color = FridayBluePalette.PlaceholderBlue) },
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text("Assistant Persona Style", color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("F.R.I.D.A.Y. (Iron Man)", "Casual Friend", "Strict Productivity Coach").forEach { p ->
                            val isSel = p == selectedPersona
                            Button(
                                onClick = { selectedPersona = p },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSel) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated1,
                                    contentColor = FridayBluePalette.PureWhite
                                )
                            ) {
                                Text(p, fontSize = 11.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = { onUpdateSettings(keyInput, selectedPersona, localModelName) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayBluePalette.RoyalBlue,
                            contentColor = FridayBluePalette.PureWhite
                        )
                    ) {
                        Text("Save Configuration")
                    }
                }
            }
        }

        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Scheduled Alarms & Cross-Device Sync", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text("Data is synced across devices via your encrypted Google Drive Vault.", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                }
            }
        }
    }
}
