package com.health.friday.ai

import android.content.Context
import android.content.ContextWrapper
import com.health.friday.actions.ActionRecorder
import com.health.friday.data.local.WaterDao
import com.health.friday.data.local.WaterEntry
import com.health.friday.device.HealthConnectRepository
import com.health.friday.memory.MemoryFactDao
import com.health.friday.memory.MemoryFactEntity
import com.health.friday.nutrition.FakeActionLogDao
import com.health.friday.nutrition.FakeMealDao
import com.health.friday.nutrition.FoodItem
import com.health.friday.nutrition.FoodParser
import com.health.friday.nutrition.LogMealTool
import com.health.friday.nutrition.LogWaterTool
import com.health.friday.nutrition.NutritionProvider
import com.health.friday.nutrition.NutritionRepository
import com.health.friday.nutrition.NutritionResult
import com.health.friday.nutrition.WaterRepository
import com.health.friday.nutrition.calibration.FoodCalibrationDao
import com.health.friday.nutrition.calibration.FoodCalibrationEngine
import com.health.friday.nutrition.calibration.FoodCalibrationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeWaterDao : WaterDao {
    val entries = mutableListOf<WaterEntry>()
    private var nextId = 1L
    override suspend fun getUnsyncedSyncIds(): List<String> = emptyList()
    override suspend fun getBySyncId(syncId: String): WaterEntry? = entries.find { it.syncId == syncId }
    override suspend fun deleteBySyncId(syncId: String): Int = 0
    override suspend fun insertWater(entry: WaterEntry): Long {
        val saved = entry.copy(id = nextId++)
        entries.add(saved)
        return saved.id
    }
    override suspend fun updateWater(entry: WaterEntry) {}
    override suspend fun deleteWater(entry: WaterEntry) { entries.removeAll { it.id == entry.id } }
    override suspend fun getWaterById(id: Long): WaterEntry? = entries.find { it.id == id }
    override fun getAllWater(): Flow<List<WaterEntry>> = flowOf(entries)
    override fun getEntriesForDay(startOfDay: Long, endOfDay: Long): Flow<List<WaterEntry>> =
        flowOf(entries.filter { it.timestamp in startOfDay until endOfDay })
    override fun getTodayWater(startOfDay: Long, endOfDay: Long): Flow<Int> =
        flowOf(entries.filter { it.timestamp in startOfDay until endOfDay }.sumOf { it.amountMl })
}

private class FakeMemoryFactDao : MemoryFactDao {
    override suspend fun insertFact(fact: MemoryFactEntity): Long = 1L
    override suspend fun deleteFact(fact: MemoryFactEntity) {}
    override suspend fun getAllFacts(): List<MemoryFactEntity> = emptyList()
    override fun observeFacts(): Flow<List<MemoryFactEntity>> = flowOf(emptyList())
}

class AiOrchestratorChunk3Test {

