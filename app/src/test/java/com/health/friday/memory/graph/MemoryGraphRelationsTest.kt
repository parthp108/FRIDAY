package com.health.friday.memory.graph

import android.content.Context
import android.content.ContextWrapper
import com.health.friday.ai.AiClient
import com.health.friday.ai.AiContext
import com.health.friday.ai.AiMessage
import com.health.friday.ai.AiResponse
import com.health.friday.memory.MemoryFactDao
import com.health.friday.memory.MemoryFactEntity
import com.health.friday.memory.MemoryTool
import com.health.friday.memory.rag.FridayEmbedder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryFactDao : MemoryFactDao {
    val facts = mutableListOf<MemoryFactEntity>()
    private var nextId = 1L

    override suspend fun insertFact(fact: MemoryFactEntity): Long {
        val saved = fact.copy(id = nextId++)
        facts.add(saved)
        return saved.id
    }

    override suspend fun deleteFact(fact: MemoryFactEntity) {
        facts.removeAll { it.id == fact.id }
    }

    override suspend fun getAllFacts(): List<MemoryFactEntity> = facts.toList()

    override fun observeFacts(): Flow<List<MemoryFactEntity>> = flowOf(facts.toList())
}

class MemoryGraphRelationsTest {

    private fun testEmbedder(): FridayEmbedder {
        val ctx: Context = object : ContextWrapper(null) {}
        return object : FridayEmbedder(ctx) {
            override suspend fun initialize() {}
            override fun embed(text: String): FloatArray {
                return when {
                    text.contains("coffee", ignoreCase = true) || text.contains("cafe", ignoreCase = true) ->
                        floatArrayOf(0.9f, 0.2f, 0.0f)
                    text.contains("oat", ignoreCase = true) ->
                        floatArrayOf(0.75f, 0.4f, 0.0f)
                    else -> floatArrayOf(0.1f, 0.2f, 0.9f)
                }
            }
        }
    }

    @Test
    fun extractsRelationsPersistsThemAndTraversesMultiHopNeighbors() = runBlocking {
        val factDao = InMemoryFactDao()
        val relationDao = FakeMemoryRelationDao()
        val embedder = testEmbedder()
        val retriever = MemoryRetriever(embedder)

        val llmClient = object : AiClient {
            override suspend fun sendMessage(
                messages: List<AiMessage>,
                context: AiContext,
                onPartialResponse: ((String) -> Unit)?
            ): AiResponse {
                val prompt = messages.lastOrNull()?.content.orEmpty()
                return when {
                    prompt.contains("contradict") -> AiResponse(message = "NO")
                    prompt.contains("New fact: \"Downtown studio") -> AiResponse(message = "[]")
                    else -> AiResponse(message = """[{"index": 0, "predicate": "BUYS_FROM"}]""")
                }
            }
        }

        val manager = GraphManager(
            factDao = factDao,
            embedder = embedder,
            retriever = retriever,
            aiClientProvider = { llmClient },
            relationDao = relationDao
        )

        val f1 = manager.insertOrUpdateMemory("Blue Bottle is my favorite morning cafe")
        val f2 = manager.insertOrUpdateMemory("I order iced coffee with oat milk")
        // Add a 2-hop connection: f1 -> LOCATED_IN -> f3 (which does not share "coffee" keywords)
        val f3 = manager.insertOrUpdateMemory("Downtown studio opens at 7 AM")
        relationDao.insertRelation(
            MemoryRelationEntity(
                subjectFactId = f1.id,
                predicate = "LOCATED_NEAR",
                objectFactId = f3.id,
                confidenceScore = 0.9f
            )
        )

        val savedRelations = relationDao.getAllRelations()
        assertTrue(savedRelations.any { it.subjectFactId == f2.id && it.objectFactId == f1.id && it.predicate == "BUYS_FROM" })

        val connected = manager.queryConnectedMemories("iced coffee", maxResults = 1, maxHops = 2)
        assertTrue(connected.any { it.contains("iced coffee") })
        assertTrue(connected.any { it.contains("Blue Bottle") && it.contains("BUYS_FROM") })
        assertTrue(connected.any { it.contains("Downtown studio") && it.contains("LOCATED_NEAR") })

        val tool = MemoryTool(factDao, manager)
        val queryOut = tool.execute(mapOf("action" to "query", "fact" to "iced coffee"))
        assertTrue(queryOut.contains("Connected Graph Relations"))
        assertTrue(queryOut.contains("Downtown studio"))

        val deleteOut = tool.execute(mapOf("action" to "delete", "fact" to "Blue Bottle"))
        assertTrue(deleteOut.startsWith("Forgot:"))
        assertEquals(0, relationDao.getAllRelationsForEntity(f1.id).size)
    }
}
