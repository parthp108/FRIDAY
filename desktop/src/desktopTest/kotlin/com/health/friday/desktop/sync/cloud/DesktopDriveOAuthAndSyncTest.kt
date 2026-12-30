package com.health.friday.desktop.sync.cloud

import com.health.friday.desktop.repository.HealthRepository
import com.health.friday.desktop.repository.NutritionRepository
import com.health.friday.desktop.repository.TasksRepository
import com.health.friday.desktop.sync.drive.DesktopDriveOAuthCredentials
import com.health.friday.desktop.sync.drive.DesktopDriveOAuthStore
import com.health.friday.shared.protocol.HlcTimestamp
import com.health.friday.shared.sync.cloud.CloudSyncEntityTypes
import com.health.friday.shared.sync.cloud.CloudSyncMutationFactory
import com.health.friday.shared.sync.cloud.SyncBatch
import com.health.friday.shared.sync.cloud.SyncCursor
import com.health.friday.shared.sync.cloud.SyncOperation
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDriveOAuthAndSyncTest {

    @Test
    fun oauthStoreRetainsClientConfigAndEmailAcrossDisconnect() {
        val dir = Files.createTempDirectory("friday-desktop-oauth-store")
        try {
            val fileStore = DpapiFileStore(dir.resolve("oauth.dpapi"), TestDpapiProtector())
            val oauthStore = DesktopDriveOAuthStore(fileStore)

            oauthStore.save(
                DesktopDriveOAuthCredentials(
                    clientId = "client-123.apps.googleusercontent.com",
                    clientSecret = "secret-abc",
                    refreshToken = "refresh-token-1",
                    accountEmail = "parth@gmail.com"
                )
            )

            val loaded = oauthStore.load()
            assertNotNull(loaded)
            assertEquals("parth@gmail.com", loaded.accountEmail)
            assertEquals("refresh-token-1", loaded.refreshToken)

            oauthStore.clearAuthorization()
            assertNull(oauthStore.load())
            val retainedClient = oauthStore.loadClientConfig()
            assertNotNull(retainedClient)
            assertEquals("client-123.apps.googleusercontent.com", retainedClient.clientId)
            assertEquals("secret-abc", retainedClient.clientSecret)

            oauthStore.clear()
            assertNull(oauthStore.loadClientConfig())
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun phoneTaskReflectsOnDesktopWithoutOutboxEcho_andDesktopTaskEnqueuesForDrive() = runBlocking {
        val dir = Files.createTempDirectory("friday-desktop-two-way")
        try {
            val nutritionRepo = NutritionRepository { }
            val healthRepo = HealthRepository { }
            val tasksRepo = TasksRepository { }
            val applier = DesktopCloudSyncRemoteApplier(
                nutritionRepository = nutritionRepo,
                healthRepository = healthRepo,
                tasksRepository = tasksRepo
            )
            var enqueuedTriggerCount = 0
            val store = DesktopCloudSyncStore(
                deviceId = "desktop-node",
                remoteApplier = applier,
                fileStore = DpapiFileStore(dir.resolve("sync.dpapi"), TestDpapiProtector()),
                onOperationEnqueued = { enqueuedTriggerCount++ }
            )

            val phoneMutation = CloudSyncMutationFactory.createTaskOrGoalMutation(
                rawTitle = "Buy coffee",
                nowMs = 1_700_000_000_000L,
                idGenerator = { "todo-phone-1" }
            )!!
            val phoneOp = SyncOperation.newUpsert(
                deviceId = "android-node",
                entityType = phoneMutation.entityType,
                entityId = phoneMutation.entityId,
                hlc = HlcTimestamp(1_700_000_000_000L, 0, "android-node").encode(),
                createdAtMs = 1_700_000_000_000L,
                payload = phoneMutation.payload
            )
            val batch = SyncBatch(
                batchId = "batch-from-phone",
                originDeviceId = "android-node",
                createdAtMs = 1_700_000_000_000L,
                operations = listOf(phoneOp)
            )

            val ingestResult = store.ingestRemoteBatch(batch, SyncCursor("token-1", 1_700_000_000_500L))
            assertEquals(1, ingestResult.appliedOperations)
            assertEquals(listOf("Buy coffee"), tasksRepo.tasks.value.map { it.title })
            assertTrue(store.pendingOutbox(50).isEmpty())
            assertEquals(0, enqueuedTriggerCount)

            val desktopMutation = CloudSyncMutationFactory.createTaskOrGoalMutation(
                rawTitle = "Finish desktop build",
                nowMs = 1_700_000_001_000L,
                idGenerator = { "todo-desktop-1" }
            )!!
            store.enqueueLocalUpsert(
                entityType = CloudSyncEntityTypes.TODO,
                entityId = desktopMutation.entityId,
                payload = desktopMutation.payload,
                createdAtMs = 1_700_000_001_000L
            )

            assertEquals(setOf("Buy coffee", "Finish desktop build"), tasksRepo.tasks.value.map { it.title }.toSet())
            assertEquals(1, store.pendingOutbox(50).size)
            assertEquals(1, enqueuedTriggerCount)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun recoveryEnvelopeRoundTripDecryptsPhoneBatchOnDesktop() {
        val security = DesktopCloudSyncSecurity()
        val (phoneKey, envelope) = security.createNewMasterKey("my-secret-passphrase".toCharArray())
        val restoredKey = security.restoreMasterKey(envelope, "my-secret-passphrase".toCharArray())
        try {
            val op = SyncOperation.newUpsert(
                deviceId = "android-node",
                entityType = CloudSyncEntityTypes.TODO,
                entityId = "todo-1",
                hlc = HlcTimestamp(1_700_000_000_000L, 0, "android-node").encode(),
                createdAtMs = 1_700_000_000_000L,
                payload = CloudSyncMutationFactory.createTaskOrGoalMutation(
                    rawTitle = "Coffee",
                    nowMs = 1_700_000_000_000L,
                    idGenerator = { "todo-1" }
                )!!.payload
            )
            val batch = SyncBatch(
                batchId = "b-1",
                originDeviceId = "android-node",
                createdAtMs = 1_700_000_000_000L,
                operations = listOf(op)
            )
            val encrypted = security.encryptBatch(batch, phoneKey)
            val decrypted = security.decryptBatch(encrypted, restoredKey)
            assertEquals(batch, decrypted)
        } finally {
            phoneKey.destroy()
            restoredKey.destroy()
        }
    }

    private class TestDpapiProtector : DpapiProtector {
        override fun protect(plaintext: ByteArray): ByteArray = plaintext.copyOf()
        override fun unprotect(ciphertext: ByteArray): ByteArray = ciphertext.copyOf()
    }
}
