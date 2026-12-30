package com.health.friday.desktop.sync.cloud

import com.health.friday.desktop.sync.drive.DesktopDriveAuthException
import com.health.friday.desktop.sync.drive.DesktopDriveVaultClient
import com.health.friday.desktop.sync.drive.DesktopGoogleDriveOAuth
import com.health.friday.shared.sync.cloud.DebouncedSyncTrigger
import com.health.friday.shared.sync.cloud.SyncCursor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class DesktopSyncState { IDLE, SYNCING, SUCCESS, FAILED, AUTH_REQUIRED }

data class DesktopSyncStatus(
    val state: DesktopSyncState = DesktopSyncState.IDLE,
    val lastSyncMs: Long = 0L,
    val errorMessage: String? = null,
    val accountEmail: String? = null,
    val progressMessage: String? = null
)

data class DesktopDriveConnectOutcome(
    val accountEmail: String?,
    val hasRemoteBackup: Boolean,
    val needsKeySetup: Boolean,
    val syncResult: DesktopDriveSyncResult? = null
)

/** Shares the same OAuth token store, DPAPI key vault and Drive client for settings and sync. */
class DesktopCloudSyncRuntime(
    deviceId: String,
    remoteApplier: DesktopCloudSyncRemoteApplier,
    onStateCorrupted: ((String) -> Unit)? = null
) {
    private val oauth = DesktopGoogleDriveOAuth()
    private val keyVault = DesktopCloudSyncKeyVault()
    private val security = DesktopCloudSyncSecurity()
    private val drive = DesktopDriveVaultClient()

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val store: DesktopCloudSyncStore = DesktopCloudSyncStore(
        deviceId = deviceId,
        remoteApplier = remoteApplier,
        onOperationEnqueued = { triggerInstantSync() },
        onStateCorrupted = onStateCorrupted
    )

    private val _syncStatus = MutableStateFlow(
        DesktopSyncStatus(
            state = when {
                !oauth.hasSavedAuthorization() -> DesktopSyncState.AUTH_REQUIRED
                else -> DesktopSyncState.IDLE
            },
            lastSyncMs = 0L,
            accountEmail = runCatching { oauth.savedAccountEmail() }.getOrNull()
        )
    )
    val syncStatus: StateFlow<DesktopSyncStatus> = _syncStatus.asStateFlow()

    val recoveryService = DesktopCloudSyncService(
        oauth = oauth,
        keyVault = keyVault,
        security = security,
        drive = drive
    )

    val syncEngine = DesktopDriveSyncEngine(
        deviceId = deviceId,
        oauth = oauth,
        keyVault = keyVault,
        security = security,
        drive = drive,
        store = store
    )

    suspend fun connectAndInspectVault(credentialsFile: File? = null): DesktopDriveConnectOutcome =
        withContext(Dispatchers.IO) {
            val previousEmail = recoveryService.savedAccountEmail()
            _syncStatus.value = _syncStatus.value.copy(
                state = DesktopSyncState.SYNCING,
                errorMessage = null,
                progressMessage = "Waiting for Google sign-in in browser..."
            )
            try {
                if (credentialsFile != null) {
                    recoveryService.connect(credentialsFile)
                } else {
                    recoveryService.connectWithSavedClient()
                }
                val newEmail = recoveryService.savedAccountEmail()
                val switchedAccount = !previousEmail.isNullOrBlank() &&
                    !newEmail.isNullOrBlank() &&
                    !previousEmail.equals(newEmail, ignoreCase = true)

                if (switchedAccount) {
                    recoveryService.resetLocalKey()
                    store.saveCursor(SyncCursor())
                    drive.clearFolderCache()
                }

                _syncStatus.value = _syncStatus.value.copy(
                    state = DesktopSyncState.SYNCING,
                    accountEmail = newEmail ?: _syncStatus.value.accountEmail,
                    progressMessage = "Checking FRIDAY backup on Google Drive..."
                )
                val hasRemoteBackup = recoveryService.hasRemoteRecoveryEnvelope()

                if (recoveryService.hasLocalMasterKey() && !switchedAccount) {
                    val syncResult = runSync()
                    DesktopDriveConnectOutcome(
                        accountEmail = newEmail ?: _syncStatus.value.accountEmail,
                        hasRemoteBackup = hasRemoteBackup,
                        needsKeySetup = false,
                        syncResult = syncResult
                    )
                } else {
                    _syncStatus.value = _syncStatus.value.copy(
                        state = DesktopSyncState.IDLE,
                        accountEmail = newEmail,
                        errorMessage = null,
                        progressMessage = null
                    )
                    DesktopDriveConnectOutcome(
                        accountEmail = newEmail,
                        hasRemoteBackup = hasRemoteBackup,
                        needsKeySetup = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                publishFailure(e)
                throw e
            }
        }

    suspend fun checkRemoteBackup(): Boolean = withContext(Dispatchers.IO) {
        recoveryService.hasRemoteRecoveryEnvelope()
    }

    suspend fun createKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        withContext(Dispatchers.IO) {
            _syncStatus.value = _syncStatus.value.copy(
                state = DesktopSyncState.SYNCING,
                errorMessage = null,
                progressMessage = "Creating encryption key & backing up..."
            )
            try {
                drive.clearFolderCache()
                store.saveCursor(SyncCursor())
                recoveryService.backUpRecoveryKey(passphrase)
                runSync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                publishFailure(e)
                throw e
            } finally {
                passphrase.fill('\u0000')
            }
        }

    suspend fun restoreKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        withContext(Dispatchers.IO) {
            _syncStatus.value = _syncStatus.value.copy(
                state = DesktopSyncState.SYNCING,
                errorMessage = null,
                progressMessage = "Unlocking backup key from Google Drive..."
            )
            try {
                drive.clearFolderCache()
                store.saveCursor(SyncCursor())
                recoveryService.restoreRecoveryKey(passphrase)
                runSync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                publishFailure(e)
                throw e
            } finally {
                passphrase.fill('\u0000')
            }
        }

    suspend fun runSync(): DesktopDriveSyncResult {
        if (!oauth.hasSavedAuthorization() || !keyVault.hasKey()) {
            val state = if (!oauth.hasSavedAuthorization()) DesktopSyncState.AUTH_REQUIRED else DesktopSyncState.IDLE
            _syncStatus.value = _syncStatus.value.copy(
                state = state,
                errorMessage = "Authorization or key required",
                progressMessage = null
            )
            error("Authorization or key required")
        }
        val knownEmail = _syncStatus.value.accountEmail ?: runCatching { recoveryService.refreshAccountEmail() }.getOrNull()
        _syncStatus.value = _syncStatus.value.copy(
            state = DesktopSyncState.SYNCING,
            accountEmail = knownEmail,
            errorMessage = null,
            progressMessage = "Syncing with Google Drive..."
        )
        return try {
            val res = syncEngine.performSync { progress ->
                _syncStatus.value = _syncStatus.value.copy(
                    state = DesktopSyncState.SYNCING,
                    progressMessage = progress
                )
            }
            val now = System.currentTimeMillis()
            _syncStatus.value = DesktopSyncStatus(
                state = DesktopSyncState.SUCCESS,
                lastSyncMs = now,
                errorMessage = null,
                accountEmail = _syncStatus.value.accountEmail ?: recoveryService.savedAccountEmail(),
                progressMessage = null
            )
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            publishFailure(e)
            throw e
        }
    }

    fun disconnectGoogleDrive(): String {
        val msg = recoveryService.disconnectGoogleDrive()
        _syncStatus.value = DesktopSyncStatus(
            state = DesktopSyncState.AUTH_REQUIRED,
            lastSyncMs = _syncStatus.value.lastSyncMs,
            errorMessage = null,
            accountEmail = null,
            progressMessage = null
        )
        return msg
    }

    suspend fun resetLocalKey(): String {
        val msg = recoveryService.resetLocalKey()
        store.saveCursor(SyncCursor())
        _syncStatus.value = DesktopSyncStatus(
            state = DesktopSyncState.IDLE,
            lastSyncMs = 0L,
            errorMessage = null,
            accountEmail = recoveryService.savedAccountEmail(),
            progressMessage = null
        )
        return msg
    }

    private fun publishFailure(e: Exception) {
        val msg = e.message ?: e.javaClass.simpleName
        val isAuth = e is DesktopDriveAuthException ||
            msg.contains("401") ||
            msg.contains("invalid_grant", ignoreCase = true) ||
            msg.contains("not connected", ignoreCase = true) ||
            msg.contains("revoked", ignoreCase = true)
        val state = if (isAuth) DesktopSyncState.AUTH_REQUIRED else DesktopSyncState.FAILED
        _syncStatus.value = _syncStatus.value.copy(
            state = state,
            errorMessage = msg,
            progressMessage = null
        )
    }

    private val instantSyncTrigger by lazy {
        DebouncedSyncTrigger(
            scope = syncScope,
            onFailure = { error ->
                System.err.println(
                    "FRIDAY Desktop sync failed: ${error.message}"
                )
            },
            action = {
                if (oauth.hasSavedAuthorization() && keyVault.hasKey()) {
                    runCatching { runSync() }
                }
            }
        )
    }

    fun triggerInstantSync() {
        if (!oauth.hasSavedAuthorization() || !keyVault.hasKey()) return

        instantSyncTrigger.request()
    }

    fun startBackgroundSync(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val savedLastSyncMs = runCatching { store.readCursor().lastSuccessfulSyncAtMs ?: 0L }.getOrDefault(0L)
            if (savedLastSyncMs > 0L && _syncStatus.value.lastSyncMs == 0L) {
                _syncStatus.value = _syncStatus.value.copy(lastSyncMs = savedLastSyncMs)
            }
            if (oauth.hasSavedAuthorization() && _syncStatus.value.accountEmail.isNullOrBlank()) {
                runCatching { recoveryService.refreshAccountEmail() }
                    .getOrNull()
                    ?.let { email ->
                        _syncStatus.value = _syncStatus.value.copy(accountEmail = email)
                    }
            }

            // Run immediate startup sync if authorized & initialized instead of waiting.
            if (oauth.hasSavedAuthorization() && keyVault.hasKey()) {
                runCatching {
                    runSync()
                }.onFailure { error ->
                    System.err.println(
                        "FRIDAY Desktop startup sync failed: ${error.message}"
                    )
                }
            }
            while (true) {
                delay(BACKGROUND_SYNC_INTERVAL_MS)
                if (oauth.hasSavedAuthorization() && keyVault.hasKey()) {
                    runCatching {
                        runSync()
                    }.onFailure { error ->
                        System.err.println(
                            "FRIDAY Desktop background sync failed: ${error.message}"
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val BACKGROUND_SYNC_INTERVAL_MS = 30_000L // 30 seconds lightweight Changes poll
    }
}
