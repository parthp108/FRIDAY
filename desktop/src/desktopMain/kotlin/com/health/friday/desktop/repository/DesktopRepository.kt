package com.health.friday.desktop.repository

import com.health.friday.desktop.ai.DesktopAiClient
import com.health.friday.desktop.backend.DesktopChatBackend
import com.health.friday.desktop.backend.DesktopExecutiveSnapshot
import com.health.friday.desktop.backend.DesktopSyncBackend
import com.health.friday.desktop.sync.cloud.DesktopDriveConnectOutcome
import com.health.friday.desktop.sync.cloud.DesktopDriveSyncResult
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.desktop.tools.DesktopGoalsTool
import com.health.friday.desktop.tools.DesktopHealthSummaryTool
import com.health.friday.desktop.tools.DesktopJournalTool
import com.health.friday.desktop.tools.DesktopNutritionTool
import com.health.friday.desktop.tools.DesktopReminderTool
import com.health.friday.desktop.tools.DesktopSystemInfoTool
import com.health.friday.desktop.tools.DesktopTasksTool
import com.health.friday.shared.ai.LocalOllamaClient
import com.health.friday.shared.ai.SharedAiOrchestrator
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import com.health.friday.shared.tools.WebSearchTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.awt.Toolkit
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin facade coordinating Desktop's separated feature repositories, [DesktopChatBackend],
 * and [DesktopSyncBackend] for the Desktop presentation layer.
 */
