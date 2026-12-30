package com.health.friday.memory.graph

import com.health.friday.ai.AiClient
import com.health.friday.ai.AiContext
import com.health.friday.ai.AiMessage
import com.health.friday.memory.MemoryFactDao
import com.health.friday.memory.MemoryFactEntity
import com.health.friday.memory.rag.FridayEmbedder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.concurrent.CopyOnWriteArrayList

class GraphManager(
    private val factDao: MemoryFactDao,
    private val embedder: FridayEmbedder,
    private val retriever: MemoryRetriever,
    private val aiClientProvider: (() -> AiClient?)? = null,
    private val relationDao: MemoryRelationDao? = null
) {
    private val traverser: GraphTraverser? = relationDao?.let { GraphTraverser(it) }
    private val memoryNodes = CopyOnWriteArrayList<MemoryNode>()
    private var isInitialized = false

    suspend fun initialize() = withContext(Dispatchers.IO) {
        if (isInitialized) return@withContext
        embedder.initialize()
        val facts = factDao.getAllFacts()
        memoryNodes.clear()
        facts.forEach { factEntity ->
            val embedding = embedder.embed(factEntity.fact) ?: FloatArray(0)
            memoryNodes.add(
                MemoryNode(
                    id = factEntity.id,
                    timestamp = factEntity.createdAt,
                    rawText = factEntity.fact,
                    embedding = embedding
                )
            )
        }
        isInitialized = true
    }

    suspend fun insertOrUpdateMemory(rawText: String, sourceApp: String = "Voice"): MemoryNode = withContext(Dispatchers.IO) {
        initialize()
        val newEmbedding = embedder.embed(rawText) ?: FloatArray(0)

        // 1. Search top 3 nearest neighbor memories
        val topNeighbors = retriever.scoreAndRank(memoryNodes.toList(), rawText, maxResults = 3)

        var supersededNode: MemoryNode? = null

        // 2. Contradiction & Supersede Check
        for ((neighbor, score) in topNeighbors) {
            if (score > 0.45f) {
                val prompt = """
                    Analyze these two user facts or preferences:
                    Old Fact: "${neighbor.rawText}"
                    New Fact: "$rawText"
                    Does the New Fact directly contradict or update/supersede the Old Fact?
                    Answer strictly "YES" or "NO".
                """.trimIndent()

                val response = runCatching {
                    aiClientProvider?.invoke()?.sendMessage(
                        listOf(AiMessage(role = "user", content = prompt)),
                        AiContext()
                    )?.message
                }.getOrNull()

                if (response?.trim()?.equals("YES", ignoreCase = true) == true) {
                    neighbor.isSuperseded = true
                    supersededNode = neighbor
                    break
                }
            }
        }

        // 3. Insert new Memory Fact into DAO & Graph
        val id = factDao.insertFact(MemoryFactEntity(fact = rawText))
        val newNode = MemoryNode(
            id = id,
            timestamp = System.currentTimeMillis(),
            sourceApp = sourceApp,
            rawText = rawText,
            embedding = newEmbedding,
            supersededById = supersededNode?.id
        )

        memoryNodes.add(newNode)

        // 4. Extract & persist structured Memory Relations (subject -> predicate -> object)
        extractAndPersistRelations(newNode, topNeighbors, supersededNode)

        return@withContext newNode
    }

    suspend fun deleteMemory(fact: MemoryFactEntity) = withContext(Dispatchers.IO) {
        factDao.deleteFact(fact)
        runCatching { relationDao?.deleteRelationsForFact(fact.id) }
        memoryNodes.removeAll { it.id == fact.id }
    }

    suspend fun queryConnectedMemories(
        query: String,
        maxResults: Int = 5,
        maxHops: Int = 2
    ): List<String> = withContext(Dispatchers.IO) {
        initialize()
        val active = memoryNodes.filter { !it.isSuperseded }
        if (active.isEmpty()) return@withContext emptyList()

        val ranked = retriever.scoreAndRank(active, query, maxResults = maxResults)
            .filterIndexed { index, (_, score) -> index == 0 || score >= 0.35f }
        val results = mutableListOf<String>()
        val includedIds = mutableSetOf<Long>()

        ranked.forEach { (node, _) ->
            results.add(node.rawText)
            includedIds.add(node.id)
        }

        val graphTraverser = traverser
        if (graphTraverser != null && ranked.isNotEmpty()) {
            val seedIds = ranked.map { it.first.id }
            val connected = graphTraverser.traverseConnectedFactIds(seedIds, maxHops = maxHops)
            val nodeById = active.associateBy { it.id }
            connected.forEach { (connectedId, predicate) ->
                if (includedIds.add(connectedId)) {
                    val node = nodeById[connectedId]
                    if (node != null) {
                        results.add("${node.rawText} [connected via $predicate]")
                    }
                }
            }
        }

        return@withContext results
    }

    suspend fun queryGraphMemory(query: String, maxResults: Int = 5): String = withContext(Dispatchers.IO) {
        initialize()
        val active = memoryNodes.filter { !it.isSuperseded }
        val ranked = retriever.scoreAndRank(active, query, maxResults = maxResults)
            .filterIndexed { index, (_, score) -> index == 0 || score >= 0.35f }
        if (ranked.isEmpty()) return@withContext "No relevant memory graph nodes found."

        val seedIds = ranked.map { it.first.id }
        val connectedMap = traverser?.traverseConnectedFactIds(seedIds, maxHops = 2).orEmpty()
        val nodeById = active.associateBy { it.id }
        val directIds = seedIds.toSet()

        return@withContext buildString {
            append("Relevant Associative Memories for '$query':\n")
            ranked.forEach { (node, score) ->
                val scorePercent = (score * 100).toInt()
                append("- [Match: $scorePercent%] ${node.rawText}\n")
            }
            val multiHop = connectedMap.filterKeys { it !in directIds && nodeById.containsKey(it) }
            if (multiHop.isNotEmpty()) {
                append("Connected Graph Relations:\n")
                multiHop.forEach { (id, predicate) ->
                    val node = nodeById[id] ?: return@forEach
                    append("- [Connected via $predicate] ${node.rawText}\n")
                }
            }
        }
    }

    fun getAllActiveNodes(): List<MemoryNode> {
        return memoryNodes.filter { !it.isSuperseded }
    }

    private suspend fun extractAndPersistRelations(
        newNode: MemoryNode,
        neighbors: List<Pair<MemoryNode, Float>>,
        supersededNode: MemoryNode?
    ) {
        val dao = relationDao ?: return

        if (supersededNode != null) {
            runCatching {
                dao.insertRelation(
                    MemoryRelationEntity(
                        subjectFactId = newNode.id,
                        predicate = "SUPERSEDES",
                        objectFactId = supersededNode.id,
                        confidenceScore = 0.95f
                    )
                )
            }
        }

        val candidates = neighbors
            .map { it.first to it.second }
            .filter { (n, _) -> n.id != newNode.id && n.id != supersededNode?.id }
        if (candidates.isEmpty()) return

        // Try structured LLM relation extraction first
        val llmExtracted = extractRelationsViaLlm(newNode.rawText, candidates.map { it.first })
        if (llmExtracted.isNotEmpty()) {
            llmExtracted.forEach { (targetNode, predicate) ->
                runCatching {
                    dao.insertRelation(
                        MemoryRelationEntity(
                            subjectFactId = newNode.id,
                            predicate = predicate,
                            objectFactId = targetNode.id,
                            confidenceScore = 0.85f
                        )
                    )
                }
            }
            return
        }

        // Deterministic fallback: link neighbors with meaningful keyword or semantic overlap
        val newTokens = extractSignificantTokens(newNode.rawText)
        for ((neighbor, score) in candidates) {
            val shared = newTokens.intersect(extractSignificantTokens(neighbor.rawText))
            if (shared.isNotEmpty() || score >= 0.32f) {
                runCatching {
                    dao.insertRelation(
                        MemoryRelationEntity(
                            subjectFactId = newNode.id,
                            predicate = "RELATES_TO",
                            objectFactId = neighbor.id,
                            confidenceScore = score.coerceIn(0.35f, 0.9f)
                        )
                    )
                }
            }
        }
    }

    private suspend fun extractRelationsViaLlm(
        newFact: String,
        candidates: List<MemoryNode>
    ): List<Pair<MemoryNode, String>> {
        val client = aiClientProvider?.invoke() ?: return emptyList()
        val numbered = candidates.mapIndexed { idx, node -> "$idx: \"${node.rawText}\"" }.joinToString("\n")
        val prompt = """
            Given a new user memory fact and candidate existing facts, identify genuine semantic relations.
            New fact: "$newFact"
            Candidates:
            $numbered

            Return ONLY a JSON array of objects like [{"index": 0, "predicate": "RELATES_TO"}],
            using concise UPPER_SNAKE_CASE predicates (e.g., PREFERS_WITH, WORKS_ON, CAUSED_BY, PART_OF, RELATES_TO).
            Return [] if none are genuinely related.
        """.trimIndent()

        val reply = runCatching {
            client.sendMessage(listOf(AiMessage(role = "user", content = prompt)), AiContext()).message
        }.getOrNull()?.trim().orEmpty()

        val jsonStart = reply.indexOf('[')
        val jsonEnd = reply.lastIndexOf(']')
        if (jsonStart == -1 || jsonEnd <= jsonStart) return emptyList()

        return runCatching {
            val arr = JSONArray(reply.substring(jsonStart, jsonEnd + 1))
            val out = mutableListOf<Pair<MemoryNode, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val idx = obj.optInt("index", -1)
                val pred = obj.optString("predicate").trim()
                    .uppercase()
                    .replace(Regex("[^A-Z0-9_]+"), "_")
                    .trim('_')
                if (idx in candidates.indices && pred.isNotEmpty()) {
                    out.add(candidates[idx] to pred)
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun extractSignificantTokens(text: String): Set<String> {
        val stopWords = setOf(
            "the", "and", "for", "with", "that", "this", "from", "have", "has",
            "are", "was", "were", "user", "likes", "prefers", "about", "into"
        )
        return text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()
    }
}
