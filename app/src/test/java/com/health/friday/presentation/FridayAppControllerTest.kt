package com.health.friday.presentation

import android.content.Context
import android.content.ContextWrapper
import com.health.friday.actions.ActionRecorder
import com.health.friday.ai.AiClient
import com.health.friday.ai.AiMessage
import com.health.friday.ai.AiOrchestrator
import com.health.friday.ai.AiResponse
import com.health.friday.ai.AiToolRegistry
import com.health.friday.chat.ChatRepository
import com.health.friday.data.local.ActionLogDao
import com.health.friday.data.local.ChatConversation
import com.health.friday.data.local.ChatConversationDao
import com.health.friday.data.local.ChatMessage
import com.health.friday.data.local.ChatMessageDao
import com.health.friday.data.local.MealDao
import com.health.friday.data.local.TodoDao
import com.health.friday.data.local.WaterDao
import com.health.friday.device.DeviceUsageRepository
import com.health.friday.device.HealthConnectRepository
import com.health.friday.domain.SignalsBuilder
import com.health.friday.journal.JournalRepository
import com.health.friday.loom.LoomDayBuilder
import com.health.friday.memory.MemoryFactDao
import com.health.friday.memory.rag.FakeJournalDao
import com.health.friday.memory.rag.TestableEmbedder
import com.health.friday.nutrition.NutritionProvider
import com.health.friday.nutrition.NutritionRepository
import com.health.friday.nutrition.WaterRepository
import com.health.friday.nutrition.calibration.FoodCalibrationDao
import com.health.friday.nutrition.calibration.FoodCalibrationEngine
import com.health.friday.proactive.FakeDailySignalsDao
import com.health.friday.tasks.TodoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate

class FridayAppControllerTest {

    private class FakeChatConversationDao : ChatConversationDao {
        val conversations = mutableListOf<ChatConversation>()
        private var nextId = 1L

        override suspend fun insert(conversation: ChatConversation): Long {
            val saved = conversation.copy(id = nextId++)
            conversations.add(saved)
            return saved.id
        }

        override suspend fun update(conversation: ChatConversation) {
            val idx = conversations.indexOfFirst { it.id == conversation.id }
            if (idx >= 0) conversations[idx] = conversation
        }

        override suspend fun delete(conversation: ChatConversation) {
            conversations.removeAll { it.id == conversation.id }
        }

        override suspend fun getById(conversationId: Long): ChatConversation? =
            conversations.firstOrNull { it.id == conversationId }

        override fun getAll(): Flow<List<ChatConversation>> = flowOf(conversations)
    }

    private class FakeChatMessageDao : ChatMessageDao {
        val messages = mutableListOf<ChatMessage>()
        private var nextId = 1L

        override suspend fun insert(message: ChatMessage): Long {
            val saved = message.copy(id = nextId++)
            messages.add(saved)
            return saved.id
        }

        override suspend fun insertAll(messages: List<ChatMessage>) {
            messages.forEach { insert(it) }
        }

        override suspend fun getForConversation(conversationId: Long): List<ChatMessage> =
            messages.filter { it.conversationId == conversationId }

        override suspend fun deleteForConversation(conversationId: Long) {
            messages.removeAll { it.conversationId == conversationId }
        }
    }

    private lateinit var conversationDao: FakeChatConversationDao
    private lateinit var messageDao: FakeChatMessageDao
    private lateinit var journalDao: FakeJournalDao
    private lateinit var mealDao: MealDao
    private lateinit var waterDao: WaterDao
    private lateinit var todoDao: TodoDao
    private lateinit var signalsDao: FakeDailySignalsDao
    private var aiFeedbackReply: String = "Keep it up."
    private lateinit var coordinator: FridayAppCoordinator

    @Before
    fun setUp() {
        val fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        conversationDao = FakeChatConversationDao()
        messageDao = FakeChatMessageDao()
        journalDao = FakeJournalDao()
        mealDao = mock()
        waterDao = mock()
        todoDao = mock()
        signalsDao = FakeDailySignalsDao()
        val aiClient = object : AiClient {
            override suspend fun sendMessage(
                messages: List<com.health.friday.ai.AiMessage>,
                context: com.health.friday.ai.AiContext,
                onPartialResponse: ((String) -> Unit)?
            ): AiResponse = AiResponse(message = aiFeedbackReply)
        }

        val healthConnectRepo = HealthConnectRepository(fakeContext)
        val usageRepo = DeviceUsageRepository(fakeContext)
        val chatRepo = ChatRepository(conversationDao, messageDao)
        val journalRepo = JournalRepository(journalDao, TestableEmbedder(fakeContext))
        val waterRepo = WaterRepository(waterDao, healthConnectRepo)
        val calibrationEngine = FoodCalibrationEngine(mock<FoodCalibrationDao>())
        val nutritionRepo = NutritionRepository(
            mealDao = mealDao,
            nutritionProvider = mock<NutritionProvider>(),
            healthConnectRepository = healthConnectRepo,
            calibrationEngine = calibrationEngine
        )
        val todoRepo = TodoRepository(todoDao)
        val actionLogDao = mock<ActionLogDao>()
        val memoryFactDao = mock<MemoryFactDao>()
        val orchestrator = AiOrchestrator(
            aiClient = aiClient,
            toolRegistry = AiToolRegistry(emptyList()),
            memoryFactDao = memoryFactDao,
            actionRecorder = ActionRecorder(actionLogDao)
        )
        val signalsBuilder = SignalsBuilder(
            signalsDao = signalsDao,
            mealDao = mealDao,
            waterDao = waterDao,
            todoDao = todoDao,
            healthConnectRepo = healthConnectRepo,
            usageRepo = usageRepo
        )
        val loomDayBuilder = LoomDayBuilder(
            mealDao = mealDao,
            waterDao = waterDao,
            todoDao = todoDao,
            journalDao = journalDao,
            signalsDao = signalsDao,
            signalsBuilder = signalsBuilder
        )

        coordinator = FridayAppCoordinator(
            chatRepository = chatRepo,
            journalRepository = journalRepo,
            aiOrchestrator = orchestrator,
            waterRepository = waterRepo,
            nutritionRepository = nutritionRepo,
            todoRepository = todoRepo,
            loomDayBuilder = loomDayBuilder
        )
    }

