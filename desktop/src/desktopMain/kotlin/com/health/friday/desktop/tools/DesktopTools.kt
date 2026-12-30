package com.health.friday.desktop.tools

import com.health.friday.desktop.repository.HealthArchiveRecordSummary
import com.health.friday.shared.ai.SharedTool
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import com.health.friday.shared.sync.cloud.JournalSyncPayload
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OpenWebPageTool : SharedTool {
    override val name: String = "open_browser"
    override val description: String = "Opens an http/https URL in the desktop default browser. Argument: 'url'"

    override suspend fun execute(params: Map<String, String>): String {
        val url = params["url"] ?: return "Error: 'url' parameter missing"
        val uri = try { URI(url.trim()) } catch (_: Exception) { return "Error: invalid URL" }
        // file:, javascript: and custom schemes are refused.
        if (uri.scheme?.lowercase() !in setOf("http", "https")) {
            return "Refused: only http and https links can be opened"
        }
        return try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                "Opened $url in the browser"
            } else {
                "Desktop browsing not supported on this platform"
            }
        } catch (e: Exception) {
            "Failed to open browser: ${e.message}"
        }
    }
}

class CopyClipboardTool : SharedTool {
    override val name: String = "copy_clipboard"
    override val description: String = "Copies text to the PC system clipboard. Argument: 'text'"

    override suspend fun execute(params: Map<String, String>): String {
        val text = params["text"] ?: return "Error: 'text' parameter missing"
        return try {
            val selection = StringSelection(text)
            Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
            "Text copied to system clipboard"
        } catch (e: Exception) {
            "Failed to copy to clipboard: ${e.message}"
        }
    }
}

class DesktopTasksTool(
    private val getTasks: () -> List<FridayTaskDto>,
    private val onAddTask: (String) -> Unit,
    private val onToggleTask: (FridayTaskDto) -> Unit
) : SharedTool {
    override val name: String = "tasks"
    override val description: String =
        "Manage tasks on FRIDAY Desktop. Args: action ('list'|'add'|'complete'), title (for add/complete)."

    override suspend fun execute(params: Map<String, String>): String {
        val action = params["action"]?.trim()?.lowercase() ?: "list"
        val title = params["title"]?.trim().orEmpty()
        return when (action) {
            "add" -> {
                if (title.isBlank()) return "Error: task 'title' is required."
                onAddTask(title)
                "Added task '$title' to FRIDAY sync store."
            }
            "complete" -> {
                if (title.isBlank()) return "Error: task 'title' is required to complete."
                val match = getTasks().firstOrNull { !it.isCompleted && it.title.contains(title, ignoreCase = true) }
                    ?: return "No pending task matching '$title'."
                onToggleTask(match)
                "Marked '${match.title}' complete."
            }
            else -> {
                val pending = getTasks().filter { !it.isCompleted }
                if (pending.isEmpty()) "No pending tasks."
                else "Pending tasks (${pending.size}): " + pending.take(10).joinToString("; ") { it.title }
            }
        }
    }
}

class DesktopNutritionTool(
    private val getTodayMeals: () -> List<FridayMealDto>,
    private val getSignals: () -> DailySignalDto,
    private val onLogMeal: (String, Int, Float, Float, Float) -> Unit,
    private val onAddWater: (Int) -> Unit
) : SharedTool {
    override val name: String = "nutrition"
    override val description: String =
        "Log water or meals, or read today's calories and hydration. Args: action ('summary'|'log_water'|'log_meal'), amount_ml, name, calories, protein, carbs, fat."

    override suspend fun execute(params: Map<String, String>): String {
        return when (params["action"]?.trim()?.lowercase() ?: "summary") {
            "log_water" -> {
                val ml = params["amount_ml"]?.toIntOrNull()?.takeIf { it > 0 } ?: 250
                onAddWater(ml)
                "Logged $ml ml water."
            }
            "log_meal" -> {
                val mealName = params["name"]?.trim().orEmpty()
                val kcal = params["calories"]?.toIntOrNull() ?: 0
                if (mealName.isBlank() || kcal <= 0) {
                    return "Error: 'name' and positive 'calories' are required."
                }
                val p = params["protein"]?.toFloatOrNull() ?: 0f
                val c = params["carbs"]?.toFloatOrNull() ?: 0f
                val f = params["fat"]?.toFloatOrNull() ?: 0f
                onLogMeal(mealName, kcal, p, c, f)
                "Logged meal '$mealName' ($kcal kcal)."
            }
            else -> {
                val meals = getTodayMeals()
                val kcal = meals.sumOf { it.calories }
                val water = getSignals().waterIntakeMl ?: 0
                "Today's nutrition: $kcal kcal across ${meals.size} meal(s), Water: $water ml."
            }
        }
    }
}

