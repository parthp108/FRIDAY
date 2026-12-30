package com.health.friday.desktop.sync.cloud

import com.health.friday.desktop.sync.drive.DesktopDriveAuthException
import com.health.friday.desktop.sync.drive.DesktopDriveHttpException
import com.health.friday.desktop.sync.drive.DesktopDriveVaultClient
import com.health.friday.desktop.sync.drive.DesktopGoogleDriveOAuth
import com.health.friday.shared.sync.cloud.EncryptedSyncPayload
import com.health.friday.shared.sync.cloud.SyncBatch
import com.health.friday.shared.sync.cloud.SyncCursor
import com.health.friday.shared.sync.cloud.SyncOperation
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

data class DesktopDriveSyncResult(
    val uploadedBatches: Int,
    val uploadedOperations: Int,
    val downloadedBatches: Int,
    val appliedOperations: Int,
    val duplicateOrStaleOperations: Int,
    val skippedForeignBatches: Int = 0
)

/** Foreground Windows Drive transport for the shared FRIDAY encrypted batch protocol. */
class DesktopDriveSyncEngine internal constructor(
    private val deviceId: String,
    private val oauth: DesktopGoogleDriveOAuth,
    private val keyVault: DesktopCloudSyncKeyVault,
    private val security: DesktopCloudSyncSecurity,
    private val drive: DesktopDriveVaultClient,
    private val store: DesktopCloudSyncStore
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syncMutex = Mutex()

    private data class UploadSummary(
        val batches: Int,
        val operations: Int,
        val uploadedBatchIds: Set<String>
    )

    private sealed interface RemoteBatchFetch {
        data class Decrypted(val batch: SyncBatch) : RemoteBatchFetch
        object ForeignKey : RemoteBatchFetch
        object Missing : RemoteBatchFetch
    }

    suspend fun performSync(onProgress: ((String) -> Unit)? = null): DesktopDriveSyncResult =
        syncMutex.withLock {
            performSyncLocked(onProgress)
        }

    private suspend fun performSyncLocked(onProgress: ((String) -> Unit)?): DesktopDriveSyncResult {
        require(deviceId.isNotBlank())

        val masterKey = keyVault.load()
            ?: error(
                "FRIDAY desktop cloud key is not initialized. " +
                    "Restore or create your recovery key first."
            )

        try {
            return try {
                val accessToken = oauth.accessToken()
                performSyncWithToken(accessToken, masterKey, onProgress)
            } catch (firstAuthError: DesktopDriveAuthException) {
                oauth.invalidateAccessToken()
                val refreshedToken = runCatching { oauth.accessToken() }.getOrElse { throw firstAuthError }
                performSyncWithToken(refreshedToken, masterKey, onProgress)
            }
        } finally {
            masterKey.destroy()
        }
    }

    private suspend fun performSyncWithToken(
        accessToken: String,
        masterKey: PortableCloudMasterKey,
        onProgress: ((String) -> Unit)?
    ): DesktopDriveSyncResult {
        onProgress?.invoke("Connecting to Google Drive vault...")
        val folderId = drive.ensureVaultFolder(accessToken)

        var uploadSummary: UploadSummary? = null
        var downloadResult: Triple<Int, Pair<Int, Int>, Int>? = null

        var uploadFailure: Exception? = null
        var downloadFailure: Exception? = null

        // PATH 1: Upload pending desktop operations.
        try {
            uploadSummary = uploadPending(
                accessToken = accessToken,
                folderId = folderId,
                masterKey = masterKey,
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            uploadFailure = e
        }

        // PATH 2: Download and apply remote operations.
        // Do not skip this just because uploading failed.
        try {
            downloadResult = downloadBatches(
                accessToken = accessToken,
                folderId = folderId,
                masterKey = masterKey,
                recentlyUploadedBatchIds = uploadSummary?.uploadedBatchIds.orEmpty(),
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            downloadFailure = e
        }

        val failure = uploadFailure ?: downloadFailure
        if (failure != null) {
            val secondary = if (uploadFailure != null) downloadFailure else null
            if (secondary != null && secondary !== failure) {
                failure.addSuppressed(secondary)
            }
            throw failure
        }

        val uploaded = checkNotNull(uploadSummary)
        val downloaded = checkNotNull(downloadResult)

        return DesktopDriveSyncResult(
            uploadedBatches = uploaded.batches,
            uploadedOperations = uploaded.operations,
            downloadedBatches = downloaded.first,
            appliedOperations = downloaded.second.first,
            duplicateOrStaleOperations = downloaded.second.second,
            skippedForeignBatches = downloaded.third
        )
    }

    private suspend fun uploadPending(
        accessToken: String,
        folderId: String,
        masterKey: PortableCloudMasterKey,
        onProgress: ((String) -> Unit)?
    ): UploadSummary {
        val pending = store.pendingOutbox(
            MAX_OPERATIONS_PER_BATCH * MAX_BATCHES_PER_SYNC
        )

        if (pending.isEmpty()) return UploadSummary(0, 0, emptySet())

        require(pending.all { it.originDeviceId == deviceId }) {
            "Desktop outbox contains an operation from another device. " +
                "Refusing to batch it under this device identity."
        }

        val batches = pending.chunked(MAX_OPERATIONS_PER_BATCH).map { operations ->
            val batchId = stableBatchId(deviceId, operations)
            SyncBatch(
                batchId = batchId,
                originDeviceId = deviceId,
                createdAtMs = System.currentTimeMillis(),
                operations = operations
            ).also { it.validate() }
        }

        onProgress?.invoke("Uploading encrypted updates (0/${batches.size})...")
        val existingByName = if (batches.size > 1) {
            drive.listBatchFiles(accessToken, folderId).associateBy { it.name }
        } else {
            null
        }

        val semaphore = Semaphore(UPLOAD_CONCURRENCY)
        val completedCount = AtomicInteger(0)

        val outcomes = supervisorScope {
            batches.map { batch ->
                async(Dispatchers.IO) {
                    try {
                        Result.success(
                            semaphore.withPermit {
                                val encrypted = security.encryptBatch(batch, masterKey)
                                val encoded = json.encodeToString(EncryptedSyncPayload.serializer(), encrypted)
                                val expectedName =
                                    "${DesktopDriveVaultClient.BATCH_FILE_PREFIX}${batch.batchId}${DesktopDriveVaultClient.BATCH_FILE_SUFFIX}"

                                val existingFile = if (existingByName != null) {
                                    existingByName[expectedName]
                                } else {
                                    drive.findBatchFile(accessToken, folderId, batch.batchId)
                                }

                                if (existingFile == null) {
                                    drive.uploadBatch(accessToken, folderId, batch.batchId, encoded)
                                } else {
                                    // Verify an earlier upload before acknowledging it.
                                    val previousContent = drive.downloadTextFile(accessToken, existingFile.id)
                                    val previousPayload = json.decodeFromString(EncryptedSyncPayload.serializer(), previousContent)
                                    val previousBatch = security.decryptBatch(previousPayload, masterKey)

                                    check(previousBatch.batchId == batch.batchId) {
                                        "Existing Drive batch filename contains a different batch ID."
                                    }
                                    check(
                                        previousBatch.operations.sortedBy { it.operationId } ==
                                            batch.operations.sortedBy { it.operationId }
                                    ) {
                                        "Existing Drive batch does not match the pending desktop outbox operations."
                                    }
                                }

                                store.markUploaded(
                                    operationIds = batch.operations.map { it.operationId },
                                    batchId = batch.batchId,
                                    uploadedAtMs = System.currentTimeMillis()
                                )

                                val done = completedCount.incrementAndGet()
                                onProgress?.invoke("Uploading encrypted updates ($done/${batches.size})...")
                                batch.batchId to batch.operations.size
                            }
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
        }

        val failures = outcomes.mapNotNull { it.exceptionOrNull() }
        if (failures.isNotEmpty()) {
            val primary = failures.first()
            failures.filter { it !== primary }.forEach(primary::addSuppressed)
            throw primary
        }

        val uploadedPairs = outcomes.map { it.getOrThrow() }
        return UploadSummary(
            batches = uploadedPairs.size,
            operations = uploadedPairs.sumOf { it.second },
            uploadedBatchIds = uploadedPairs.mapTo(mutableSetOf()) { it.first }
        )
    }

    private suspend fun downloadBatches(
        accessToken: String,
        folderId: String,
        masterKey: PortableCloudMasterKey,
        recentlyUploadedBatchIds: Set<String>,
        onProgress: ((String) -> Unit)?
    ): Triple<Int, Pair<Int, Int>, Int> {
        onProgress?.invoke("Checking for updates from Google Drive...")
        val currentCursor = store.readCursor()
        var activeFolderId = folderId

        val files: List<com.health.friday.desktop.sync.drive.DesktopDriveFile>
        val nextPageToken: String
        val pageToken = currentCursor.drivePageToken

        if (pageToken.isNullOrBlank()) {
            val startToken = drive.fetchStartPageToken(accessToken)
            files = drive.listBatchFiles(accessToken, activeFolderId)
            nextPageToken = startToken
        } else {
            val changesResult = try {
                drive.fetchChanges(accessToken, pageToken, activeFolderId)
            } catch (e: DesktopDriveHttpException) {
                if (e.statusCode == 410 || e.statusCode == 404) {
                    if (e.statusCode == 404) {
                        drive.clearFolderCache()
                        activeFolderId = drive.ensureVaultFolder(accessToken)
                    }
                    val startToken = drive.fetchStartPageToken(accessToken)
                    val baselineFiles = drive.listBatchFiles(accessToken, activeFolderId)
                    com.health.friday.desktop.sync.drive.DesktopChangesResult(baselineFiles, startToken)
                } else {
                    throw e
                }
            }
            files = changesResult.newFiles
            nextPageToken = changesResult.newPageToken
        }

        var downloadedBatches = 0
        var appliedOperations = 0
        var duplicates = 0
        var skippedForeignBatches = 0

        val uniqueFiles = files
            .filter {
                it.name.startsWith(DesktopDriveVaultClient.BATCH_FILE_PREFIX) &&
                    it.name.endsWith(DesktopDriveVaultClient.BATCH_FILE_SUFFIX)
            }
            .distinctBy { it.id }
            .filter { file ->
                val batchId = file.name
                    .removePrefix(DesktopDriveVaultClient.BATCH_FILE_PREFIX)
                    .removeSuffix(DesktopDriveVaultClient.BATCH_FILE_SUFFIX)
                batchId !in recentlyUploadedBatchIds
            }

        if (uniqueFiles.isNotEmpty()) {
            onProgress?.invoke("Downloading updates (0/${uniqueFiles.size})...")
            val semaphore = Semaphore(DOWNLOAD_CONCURRENCY)
            val fetchedCount = AtomicInteger(0)

            for (chunk in uniqueFiles.chunked(DOWNLOAD_CHUNK_SIZE)) {
                val fetchedChunk = supervisorScope {
                    chunk.map { file ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val content = try {
                                    drive.downloadTextFile(accessToken, file.id)
                                } catch (e: DesktopDriveHttpException) {
                                    if (e.statusCode == 404) return@withPermit RemoteBatchFetch.Missing else throw e
                                }
                                val encrypted = json.decodeFromString(EncryptedSyncPayload.serializer(), content)
                                val batch = try {
                                    security.decryptBatch(encrypted, masterKey)
                                } catch (_: DesktopForeignSyncKeyException) {
                                    return@withPermit RemoteBatchFetch.ForeignKey
                                }
                                batch.validate()

                                val expectedName =
                                    "${DesktopDriveVaultClient.BATCH_FILE_PREFIX}${batch.batchId}${DesktopDriveVaultClient.BATCH_FILE_SUFFIX}"
                                check(file.name == expectedName) {
                                    "Drive batch filename does not match its authenticated batch ID."
                                }

                                val done = fetchedCount.incrementAndGet()
                                onProgress?.invoke("Downloading & applying updates ($done/${uniqueFiles.size})...")
                                RemoteBatchFetch.Decrypted(batch)
                            }
                        }
                    }.awaitAll()
                }

                for (item in fetchedChunk) {
                    when (item) {
                        RemoteBatchFetch.Missing -> Unit
                        RemoteBatchFetch.ForeignKey -> skippedForeignBatches++
                        is RemoteBatchFetch.Decrypted -> {
                            val result = store.ingestRemoteBatch(
                                item.batch,
                                SyncCursor(
                                    drivePageToken = currentCursor.drivePageToken,
                                    lastSuccessfulSyncAtMs = System.currentTimeMillis()
                                )
                            )
                            downloadedBatches++
                            appliedOperations += result.appliedOperations
                            duplicates += result.duplicateOperations
                        }
                    }
                }
            }
        }

        store.saveCursor(
            SyncCursor(
                drivePageToken = nextPageToken,
                lastSuccessfulSyncAtMs = System.currentTimeMillis()
            )
        )

        return Triple(downloadedBatches, appliedOperations to duplicates, skippedForeignBatches)
    }

    private fun stableBatchId(deviceId: String, operations: List<SyncOperation>): String {
        require(deviceId.isNotBlank() && operations.isNotEmpty())
        val canonical = buildString {
            append(deviceId)
            append('\n')
            operations.map { it.operationId }.sorted().forEach {
                append(it)
                append('\n')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private companion object {
        const val UPLOAD_CONCURRENCY = 3
        const val DOWNLOAD_CONCURRENCY = 4
        const val DOWNLOAD_CHUNK_SIZE = 8
        const val MAX_OPERATIONS_PER_BATCH = 200
        const val MAX_BATCHES_PER_SYNC = 50
    }
}
