package com.health.friday.desktop.features.hud

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.health.friday.desktop.features.windows.WindowManager
import com.health.friday.desktop.repository.DesktopRepository
import com.health.friday.desktop.sync.cloud.DesktopDriveConnectOutcome
import com.health.friday.desktop.sync.cloud.DesktopDriveSyncResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class HudScreenModel(
    private val repository: DesktopRepository,
    private val windowManager: WindowManager? = null
) : StateScreenModel<HudState>(HudState()) {

    init {
        screenModelScope.launch(Dispatchers.IO) {
            repository.initSync()
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.messages.collect { msgs ->
                updateState { it.copy(messages = msgs) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.sessions.collect { sess ->
                updateState { it.copy(sessions = sess) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.currentSessionId.collect { id ->
                updateState { it.copy(currentSessionId = id) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.tasks.collect { t ->
                updateState { it.copy(tasks = t) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.goals.collect { g ->
                updateState { it.copy(goals = g) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.journalEntries.collect { entries ->
                updateState { it.copy(journalEntries = entries) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.healthArchiveRecords.collect { records ->
                updateState { it.copy(healthArchiveRecords = records) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.reminders.collect { r ->
                updateState { it.copy(reminders = r) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.meals.collect { m ->
                updateState { it.copy(meals = m) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.cloudWaterEntries.collect { water ->
                updateState { it.copy(waterEntries = water) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.dailySignals.collect { s ->
                updateState { it.copy(dailySignals = s) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.apiKey.collect { key ->
                updateState { it.copy(apiKey = key) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.personaStyle.collect { persona ->
                updateState { it.copy(personaStyle = persona) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.localModelName.collect { model ->
                updateState { it.copy(localModelName = model, activeModel = "Local Ollama ($model)") }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.notice.collect { note ->
                updateState { it.copy(notice = note) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.dueReminderAlert.collect { alert ->
                updateState { it.copy(dueReminderAlert = alert) }
            }
        }

        screenModelScope.launch(Dispatchers.IO) {
            repository.desktopSyncStatus.collect { status ->
                val outboxCount = repository.pendingOutboxCount()
                updateState {
                    it.copy(
                        desktopSyncStatus = status,
                        pendingOutboxCount = outboxCount,
                        isDriveConnected = repository.isDriveConnected,
                        hasDriveAuthorization = repository.hasDriveAuthorization,
                        hasSavedDriveClientConfig = repository.hasSavedDriveClientConfig
                    )
                }
            }
        }

        windowManager?.let { wm ->
            screenModelScope.launch(Dispatchers.IO) {
                wm.isHudOverlayMode.collect { hud ->
                    updateState { it.copy(isHudOverlayMode = hud) }
                }
            }
            screenModelScope.launch(Dispatchers.IO) {
                wm.isOverlayVisible.collect { orb ->
                    updateState { it.copy(isOverlayVisible = orb) }
                }
            }
        }
    }

    suspend fun connectGoogleDrive(credentialsFile: File? = null): DesktopDriveConnectOutcome =
        repository.connectGoogleDrive(credentialsFile)

    suspend fun checkDriveBackupExists(): Boolean =
        repository.checkDriveBackupExists()

    suspend fun createDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        repository.createDriveKeyAndSync(passphrase)

    suspend fun restoreDriveKeyAndSync(passphrase: CharArray): DesktopDriveSyncResult =
        repository.restoreDriveKeyAndSync(passphrase)

    fun disconnectGoogleDrive(): String = repository.disconnectGoogleDrive()
    suspend fun resetLocalDriveKey(): String = repository.resetLocalDriveKey()
    suspend fun syncGoogleDrive(): DesktopDriveSyncResult = repository.syncGoogleDrive()

    fun processIntent(intent: HudIntent) {
        when (intent) {
            is HudIntent.ChangeTab -> updateState { it.copy(selectedTab = intent.tab) }
            is HudIntent.DismissNotice -> repository.clearNotice()
            is HudIntent.DismissDueReminder -> repository.dismissDueReminderAlert()
            is HudIntent.ToggleHudMode -> windowManager?.toggleHudMode()
            is HudIntent.ToggleFloatingOrb -> windowManager?.toggleOverlay()

            is HudIntent.SendMessage -> repository.sendMessage(intent.message)
            is HudIntent.NewChat -> repository.createNewSession()
            is HudIntent.SelectSession -> repository.switchSession(intent.sessionId)
            is HudIntent.DeleteSession -> repository.deleteSession(intent.sessionId)
            is HudIntent.ClearHistory -> repository.clearAllChatSessions()

            is HudIntent.AddTask -> repository.addTask(intent.taskTitle)
            is HudIntent.AddGoal -> repository.addGoal(intent.goalTitle)
            is HudIntent.ToggleTask -> repository.toggleTask(intent.task)
            is HudIntent.DeleteTask -> repository.deleteTask(intent.taskId)
            is HudIntent.ToggleGoal -> repository.toggleGoal(intent.goal)
            is HudIntent.AddJournalEntry -> repository.addJournalEntry(intent.text)
            is HudIntent.AddJournalEntryWithFeedback -> repository.addJournalEntryWithFeedback(intent.text)
            is HudIntent.RequestJournalFeedback -> repository.requestJournalFeedback(intent.entryId, intent.content, intent.createdAt)
            is HudIntent.EditJournalEntry -> repository.updateJournalEntry(intent.entryId, intent.newText, intent.feedback, intent.createdAt)
            is HudIntent.DeleteJournalEntry -> repository.deleteJournalEntry(intent.entryId)
            is HudIntent.AddReminder -> repository.addReminder(intent.title, intent.timeMs, intent.repeatDaily)
            is HudIntent.ToggleReminder -> repository.toggleReminder(intent.reminder)
            is HudIntent.DeleteReminder -> repository.deleteReminder(intent.reminderId)
            is HudIntent.LogMeal -> repository.logMeal(intent.name, intent.cals, intent.p, intent.c, intent.f)
            is HudIntent.DeleteMeal -> repository.deleteMeal(intent.mealId)
            is HudIntent.AddWater -> repository.addWater(intent.amountMl)
            is HudIntent.DeleteWaterEntry -> repository.deleteWaterEntry(intent.entryId)
            is HudIntent.UpdateSettings -> repository.updateSettings(intent.apiKey, intent.persona, intent.localModel)
        }
    }

    private fun updateState(transform: (HudState) -> HudState) {
        mutableState.value = transform(mutableState.value)
    }
}
