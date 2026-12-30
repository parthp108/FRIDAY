package com.health.friday.presentation

import com.health.friday.agentic.SystemController
import com.health.friday.ai.AiMessage
import com.health.friday.ai.AiOrchestrator
import com.health.friday.alarms.AlarmRepository
import com.health.friday.chat.ChatRepository
import com.health.friday.data.local.ChatMessage
import com.health.friday.data.local.JournalEntry
import com.health.friday.device.DeviceUsageRepository
import com.health.friday.device.HealthConnectArchiveSyncer
import com.health.friday.device.HealthConnectRepository
import com.health.friday.journal.JournalRepository
import com.health.friday.loom.LoomDay
import com.health.friday.loom.LoomDayBuilder
import com.health.friday.memory.graph.GraphManager
import com.health.friday.nutrition.NutritionRepository
import com.health.friday.nutrition.WaterRepository
import com.health.friday.proactive.ProactiveDao
import com.health.friday.protocols.ProtocolEngine
import com.health.friday.reminders.ReminderRepository
import com.health.friday.settings.SettingsRepository
import com.health.friday.sovereign.SovereignMeshCoordinator
import com.health.friday.spotify.SpotifyAuth
import com.health.friday.sync.cloud.DriveSyncStatusRepository
import com.health.friday.tasks.GoalRepository
import com.health.friday.tasks.TodoRepository
import com.health.friday.voice.FridaySpeechRecognizer
import com.health.friday.voice.FridayTtsEngine
import java.time.LocalDate

/**
 * Pure presentation-backend coordinator handling multi-repository flows
 * (conversation persistence, journal AI feedback, and Loom quick actions)
 * without Android UI or Context dependencies.
 */
