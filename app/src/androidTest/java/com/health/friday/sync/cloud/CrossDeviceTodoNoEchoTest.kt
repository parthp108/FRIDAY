package com.health.friday.sync.cloud

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.health.friday.data.local.FridayDatabase
import com.health.friday.shared.sync.cloud.SyncBatch
import com.health.friday.shared.sync.cloud.SyncCursor
import com.health.friday.tasks.TodoRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CrossDeviceTodoNoEchoTest {

    @Test
    fun todoAddedOnPhone1SyncsToPhone2WithoutEchoOrChainReaction() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbNameA = "sync-phone1-${UUID.randomUUID()}.db"
        val dbNameB = "sync-phone2-${UUID.randomUUID()}.db"

        val dbA = Room.databaseBuilder(context, FridayDatabase::class.java, dbNameA)
            .allowMainThreadQueries()
            .build()
        val dbB = Room.databaseBuilder(context, FridayDatabase::class.java, dbNameB)
            .allowMainThreadQueries()
            .build()

        try {
            val clockA = AndroidHybridLogicalClock(dbA, dbA.cloudSyncDao(), "phone-1")
            val writerA = AndroidCloudSyncWriter(dbA, dbA.cloudSyncDao(), clockA, "phone-1")
            val storeA = AndroidCloudSyncStore(
                database = dbA,
                dao = dbA.cloudSyncDao(),
                remoteApplier = RoomCloudSyncRemoteApplier(dbA, clockA)
            )
            val todosA = TodoRepository(dbA.todoDao(), writerA)

            val clockB = AndroidHybridLogicalClock(dbB, dbB.cloudSyncDao(), "phone-2")
            val writerB = AndroidCloudSyncWriter(dbB, dbB.cloudSyncDao(), clockB, "phone-2")
            val storeB = AndroidCloudSyncStore(
                database = dbB,
                dao = dbB.cloudSyncDao(),
                remoteApplier = RoomCloudSyncRemoteApplier(dbB, clockB)
            )
            val backfillB = CloudSyncBackfill(dbB, writerB)

            // 1. User adds "i wanna have coffee" on Phone 1
            val created = todosA.addTodo("i wanna have coffee")!!
            val pendingA = storeA.pendingOutbox(50)
            assertEquals(1, pendingA.size)

            val batch = SyncBatch(
                batchId = StableCloudBatchId.from("phone-1", pendingA),
                originDeviceId = "phone-1",
                createdAtMs = System.currentTimeMillis(),
                operations = pendingA
            )
            storeA.markUploaded(pendingA.map { it.operationId }, batch.batchId, System.currentTimeMillis())

            // 2. Phone 2 downloads and ingests batch
            val resultB = storeB.ingestRemoteBatch(batch, SyncCursor("token-2", System.currentTimeMillis()))
            assertEquals(1, resultB.appliedOperations)
            assertEquals(0, resultB.duplicateOperations)

            val todosOnPhone2 = dbB.todoDao().getAll().first()
            assertEquals(1, todosOnPhone2.size)
            assertEquals("i wanna have coffee", todosOnPhone2.first().title)
            assertEquals(created.syncId, todosOnPhone2.first().syncId)

            // 3. Phone 2 MUST have 0 pending outbox operations (no echo back to Drive)
            assertTrue(storeB.pendingOutbox(50).isEmpty())

            // 4. Phone 2 running backfill MUST skip synced remote items (0 echo operations)
            val backfillReport = backfillB.run()
            assertEquals(0, backfillReport.todos)
            assertTrue(storeB.pendingOutbox(50).isEmpty())

            // 5. Re-ingesting the same batch on Phone 2 is a no-op
            val replayB = storeB.ingestRemoteBatch(batch, SyncCursor("token-3", System.currentTimeMillis()))
            assertEquals(0, replayB.appliedOperations)
            assertEquals(1, replayB.duplicateOperations)
            assertTrue(storeB.pendingOutbox(50).isEmpty())

            // 6. Phone 1 seeing its own uploaded batch in Drive Changes does NOT duplicate or re-enqueue
            val echoA = storeA.ingestRemoteBatch(batch, SyncCursor("token-4", System.currentTimeMillis()))
            assertEquals(0, echoA.appliedOperations)
            assertTrue(storeA.pendingOutbox(50).isEmpty())
            assertEquals(1, dbA.todoDao().getAll().first().size)
        } finally {
            dbA.close()
            dbB.close()
            context.deleteDatabase(dbNameA)
            context.deleteDatabase(dbNameB)
        }
    }
}
