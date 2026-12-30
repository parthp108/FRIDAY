package com.health.friday.sync.drive

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.Scope
import com.health.friday.FridayApplication
import com.health.friday.sync.cloud.AndroidCloudSyncSecurity
import com.health.friday.sync.cloud.DriveSyncExecutionResult
import com.health.friday.sync.cloud.DriveSyncState
import com.health.friday.sync.cloud.DriveSyncWorker
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.theme.FRIDAYTheme
import com.health.friday.ui.theme.FridayBackground
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayGreen
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayOrange
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRed
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ─── Colors ──────────────────────────────────────────────────────────────────
private val BgDark       : Color @Composable get() = FridayBackground
private val Surface1     : Color @Composable get() = FridayCard
private val Surface2     : Color @Composable get() = FridayCardLight
private val AccentBlue   : Color @Composable get() = FridayRoyalBlue
private val AccentGreen  : Color @Composable get() = FridayGreen
private val AccentAmber  : Color @Composable get() = FridayOrange
private val AccentRed    : Color @Composable get() = FridayRed
private val TextPrimary  : Color @Composable get() = FridayText
private val TextSecond   : Color @Composable get() = FridayMuted
private val Divider      : Color @Composable get() = FridayBorder

// ─── Screen states ───────────────────────────────────────────────────────────
private sealed interface DriveScreen {
    object ConnectAccount : DriveScreen
    data class CreateKey(val email: String, val accessToken: String?) : DriveScreen
    data class RestoreKey(val email: String, val accessToken: String?) : DriveScreen
    data class Ready(val email: String, val lastSyncMs: Long) : DriveScreen
    data class AuthRequired(val email: String) : DriveScreen
    data class Error(val message: String, val returnTo: DriveScreen? = null) : DriveScreen
    data class Loading(val message: String) : DriveScreen
    object ConfirmDelete : DriveScreen
}

class DriveConnectionActivity : ComponentActivity() {

    private var pendingAccountCallback: ((email: String?, token: String?) -> Unit)? = null
    private var pendingSelectedEmail: String? = null