    @Test
    fun saveConversationExtractsTitleFromFirstNonBlankUserMessage() {
        runBlocking {
            val messages = listOf(
                AiMessage(role = "assistant", content = "Hello", createdAt = 1L),
                AiMessage(role = "user", content = "  Plan my morning routine for tomorrow  ", createdAt = 2L)
            )

            coordinator.saveConversation(messages = messages, conversationId = null)

            assertEquals(1, conversationDao.conversations.size)
            assertEquals("Plan my morning routine for tomorrow", conversationDao.conversations.first().title)
            assertEquals(2, messageDao.messages.size)
        }
    }

    @Test
    fun loadSavedConversationReturnsMessagesFromChatRepository() {
        runBlocking {
            val convId = conversationDao.insert(
                ChatConversation(title = "Morning", createdAt = 10L, updatedAt = 10L)
            )
            messageDao.insertAll(
                listOf(
                    ChatMessage(conversationId = convId, role = "user", content = "Hi", createdAt = 10L),
                    ChatMessage(conversationId = convId, role = "assistant", content = "Hey!", createdAt = 20L)
                )
            )

            val restored = coordinator.loadSavedConversation(convId)

            assertEquals(2, restored.size)
            assertEquals("Hi", restored[0].content)
            assertEquals("Hey!", restored[1].content)
        }
    }

    @Test
    fun saveJournalWithFeedbackSavesEntryAndAttachesAiFeedback() {
        runBlocking {
            aiFeedbackReply = "Keep it up."

            coordinator.saveJournalWithFeedback("Great focus today")

            val saved = journalDao.entries.singleOrNull()
            assertNotNull(saved)
            assertEquals("Great focus today", saved?.text)
            assertEquals("Keep it up.", saved?.feedback)
        }
    }

    @Test
    fun quickLogMethodsDelegateToRepositoriesAndLoomBuilder() {
        runBlocking {
            whenever(mealDao.getMealsForDay(any(), any())).thenReturn(flowOf(emptyList()))
            whenever(mealDao.getMealsBetween(any(), any())).thenReturn(emptyList())
            whenever(waterDao.getEntriesForDay(any(), any())).thenReturn(flowOf(emptyList()))
            whenever(waterDao.getTodayWater(any(), any())).thenReturn(flowOf(0))
            whenever(todoDao.getAll()).thenReturn(flowOf(emptyList()))
            whenever(waterDao.insertWater(any())).thenReturn(1L)
            whenever(todoDao.insert(any())).thenReturn(1L)
            whenever(mealDao.insertMeal(any())).thenReturn(1L)

            val day = coordinator.buildLoomDay(LocalDate.of(2026, 12, 8))
            coordinator.quickLogWater(250)
            coordinator.quickLogTodo("Stretch")
            coordinator.quickLogJournal("Calm evening")
            coordinator.quickLogEstimatedMeal("Apple", 95)

            assertEquals(LocalDate.of(2026, 12, 8), day.date)
            verify(waterDao).insertWater(any())
            verify(todoDao).insert(any())
            verify(mealDao).insertMeal(any())
            assertTrue(journalDao.entries.any { it.text == "Calm evening" })
        }
    }

    @Test
    fun generateFeedbackForExistingAndUpdatedJournalEntriesWorks() {
        runBlocking {
            coordinator.quickLogJournal("Quiet morning")
            val entry = journalDao.entries.single()
            aiFeedbackReply = "Notice the calm energy."

            coordinator.generateJournalFeedbackForEntry(entry)
            assertEquals("Notice the calm energy.", journalDao.entries.single().feedback)

            coordinator.updateJournalEntry(journalDao.entries.single(), "Quiet productive morning")
            assertEquals("Quiet productive morning", journalDao.entries.single().text)
        }
    }
}