    private lateinit var fakeContext: Context
    private lateinit var fakeMealDao: FakeMealDao
    private lateinit var fakeWaterDao: FakeWaterDao
    private lateinit var nutritionRepository: NutritionRepository
    private lateinit var waterRepository: WaterRepository
    private lateinit var actionRecorder: ActionRecorder
    private var nowMs: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        fakeMealDao = FakeMealDao()
        fakeWaterDao = FakeWaterDao()
        val hcRepo = HealthConnectRepository(fakeContext)
        val calEngine = FoodCalibrationEngine(object : FoodCalibrationDao {
            override suspend fun getCalibration(name: String): FoodCalibrationEntity? = null
            override suspend fun insertOrUpdate(calibration: FoodCalibrationEntity) {}
            override suspend fun deleteCalibration(name: String) {}
        })
        val provider = object : NutritionProvider {
            override suspend fun getNutrition(food: FoodItem): NutritionResult? {
                return when {
                    food.name.contains("egg", ignoreCase = true) ->
                        NutritionResult(calories = 140.0, protein = 12.0, carbohydrates = 1.0, fat = 10.0)
                    food.name.contains("toast", ignoreCase = true) ->
                        NutritionResult(calories = 160.0, protein = 5.0, carbohydrates = 30.0, fat = 2.0)
                    else -> null
                }
            }
        }
        nutritionRepository = NutritionRepository(fakeMealDao, provider, hcRepo, calEngine)
        waterRepository = WaterRepository(fakeWaterDao, hcRepo)
        actionRecorder = ActionRecorder(FakeActionLogDao())
    }

    @Test
    fun orchestrator_labelsToolFailuresAsFailedNotSucceeded() = runBlocking {
        val failingTool = object : AiTool {
            override val name = "fail_tool"
            override val description = "Always fails"
            override val parameters = emptyList<AiToolParameter>()
            override suspend fun execute(arguments: Map<String, String>): String = "failed"
            override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome =
                AiToolOutcome.Failure("Invalid metric format")
        }
        var capturedToolFeedMessage = ""
        var round = 0
        val fakeClient = object : AiClient {
            override suspend fun sendMessage(
                messages: List<AiMessage>,
                context: AiContext,
                onPartialResponse: ((String) -> Unit)?
            ): AiResponse {
                round++
                return if (round == 1) {
                    AiResponse(
                        message = "",
                        toolCalls = listOf(AiToolCall(name = "fail_tool", arguments = emptyMap()))
                    )
                } else {
                    capturedToolFeedMessage = messages.last().content
                    AiResponse(message = "Sorry, that metric failed.")
                }
            }
        }
        val orchestrator = AiOrchestrator(
            aiClient = fakeClient,
            toolRegistry = AiToolRegistry(listOf(failingTool)),
            memoryFactDao = FakeMemoryFactDao(),
            actionRecorder = actionRecorder
        )

        val reply = orchestrator.sendMessage("run fail tool")
        assertTrue(capturedToolFeedMessage.contains("FAILED"))
        assertFalse(capturedToolFeedMessage.contains("succeeded"))
        assertEquals("Sorry, that metric failed.", reply)
    }

    @Test
    fun logMealTool_isIdempotentOnRetry_andPersistsBatchAtomically() = runBlocking {
        val tool = LogMealTool(
            nutritionRepository = nutritionRepository,
            actionRecorder = actionRecorder,
            foodParser = FoodParser(),
            clockMs = { nowMs }
        )

        val first = tool.executeTyped(mapOf("text" to "2 eggs and 2 toast"))
        assertTrue(first is AiToolOutcome.Success)
        assertEquals(2, fakeMealDao.getAllMeals().first().size)

        // Immediate retry within 5s deduplication window should NOT double-log
        nowMs += 1_000L
        val second = tool.executeTyped(mapOf("text" to "2 eggs and 2 toast"))
        assertTrue(second is AiToolOutcome.Success)
        assertEquals("true", (second as AiToolOutcome.Success).data["idempotentReplay"])
        assertEquals(2, fakeMealDao.getAllMeals().first().size)

        // Explicit idempotency_key replay even later should NOT double-log
        val keyedFirst = tool.executeTyped(mapOf("text" to "1 egg", "idempotency_key" to "req-42"))
        assertTrue(keyedFirst is AiToolOutcome.Success)
        assertEquals(3, fakeMealDao.getAllMeals().first().size)

        nowMs += 60_000L
        val keyedReplay = tool.executeTyped(mapOf("text" to "1 egg", "idempotency_key" to "req-42"))
        assertTrue(keyedReplay is AiToolOutcome.Success)
        assertEquals(3, fakeMealDao.getAllMeals().first().size)
    }

    @Test
    fun logWaterTool_isIdempotentOnRetry() = runBlocking {
        val tool = LogWaterTool(
            waterRepository = waterRepository,
            actionRecorder = actionRecorder,
            clockMs = { nowMs }
        )

        val first = tool.executeTyped(mapOf("amount_ml" to "500"))
        assertTrue(first is AiToolOutcome.Success)
        assertEquals(1, fakeWaterDao.entries.size)

        nowMs += 2_000L
        val replay = tool.executeTyped(mapOf("amount_ml" to "500"))
        assertTrue(replay is AiToolOutcome.Success)
        assertEquals(1, fakeWaterDao.entries.size)
    }
}