class DesktopReminderTool(
    private val getReminders: () -> List<FridayReminderDto>,
    private val onAddReminder: (String, Long, Boolean) -> Unit
) : SharedTool {
    override val name: String = "reminders"
    override val description: String =
        "List or create synced reminders on Desktop & Android. Args: action ('list'|'add'), title, in_minutes, time_millis, repeat_daily."

    override suspend fun execute(params: Map<String, String>): String {
        return when (params["action"]?.trim()?.lowercase() ?: "list") {
            "add" -> {
                val title = params["title"]?.trim().orEmpty()
                if (title.isBlank()) return "Error: reminder 'title' is required."
                val inMinutes = params["in_minutes"]?.toLongOrNull()
                val timeMillis = params["time_millis"]?.toLongOrNull()
                    ?: if (inMinutes != null && inMinutes > 0L) System.currentTimeMillis() + inMinutes * 60_000L
                    else System.currentTimeMillis() + 30 * 60_000L
                val repeatDaily = params["repeat_daily"]?.equals("true", ignoreCase = true) == true
                onAddReminder(title, timeMillis, repeatDaily)
                val fmt = SimpleDateFormat("HH:mm, dd MMM", Locale.getDefault())
                "Scheduled reminder '$title' for ${fmt.format(Date(timeMillis))}."
            }
            else -> {
                val active = getReminders().filter { !it.isTriggered }
                if (active.isEmpty()) return "No active reminders scheduled."
                val fmt = SimpleDateFormat("HH:mm, dd MMM", Locale.getDefault())
                "Active reminders (${active.size}): " + active.take(10).joinToString("; ") {
                    "${it.message} at ${fmt.format(Date(it.timeMillis))}"
                }
            }
        }
    }
}

class DesktopSystemInfoTool : SharedTool {
    override val name: String = "system_info"
    override val description: String = "Returns host PC OS, JVM memory, CPU cores, and current local time."

    override suspend fun execute(params: Map<String, String>): String {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val maxMb = rt.maxMemory() / (1024 * 1024)
        val now = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        return "OS: ${System.getProperty("os.name")} (${System.getProperty("os.arch")}), " +
            "CPU cores: ${rt.availableProcessors()}, Heap: ${usedMb}MB / ${maxMb}MB, Time: $now"
    }
}

class DesktopGoalsTool(
    private val getGoals: () -> List<GoalSyncPayload>,
    private val onAddGoal: (String) -> Unit,
    private val onToggleGoal: (GoalSyncPayload) -> Unit
) : SharedTool {
    override val name: String = "goals"
    override val description: String =
        "Manage long-term goals on FRIDAY Desktop. Args: action ('list'|'add'|'complete'), title."

    override suspend fun execute(params: Map<String, String>): String {
        val action = params["action"]?.trim()?.lowercase() ?: "list"
        val title = params["title"]?.trim().orEmpty()
        return when (action) {
            "add" -> {
                if (title.isBlank()) return "Error: goal 'title' is required."
                onAddGoal(title)
                "Added goal '$title' to FRIDAY sync store."
            }
            "complete" -> {
                if (title.isBlank()) return "Error: goal 'title' is required."
                val match = getGoals().firstOrNull { !it.isDone && it.title.contains(title, ignoreCase = true) }
                    ?: return "No active goal matching '$title'."
                onToggleGoal(match)
                "Marked goal '${match.title}' complete."
            }
            else -> {
                val active = getGoals().filter { !it.isDone }
                if (active.isEmpty()) "No active goals."
                else "Active goals (${active.size}): " + active.take(10).joinToString("; ") { it.title }
            }
        }
    }
}

class DesktopJournalTool(
    private val getEntries: () -> List<JournalSyncPayload>,
    private val onAddEntry: (String) -> Unit
) : SharedTool {
    override val name: String = "journal"
    override val description: String =
        "Search, read recent, or add journal entries on FRIDAY Desktop. Args: action ('recent'|'search'|'add'), query, text."

    override suspend fun execute(params: Map<String, String>): String {
        return when (params["action"]?.trim()?.lowercase() ?: "recent") {
            "add" -> {
                val text = (params["text"] ?: params["query"])?.trim().orEmpty()
                if (text.isBlank()) return "Error: journal 'text' is required."
                onAddEntry(text)
                "Saved journal entry to FRIDAY sync store."
            }
            "search" -> {
                val q = (params["query"] ?: params["text"])?.trim().orEmpty()
                if (q.isBlank()) return "Error: 'query' is required."
                val matches = getEntries().filter {
                    it.text.contains(q, ignoreCase = true) || (it.feedback?.contains(q, ignoreCase = true) == true)
                }.sortedByDescending { it.createdAt }.take(5)
                if (matches.isEmpty()) "No journal entries matching '$q'."
                else "Matching journal entries (${matches.size}):\n" + matches.joinToString("\n") {
                    "- ${it.text.take(120)}"
                }
            }
            else -> {
                val recent = getEntries().sortedByDescending { it.createdAt }.take(5)
                if (recent.isEmpty()) "No journal entries recorded yet."
                else "Recent journal entries (${recent.size}):\n" + recent.joinToString("\n") {
                    "- ${it.text.take(120)}"
                }
            }
        }
    }
}

class DesktopHealthSummaryTool(
    private val getSignals: () -> DailySignalDto,
    private val getArchiveRecords: () -> List<HealthArchiveRecordSummary>
) : SharedTool {
    override val name: String = "health_summary"
    override val description: String = "Returns today's synced health vitals and Health Connect archive counts."

    override suspend fun execute(params: Map<String, String>): String {
        val s = getSignals()
        val archive = getArchiveRecords()
        val sleepText = if (s.sleepDurationMinutes > 0) "${s.sleepDurationMinutes / 60}h ${s.sleepDurationMinutes % 60}m" else "—"
        val hrText = if (s.heartRateBpm > 0) "${s.heartRateBpm} bpm" else "—"
        val archiveBreakdown = archive.groupingBy { it.recordType }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(5)
            .joinToString(", ") { "${it.key}: ${it.value}" }
            .ifBlank { "none synced yet" }
        return "Health Vitals — Steps: ${s.stepCount}, Sleep: $sleepText, HR: $hrText, " +
            "Active mins: ${s.activeMinutes ?: 0}, Water: ${s.waterIntakeMl ?: 0} ml. " +
            "Health Connect Archive (${archive.size} total): $archiveBreakdown."
    }
}
