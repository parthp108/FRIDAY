package com.health.friday.sync.cloud

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.health.friday.shared.sync.cloud.CloudSyncKeyEnvelope
import com.health.friday.shared.sync.cloud.CloudSyncStore
import com.health.friday.shared.sync.cloud.DebouncedSyncTrigger
import com.health.friday.shared.sync.cloud.EncryptedSyncPayload
import com.health.friday.shared.sync.cloud.SyncBatch
import com.health.friday.shared.sync.cloud.SyncCursor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

data class DriveSyncResult(
    val backfilledRecords: Int,
    val uploadedBatches: Int,
    val uploadedOperations: Int,
    val downloadedBatches: Int,
    val appliedOperations: Int,
    val skippedForeignBatches: Int = 0
)

sealed interface DriveAuthorizationResult {
    data class Authorized(val accessToken: String) : DriveAuthorizationResult

    data class UserActionRequired(
        val pendingIntent: PendingIntent
    ) : DriveAuthorizationResult

    data class Unavailable(
        val cause: Throwable
    ) : DriveAuthorizationResult
}

sealed interface DriveSyncExecutionResult {
    data class Success(
        val result: DriveSyncResult
    ) : DriveSyncExecutionResult

    data class AuthRequired(
        val pendingIntent: PendingIntent? = null
    ) : DriveSyncExecutionResult

    data class TransientFailure(
        val cause: Throwable
    ) : DriveSyncExecutionResult

    data class PermanentFailure(
        val cause: Throwable
    ) : DriveSyncExecutionResult
}

private suspend fun <T> Task<T>.awaitTask(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) {
                continuation.resume(value)
            }
        }

        addOnFailureListener { error ->
            if (continuation.isActive) {
                continuation.resumeWith(Result.failure(error))
            }
        }

        addOnCanceledListener {
            continuation.cancel()
        }
    }