    private val accountPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val selectedEmail = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        } else {
            null
        }
        if (selectedEmail.isNullOrBlank()) {
            val cb = pendingAccountCallback
            pendingAccountCallback = null
            cb?.invoke(null, null)
            return@registerForActivityResult
        }
        authorizeAccountForDrive(selectedEmail)
    }

    private val authorizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val callback = pendingAccountCallback
        val selectedEmail = pendingSelectedEmail
        pendingAccountCallback = null
        pendingSelectedEmail = null

        if (result.resultCode != Activity.RESULT_OK) {
            callback?.invoke(null, null)
            return@registerForActivityResult
        }
        try {
            val authorization = Identity.getAuthorizationClient(this)
                .getAuthorizationResultFromIntent(result.data)
            val resolvedEmail = selectedEmail
                ?: authorization.toGoogleSignInAccount()?.email
                ?: AccountManager.get(this).getAccountsByType("com.google").firstOrNull()?.name
                ?: "Google Account Connected"
            callback?.invoke(resolvedEmail, authorization.accessToken)
        } catch (_: Exception) {
            callback?.invoke(null, null)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as FridayApplication).container

        val isDark = container.settingsRepository.isDarkModeEnabled()
        enableEdgeToEdge(
            statusBarStyle = if (isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            },
            navigationBarStyle = if (isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
        )

        setContent {
            FRIDAYTheme(darkTheme = isDark, dynamicColor = false) {
                val syncStatus by container.driveSyncStatusRepository.status.collectAsState()
                val hasMasterKey = container.cloudSyncSecurity.hasLocalMasterKey()

                val initial: DriveScreen = when {
                    syncStatus.state == DriveSyncState.AUTH_REQUIRED ->
                        DriveScreen.AuthRequired(email = syncStatus.accountEmail.orEmpty())
                    hasMasterKey ->
                        DriveScreen.Ready(
                            email = syncStatus.accountEmail.orEmpty(),
                            lastSyncMs = syncStatus.lastSyncTimeMs
                        )
                    else ->
                        DriveScreen.ConnectAccount
                }

                var screen by remember { mutableStateOf<DriveScreen>(initial) }
                var launchedInitialPicker by remember { mutableStateOf(false) }

                fun startAccountSelectionFlow() {
                    screen = DriveScreen.Loading("Opening Google Account Picker...")
                    chooseAndAuthorizeGoogleAccount { email, token ->
                        if (email == null || token == null) {
                            screen = if (container.cloudSyncSecurity.hasLocalMasterKey()) {
                                DriveScreen.Ready(
                                    syncStatus.accountEmail.orEmpty(),
                                    syncStatus.lastSyncTimeMs
                                )
                            } else {
                                DriveScreen.ConnectAccount
                            }
                            return@chooseAndAuthorizeGoogleAccount
                        }

                        val previousEmail = syncStatus.accountEmail.orEmpty()
                        screen = DriveScreen.Loading("Checking FRIDAY vault on $email...")
                        lifecycleScope.launch {
                            try {
                                if (previousEmail.isNotBlank() && !previousEmail.equals(email, ignoreCase = true)) {
                                    container.driveSyncEngine.clearDriveCache()
                                    container.driveSyncEngine.resetCursor()
                                }
                                val hasVault = container.driveSyncEngine.hasRemoteRecoveryEnvelope(token)
                                screen = if (container.cloudSyncSecurity.hasLocalMasterKey() &&
                                    previousEmail.equals(email, ignoreCase = true)
                                ) {
                                    val syncResult = withContext(Dispatchers.IO) {
                                        container.driveSyncEngine.performSyncWithAccessToken(
                                            this@DriveConnectionActivity,
                                            token,
                                            onProgress = { msg -> runOnUiThread { screen = DriveScreen.Loading(msg) } }
                                        )
                                    }
                                    when (syncResult) {
                                        is DriveSyncExecutionResult.Success -> {
                                            container.driveSyncStatusRepository.updateStatus(
                                                DriveSyncState.SUCCESS,
                                                accountEmail = email
                                            )
                                            DriveSyncWorker.schedulePeriodic(this@DriveConnectionActivity)
                                            DriveScreen.Ready(email, System.currentTimeMillis())
                                        }
                                        is DriveSyncExecutionResult.AuthRequired -> DriveScreen.AuthRequired(email)
                                        is DriveSyncExecutionResult.TransientFailure -> DriveScreen.Error(
                                            syncResult.cause.message ?: "Network error while syncing.",
                                            returnTo = DriveScreen.Ready(email, syncStatus.lastSyncTimeMs)
                                        )
                                        is DriveSyncExecutionResult.PermanentFailure -> DriveScreen.Error(
                                            syncResult.cause.message ?: "Sync failed.",
                                            returnTo = DriveScreen.Ready(email, syncStatus.lastSyncTimeMs)
                                        )
                                    }
                                } else if (hasVault) {
                                    DriveScreen.RestoreKey(email = email, accessToken = token)
                                } else {
                                    DriveScreen.CreateKey(email = email, accessToken = token)
                                }
                            } catch (e: Exception) {
                                Log.w("FridayDriveSync", "Vault check failed: ${e.message}", e)
                                screen = DriveScreen.Error(
                                    e.message ?: "Could not check Google Drive backup.",
                                    returnTo = DriveScreen.ConnectAccount
                                )
                            }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    if (initial is DriveScreen.ConnectAccount && !launchedInitialPicker) {
                        launchedInitialPicker = true
                        startAccountSelectionFlow()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .fridayGlassBackdrop()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { current ->
                        when (current) {
                            is DriveScreen.ConnectAccount ->
                                ConnectAccountScreen(
                                    onConnectClick = { startAccountSelectionFlow() },
                                    onBack = { finish() }
                                )

                            is DriveScreen.CreateKey ->
                                PassphraseScreen(
                                    accountEmail = current.email,
                                    title    = "Set up Google Drive Sync",
                                    subtitle = "Create an 8+ character recovery passphrase to encrypt your FRIDAY data before uploading to Google Drive.",
                                    cta      = "Encrypt & Sync to Google Drive",
                                    confirm  = true,
                                    switchLabel = "Already have a key? Restore from Drive",
                                    onSwitchMode = { screen = DriveScreen.RestoreKey(current.email, current.accessToken) },
                                    onChangeAccount = { startAccountSelectionFlow() },
                                    onBack   = { finish() },
                                    onSubmit = { passphrase ->
                                        val token = current.accessToken
                                        val finishSetupWithToken: (String, String) -> Unit = { resolvedEmail, resolvedToken ->
                                            screen = DriveScreen.Loading("Creating encryption key & backing up...")
                                            lifecycleScope.launch {
                                                try {
                                                    container.driveSyncStatusRepository.setAccountEmail(resolvedEmail)
                                                    withContext(Dispatchers.IO) {
                                                        container.driveSyncEngine.clearDriveCache()
                                                        container.driveSyncEngine.resetCursor()
                                                        container.driveSyncEngine.backUpRecoveryKey(resolvedToken, passphrase)
                                                    }
                                                    val syncResult = withContext(Dispatchers.IO) {
                                                        container.driveSyncEngine.performSyncWithAccessToken(
                                                            this@DriveConnectionActivity,
                                                            resolvedToken,
                                                            onProgress = { msg -> runOnUiThread { screen = DriveScreen.Loading(msg) } }
                                                        )
                                                    }
                                                    screen = when (syncResult) {
                                                        is DriveSyncExecutionResult.Success -> {
                                                            container.driveSyncStatusRepository.updateStatus(
                                                                state = DriveSyncState.SUCCESS,
                                                                accountEmail = resolvedEmail
                                                            )
                                                            DriveSyncWorker.schedulePeriodic(this@DriveConnectionActivity)
                                                            DriveScreen.Ready(resolvedEmail, System.currentTimeMillis())
                                                        }
                                                        is DriveSyncExecutionResult.AuthRequired -> {
                                                            DriveScreen.AuthRequired(resolvedEmail)
                                                        }
                                                        is DriveSyncExecutionResult.TransientFailure -> {
                                                            DriveScreen.Error(
                                                                "Key backed up, initial sync failed: ${syncResult.cause.message ?: "Network error"}",
                                                                returnTo = DriveScreen.Ready(resolvedEmail, 0L)
                                                            )
                                                        }
                                                        is DriveSyncExecutionResult.PermanentFailure -> {
                                                            DriveScreen.Error(
                                                                "Key backed up, initial sync failed: ${syncResult.cause.message ?: "Sync error"}",
                                                                returnTo = DriveScreen.Ready(resolvedEmail, 0L)
                                                            )
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    Log.w("FridayDriveSync", "CreateKey failed: ${e.message}", e)
                                                    screen = DriveScreen.Error(
                                                        e.message ?: "Key creation failed.",
                                                        returnTo = DriveScreen.CreateKey(resolvedEmail, null)
                                                    )
                                                } finally {
                                                    passphrase.fill('\u0000')
                                                }
                                            }
                                        }

                                        if (!token.isNullOrBlank()) {
                                            finishSetupWithToken(current.email, token)
                                        } else {
                                            screen = DriveScreen.Loading("Authorizing ${current.email}...")
                                            authorizeExistingOrPick(current.email) { resolvedEmail, resolvedToken ->
                                                if (resolvedEmail == null || resolvedToken == null) {
                                                    passphrase.fill('\u0000')
                                                    screen = DriveScreen.Error(
                                                        "Google Drive authorization was cancelled or failed.",
                                                        returnTo = DriveScreen.CreateKey(current.email, null)
                                                    )
                                                } else {
                                                    finishSetupWithToken(resolvedEmail, resolvedToken)
                                                }
                                            }
                                        }
                                    }
                                )

                            is DriveScreen.RestoreKey ->
                                PassphraseScreen(
                                    accountEmail = current.email,
                                    title    = "Restore FRIDAY Backup",
                                    subtitle = "Existing encrypted backup found! Enter your 8+ character recovery passphrase to unlock and sync your data.",
                                    cta      = "Unlock & Sync Data",
                                    confirm  = false,
                                    switchLabel = "Create a new encryption key instead",
                                    onSwitchMode = { screen = DriveScreen.CreateKey(current.email, current.accessToken) },
                                    onChangeAccount = { startAccountSelectionFlow() },
                                    onBack   = { finish() },
                                    onSubmit = { passphrase ->
                                        val token = current.accessToken
                                        val finishRestoreWithToken: (String, String) -> Unit = { resolvedEmail, resolvedToken ->
                                            screen = DriveScreen.Loading("Restoring key & downloading your data from Drive...")
                                            lifecycleScope.launch {
                                                try {
                                                    container.driveSyncStatusRepository.setAccountEmail(resolvedEmail)
                                                    withContext(Dispatchers.IO) {
                                                        container.driveSyncEngine.clearDriveCache()
                                                        container.driveSyncEngine.resetCursor()
                                                        container.driveSyncEngine.restoreRecoveryKey(resolvedToken, passphrase)
                                                    }
                                                    val syncResult = withContext(Dispatchers.IO) {
                                                        container.driveSyncEngine.performSyncWithAccessToken(
                                                            this@DriveConnectionActivity,
                                                            resolvedToken,
                                                            onProgress = { msg -> runOnUiThread { screen = DriveScreen.Loading(msg) } }
                                                        )
                                                    }
                                                    screen = when (syncResult) {
                                                        is DriveSyncExecutionResult.Success -> {
                                                            container.driveSyncStatusRepository.updateStatus(
                                                                state = DriveSyncState.SUCCESS,
                                                                accountEmail = resolvedEmail
                                                            )
                                                            DriveSyncWorker.schedulePeriodic(this@DriveConnectionActivity)
                                                            DriveScreen.Ready(resolvedEmail, System.currentTimeMillis())
                                                        }
                                                        is DriveSyncExecutionResult.AuthRequired -> {
                                                            DriveScreen.AuthRequired(resolvedEmail)
                                                        }
                                                        is DriveSyncExecutionResult.TransientFailure -> {
                                                            DriveScreen.Error(
                                                                "Key restored, initial sync failed: ${syncResult.cause.message ?: "Network error"}",
                                                                returnTo = DriveScreen.Ready(resolvedEmail, 0L)
                                                            )
                                                        }
                                                        is DriveSyncExecutionResult.PermanentFailure -> {
                                                            DriveScreen.Error(
                                                                "Key restored, initial sync failed: ${syncResult.cause.message ?: "Sync error"}",
                                                                returnTo = DriveScreen.Ready(resolvedEmail, 0L)
                                                            )
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    Log.w("FridayDriveSync", "RestoreKey failed: ${e.message}", e)
                                                    screen = DriveScreen.Error(
                                                        e.message ?: "Key restore failed. Check your passphrase.",
                                                        returnTo = DriveScreen.RestoreKey(resolvedEmail, resolvedToken)
                                                    )
                                                } finally {
                                                    passphrase.fill('\u0000')
                                                }
                                            }
                                        }

                                        if (!token.isNullOrBlank()) {
                                            finishRestoreWithToken(current.email, token)
                                        } else {
                                            screen = DriveScreen.Loading("Authorizing ${current.email}...")
                                            authorizeExistingOrPick(current.email) { resolvedEmail, resolvedToken ->
                                                if (resolvedEmail == null || resolvedToken == null) {
                                                    passphrase.fill('\u0000')
                                                    screen = DriveScreen.Error(
                                                        "Google Drive authorization was cancelled or failed.",
                                                        returnTo = DriveScreen.RestoreKey(current.email, null)
                                                    )
                                                } else {
                                                    finishRestoreWithToken(resolvedEmail, resolvedToken)
                                                }
                                            }
                                        }
                                    }
                                )

                            is DriveScreen.Ready ->
                                ReadyScreen(
                                    email       = current.email.ifBlank { syncStatus.accountEmail ?: "Google Account Connected" },
                                    lastSyncMs  = current.lastSyncMs.takeIf { it > 0 } ?: syncStatus.lastSyncTimeMs,
                                    syncState   = syncStatus.state,
                                    onSyncNow   = {
                                        val knownEmail = current.email.ifBlank { syncStatus.accountEmail.orEmpty() }
                                        screen = DriveScreen.Loading("Syncing...")
                                        authorizeExistingOrPick(knownEmail) { email, token ->
                                            if (token == null) {
                                                screen = DriveScreen.AuthRequired(knownEmail)
                                                return@authorizeExistingOrPick
                                            }
                                            val accountEmail = email ?: knownEmail
                                            if (accountEmail.contains("@")) {
                                                container.driveSyncStatusRepository.setAccountEmail(accountEmail)
                                            }
                                            lifecycleScope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    container.driveSyncEngine.performSyncWithAccessToken(
                                                        this@DriveConnectionActivity,
                                                        token,
                                                        onProgress = { msg -> runOnUiThread { screen = DriveScreen.Loading(msg) } }
                                                    )
                                                }
                                                screen = when (result) {
                                                    is DriveSyncExecutionResult.Success -> {
                                                        container.driveSyncStatusRepository.updateStatus(
                                                            DriveSyncState.SUCCESS,
                                                            accountEmail = accountEmail
                                                        )
                                                        DriveSyncWorker.schedulePeriodic(this@DriveConnectionActivity)
                                                        DriveScreen.Ready(accountEmail, System.currentTimeMillis())
                                                    }
                                                    is DriveSyncExecutionResult.AuthRequired ->
                                                        DriveScreen.AuthRequired(accountEmail)
                                                    is DriveSyncExecutionResult.TransientFailure ->
                                                        DriveScreen.Error(
                                                            result.cause.message ?: "Sync failed. Check network connection.",
                                                            returnTo = DriveScreen.Ready(accountEmail, current.lastSyncMs)
                                                        )
                                                    is DriveSyncExecutionResult.PermanentFailure ->
                                                        DriveScreen.Error(
                                                            result.cause.message ?: "Sync failed.",
                                                            returnTo = DriveScreen.Ready(accountEmail, current.lastSyncMs)
                                                        )
                                                }
                                            }
                                        }
                                    },
                                    onSwitchAccount = { startAccountSelectionFlow() },
                                    onDelete = { screen = DriveScreen.ConfirmDelete },
                                    onBack   = { finish() }
                                )

                            is DriveScreen.AuthRequired ->
                                ReconnectScreen(
                                    email = current.email.ifBlank { "Google Account" },
                                    onReconnect = {
                                        val knownEmail = current.email.ifBlank { syncStatus.accountEmail.orEmpty() }
                                        screen = DriveScreen.Loading("Opening Google Account Chooser...")
                                        authorizeExistingOrPick(knownEmail, forcePickerIfBlank = true) { email, token ->
                                            if (token == null) {
                                                screen = DriveScreen.Error(
                                                    "Authorization cancelled.",
                                                    returnTo = DriveScreen.AuthRequired(knownEmail)
                                                )
                                                return@authorizeExistingOrPick
                                            }
                                            val accountEmail = email ?: knownEmail
                                            if (accountEmail.contains("@")) {
                                                container.driveSyncStatusRepository.setAccountEmail(accountEmail)
                                            }
                                            lifecycleScope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    container.driveSyncEngine.performSyncWithAccessToken(
                                                        this@DriveConnectionActivity,
                                                        token,
                                                        onProgress = { msg -> runOnUiThread { screen = DriveScreen.Loading(msg) } }
                                                    )
                                                }
                                                screen = when (result) {
                                                    is DriveSyncExecutionResult.Success -> {
                                                        container.driveSyncStatusRepository.updateStatus(
                                                            DriveSyncState.SUCCESS,
                                                            accountEmail = accountEmail
                                                        )
                                                        DriveSyncWorker.schedulePeriodic(this@DriveConnectionActivity)
                                                        DriveScreen.Ready(accountEmail, System.currentTimeMillis())
                                                    }
                                                    is DriveSyncExecutionResult.TransientFailure ->
                                                        DriveScreen.Error(
                                                            result.cause.message ?: "Reconnect sync failed. Check network.",
                                                            returnTo = DriveScreen.AuthRequired(accountEmail)
                                                        )
                                                    is DriveSyncExecutionResult.PermanentFailure ->
                                                        DriveScreen.Error(
                                                            result.cause.message ?: "Reconnect failed.",
                                                            returnTo = DriveScreen.AuthRequired(accountEmail)
                                                        )
                                                    is DriveSyncExecutionResult.AuthRequired ->
                                                        DriveScreen.Error(
                                                            "Google Drive still requires authorization.",
                                                            returnTo = DriveScreen.AuthRequired(accountEmail)
                                                        )
                                                }
                                            }
                                        }
                                    },
                                    onBack = { finish() }
                                )

                            is DriveScreen.Loading ->
                                LoadingScreen(message = current.message)

                            is DriveScreen.Error ->
                                ErrorScreen(
                                    message = current.message,
                                    onRetry = {
                                        screen = current.returnTo ?: if (hasMasterKey) {
                                            DriveScreen.Ready(syncStatus.accountEmail.orEmpty(), syncStatus.lastSyncTimeMs)
                                        } else {
                                            DriveScreen.ConnectAccount
                                        }
                                    },
                                    onBack  = { finish() }
                                )

                            is DriveScreen.ConfirmDelete ->
                                DeleteScreen(
                                    onDeleteKeyOnly = {
                                        screen = DriveScreen.Loading("Removing local key...")
                                        lifecycleScope.launch {
                                            withContext(Dispatchers.IO) {
                                                container.cloudSyncSecurity.deleteLocalKey()
                                                container.driveSyncEngine.clearDriveCache()
                                                container.driveSyncEngine.resetCursor()
                                                container.driveSyncStatusRepository.clearAll()
                                            }
                                            screen = DriveScreen.ConnectAccount
                                        }
                                    },
                                    onDeleteAll = {
                                        val knownEmail = syncStatus.accountEmail.orEmpty()
                                        screen = DriveScreen.Loading("Deleting all Drive data...")
                                        authorizeExistingOrPick(knownEmail) { _, token ->
                                            lifecycleScope.launch {
                                                try {
                                                    if (token != null) {
                                                        withContext(Dispatchers.IO) {
                                                            container.driveSyncEngine.deleteVaultAndLocalKey(token)
                                                            container.driveSyncEngine.resetCursor()
                                                        }
                                                    } else {
                                                        container.cloudSyncSecurity.deleteLocalKey()
                                                    }
                                                } catch (_: Exception) {
                                                    container.cloudSyncSecurity.deleteLocalKey()
                                                } finally {
                                                    container.driveSyncStatusRepository.clearAll()
                                                }
                                                screen = DriveScreen.ConnectAccount
                                            }
                                        }
                                    },
                                    onCancel = {
                                        screen = DriveScreen.Ready(
                                            syncStatus.accountEmail.orEmpty(),
                                            syncStatus.lastSyncTimeMs
                                        )
                                    }
                                )
                        }
                    }
                }
            }
        }
    }

    private fun chooseAndAuthorizeGoogleAccount(
        onResult: (email: String?, token: String?) -> Unit
    ) {
        pendingAccountCallback = onResult
        pendingSelectedEmail = null
        val pickerIntent = AccountPicker.newChooseAccountIntent(
            AccountPicker.AccountChooserOptions.Builder()
                .setAllowableAccountsTypes(listOf("com.google"))
                .setAlwaysShowAccountPicker(true)
                .setTitleOverrideText("Choose a Google account for FRIDAY")
                .build()
        )
        try {
            accountPickerLauncher.launch(pickerIntent)
        } catch (_: Exception) {
            authorizeAccountForDrive(null)
        }
    }

    private fun authorizeExistingOrPick(
        knownEmail: String?,
        forcePickerIfBlank: Boolean = false,
        onResult: (email: String?, token: String?) -> Unit
    ) {
        val cleanEmail = knownEmail?.takeIf { it.contains("@") }
        if (cleanEmail != null) {
            pendingAccountCallback = onResult
            authorizeAccountForDrive(cleanEmail)
        } else if (forcePickerIfBlank) {
            chooseAndAuthorizeGoogleAccount(onResult)
        } else {
            chooseAndAuthorizeGoogleAccount(onResult)
        }
    }

    private fun authorizeAccountForDrive(selectedEmail: String?) {
        pendingSelectedEmail = selectedEmail
        val requestBuilder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))

        if (!selectedEmail.isNullOrBlank() && selectedEmail.contains("@")) {
            requestBuilder.setAccount(Account(selectedEmail, "com.google"))
        }

        val request = requestBuilder.build()

        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pi = result.pendingIntent
                    if (pi == null) {
                        val callback = pendingAccountCallback
                        pendingAccountCallback = null
                        pendingSelectedEmail = null
                        callback?.invoke(null, null)
                    } else {
                        authorizationLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    }
                } else {
                    val token = result.accessToken?.takeIf { it.isNotBlank() }
                    val resolvedEmail = selectedEmail
                        ?: result.toGoogleSignInAccount()?.email
                        ?: AccountManager.get(this).getAccountsByType("com.google").firstOrNull()?.name
                        ?: "Google Account Connected"
                    val callback = pendingAccountCallback
                    pendingAccountCallback = null
                    pendingSelectedEmail = null
                    callback?.invoke(resolvedEmail, token)
                }
            }
            .addOnFailureListener {
                val callback = pendingAccountCallback
                pendingAccountCallback = null
                pendingSelectedEmail = null
                callback?.invoke(null, null)
            }
    }

    companion object {
        private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}

