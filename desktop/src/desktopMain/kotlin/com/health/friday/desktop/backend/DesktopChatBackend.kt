package com.health.friday.desktop.backend

import com.health.friday.desktop.ai.DesktopAiClient
import com.health.friday.desktop.repository.todayMeals
import com.health.friday.shared.ai.LocalOllamaClient
import com.health.friday.shared.ai.SharedAiOrchestrator
import com.health.friday.shared.domain.ExecutiveReportBuilder
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.ChatRole
import com.health.friday.shared.models.ChatSessionDto
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.tools.WebSearchTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object DesktopChatStorage {
    private val sessionsFile by lazy {
        val userHome = System.getProperty("user.home") ?: "."
        val downloadsDir = File(userHome, "Downloads")
        val dir = File(downloadsDir, "FRIDAY_DATA").apply { if (!exists()) mkdirs() }
        val primaryFile = File(dir, "desktop_chat_sessions.json")

        if (!primaryFile.exists()) {
            runCatching {
                val legacyDFile = File("D:/FRIDAY", "desktop_chat_sessions.json")
                if (legacyDFile.exists() && legacyDFile.canRead()) {
                    legacyDFile.copyTo(primaryFile, overwrite = true)
                } else {
                    val legacyRootFile = File("desktop_chat_sessions.json")
                    if (legacyRootFile.exists() && legacyRootFile.canRead()) {
                        legacyRootFile.copyTo(primaryFile, overwrite = true)
                    }
                }
            }
        }
        primaryFile
    }

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun loadSessions(): List<ChatSessionDto> {
        return try {
            if (sessionsFile.exists()) {
                val text = sessionsFile.readText()
                if (text.isNotBlank()) {
                    json.decodeFromString<List<ChatSessionDto>>(text)
                } else emptyList()
            } else emptyList()
        } catch (e: Exception) {
            System.err.println("[ChatStorage] Load error: ${e.message}")
            emptyList()
        }
    }

    fun saveSessions(sessions: List<ChatSessionDto>) {
        try {
            val jsonText = json.encodeToString(sessions)
            sessionsFile.writeText(jsonText)
        } catch (e: Exception) {
            System.err.println("[ChatStorage] Save error: ${e.message}")
        }
    }

    fun clearAll() {
        try {
            if (sessionsFile.exists()) {
                sessionsFile.delete()
            }
        } catch (_: Exception) {}
    }
}

data class DesktopExecutiveSnapshot(
    val meals: List<FridayMealDto>,
    val signals: DailySignalDto,
    val tasks: List<FridayTaskDto>
)

/**
 * Desktop AI & chat session backend, decoupled from Compose UI state and sync persistence.
 */
