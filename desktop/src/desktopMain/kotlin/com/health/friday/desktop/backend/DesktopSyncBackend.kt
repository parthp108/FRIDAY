package com.health.friday.desktop.backend

import com.health.friday.desktop.bridge.DesktopIdentity
import com.health.friday.desktop.repository.HealthArchiveRepository
import com.health.friday.desktop.repository.HealthRepository
import com.health.friday.desktop.repository.NutritionRepository
import com.health.friday.desktop.repository.TasksRepository
import com.health.friday.desktop.sync.cloud.DesktopCloudSyncRemoteApplier
import com.health.friday.desktop.sync.cloud.DesktopCloudSyncRuntime
import com.health.friday.desktop.sync.cloud.DesktopDriveConnectOutcome
import com.health.friday.desktop.sync.cloud.DesktopDriveSyncResult
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.CloudSyncEntityTypes
import com.health.friday.shared.sync.cloud.CloudSyncMutation
import com.health.friday.shared.sync.cloud.CloudSyncMutationFactory
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Desktop encrypted sync & mutation backend. Owns outbox writes, remote projection wiring,
 * and Google Drive vault lifecycle without any UI dependencies.
 */
class DesktopSyncBackend(
    nutritionRepo: NutritionRepository,
    healthRepo: HealthRepository,
    tasksRepo: TasksRepository,
    healthArchiveRepo: HealthArchiveRepository,
    deviceId: String = DesktopIdentity.deviceId,
    private val onError: (String) -> Unit,
    val cloudSyncRuntime: DesktopCloudSyncRuntime = DesktopCloudSyncRuntime(
        deviceId = deviceId,
        remoteApplier = DesktopCloudSyncRemoteApplier(
            nutritionRepository = nutritionRepo,
            healthRepository = healthRepo,
            tasksRepository = tasksRepo,
            healthArchiveRepository = healthArchiveRepo
        ),
        onStateCorrupted = { msg -> onError(msg) }
    )
) {
    val isDriveConnected: Boolean
        get() = cloudSyncRuntime.recoveryService.hasSavedAuthorization() &&
            cloudSyncRuntime.recoveryService.hasLocalMasterKey()

    val hasDriveAuthorization: Boolean
        get() = cloudSyncRuntime.recoveryService.hasSavedAuthorization()

    val hasSavedDriveClientConfig: Boolean
        get() = cloudSyncRuntime.recoveryService.hasSavedClientConfig()

    val syncStatus: StateFlow<DesktopSyncStatus> = cloudSyncRuntime.syncStatus

    fun startBackgroundSync(scope: CoroutineScope) {
        cloudSyncRuntime.startBackgroundSync(scope)
    }

    fun addTask(title: String, scope: CoroutineScope) {
        val mutation = CloudSyncMutationFactory.createTaskOrGoalMutation(
            rawTitle = title,
            nowMs = System.currentTimeMillis()
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun toggleTask(task: FridayTaskDto, scope: CoroutineScope) {
        val mutation = CloudSyncMutationFactory.toggleTaskMutation(
            task = task,
            nowMs = System.currentTimeMillis()
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun toggleGoal(goal: GoalSyncPayload, scope: CoroutineScope) {
        val mutation = CloudSyncMutationFactory.toggleGoalMutation(goal) ?: return
        enqueueMutation(mutation, scope)
    }

    fun logMeal(
        name: String,
        calories: Int,
        protein: Float,
        carbs: Float,
        fat: Float,
        scope: CoroutineScope
    ) {
        val mutation = CloudSyncMutationFactory.createMealMutation(
            name = name,
            calories = calories,
            protein = protein,
            carbs = carbs,
            fat = fat,
            nowMs = System.currentTimeMillis()
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun addWater(amountMl: Int, scope: CoroutineScope) {
        val mutation = CloudSyncMutationFactory.createWaterMutation(
            amountMl = amountMl,
            nowMs = System.currentTimeMillis()
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun addJournalEntry(text: String, scope: CoroutineScope): CloudSyncMutation? {
        val mutation = CloudSyncMutationFactory.createJournalMutation(
            text = text,
            nowMs = System.currentTimeMillis()
        ) ?: return null
        enqueueMutation(mutation, scope)
        return mutation
    }

    fun updateJournalEntry(
        syncId: String,
        text: String,
        feedback: String?,
        createdAt: Long,
        scope: CoroutineScope
    ) {
        val mutation = CloudSyncMutationFactory.updateJournalMutation(
            syncId = syncId,
            text = text,
            feedback = feedback,
            createdAt = createdAt
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun deleteJournalEntry(entryId: String, scope: CoroutineScope) =
        enqueueDelete(CloudSyncEntityTypes.JOURNAL_ENTRY, entryId, "Journal deletion", scope)

    fun deleteTask(taskId: String, scope: CoroutineScope) =
        enqueueDelete(CloudSyncEntityTypes.TODO, taskId, "Task deletion", scope)

    fun deleteMeal(mealId: String, scope: CoroutineScope) =
        enqueueDelete(CloudSyncEntityTypes.MEAL, mealId, "Meal deletion", scope)

    fun deleteWaterEntry(entryId: String, scope: CoroutineScope) =
        enqueueDelete(CloudSyncEntityTypes.WATER_ENTRY, entryId, "Water deletion", scope)

    fun addReminder(
        title: String,
        timeMillis: Long,
        repeatDaily: Boolean = false,
        scope: CoroutineScope
    ) {
        val mutation = CloudSyncMutationFactory.createReminderMutation(
            title = title,
            timeMillis = timeMillis,
            repeatDaily = repeatDaily
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun toggleReminder(reminder: FridayReminderDto, scope: CoroutineScope) {
        val nextEnabled = reminder.isTriggered // isTriggered == !enabled
        val mutation = CloudSyncMutationFactory.updateReminderMutation(
            syncId = reminder.id,
            title = reminder.message,
            timeMillis = reminder.timeMillis,
            enabled = nextEnabled,
            repeatDaily = reminder.isRecurring
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun updateReminder(
        syncId: String,
        title: String,
        timeMillis: Long,
        enabled: Boolean,
        repeatDaily: Boolean,
        scope: CoroutineScope
    ) {
        val mutation = CloudSyncMutationFactory.updateReminderMutation(
            syncId = syncId,
            title = title,
            timeMillis = timeMillis,
            enabled = enabled,
            repeatDaily = repeatDaily
        ) ?: return
        enqueueMutation(mutation, scope)
    }

    fun deleteReminder(reminderId: String, scope: CoroutineScope) =
        enqueueDelete(CloudSyncEntityTypes.REMINDER, reminderId, "Reminder deletion", scope)

    suspend fun connectGoogleDrive(credentialsFile: File? = null): DesktopDriveConnectOutcome =
        cloudSyncRuntime.connectAndInspectVault(credentialsFile)

    suspend fun checkDriveBackupExists(): Boolean =
        cloudSyncRuntime.checkRemoteBackup()

    suspend fun createDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        cloudSyncRuntime.createKeyAndSync(passphrase)

    suspend fun restoreDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        cloudSyncRuntime.restoreKeyAndSync(passphrase)

    fun disconnectGoogleDrive(): String =
        cloudSyncRuntime.disconnectGoogleDrive()

    suspend fun resetLocalDriveKey(): String =
        cloudSyncRuntime.resetLocalKey()

    suspend fun syncGoogleDrive(): DesktopDriveSyncResult =
        cloudSyncRuntime.runSync()

    private fun enqueueMutation(mutation: CloudSyncMutation, scope: CoroutineScope) {
        scope.launch {
            runCatching {
                cloudSyncRuntime.store.enqueueLocalUpsert(
                    mutation.entityType,
                    mutation.entityId,
                    mutation.payload
                )
            }.onFailure { error ->
                onError(
                    "${mutation.label} could not be saved to FRIDAY's encrypted sync store: " +
                        (error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }

    private fun enqueueDelete(
        entityType: String,
        entityId: String,
        label: String,
        scope: CoroutineScope
    ) {
        if (entityId.isBlank()) return
        scope.launch {
            runCatching {
                cloudSyncRuntime.store.enqueueLocalDelete(entityType, entityId)
            }.onFailure { error ->
                onError(
                    "$label could not be saved to FRIDAY's encrypted sync store: " +
                        (error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }
}