class FridayAppCoordinator(
    private val chatRepository: ChatRepository,
    private val journalRepository: JournalRepository,
    private val aiOrchestrator: AiOrchestrator,
    private val waterRepository: WaterRepository,
    private val nutritionRepository: NutritionRepository,
    private val todoRepository: TodoRepository,
    private val loomDayBuilder: LoomDayBuilder,
    private val graphManager: GraphManager? = null
) {
    fun clearAssistantConversation() {
        aiOrchestrator.clearConversation()
    }

    suspend fun saveConversation(
        messages: List<AiMessage>,
        conversationId: Long?
    ) {
        val userMessage = messages.firstOrNull {
            it.role == "user" && it.content.isNotBlank()
        }

        val title = userMessage
            ?.content
            ?.trim()
            ?.let { if (it.length > 50) it.take(50) + "…" else it }
            ?: "FRIDAY conversation"

        val storedMessages = messages.map {
            ChatMessage(
                conversationId = 0,
                role = it.role,
                content = it.content,
                createdAt = it.createdAt
            )
        }

        chatRepository.saveConversation(
            title = title,
            messages = storedMessages,
            conversationId = conversationId
        )
    }

    suspend fun loadSavedConversation(conversationId: Long): List<AiMessage> {
        val storedMessages = chatRepository.getMessages(conversationId = conversationId)
        val messages = storedMessages.map {
            AiMessage(
                role = it.role,
                content = it.content,
                createdAt = it.createdAt
            )
        }
        aiOrchestrator.restoreConversation(messages)
        return messages
    }

    suspend fun saveJournalWithFeedback(entryText: String) {
        val entry = journalRepository.saveEntry(entryText)
            ?: throw IllegalArgumentException("Journal entry is empty")
        val feedback = aiOrchestrator.generateJournalFeedback(journalText = entryText)
        journalRepository.attachFeedback(entry = entry, feedback = feedback)
        maybeExtractJournalInsight(entryText)
    }

    private suspend fun maybeExtractJournalInsight(entryText: String) {
        val gm = graphManager ?: return
        val lower = entryText.lowercase()
        val insightKeywords = listOf(
            "prefer", "allergic", "love ", "hate ", "decided", "goal",
            "sleep", "stressed", "grateful", "focus", "habit", "workout"
        )
        if (entryText.length >= 20 && insightKeywords.any { lower.contains(it) }) {
            runCatching {
                gm.insertOrUpdateMemory(
                    rawText = "Journal: ${entryText.trim().take(180)}",
                    sourceApp = "Journal"
                )
            }
        }
    }

    suspend fun generateJournalFeedbackForEntry(entry: JournalEntry) {
        val feedback = aiOrchestrator.generateJournalFeedback(journalText = entry.text)
        journalRepository.attachFeedback(entry = entry, feedback = feedback)
    }

    suspend fun updateJournalEntry(entry: JournalEntry, newText: String) {
        journalRepository.updateEntryText(entry, newText)
    }

    suspend fun buildLoomDay(date: LocalDate): LoomDay = loomDayBuilder.build(date)

    suspend fun quickLogWater(amountMl: Int) {
        waterRepository.addWater(amountMl)
    }

    suspend fun quickLogEstimatedMeal(name: String, calories: Int) {
        nutritionRepository.logEstimated(
            name = name,
            mealType = "snack",
            calories = calories,
            protein = 15.0,
            carbohydrates = 40.0,
            fat = 10.0,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun quickLogTodo(title: String) {
        todoRepository.addTodo(title)
    }

    suspend fun quickLogJournal(text: String) {
        journalRepository.saveEntry(text)
    }
}

/**
 * Presentation-to-backend boundary for the Android UI.
 * Prevents Compose screens from importing Room, AppContainer, or orchestrating persistence inline.
 */
class FridayAppController(
    val nutritionRepository: NutritionRepository,
    val waterRepository: WaterRepository,
    val healthConnectRepository: HealthConnectRepository,
    val healthConnectArchiveSyncer: HealthConnectArchiveSyncer?,
    val todoRepository: TodoRepository,
    val goalRepository: GoalRepository,
    val reminderRepository: ReminderRepository,
    val journalRepository: JournalRepository,
    val chatRepository: ChatRepository,
    val usageRepository: DeviceUsageRepository,
    val settingsRepository: SettingsRepository,
    val alarmRepository: AlarmRepository,
    val systemController: SystemController,
    val aiOrchestrator: AiOrchestrator,
    val speechRecognizer: FridaySpeechRecognizer,
    val ttsEngine: FridayTtsEngine,
    loomDayBuilder: LoomDayBuilder,
    val proactiveDao: ProactiveDao? = null,
    val protocolEngine: ProtocolEngine? = null,
    val driveSyncStatusRepository: DriveSyncStatusRepository? = null,
    val sovereignMeshCoordinator: SovereignMeshCoordinator? = null,
    val spotifyAuth: SpotifyAuth? = null,
    val graphManager: GraphManager? = null
) {
    val coordinator = FridayAppCoordinator(
        chatRepository = chatRepository,
        journalRepository = journalRepository,
        aiOrchestrator = aiOrchestrator,
        waterRepository = waterRepository,
        nutritionRepository = nutritionRepository,
        todoRepository = todoRepository,
        loomDayBuilder = loomDayBuilder,
        graphManager = graphManager
    )

    fun clearAssistantConversation() = coordinator.clearAssistantConversation()

    suspend fun saveConversation(messages: List<AiMessage>, conversationId: Long?) =
        coordinator.saveConversation(messages, conversationId)

    suspend fun loadSavedConversation(conversationId: Long): List<AiMessage> =
        coordinator.loadSavedConversation(conversationId)

    suspend fun saveJournalWithFeedback(entryText: String) =
        coordinator.saveJournalWithFeedback(entryText)

    suspend fun generateJournalFeedbackForEntry(entry: JournalEntry) =
        coordinator.generateJournalFeedbackForEntry(entry)

    suspend fun updateJournalEntry(entry: JournalEntry, newText: String) =
        coordinator.updateJournalEntry(entry, newText)

    suspend fun buildLoomDay(date: LocalDate): LoomDay =
        coordinator.buildLoomDay(date)

    suspend fun quickLogWater(amountMl: Int) =
        coordinator.quickLogWater(amountMl)

    suspend fun quickLogEstimatedMeal(name: String, calories: Int) =
        coordinator.quickLogEstimatedMeal(name, calories)

    suspend fun quickLogTodo(title: String) =
        coordinator.quickLogTodo(title)

    suspend fun quickLogJournal(text: String) =
        coordinator.quickLogJournal(text)
}