suspend fun obtainDriveAuthorization(
    context: Context,
    accountEmail: String? = null
): DriveAuthorizationResult {
    val requestBuilder = AuthorizationRequest.builder()
        .setRequestedScopes(
            listOf(
                Scope("https://www.googleapis.com/auth/drive.file")
            )
        )

    if (!accountEmail.isNullOrBlank() && accountEmail.contains("@")) {
        requestBuilder.setAccount(Account(accountEmail, "com.google"))
    }

    val request = requestBuilder.build()

    return try {
        val result: AuthorizationResult =
            Identity.getAuthorizationClient(context.applicationContext)
                .authorize(request)
                .awaitTask()

        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: return DriveAuthorizationResult.Unavailable(
                    IllegalStateException(
                        "Authorization requires user interaction but no PendingIntent was returned."
                    )
                )

            DriveAuthorizationResult.UserActionRequired(pendingIntent)
        } else {
            val token = result.accessToken
                ?.takeIf { it.isNotBlank() }

            if (token != null) {
                DriveAuthorizationResult.Authorized(token)
            } else {
                DriveAuthorizationResult.Unavailable(
                    IllegalStateException(
                        "Google authorization succeeded without returning an access token."
                    )
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DriveAuthorizationResult.Unavailable(e)
    }
}

class AndroidDriveSyncEngine(
    private val cloudSyncStore: CloudSyncStore,
    private val security: AndroidCloudSyncSecurity,
    private val deviceId: String,
    private val backfill: CloudSyncBackfill,
    private val drive: DriveVaultClient = DriveVaultClient(),
    val statusRepository: DriveSyncStatusRepository? = null
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    @Volatile
    private var latestSyncContext: Context? = null

    private val instantSyncTrigger = DebouncedSyncTrigger(
        scope = syncScope,
        onFailure = { error ->
            statusRepository?.updateStatus(
                DriveSyncState.FAILED,
                error.message ?: error.javaClass.simpleName
            )
        },
        action = {
            val context = latestSyncContext

            if (context != null && security.hasLocalMasterKey()) {
                performAuthorizedSync(context)
            }
        }
    )

    fun classifyFailure(cause: Throwable): DriveSyncExecutionResult {
        if (cause is DriveAuthException) {
            return DriveSyncExecutionResult.AuthRequired()
        }

        if (cause is DriveAuthorizationRequiredException) {
            return DriveSyncExecutionResult.AuthRequired(cause.pendingIntent)
        }

        if (cause is CancellationException) {
            throw cause
        }

        if (cause is DriveHttpException) {
            return if (cause.isTransient) {
                DriveSyncExecutionResult.TransientFailure(cause)
            } else {
                DriveSyncExecutionResult.PermanentFailure(cause)
            }
        }

        if (cause is SocketTimeoutException ||
            cause is UnknownHostException ||
            cause is IOException ||
            (cause is ApiException && (
                cause.statusCode == CommonStatusCodes.NETWORK_ERROR ||
                cause.statusCode == CommonStatusCodes.TIMEOUT ||
                cause.statusCode == CommonStatusCodes.INTERNAL_ERROR
            ))
        ) {
            return DriveSyncExecutionResult.TransientFailure(cause)
        }

        return DriveSyncExecutionResult.PermanentFailure(cause)
    }

    fun triggerInstantSync(context: Context) {
        if (!security.hasLocalMasterKey()) return

        latestSyncContext = context.applicationContext
        instantSyncTrigger.request()
    }

    suspend fun performAuthorizedSync(
        context: Context
    ): DriveSyncExecutionResult =
        syncMutex.withLock {
            performAuthorizedSyncLocked(context)
        }

    private suspend fun performAuthorizedSyncLocked(
        context: Context
    ): DriveSyncExecutionResult {
        if (!security.hasLocalMasterKey()) {
            val cause = IllegalStateException("FRIDAY cloud key is not initialized.")
            statusRepository?.updateStatus(DriveSyncState.FAILED, cause.message)
            return DriveSyncExecutionResult.PermanentFailure(cause)
        }

        statusRepository?.updateStatus(DriveSyncState.SYNCING)
        val savedEmail = statusRepository?.status?.value?.accountEmail

        return when (val authorization = obtainDriveAuthorization(context.applicationContext, savedEmail)) {
            is DriveAuthorizationResult.Authorized ->
                executeSyncWithToken(
                    context = context.applicationContext,
                    accessToken = authorization.accessToken,
                    retryAfter401 = true
                )

            is DriveAuthorizationResult.UserActionRequired -> {
                statusRepository?.updateStatus(
                    DriveSyncState.AUTH_REQUIRED,
                    "Google Drive authorization required."
                )
                DriveSyncExecutionResult.AuthRequired(authorization.pendingIntent)
            }

            is DriveAuthorizationResult.Unavailable -> {
                val failure = classifyFailure(authorization.cause)
                statusRepository?.updateStatus(
                    if (failure is DriveSyncExecutionResult.AuthRequired)
                        DriveSyncState.AUTH_REQUIRED else DriveSyncState.FAILED,
                    authorization.cause.message
                )
                failure
            }
        }
    }

    /**
     * Foreground sync entry point for DriveConnectionActivity.
     * The Activity obtains the token through the foreground consent flow,
     * then calls this method. A 401 triggers one further authorization attempt.
     */
    suspend fun performSyncWithAccessToken(
        context: Context,
        accessToken: String,
        onProgress: ((String) -> Unit)? = null
    ): DriveSyncExecutionResult {
        Log.i(TAG, "performSyncWithAccessToken waiting for syncMutex")
        return syncMutex.withLock {
            performSyncWithAccessTokenLocked(
                context = context,
                accessToken = accessToken,
                onProgress = onProgress
            )
        }
    }

    private suspend fun performSyncWithAccessTokenLocked(
        context: Context,
        accessToken: String,
        onProgress: ((String) -> Unit)? = null
    ): DriveSyncExecutionResult {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }

        if (!security.hasLocalMasterKey()) {
            val cause = IllegalStateException("FRIDAY cloud key is not initialized.")
            statusRepository?.updateStatus(DriveSyncState.FAILED, cause.message)
            return DriveSyncExecutionResult.PermanentFailure(cause)
        }

        statusRepository?.updateStatus(DriveSyncState.SYNCING)

        return executeSyncWithToken(
            context = context.applicationContext,
            accessToken = accessToken,
            retryAfter401 = true,
            onProgress = onProgress
        )
    }

    private suspend fun executeSyncWithToken(
        context: Context,
        accessToken: String,
        retryAfter401: Boolean,
        onProgress: ((String) -> Unit)? = null
    ): DriveSyncExecutionResult {
        try {
            val result = performSync(accessToken, onProgress)
            statusRepository?.updateStatus(DriveSyncState.SUCCESS)
            return DriveSyncExecutionResult.Success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (firstError: DriveAuthException) {
            if (!retryAfter401) {
                statusRepository?.updateStatus(
                    DriveSyncState.AUTH_REQUIRED,
                    firstError.message
                )
                return DriveSyncExecutionResult.AuthRequired()
            }

            // A 401 can occur after a long-running sync. Ask Google Identity
            // for a fresh token and retry the complete sync at most once.
            val savedEmail = statusRepository?.status?.value?.accountEmail
            return when (val authorization = obtainDriveAuthorization(context, savedEmail)) {
                is DriveAuthorizationResult.Authorized -> {
                    try {
                        val result = performSync(authorization.accessToken, onProgress)
                        statusRepository?.updateStatus(DriveSyncState.SUCCESS)
                        DriveSyncExecutionResult.Success(result)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (secondError: DriveAuthException) {
                        statusRepository?.updateStatus(
                            DriveSyncState.AUTH_REQUIRED,
                            "Google Drive rejected the renewed authorization."
                        )
                        DriveSyncExecutionResult.AuthRequired()
                    } catch (e: Exception) {
                        val failure = classifyFailure(e)
                        statusRepository?.updateStatus(
                            if (failure is DriveSyncExecutionResult.AuthRequired)
                                DriveSyncState.AUTH_REQUIRED else DriveSyncState.FAILED,
                            e.message ?: e.javaClass.simpleName
                        )
                        failure
                    }
                }

                is DriveAuthorizationResult.UserActionRequired -> {
                    statusRepository?.updateStatus(
                        DriveSyncState.AUTH_REQUIRED,
                        "Google Drive authorization required."
                    )
                    DriveSyncExecutionResult.AuthRequired(authorization.pendingIntent)
                }

                is DriveAuthorizationResult.Unavailable -> {
                    val failure = classifyFailure(authorization.cause)
                    statusRepository?.updateStatus(
                        if (failure is DriveSyncExecutionResult.AuthRequired)
                            DriveSyncState.AUTH_REQUIRED else DriveSyncState.FAILED,
                        authorization.cause.message
                    )
                    failure
                }
            }
        } catch (e: Exception) {
            val failure = classifyFailure(e)
            statusRepository?.updateStatus(
                if (failure is DriveSyncExecutionResult.AuthRequired)
                    DriveSyncState.AUTH_REQUIRED else DriveSyncState.FAILED,
                e.message ?: e.javaClass.simpleName
            )
            return failure
        }
    }

    fun clearDriveCache() {
        drive.clearFolderCache()
    }

    suspend fun resetCursor() = withContext(Dispatchers.IO) {
        cloudSyncStore.saveCursor(SyncCursor())
    }

    suspend fun hasRemoteRecoveryEnvelope(accessToken: String): Boolean = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank())
        val folderId = drive.ensureVaultFolder(accessToken)
        drive.findLatestRecoveryEnvelope(accessToken, folderId) != null
    }

    suspend fun backUpRecoveryKey(
        accessToken: String,
        passphrase: CharArray
    ): CloudSyncKeyEnvelope = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank())
        val startMs = System.currentTimeMillis()
        Log.i(TAG, "backUpRecoveryKey: creating recovery envelope")
        val envelope = security.createRecoveryEnvelope(passphrase)
        val folderId = drive.ensureVaultFolder(accessToken)
        val fileName = "${DriveVaultClient.RECOVERY_FILE_PREFIX}${envelope.createdAtMs}${DriveVaultClient.RECOVERY_FILE_SUFFIX}"
        val content = json.encodeToString(CloudSyncKeyEnvelope.serializer(), envelope)
        drive.uploadTextFile(
            accessToken = accessToken,
            folderId = folderId,
            fileName = fileName,
            content = content,
            appProperties = mapOf("fridayKind" to "key-envelope", "keyId" to envelope.keyId)
        )
        Log.i(TAG, "backUpRecoveryKey: uploaded envelope in ${System.currentTimeMillis() - startMs}ms")
        envelope
    }

    suspend fun restoreRecoveryKey(
        accessToken: String,
        passphrase: CharArray
    ): CloudSyncKeyEnvelope = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank())
        val startMs = System.currentTimeMillis()
        val folderId = drive.ensureVaultFolder(accessToken)
        val file = drive.findLatestRecoveryEnvelope(accessToken, folderId)
            ?: error("No FRIDAY recovery-key envelope was found in this Google Drive vault")
        val content = drive.downloadTextFile(accessToken, file.id)
        val envelope = json.decodeFromString(CloudSyncKeyEnvelope.serializer(), content)
        envelope.validate()
        security.restoreFromEnvelope(envelope, passphrase)
        Log.i(TAG, "restoreRecoveryKey: restored envelope in ${System.currentTimeMillis() - startMs}ms")
        envelope
    }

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

    suspend fun performSync(
        accessToken: String,
        onProgress: ((String) -> Unit)? = null
    ): DriveSyncResult =
        withContext(Dispatchers.IO) {
            require(accessToken.isNotBlank()) {
                "accessToken must not be blank"
            }
            check(security.hasLocalMasterKey()) {
                "FRIDAY cloud key is not initialized. Back up or restore the recovery key first."
            }

            val syncStartMs = System.currentTimeMillis()
            Log.i(TAG, "performSync: starting")
            onProgress?.invoke("Connecting to Google Drive vault...")
            val folderId = drive.ensureVaultFolder(accessToken)

            var backfilledRecords = 0
            var uploadSummary: UploadSummary? = null
            var downloadResult: Triple<Int, Int, Int>? = null

            var backfillFailure: Exception? = null
            var uploadFailure: Exception? = null
            var downloadFailure: Exception? = null

            // Legacy backfill.
            try {
                onProgress?.invoke("Preparing local records for encryption...")
                val backfillStartMs = System.currentTimeMillis()
                backfilledRecords = backfill.run().totalRecords
                Log.i(TAG, "performSync: backfill wrote $backfilledRecords records in ${System.currentTimeMillis() - backfillStartMs}ms")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "performSync: backfill failed: ${e.message}", e)
                backfillFailure = e
            }

            // Upload already-pending operations even if backfill failed.
            try {
                val uploadStartMs = System.currentTimeMillis()
                uploadSummary = uploadPendingOutbox(
                    accessToken = accessToken,
                    folderId = folderId,
                    onProgress = onProgress
                )
                Log.i(
                    TAG,
                    "performSync: uploaded ${uploadSummary.batches} batches (${uploadSummary.operations} ops) in ${System.currentTimeMillis() - uploadStartMs}ms"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "performSync: upload failed: ${e.message}", e)
                uploadFailure = e
            }

            // Always attempt download after the upload path attempts.
            try {
                val downloadStartMs = System.currentTimeMillis()
                downloadResult = downloadRemoteBatches(
                    accessToken = accessToken,
                    folderId = folderId,
                    recentlyUploadedBatchIds = uploadSummary?.uploadedBatchIds.orEmpty(),
                    onProgress = onProgress
                )
                Log.i(
                    TAG,
                    "performSync: downloaded ${downloadResult.first} batches (applied=${downloadResult.second}, skippedForeign=${downloadResult.third}) in ${System.currentTimeMillis() - downloadStartMs}ms"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "performSync: download failed: ${e.message}", e)
                downloadFailure = e
            }

            val failures = listOfNotNull(
                backfillFailure,
                uploadFailure,
                downloadFailure
            )

            if (failures.isNotEmpty()) {
                val primary = failures.firstOrNull {
                    it is DriveAuthException ||
                        it is DriveAuthorizationRequiredException
                } ?: failures.first()

                failures
                    .filter { it !== primary }
                    .forEach(primary::addSuppressed)

                throw primary
            }

            val uploaded = checkNotNull(uploadSummary)
            val downloaded = checkNotNull(downloadResult)
            Log.i(TAG, "performSync: completed in ${System.currentTimeMillis() - syncStartMs}ms")

            DriveSyncResult(
                backfilledRecords = backfilledRecords,
                uploadedBatches = uploaded.batches,
                uploadedOperations = uploaded.operations,
                downloadedBatches = downloaded.first,
                appliedOperations = downloaded.second,
                skippedForeignBatches = downloaded.third
            )
        }

    private suspend fun uploadPendingOutbox(
        accessToken: String,
        folderId: String,
        onProgress: ((String) -> Unit)? = null
    ): UploadSummary {
        val pending = cloudSyncStore.pendingOutbox(
            limit = MAX_OPERATIONS_PER_BATCH * MAX_BATCHES_PER_SYNC
        )

        if (pending.isEmpty()) return UploadSummary(0, 0, emptySet())

        // Snapshot and partition once. Every worker receives a distinct batch.
        val batches = pending.chunked(MAX_OPERATIONS_PER_BATCH).map { operations ->
            val batchId = StableCloudBatchId.from(deviceId, operations)

            SyncBatch(
                batchId = batchId,
                originDeviceId = deviceId,
                createdAtMs = System.currentTimeMillis(),
                operations = operations
            ).also { it.validate() }
        }

        onProgress?.invoke("Uploading encrypted data (0/${batches.size})...")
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
                                val encrypted = security.encryptBatch(batch)
                                val payload = json.encodeToString(
                                    EncryptedSyncPayload.serializer(),
                                    encrypted
                                )

                                val fileName =
                                    "${DriveVaultClient.BATCH_FILE_PREFIX}" +
                                        "${batch.batchId}" +
                                        "${DriveVaultClient.BATCH_FILE_SUFFIX}"

                                val existingFile = if (existingByName != null) {
                                    existingByName[fileName]
                                } else {
                                    drive.findTextFile(
                                        accessToken,
                                        folderId,
                                        fileName
                                    )
                                }

                                if (existingFile == null) {
                                    drive.uploadTextFile(
                                        accessToken = accessToken,
                                        folderId = folderId,
                                        fileName = fileName,
                                        content = payload,
                                        appProperties = mapOf(
                                            "fridayKind" to "sync-batch",
                                            "batchId" to batch.batchId
                                        )
                                    )
                                } else {
                                    // Recover safely if a previous upload completed
                                    // but its local acknowledgement did not.
                                    val previousJson = drive.downloadTextFile(
                                        accessToken,
                                        existingFile.id
                                    )

                                    val previousEncrypted = json.decodeFromString(
                                        EncryptedSyncPayload.serializer(),
                                        previousJson
                                    )

                                    val previousBatch =
                                        security.decryptBatch(previousEncrypted)

                                    check(previousBatch.batchId == batch.batchId) {
                                        "Existing Drive batch filename contains a different batch ID."
                                    }

                                    check(
                                        previousBatch.operations
                                            .map { it.operationId }.toSet() ==
                                        batch.operations
                                            .map { it.operationId }.toSet()
                                    ) {
                                        "Existing Drive batch does not contain the expected outbox operations."
                                    }
                                }

                                // Acknowledge only this successfully uploaded batch.
                                cloudSyncStore.markUploaded(
                                    operationIds = batch.operations.map { it.operationId },
                                    batchId = batch.batchId,
                                    uploadedAtMs = System.currentTimeMillis()
                                )

                                val done = completedCount.incrementAndGet()
                                onProgress?.invoke("Uploading encrypted data ($done/${batches.size})...")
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
            val primary = failures.firstOrNull {
                it is DriveAuthException ||
                    it is DriveAuthorizationRequiredException
            } ?: failures.first()

            failures
                .filter { it !== primary }
                .forEach(primary::addSuppressed)

            throw primary
        }

        val uploadedPairs = outcomes.map { it.getOrThrow() }
        return UploadSummary(
            batches = uploadedPairs.size,
            operations = uploadedPairs.sumOf { it.second },
            uploadedBatchIds = uploadedPairs.mapTo(mutableSetOf()) { it.first }
        )
    }

    private suspend fun downloadRemoteBatches(
        accessToken: String,
        folderId: String,
        recentlyUploadedBatchIds: Set<String> = emptySet(),
        onProgress: ((String) -> Unit)? = null
    ): Triple<Int, Int, Int> {
        onProgress?.invoke("Checking for changes from other devices...")
        val currentCursor = cloudSyncStore.readCursor()
        var activeFolderId = folderId

        val files: List<DriveVaultFile>
        val nextPageToken: String
        val pageToken = currentCursor.drivePageToken

        if (pageToken == null) {
            // Establish checkpoint BEFORE baseline scan.
            val startToken = drive.fetchStartPageToken(accessToken)
            files = drive.listBatchFiles(accessToken, activeFolderId)
            nextPageToken = startToken
        } else {
            val changesResult = try {
                drive.fetchChanges(
                    accessToken = accessToken,
                    pageToken = pageToken,
                    folderId = activeFolderId
                )
            } catch (e: DriveHttpException) {
                if (e.statusCode == 410 || e.statusCode == 404) {
                    if (e.statusCode == 404) {
                        drive.clearFolderCache()
                        activeFolderId = drive.ensureVaultFolder(accessToken)
                    }
                    // HTTP 410/404: Page token expired or folder moved. Perform baseline recovery.
                    val startToken = drive.fetchStartPageToken(accessToken)
                    val baselineFiles = drive.listBatchFiles(accessToken, activeFolderId)
                    DriveChangesResult(baselineFiles, startToken)
                } else {
                    throw e
                }
            }

            files = changesResult.newFiles
            nextPageToken = changesResult.newPageToken
        }

        var downloaded = 0
        var applied = 0
        var skippedForeign = 0

        // A file can appear more than once in a Changes API response.
        // Skip batches this device literally just uploaded in the same performSync pass.
        val uniqueFiles = files
            .filter {
                it.name.startsWith(DriveVaultClient.BATCH_FILE_PREFIX) &&
                    it.name.endsWith(DriveVaultClient.BATCH_FILE_SUFFIX)
            }
            .distinctBy { it.id }
            .filter { file ->
                val batchId = file.name
                    .removePrefix(DriveVaultClient.BATCH_FILE_PREFIX)
                    .removeSuffix(DriveVaultClient.BATCH_FILE_SUFFIX)
                batchId !in recentlyUploadedBatchIds
            }

        if (uniqueFiles.isNotEmpty()) {
            onProgress?.invoke("Downloading remote updates (0/${uniqueFiles.size})...")
            val semaphore = Semaphore(DOWNLOAD_CONCURRENCY)
            val fetchedCount = AtomicInteger(0)

            for (chunk in uniqueFiles.chunked(DOWNLOAD_CHUNK_SIZE)) {
                val fetchedChunk = supervisorScope {
                    chunk.map { file ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val content = try {
                                    drive.downloadTextFile(
                                        accessToken = accessToken,
                                        fileId = file.id
                                    )
                                } catch (e: DriveHttpException) {
                                    if (e.statusCode == 404) return@withPermit RemoteBatchFetch.Missing else throw e
                                }

                                val encrypted = json.decodeFromString(
                                    EncryptedSyncPayload.serializer(),
                                    content
                                )

                                val batch = try {
                                    security.decryptBatch(encrypted)
                                } catch (_: ForeignSyncKeyException) {
                                    return@withPermit RemoteBatchFetch.ForeignKey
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
                        RemoteBatchFetch.ForeignKey -> skippedForeign++
                        is RemoteBatchFetch.Decrypted -> {
                            // Keep the old page token during ingestion of remote batches.
                            val result = cloudSyncStore.ingestRemoteBatch(
                                batch = item.batch,
                                nextCursor = currentCursor.copy(
                                    lastSuccessfulSyncAtMs = System.currentTimeMillis()
                                )
                            )
                            downloaded++
                            applied += result.appliedOperations
                        }
                    }
                }
            }
        }

        // Commit the new checkpoint cursor ONLY after successful processing of all changed files.
        cloudSyncStore.saveCursor(
            SyncCursor(
                drivePageToken = nextPageToken,
                lastSuccessfulSyncAtMs = System.currentTimeMillis()
            )
        )

        return Triple(downloaded, applied, skippedForeign)
    }


    /**
     * Deletes all FRIDAY_Vault batch and recovery files from Google Drive, then wipes the
     * local master key. Called by the UI's "Delete everything" option.
     * Best-effort: local key is wiped even if the Drive deletion partially fails.
     */
    suspend fun deleteVaultAndLocalKey(accessToken: String) = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank())
        try {
            val folderId = drive.ensureVaultFolder(accessToken)
            val batchFiles = drive.listBatchFiles(accessToken, folderId)
            val envelopeFiles = drive.listRecoveryEnvelopes(accessToken, folderId)
            for (file in batchFiles + envelopeFiles) {
                runCatching { drive.deleteFile(accessToken, file.id) }
            }
            drive.clearFolderCache()
        } finally {
            security.deleteLocalKey()
        }
    }

    companion object {
        private const val TAG = "FridayDriveSync"
        private const val UPLOAD_CONCURRENCY = 3
        private const val DOWNLOAD_CONCURRENCY = 4
        private const val DOWNLOAD_CHUNK_SIZE = 8
        private const val MAX_OPERATIONS_PER_BATCH = 200
        private const val MAX_BATCHES_PER_SYNC = 50
    }
}