class DesktopChatBackend(
    val orchestrator: SharedAiOrchestrator,
    private val ollamaClient: LocalOllamaClient = LocalOllamaClient(),
    private val aiClient: DesktopAiClient = DesktopAiClient(orchestrator, ollamaClient),
    private val webSearchTool: WebSearchTool = WebSearchTool(),
    private val snapshotProvider: () -> DesktopExecutiveSnapshot
) {
    private val defaultWelcomeMsg = ChatMessageDto(
        "1",
        ChatRole.ASSISTANT,
        "F.R.I.D.A.Y. Desktop online.",
        System.currentTimeMillis()
    )

    val sessions = MutableStateFlow<List<ChatSessionDto>>(emptyList())
    val currentSessionId = MutableStateFlow("")
    val messages = MutableStateFlow<List<ChatMessageDto>>(listOf(defaultWelcomeMsg))

    val apiKey = MutableStateFlow("")
    val personaStyle = MutableStateFlow("Clean Assistant")
    val localModelName = MutableStateFlow("llama3.2:1b")

    init {
        orchestrator.registerTool(webSearchTool)
        loadInitialSessions()
    }

    private fun loadInitialSessions() {
        val loaded = DesktopChatStorage.loadSessions()
        if (loaded.isNotEmpty()) {
            sessions.value = loaded
            val active = loaded.first()
            currentSessionId.value = active.id
            messages.value = active.messages.ifEmpty { listOf(defaultWelcomeMsg) }
        } else {
            createNewSession()
        }
    }

    fun createNewSession() {
        val freshId = "session_${System.currentTimeMillis()}"
        val freshSession = ChatSessionDto(
            id = freshId,
            title = "New Chat",
            timestamp = System.currentTimeMillis(),
            messages = listOf(defaultWelcomeMsg)
        )
        sessions.value = listOf(freshSession) + sessions.value
        currentSessionId.value = freshId
        messages.value = freshSession.messages
        DesktopChatStorage.saveSessions(sessions.value)
    }

    fun switchSession(sessionId: String) {
        val session = sessions.value.firstOrNull { it.id == sessionId } ?: return
        currentSessionId.value = session.id
        messages.value = session.messages.ifEmpty { listOf(defaultWelcomeMsg) }
    }

    fun deleteSession(sessionId: String) {
        val updated = sessions.value.filter { it.id != sessionId }
        sessions.value = updated
        DesktopChatStorage.saveSessions(updated)

        if (currentSessionId.value == sessionId) {
            if (updated.isNotEmpty()) {
                switchSession(updated.first().id)
            } else {
                createNewSession()
            }
        }
    }

    fun clearAllChatSessions() {
        DesktopChatStorage.clearAll()
        sessions.value = emptyList()
        createNewSession()
    }

    fun updateSettings(newKey: String, newPersona: String, newModel: String = "llama3.2:1b") {
        apiKey.value = newKey
        personaStyle.value = newPersona
        localModelName.value = newModel
    }

    fun sendMessage(userText: String, scope: CoroutineScope) {
        val userMsg = ChatMessageDto(
            id = "msg_${System.currentTimeMillis()}",
            sender = ChatRole.USER,
            text = userText,
            timestamp = System.currentTimeMillis()
        )
        messages.value = messages.value + userMsg

        val currSession = sessions.value.firstOrNull { it.id == currentSessionId.value }
        if (currSession != null && (currSession.title == "New Chat" || currSession.title.isBlank())) {
            updateSessionTitle(currentSessionId.value, generateSmartTitle(userText))
        }

        saveCurrentSessionMessages()

        scope.launch {
            val botMsgId = "msg_${System.currentTimeMillis() + 1}"
            val initialBotMsg = ChatMessageDto(
                id = botMsgId,
                sender = ChatRole.ASSISTANT,
                text = "⚡ Analyzing prompt & initializing AI...",
                timestamp = System.currentTimeMillis()
            )
            messages.value = messages.value + initialBotMsg

            val directOutcome = tryExecuteDeterministicTool(userText)
            if (directOutcome != null) {
                updateBotMessage(botMsgId, directOutcome)
                return@launch
            }

            val lower = userText.lowercase().trim()
            if (lower.contains("analyze") || lower.contains("analysis") || lower.contains("report") || lower.contains("audit")) {
                val report = buildExecutiveReport(lower)
                updateBotMessage(botMsgId, report)
                return@launch
            }

            val historyText = messages.value
                .filter { !it.text.startsWith("⚡") && !it.text.startsWith("🌐") }
                .takeLast(6)
                .joinToString("\n") { msg ->
                    val role = if (msg.sender == ChatRole.USER) "User" else "Assistant"
                    "$role: ${msg.text}"
                }

            val promptToUse = if (requiresWebSearch(userText)) {
                val searchQuery = userText
                    .removePrefix("search ")
                    .removePrefix("find ")
                    .removePrefix("tell me about ")
                    .removePrefix("what is ")
                    .removePrefix("latest info on ")
                    .trim()
                updateBotMessage(botMsgId, "🌐 Searching web for: \"$searchQuery\"...")
                val webResults = webSearchTool.execute(mapOf("query" to searchQuery.ifEmpty { userText }))
                updateBotMessage(botMsgId, "⚡ Synthesizing web results...")
                """
                    Search Results:
                    $webResults

                    User Query: $userText
                """.trimIndent()
            } else {
                if (historyText.isNotBlank()) {
                    "Conversation Context:\n$historyText\n\n$userText"
                } else {
                    userText
                }
            }

            val sb = StringBuilder()
            val success = aiClient.generateStreamingResponse(
                userPrompt = promptToUse,
                apiKey = apiKey.value,
                personaStyle = personaStyle.value,
                localModelName = localModelName.value
            ) { token ->
                sb.append(token)
                updateBotMessage(botMsgId, sb.toString())
            }

            if (!success || sb.isBlank()) {
                val fallback = aiClient.generateFallbackResponse(userText, personaStyle.value)
                updateBotMessage(botMsgId, fallback)
            }
        }
    }

    internal suspend fun tryExecuteDeterministicTool(userText: String): String? {
        val trimmed = userText.trim()
        val lower = trimmed.lowercase()

        val urlMatch = Regex("""https?://\S+""").find(trimmed)
        if (lower.startsWith("open ") && urlMatch != null) {
            val tool = findTool("open_browser") ?: return null
            return "${tool.execute(mapOf("url" to urlMatch.value))}."
        }

        if (lower.startsWith("copy ")) {
            val tool = findTool("copy_clipboard") ?: return null
            return "${tool.execute(mapOf("text" to trimmed.substring(5).trim()))}."
        }

        // /task <title> or "add task <title>"
        if (lower.startsWith("/task ") || lower.startsWith("add task ") || lower.startsWith("create task ")) {
            val title = trimmed.replace(Regex("""^(?i)(/task|add task|create task)\s+"""), "").trim()
            val tool = findTool("tasks") ?: return null
            if (title.isNotBlank()) {
                return tool.execute(mapOf("action" to "add", "title" to title))
            }
        }

        if (lower == "/tasks" || lower == "list tasks" || lower == "show my tasks") {
            val tool = findTool("tasks") ?: return null
            return tool.execute(mapOf("action" to "list"))
        }

        // /water <ml> or "log water <ml>"
        val waterMatch = Regex("""^(?i)(?:/water|log water|drank|drink)\s+(\d{2,4})\s*(?:ml)?$""").find(trimmed)
        if (waterMatch != null) {
            val tool = findTool("nutrition") ?: return null
            return tool.execute(mapOf("action" to "log_water", "amount_ml" to waterMatch.groupValues[1]))
        }

        // /remind <title> in <N>m OR "remind me to <title> in <N> minutes"
        val remindMatch = Regex("""^(?i)(?:/remind|remind me(?: to)?)\s+(.+?)\s+in\s+(\d{1,4})\s*(?:m|min|mins|minutes?)$""").find(trimmed)
        if (remindMatch != null) {
            val tool = findTool("reminders") ?: return null
            return tool.execute(
                mapOf(
                    "action" to "add",
                    "title" to remindMatch.groupValues[1].trim(),
                    "in_minutes" to remindMatch.groupValues[2]
                )
            )
        }
        if (lower == "/reminders" || lower == "list reminders" || lower == "show reminders") {
            val tool = findTool("reminders") ?: return null
            return tool.execute(mapOf("action" to "list"))
        }

        if (lower == "/sys" || lower == "system info" || lower == "pc status") {
            val tool = findTool("system_info") ?: return null
            return tool.execute(emptyMap())
        }

        if (lower.startsWith("/goal ") || lower.startsWith("add goal ") || lower.startsWith("create goal ")) {
            val title = trimmed.replace(Regex("""^(?i)(/goal|add goal|create goal)\s+"""), "").trim()
            val tool = findTool("goals") ?: return null
            if (title.isNotBlank()) {
                return tool.execute(mapOf("action" to "add", "title" to title))
            }
        }
        if (lower == "/goals" || lower == "list goals" || lower == "show my goals") {
            val tool = findTool("goals") ?: return null
            return tool.execute(mapOf("action" to "list"))
        }

        if (lower.startsWith("/journal search ")) {
            val query = trimmed.substringAfter("/journal search ").trim()
            val tool = findTool("journal") ?: return null
            return tool.execute(mapOf("action" to "search", "query" to query))
        }
        if (lower.startsWith("/journal ")) {
            val text = trimmed.substringAfter("/journal ").trim()
            val tool = findTool("journal") ?: return null
            if (text.isNotBlank()) {
                return tool.execute(mapOf("action" to "add", "text" to text))
            }
        }
        if (lower == "/journal" || lower == "recent journal") {
            val tool = findTool("journal") ?: return null
            return tool.execute(mapOf("action" to "recent"))
        }

        if (lower == "/health" || lower == "health summary") {
            val tool = findTool("health_summary") ?: return null
            return tool.execute(emptyMap())
        }

        if (lower == "/briefing" || lower == "briefing" || lower == "executive briefing") {
            return buildExecutiveReport("briefing")
        }

        return null
    }

    private fun findTool(name: String) =
        orchestrator.getAvailableTools().firstOrNull { it.name == name }

    suspend fun generateJournalFeedback(journalText: String): String {
        val cleanText = journalText.trim()
        require(cleanText.isNotEmpty()) { "Journal entry is empty" }

        val prompt = """
            Read this journal entry and respond naturally, like a good friend.
            Reply in 1-3 sentences. Show you understood it. Do not diagnose, invent details,
            force advice, use emojis, start with a greeting, or mention being an AI.
            Return only the plain-text response that should appear under the journal entry.

            Journal entry:
            $cleanText
        """.trimIndent()

        val reply = aiClient.generateResponse(
            userPrompt = prompt,
            apiKey = apiKey.value,
            personaStyle = personaStyle.value,
            localModelName = localModelName.value
        ).trim()

        if (reply.isEmpty() || reply.contains("couldn't reach your local Ollama model", ignoreCase = true)) {
            throw IllegalStateException("Local Ollama model and Gemini fallback are unavailable for journal feedback.")
        }
        return cleanAiFormatting(reply)
    }

    internal fun buildExecutiveReport(lowerQuery: String): String {
        val snapshot = snapshotProvider()
        val todayMeals = snapshot.meals.todayMeals()
        return when {
            lowerQuery.contains("nutrition") || lowerQuery.contains("food") ||
                lowerQuery.contains("calorie") || lowerQuery.contains("diet") ->
                ExecutiveReportBuilder.analyzeNutrition(todayMeals)

            lowerQuery.contains("health") || lowerQuery.contains("sleep") ||
                lowerQuery.contains("body") || lowerQuery.contains("recovery") ->
                ExecutiveReportBuilder.analyzeHealth(snapshot.signals)

            lowerQuery.contains("task") || lowerQuery.contains("todo") ||
                lowerQuery.contains("productivity") || lowerQuery.contains("goal") ->
                ExecutiveReportBuilder.analyzeProductivity(snapshot.tasks)

            else ->
                ExecutiveReportBuilder.buildExecutiveStatus(todayMeals, snapshot.signals, snapshot.tasks)
        }
    }

    private fun generateSmartTitle(input: String): String {
        val clean = input
            .removePrefix("search ")
            .removePrefix("find ")
            .removePrefix("tell me about ")
            .removePrefix("what is ")
            .removePrefix("latest info on ")
            .trim()
        val words = clean.split(" ").filter { it.isNotBlank() }.take(6)
        val title = words.joinToString(" ").replaceFirstChar {
            if (it.isLowerCase()) it.titlecase() else it.toString()
        }
        return if (title.length > 42) title.substring(0, 40) + "..." else title.ifEmpty { "General Chat" }
    }

    private fun updateSessionTitle(sessionId: String, newTitle: String) {
        sessions.value = sessions.value.map { s ->
            if (s.id == sessionId) s.copy(title = newTitle) else s
        }
        DesktopChatStorage.saveSessions(sessions.value)
    }

    private fun requiresWebSearch(text: String): Boolean {
        val cleanLower = text.lowercase().replace(Regex("""[^a-z0-9\s]"""), "").trim()
        if (cleanLower.startsWith("search ") || cleanLower.startsWith("find news") || cleanLower.startsWith("google ")) {
            return true
        }
        val liveSignals = listOf("latest news", "weather in", "stock price", "live score", "today news", "upcoming movie")
        return liveSignals.any { cleanLower.contains(it) }
    }

    private fun cleanAiFormatting(text: String): String {
        var clean = text
        clean = clean.replace(Regex("""(?s)^\s*I'm happy to help you with your questions.*?\n\n"""), "")
        clean = clean.replace(Regex("""(?m)^\s*(Recent Context:|Your Question:|Current Question:|Current User Query:|Conversation Context:).*$"""), "")
        clean = clean.replace(Regex("""\[([^\]]+)\]\([^\)]+\)"""), "$1")
        clean = clean.replace(Regex("""https?://\S+"""), "")
        clean = clean.replace(Regex("""(?m)^\s*Please note that this is a synthesis.*$"""), "")
        return clean.trim()
    }

    private fun updateBotMessage(msgId: String, newText: String) {
        val formattedText = if (newText.startsWith("⚡") || newText.startsWith("🌐")) newText else cleanAiFormatting(newText)
        messages.value = messages.value.map { msg ->
            if (msg.id == msgId) msg.copy(text = formattedText) else msg
        }
        saveCurrentSessionMessages()
    }

    private fun saveCurrentSessionMessages() {
        val cleanMsgs = messages.value.filter { !it.text.startsWith("⚡") && !it.text.startsWith("🌐") }
        sessions.value = sessions.value.map { s ->
            if (s.id == currentSessionId.value) s.copy(messages = cleanMsgs, timestamp = System.currentTimeMillis()) else s
        }
        DesktopChatStorage.saveSessions(sessions.value)
    }
}
