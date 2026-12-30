package com.health.friday.desktop.sync.cloud

import com.health.friday.desktop.repository.HealthRepository
import com.health.friday.desktop.repository.NutritionRepository
import com.health.friday.desktop.repository.TasksRepository
import com.health.friday.shared.protocol.HlcTimestamp
import com.health.friday.shared.sync.cloud.CloudSyncEntityTypes
import com.health.friday.shared.sync.cloud.CloudSyncMutationFactory
import com.health.friday.shared.sync.cloud.ReminderSyncPayload
import com.health.friday.shared.sync.cloud.SyncBatch
import com.health.friday.shared.sync.cloud.SyncCursor
import com.health.friday.shared.sync.cloud.SyncOperation
import com.health.friday.shared.sync.cloud.SyncOperationType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopReminderSyncProjectionTest {

    @Test
    fun reminderMutationFactoryBuildsValidCreateAndUpdatePayloads() {
        val created = CloudSyncMutationFactory.createReminderMutation(
            title = "Hydrate now",
            timeMillis = 1_750_000_000_000L,
            repeatDaily = true,
            idGenerator = { "rem-1" }
        )
        assertNotNull(created)
        assertEquals(CloudSyncEntityTypes.REMINDER, created.entityType)
        assertEquals("rem-1", created.entityId)
        assertEquals("Hydrate now", created.payload["title"]?.jsonPrimitive?.content)
        assertEquals(true, created.payload["repeatDaily"]?.jsonPrimitive?.boolean)
        assertEquals(true, created.payload["enabled"]?.jsonPrimitive?.boolean)

        val updated = CloudSyncMutationFactory.updateReminderMutation(
            syncId = "rem-1",
            title = "Hydrate now",
            timeMillis = 1_750_000_000_000L,
            enabled = false,
            repeatDaily = true
        )
        assertNotNull(updated)
        assertEquals(false, updated.payload["enabled"]?.jsonPrimitive?.boolean)
    }

    @Test
    fun remoteReminderUpsertAndDeleteProjectIntoDesktopTasksRepository() = runBlocking {
        val dir = Files.createTempDirectory("friday-reminder-projection")
        val fileStore = DpapiFileStore(dir.resolve("state.dpapi"), TestProtector())
        val tasks = TasksRepository { }
        val applier = DesktopCloudSyncRemoteApplier(
            nutritionRepository = NutritionRepository { },
            healthRepository = HealthRepository { },
            tasksRepository = tasks
        )
        try {
            val store = DesktopCloudSyncStore(
                deviceId = "desktop-node",
                remoteApplier = applier,
                fileStore = fileStore
            )
            val now = System.currentTimeMillis()
            val json = Json { encodeDefaults = true }
            val payload = ReminderSyncPayload(
                syncId = "rem-remote-1",
                title = "Stretch break",
                timeMillis = now + 60_000L,
                enabled = true,
                repeatDaily = false
            )
            val upsertOp = SyncOperation(
                operationId = "op-rem-1",
                originDeviceId = "android-node",
                entityType = CloudSyncEntityTypes.REMINDER,
                entityId = payload.syncId,
                operationType = SyncOperationType.UPSERT,
                hlc = HlcTimestamp(now, 1, "android-node").encode(),
                createdAtMs = now,
                payload = json.encodeToJsonElement(ReminderSyncPayload.serializer(), payload).jsonObject
            )
            store.ingestRemoteBatch(
                SyncBatch(
                    batchId = "batch-rem-1",
                    originDeviceId = "android-node",
                    createdAtMs = now,
                    operations = listOf(upsertOp)
                ),
                SyncCursor(lastSuccessfulSyncAtMs = now)
            )
            assertEquals(1, tasks.reminders.value.size)
            assertEquals("Stretch break", tasks.reminders.value.first().message)
            assertEquals(false, tasks.reminders.value.first().isTriggered)

            val deleteOp = SyncOperation.newDelete(
                deviceId = "android-node",
                entityType = CloudSyncEntityTypes.REMINDER,
                entityId = payload.syncId,
                hlc = HlcTimestamp(now + 100, 1, "android-node").encode(),
                createdAtMs = now + 100
            )
            store.ingestRemoteBatch(
                SyncBatch(
                    batchId = "batch-rem-2",
                    originDeviceId = "android-node",
                    createdAtMs = now + 100,
                    operations = listOf(deleteOp)
                ),
                SyncCursor(lastSuccessfulSyncAtMs = now + 100)
            )
            assertTrue(tasks.reminders.value.isEmpty())
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private class TestProtector : DpapiProtector {
        override fun protect(plaintext: ByteArray): ByteArray = plaintext.copyOf()
        override fun unprotect(ciphertext: ByteArray): ByteArray = ciphertext.copyOf()
    }
}
