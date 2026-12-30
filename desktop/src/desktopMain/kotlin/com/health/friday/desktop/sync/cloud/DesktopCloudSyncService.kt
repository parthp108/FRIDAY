package com.health.friday.desktop.sync.cloud

import com.health.friday.desktop.sync.drive.DesktopDriveVaultClient
import com.health.friday.desktop.sync.drive.DesktopGoogleDriveOAuth
import com.health.friday.shared.sync.cloud.CloudSyncKeyEnvelope
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Windows-stage integration for shared FRIDAY key recovery.
 * This service does not yet upload or apply data batches; that follows once the
 * desktop repository has durable outbox/inbox storage and a remote applier.
 */
class DesktopCloudSyncService internal constructor(
    private val oauth: DesktopGoogleDriveOAuth = DesktopGoogleDriveOAuth(),
    private val keyVault: DesktopCloudSyncKeyVault = DesktopCloudSyncKeyVault(),
    private val security: DesktopCloudSyncSecurity = DesktopCloudSyncSecurity(),
    private val drive: DesktopDriveVaultClient = DesktopDriveVaultClient()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun hasSavedAuthorization(): Boolean = oauth.hasSavedAuthorization()

    fun hasSavedClientConfig(): Boolean = oauth.hasSavedClientConfig()

    fun savedAccountEmail(): String? = oauth.savedAccountEmail()

    fun hasLocalMasterKey(): Boolean = keyVault.hasKey()

    /** Opens Google authorization with a selected OAuth JSON and verifies vault access. */
    fun connect(credentialsFile: File): String {
        oauth.connect(credentialsFile)
        return finalizeConnection()
    }

    /** Reconnects or switches Google account using the previously saved OAuth client config. */
    fun connectWithSavedClient(): String {
        oauth.connectWithSavedClient()
        return finalizeConnection()
    }

    fun hasRemoteRecoveryEnvelope(): Boolean {
        val token = oauth.accessToken()
        val folderId = drive.ensureVaultFolder(token)
        return drive.findLatestRecoveryEnvelope(token, folderId) != null
    }

    fun refreshAccountEmail(): String? {
        val existing = oauth.savedAccountEmail()
        if (!existing.isNullOrBlank()) return existing
        val token = oauth.accessToken()
        val email = runCatching { drive.fetchAccountEmail(token) }.getOrNull()
        if (!email.isNullOrBlank()) {
            oauth.updateSavedAccountEmail(email)
        }
        return email
    }

    private fun finalizeConnection(): String {
        drive.clearFolderCache()
        val token = oauth.accessToken()
        val email = runCatching { drive.fetchAccountEmail(token) }.getOrNull()
        if (!email.isNullOrBlank()) {
            oauth.updateSavedAccountEmail(email)
        }
        drive.ensureVaultFolder(token)
        return if (!email.isNullOrBlank()) {
            "Connected to Google Drive as $email."
        } else {
            "Connected to Google Drive."
        }
    }

    /** Creates/persists a master key if needed, then uploads its passphrase-wrapped envelope. */
    fun backUpRecoveryKey(passphrase: CharArray): String {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Recovery phrase must contain at least $MIN_PASSPHRASE_LENGTH characters."
        }
        val token = oauth.accessToken()
        val folderId = drive.ensureVaultFolder(token)
        val existing = keyVault.load()

        if (existing == null) {
            val (newMaster, envelope) = security.createNewMasterKey(passphrase)
            try {
                keyVault.save(newMaster)
                uploadEnvelope(token, folderId, envelope)
                return "Windows recovery key backed up. Key ID: ${envelope.keyId}. The local master key is DPAPI protected."
            } finally {
                newMaster.destroy()
            }
        }

        try {
            val envelope = security.createRecoveryEnvelope(existing, passphrase)
            uploadEnvelope(token, folderId, envelope)
            return "Windows recovery key backed up. Key ID: ${envelope.keyId}. The existing local key was retained."
        } finally {
            existing.destroy()
        }
    }

    /** Restores Android's portable envelope, without overwriting a different local key. */
    fun restoreRecoveryKey(passphrase: CharArray): String {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Recovery phrase must contain at least $MIN_PASSPHRASE_LENGTH characters."
        }
        val token = oauth.accessToken()
        val folderId = drive.ensureVaultFolder(token)
        val file = drive.findLatestRecoveryEnvelope(token, folderId)
            ?: error("No FRIDAY recovery envelope was found in FRIDAY_Vault.")
        val content = drive.downloadTextFile(token, file.id)
        val envelope = json.decodeFromString<CloudSyncKeyEnvelope>(content)
        envelope.validate()

        val recovered = security.restoreMasterKey(envelope, passphrase)
        try {
            keyVault.save(recovered)
            return "Recovery key restored to this Windows account. Key ID: ${recovered.keyId}. The local key is DPAPI protected."
        } finally {
            recovered.destroy()
        }
    }

    fun disconnectGoogleDrive(): String {
        oauth.disconnect()
        drive.clearFolderCache()
        return "Google Drive disconnected. Local DPAPI OAuth token cleared."
    }

    fun resetLocalKey(): String {
        keyVault.deleteKey()
        drive.clearFolderCache()
        return "Local FRIDAY sync key removed from this PC. You can now restore a key from Drive or back up a new one."
    }

    fun wipeDriveVaultAndLocalKey(): String {
        val token = oauth.accessToken()
        val folderId = drive.ensureVaultFolder(token)
        val files = drive.listBatchFiles(token, folderId) + drive.listRecoveryEnvelopes(token, folderId)
        for (file in files) {
            runCatching { drive.deleteFile(token, file.id) }
        }
        drive.clearFolderCache()
        keyVault.deleteKey()
        return "Deleted ${files.size} vault files from Google Drive and removed the local key."
    }

    private fun uploadEnvelope(
        accessToken: String,
        folderId: String,
        envelope: CloudSyncKeyEnvelope
    ) {
        val content = json.encodeToString(envelope)
        drive.uploadRecoveryEnvelope(
            accessToken = accessToken,
            folderId = folderId,
            createdAtMs = envelope.createdAtMs,
            content = content,
            keyId = envelope.keyId
        )
    }

    private companion object {
        const val MIN_PASSPHRASE_LENGTH = 8
    }
}