class DesktopRepository(
    val orchestrator: SharedAiOrchestrator,
    private val ollamaClient: LocalOllamaClient = LocalOllamaClient(),
    private val aiClient: DesktopAiClient = DesktopAiClient(orchestrator, ollamaClient)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val webSearchTool = WebSearchTool()
    private val reminderMonitorStarted = AtomicBoolean(false)

    /** One-line banner shown in the UI (read-only rejections or sync write failures). */
    val notice = MutableStateFlow<String?>(null)

    /** Active due reminder popup banner on Windows Desktop. */
    val dueReminderAlert = MutableStateFlow<FridayReminderDto?>(null)

    private fun readOnly(action: String) {
        notice.value = "$action isn't available yet on Desktop."
    }

    fun clearNotice() {
        notice.value = null
    }

    fun dismissDueReminderAlert() {
        dueReminderAlert.value = null
    }

    val nutritionRepo = NutritionRepository(this::readOnly)
    val healthRepo = HealthRepository(this::readOnly)
    val tasksRepo = TasksRepository(this::readOnly)
    val healthArchiveRepo = HealthArchiveRepository()

    val syncBackend = DesktopSyncBackend(
        nutritionRepo = nutritionRepo,
        healthRepo = healthRepo,
        tasksRepo = tasksRepo,
        healthArchiveRepo = healthArchiveRepo,
        onError = { message -> notice.value = message }
    )

    val chatBackend = DesktopChatBackend(
        orchestrator = orchestrator,
        ollamaClient = ollamaClient,
        aiClient = aiClient,
        webSearchTool = webSearchTool,
        snapshotProvider = {
            DesktopExecutiveSnapshot(
                meals = nutritionRepo.meals.value,
                signals = healthRepo.signals.value,
                tasks = tasksRepo.tasks.value
            )
        }
    )

    init {
        orchestrator.registerTool(
            DesktopTasksTool(
                getTasks = { tasksRepo.tasks.value },
                onAddTask = { addTask(it) },
                onToggleTask = { toggleTask(it) }
            )
        )
        orchestrator.registerTool(
            DesktopNutritionTool(
                getTodayMeals = { nutritionRepo.meals.value.todayMeals() },
                getSignals = { healthRepo.signals.value },
                onLogMeal = { n, cal, p, c, f -> logMeal(n, cal, p, c, f) },
                onAddWater = { addWater(it) }
            )
        )
        orchestrator.registerTool(
            DesktopReminderTool(
                getReminders = { tasksRepo.reminders.value },
                onAddReminder = { title, ms, daily -> addReminder(title, ms, daily) }
            )
        )
        orchestrator.registerTool(DesktopSystemInfoTool())
        orchestrator.registerTool(
            DesktopGoalsTool(
                getGoals = { tasksRepo.goals.value },
                onAddGoal = { addGoal(it) },
                onToggleGoal = { toggleGoal(it) }
            )
        )
        orchestrator.registerTool(
            DesktopJournalTool(
                getEntries = { tasksRepo.journalEntries.value },
                onAddEntry = { addJournalEntry(it) }
            )
        )
        orchestrator.registerTool(
            DesktopHealthSummaryTool(
                getSignals = { healthRepo.signals.value },
                getArchiveRecords = { healthArchiveRepo.records.value }
            )
        )
    }

    val cloudSyncRuntime get() = syncBackend.cloudSyncRuntime

    val sessions get() = chatBackend.sessions
    val currentSessionId get() = chatBackend.currentSessionId
    val messages get() = chatBackend.messages
    val apiKey get() = chatBackend.apiKey
    val personaStyle get() = chatBackend.personaStyle
    val localModelName get() = chatBackend.localModelName

    val meals = nutritionRepo.meals
    val dailySignals = healthRepo.signals
    val cloudWaterEntries = healthRepo.cloudWaterEntries
    val tasks = tasksRepo.tasks
    val goals = tasksRepo.goals
    val journalEntries = tasksRepo.journalEntries
    val healthArchiveRecords = healthArchiveRepo.records
    val reminders = tasksRepo.reminders

    fun initSync() {
        syncBackend.startBackgroundSync(scope)
        startReminderMonitor()
    }

    private fun startReminderMonitor() {
        if (!reminderMonitorStarted.compareAndSet(false, true)) return
        scope.launch {
            while (isActive) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val dueList = tasksRepo.reminders.value.filter { !it.isTriggered && it.timeMillis in 1L..now }
                    for (reminder in dueList) {
                        dueReminderAlert.value = reminder
                        notice.value = "⏰ Reminder: ${reminder.message}"
                        runCatching { Toolkit.getDefaultToolkit().beep() }
                        if (reminder.isRecurring) {
                            syncBackend.updateReminder(
                                syncId = reminder.id,
                                title = reminder.message,
                                timeMillis = reminder.timeMillis + 86_400_000L,
                                enabled = true,
                                repeatDaily = true,
                                scope = scope
                            )
                        } else {
                            syncBackend.updateReminder(
                                syncId = reminder.id,
                                title = reminder.message,
                                timeMillis = reminder.timeMillis,
                                enabled = false,
                                repeatDaily = false,
                                scope = scope
                            )
                        }
                    }
                }
                delay(15_000L)
            }
        }
    }

    fun createNewSession() = chatBackend.createNewSession()
    fun switchSession(sessionId: String) = chatBackend.switchSession(sessionId)
    fun deleteSession(sessionId: String) = chatBackend.deleteSession(sessionId)
    fun clearAllChatSessions() = chatBackend.clearAllChatSessions()
    fun sendMessage(userText: String) = chatBackend.sendMessage(userText, scope)
    fun updateSettings(newKey: String, newPersona: String, newModel: String = "llama3.2:1b") =
        chatBackend.updateSettings(newKey, newPersona, newModel)

    fun addTask(title: String) = syncBackend.addTask(title, scope)
    fun addGoal(title: String) {
        val clean = title.trim()
        if (clean.isNotEmpty()) syncBackend.addTask("[GOAL] $clean", scope)
    }
    fun toggleTask(task: FridayTaskDto) = syncBackend.toggleTask(task, scope)
    fun toggleGoal(goal: GoalSyncPayload) = syncBackend.toggleGoal(goal, scope)
    fun logMeal(name: String, calories: Int, protein: Float, carbs: Float, fat: Float) =
        syncBackend.logMeal(name, calories, protein, carbs, fat, scope)
    fun addWater(amountMl: Int) = syncBackend.addWater(amountMl, scope)
    fun addJournalEntry(text: String) {
        syncBackend.addJournalEntry(text, scope)
    }

    fun addJournalEntryWithFeedback(text: String) {
        val mutation = syncBackend.addJournalEntry(text, scope) ?: return
        val createdAt = (mutation.payload["createdAt"]?.toString()?.toLongOrNull()) ?: System.currentTimeMillis()
        scope.launch {
            runCatching {
                val feedback = chatBackend.generateJournalFeedback(text)
                syncBackend.updateJournalEntry(
                    syncId = mutation.entityId,
                    text = text,
                    feedback = feedback,
                    createdAt = createdAt,
                    scope = scope
                )
            }.onFailure { error ->
                notice.value = "Journal saved, but AI feedback failed: ${error.message ?: error.javaClass.simpleName}"
            }
        }
    }

    fun requestJournalFeedback(entryId: String, content: String, createdAt: Long) {
        scope.launch {
            runCatching {
                val feedback = chatBackend.generateJournalFeedback(content)
                syncBackend.updateJournalEntry(
                    syncId = entryId,
                    text = content,
                    feedback = feedback,
                    createdAt = createdAt,
                    scope = scope
                )
            }.onFailure { error ->
                notice.value = "AI journal feedback failed: ${error.message ?: error.javaClass.simpleName}"
            }
        }
    }

    fun updateJournalEntry(entryId: String, newText: String, feedback: String?, createdAt: Long) =
        syncBackend.updateJournalEntry(entryId, newText, feedback, createdAt, scope)

    fun deleteJournalEntry(entryId: String) =
        syncBackend.deleteJournalEntry(entryId, scope)

    fun deleteTask(taskId: String) = syncBackend.deleteTask(taskId, scope)
    fun deleteMeal(mealId: String) = syncBackend.deleteMeal(mealId, scope)
    fun deleteWaterEntry(entryId: String) = syncBackend.deleteWaterEntry(entryId, scope)

    fun addReminder(title: String = "", timeMillis: Long = 0L, repeatDaily: Boolean = false) =
        syncBackend.addReminder(title, timeMillis, repeatDaily, scope)

    fun toggleReminder(reminder: FridayReminderDto) =
        syncBackend.toggleReminder(reminder, scope)

    fun deleteReminder(reminderId: String) =
        syncBackend.deleteReminder(reminderId, scope)

    suspend fun pendingOutboxCount(): Int =
        runCatching { cloudSyncRuntime.store.pendingOutbox(1000).size }.getOrDefault(0)

    val isDriveConnected: Boolean
        get() = syncBackend.isDriveConnected

    val hasDriveAuthorization: Boolean
        get() = syncBackend.hasDriveAuthorization

    val hasSavedDriveClientConfig: Boolean
        get() = syncBackend.hasSavedDriveClientConfig

    val desktopSyncStatus: StateFlow<DesktopSyncStatus> = syncBackend.syncStatus

    suspend fun connectGoogleDrive(credentialsFile: File? = null): DesktopDriveConnectOutcome =
        syncBackend.connectGoogleDrive(credentialsFile)

    suspend fun checkDriveBackupExists(): Boolean =
        syncBackend.checkDriveBackupExists()

    suspend fun createDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        syncBackend.createDriveKeyAndSync(passphrase)

    suspend fun restoreDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        syncBackend.restoreDriveKeyAndSync(passphrase)

    fun disconnectGoogleDrive(): String =
        syncBackend.disconnectGoogleDrive()

    suspend fun resetLocalDriveKey(): String =
        syncBackend.resetLocalDriveKey()

    suspend fun syncGoogleDrive(): DesktopDriveSyncResult =
        syncBackend.syncGoogleDrive()
}