// ─── Screens ─────────────────────────────────────────────────────────────────

@Composable
private fun ScreenShell(
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextSecond)
            }
        } else Spacer(Modifier.height(56.dp))
        content()
    }
}

@Composable
private fun ConnectAccountScreen(
    onConnectClick: () -> Unit,
    onBack: () -> Unit
) {
    ScreenShell(onBack = onBack) {
        Spacer(Modifier.height(32.dp))
        Text(
            "Connect Google Drive",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Choose a Google account on this device to back up and sync all your FRIDAY data across phones and your Windows PC. Everything is end-to-end encrypted before leaving your device.",
            color = TextSecond,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(32.dp))
        FridayPrimaryButton(
            label = "Connect with Google",
            onClick = onConnectClick
        )
    }
}

@Composable
private fun PassphraseScreen(
    accountEmail: String,
    title: String,
    subtitle: String,
    cta: String,
    confirm: Boolean,
    switchLabel: String?,
    onSwitchMode: (() -> Unit)?,
    onChangeAccount: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (CharArray) -> Unit
) {
    var key     by remember { mutableStateOf("") }
    var conf    by remember { mutableStateOf("") }
    var showKey  by remember { mutableStateOf(false) }
    var showConf by remember { mutableStateOf(false) }

    val minLen = AndroidCloudSyncSecurity.MIN_RECOVERY_PASSPHRASE_LENGTH
    val keyOk  = key.length >= minLen
    val confOk = !confirm || key == conf
    val canGo  = keyOk && confOk

    ScreenShell(onBack = onBack) {
        Spacer(Modifier.height(12.dp))
        if (accountEmail.isNotBlank()) {
            Surface(
                color = Surface1,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Divider, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Account", color = TextSecond, fontSize = 11.sp)
                        Text(accountEmail, color = AccentGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = onChangeAccount) {
                        Text("Change", color = AccentBlue, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Text(title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = TextSecond, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(24.dp))

        FridayTextField(
            value         = key,
            onValueChange = { key = it },
            label         = "Passphrase (min $minLen characters)",
            visible       = showKey,
            onToggle      = { showKey = !showKey }
        )

        if (confirm) {
            Spacer(Modifier.height(12.dp))
            FridayTextField(
                value         = conf,
                onValueChange = { conf = it },
                label         = "Confirm passphrase",
                visible       = showConf,
                onToggle      = { showConf = !showConf },
                isError       = conf.isNotEmpty() && key != conf,
                errorText     = "Passphrases don't match"
            )
        }

        Spacer(Modifier.height(24.dp))
        FridayPrimaryButton(
            label   = cta,
            enabled = canGo,
            onClick = { onSubmit(key.toCharArray()) }
        )

        if (onSwitchMode != null && !switchLabel.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = onSwitchMode,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(switchLabel, color = AccentBlue, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Write this down. FRIDAY cannot recover your passphrase.",
            color = TextSecond,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun ReadyScreen(
    email: String,
    lastSyncMs: Long,
    syncState: DriveSyncState,
    onSyncNow: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    val syncLabel = when {
        lastSyncMs == 0L -> "Never synced"
        else -> {
            val diff = System.currentTimeMillis() - lastSyncMs
            when {
                diff < 60_000       -> "Synced just now"
                diff < 3_600_000    -> "Synced ${diff / 60_000}m ago"
                else                -> "Synced ${diff / 3_600_000}h ago"
            }
        }
    }
    val isSyncing = syncState == DriveSyncState.SYNCING

    ScreenShell(onBack = onBack) {
        Spacer(Modifier.height(24.dp))
        Text("Drive Sync Active", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        // Account Card
        Surface(
            color = Surface1,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Divider, RoundedCornerShape(24.dp))
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AccentBlue.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = email.take(1).uppercase().ifBlank { "G" },
                            color = FridayCyan,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = email.ifBlank { "Google Account Connected" },
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(8.dp).background(AccentGreen, CircleShape))
                            Text("Connected & Vault Ready", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                HorizontalDivider(color = Divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Last Sync", color = TextSecond, fontSize = 13.sp)
                    Text(syncLabel, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        FridayPrimaryButton(
            label   = if (isSyncing) "Syncing..." else "Sync Now",
            enabled = !isSyncing,
            onClick = onSyncNow
        )

        if (isSyncing) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
                color = FridayCyan,
                trackColor = Surface2
            )
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = onSwitchAccount,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(50),
            border = androidx.compose.foundation.BorderStroke(1.dp, FridayBorderBright),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
        ) {
            Icon(Icons.Default.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Switch / Connect Another Google Account", fontSize = 13.sp)
        }

        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onDelete)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, tint = AccentRed, modifier = Modifier.size(20.dp))
            Column {
                Text("Remove / Delete Sync Data", color = AccentRed, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Delete local key or wipe Google Drive vault", color = TextSecond, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ReconnectScreen(email: String, onReconnect: () -> Unit, onBack: () -> Unit) {
    ScreenShell(onBack = onBack) {
        Spacer(Modifier.height(48.dp))
        Icon(Icons.Default.Warning, contentDescription = null, tint = AccentAmber,
            modifier = Modifier.size(48.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        Text("Reconnect Required", color = TextPrimary, fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
        Text(
            if (email.contains("@")) "Google Drive authorization for $email expired. Re-authenticate to resume sync."
            else "Your Google Drive authorization has expired. Re-authenticate to resume background sync.",
            color = TextSecond, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(40.dp))
        FridayPrimaryButton(label = "Sign in with Google", onClick = onReconnect)
    }
}

@Composable
private fun LoadingScreen(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(color = FridayCyan)
            Text(message, color = TextSecond, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}

@Composable
private fun ErrorScreen(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    ScreenShell(onBack = onBack) {
        Spacer(Modifier.height(48.dp))
        Icon(Icons.Default.Warning, contentDescription = null, tint = AccentRed,
            modifier = Modifier.size(48.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        Text("Something went wrong", color = TextPrimary, fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
        Text(message, color = TextSecond, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(32.dp))
        FridayPrimaryButton(label = "Try again", onClick = onRetry)
    }
}

@Composable
private fun DeleteScreen(
    onDeleteKeyOnly: () -> Unit,
    onDeleteAll: () -> Unit,
    onCancel: () -> Unit
) {
    ScreenShell {
        Spacer(Modifier.height(32.dp))
        Text("Remove Sync Data", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("Choose what to remove. This action cannot be undone.", color = TextSecond, fontSize = 14.sp)
        Spacer(Modifier.height(32.dp))

        // Option A — key only
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onDeleteKeyOnly)
                .border(1.dp, Divider, RoundedCornerShape(16.dp)),
            color = Surface1
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Remove local key only", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Deletes the key from this device. Your Drive vault files stay intact — you can restore access anytime with your passphrase.",
                    color = TextSecond, fontSize = 13.sp, lineHeight = 18.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Option B — wipe everything
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onDeleteAll)
                .border(1.dp, AccentRed.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
            color = Surface1
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Delete everything", color = AccentRed, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Removes the local key AND deletes all encrypted batch files from Google Drive.",
                    color = TextSecond, fontSize = 13.sp, lineHeight = 18.sp
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Cancel", color = TextSecond)
        }
    }
}

// ─── Shared components ────────────────────────────────────────────────────────

@Composable
private fun FridayPrimaryButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = AccentBlue,
            contentColor = FridayPureWhite,
            disabledContainerColor = Surface2,
            disabledContentColor = TextSecond
        )
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FridayTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggle: () -> Unit,
    isError: Boolean = false,
    errorText: String = ""
) {
    Column {
        OutlinedTextField(
            value         = value,
            onValueChange = onValueChange,
            modifier      = Modifier.fillMaxWidth(),
            shape         = RoundedCornerShape(18.dp),
            label         = { Text(label, fontSize = 13.sp) },
            singleLine    = true,
            isError       = isError,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions      = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = onToggle) {
                    Icon(
                        if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (visible) "Hide" else "Show",
                        tint = TextSecond
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor       = TextPrimary,
                unfocusedTextColor     = TextPrimary,
                focusedBorderColor     = FridayCyan,
                unfocusedBorderColor   = Divider,
                errorBorderColor       = AccentRed,
                focusedContainerColor  = Surface1,
                unfocusedContainerColor= Surface1,
                focusedLabelColor      = FridayCyan,
                unfocusedLabelColor    = TextSecond
            )
        )
        if (isError && errorText.isNotEmpty()) {
            Text(errorText, color = AccentRed, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
        }
    }
}
