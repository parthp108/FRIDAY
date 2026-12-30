package com.health.friday.desktop.features.hud

import com.health.friday.desktop.repository.HealthArchiveRecordSummary
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.desktop.ui.components.DesktopNavTab
import com.health.friday.shared.models.*
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import com.health.friday.shared.sync.cloud.JournalSyncPayload

data class HudState(
    val selectedTab: DesktopNavTab = DesktopNavTab.HOME,
    val notice: String? = null,
    val dueReminderAlert: FridayReminderDto? = null,
    val activeModel: String = "Local Ollama (llama3.2:1b)",
    val localModelName: String = "llama3.2:1b",
    val personaStyle: String = "Clean Assistant",
    val apiKey: String = "",
    val messages: List<ChatMessageDto> = emptyList(),
    val sessions: List<ChatSessionDto> = emptyList(),
    val currentSessionId: String = "",
    val tasks: List<FridayTaskDto> = emptyList(),
    val goals: List<GoalSyncPayload> = emptyList(),
    val journalEntries: List<JournalSyncPayload> = emptyList(),
    val healthArchiveRecords: List<HealthArchiveRecordSummary> = emptyList(),
    val reminders: List<FridayReminderDto> = emptyList(),
    val meals: List<FridayMealDto> = emptyList(),
    val waterEntries: List<HydrationLogDto> = emptyList(),
    val dailySignals: DailySignalDto = DailySignalDto(),
    val desktopSyncStatus: DesktopSyncStatus = DesktopSyncStatus(),
    val pendingOutboxCount: Int = 0,
    val isDriveConnected: Boolean = false,
    val hasDriveAuthorization: Boolean = false,
    val hasSavedDriveClientConfig: Boolean = false,
    val isHudOverlayMode: Boolean = false,
    val isOverlayVisible: Boolean = false
)

sealed class HudIntent {
    data class ChangeTab(val tab: DesktopNavTab) : HudIntent()
    object DismissNotice : HudIntent()
    object DismissDueReminder : HudIntent()
    object ToggleHudMode : HudIntent()
    object ToggleFloatingOrb : HudIntent()

    // Feature Actions
    data class SendMessage(val message: String) : HudIntent()
    object NewChat : HudIntent()
    data class SelectSession(val sessionId: String) : HudIntent()
    data class DeleteSession(val sessionId: String) : HudIntent()
    object ClearHistory : HudIntent()

    // Tasks, Goals, Reminders, Journal & Health Actions
    data class AddTask(val taskTitle: String) : HudIntent()
    data class AddGoal(val goalTitle: String) : HudIntent()
    data class ToggleTask(val task: FridayTaskDto) : HudIntent()
    data class DeleteTask(val taskId: String) : HudIntent()
    data class ToggleGoal(val goal: GoalSyncPayload) : HudIntent()
    data class AddJournalEntry(val text: String) : HudIntent()
    data class AddJournalEntryWithFeedback(val text: String) : HudIntent()
    data class RequestJournalFeedback(val entryId: String, val content: String, val createdAt: Long) : HudIntent()
    data class EditJournalEntry(val entryId: String, val newText: String, val feedback: String?, val createdAt: Long) : HudIntent()
    data class DeleteJournalEntry(val entryId: String) : HudIntent()
    data class AddReminder(val title: String, val timeMs: Long, val repeatDaily: Boolean = false) : HudIntent()
    data class ToggleReminder(val reminder: FridayReminderDto) : HudIntent()
    data class DeleteReminder(val reminderId: String) : HudIntent()
    data class LogMeal(val name: String, val cals: Int, val p: Float, val c: Float, val f: Float) : HudIntent()
    data class DeleteMeal(val mealId: String) : HudIntent()
    data class AddWater(val amountMl: Int) : HudIntent()
    data class DeleteWaterEntry(val entryId: String) : HudIntent()
    data class UpdateSettings(val apiKey: String, val persona: String, val localModel: String) : HudIntent()
}
