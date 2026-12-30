package com.health.friday.protocols

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.health.friday.MainActivity
import com.health.friday.ai.AiToolRegistry
import com.health.friday.data.local.DailySignalsDao
import com.health.friday.data.local.DailySignalsEntity
import com.health.friday.proactive.NotificationActionReceiver
import com.health.friday.proactive.NudgePolicy
import com.health.friday.proactive.ProactiveDao
import com.health.friday.proactive.ProtocolEntity
import com.health.friday.ui.dynamicisland.DynamicIslandManager
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import com.health.friday.util.DayRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * The "If-This-Then-That" engine. It never calls the LLM: when a protocol's condition
 * is true it looks the tool up in [AiToolRegistry] and executes it directly.
 *
 * Trigger JSON (leaf):  {"metric":"hour","operator":">=","value":22}
 * Combine with "and" / "or" (an object or an array of objects), nested as deep as needed:
 *   {"metric":"hour","operator":">=","value":22,
 *    "and":{"metric":"screenTimeMinutes","operator":">","value":120}}
 *
 * Metrics: hour, steps, water (waterMl), kcal, protein, carbs, fat, sleepMinutes,
 * screenTimeMinutes, restingHr, lastMealHour, tasksPending, tasksCompleted, workoutMinutes.
 * Unknown (null) data never satisfies a condition.
 *
 * Autonomy levels: SILENT_AUTO (run), TELL_AFTER (run, then notify),
 * ASK_FIRST (notify with a "Run it" button). Anything else is treated as ASK_FIRST.
 */
class ProtocolEngine(
    private val context: Context,
    private val proactiveDao: ProactiveDao,
    private val signalsDao: DailySignalsDao,
    private val toolRegistry: AiToolRegistry
) {

    /** Seeds the example protocol on first run so the engine has something to evaluate. */
    suspend fun seedDefaultsIfEmpty() {
        if (proactiveDao.getProtocolCount() > 0) return
        proactiveDao.insertProtocol(
            ProtocolEntity(
                title = "Late Night Lock Down",
                triggerConditionJson =
                    """{"metric":"hour","operator":">=","value":22,"and":{"metric":"screenTimeMinutes","operator":">","value":120}}""",
                actionTool = "start_focus_mode",
                actionPayloadJson = """{"state":"on"}""",
                autonomyLevel = "ASK_FIRST"
            )
        )
    }

    /** Called by HealthTelemetryWorker right after it has refreshed today's daily_signals row. */
    suspend fun evaluateAndTrigger() {
        val protocols = proactiveDao.getActiveProtocols()
        if (protocols.isEmpty()) return

        // Must be TODAY's row; the newest row could be stale if today was never built.
        val todayStr = LocalDate.now().toString()
        val signals = signalsDao.getSignalForDate(todayStr) ?: return

        for (protocol in protocols) {
            try {
                val condition = JSONObject(protocol.triggerConditionJson)
                if (!evaluate(condition, signals)) continue
                if (alreadyFiredToday(protocol)) continue

                // Claim the slot first so a slow/failed action can't fire twice in one day.
                proactiveDao.insertNudge(
                    com.health.friday.proactive.NudgeHistoryEntity(
                        type = nudgeType(protocol),
                        timestamp = System.currentTimeMillis(),
                        interacted = false
                    )
                )
                dispatch(protocol)
            } catch (e: Exception) {
                Log.w(TAG, "Skipping protocol '${protocol.title}'", e)
            }
        }
    }

    /** Runs a protocol's action immediately (used by the notification "Run it" button or UI/tool). */
    suspend fun runProtocolById(id: Long): Boolean {
        val protocol = proactiveDao.getProtocolById(id) ?: return false
        return executeAction(protocol) != null
    }

    // ---- condition validation & human formatting -----------------------------------------

    fun validateConditionJson(triggerJson: String): Result<String> {
        return runCatching {
            val root = JSONObject(triggerJson)
            validateNode(root)
            describeNode(root)
        }
    }

    private fun validateNode(node: JSONObject) {
        var hasPart = false
        if (node.has("metric")) {
            val metric = node.optString("metric").trim()
            val operator = node.optString("operator").trim()
            require(isSupportedMetric(metric)) { "Unsupported metric '$metric'. Supported: ${SUPPORTED_METRICS.joinToString()}" }
            require(normalizeOperator(operator) != null) { "Unsupported operator '$operator'. Use <, <=, >, >=, ==, !=" }
            node.getDouble("value")
            hasPart = true
        }
        if (node.has("and")) {
            validateBranch(node.get("and"))
            hasPart = true
        }
        if (node.has("or")) {
            validateBranch(node.get("or"))
            hasPart = true
        }
        require(hasPart) { "Condition object must include 'metric', 'and', or 'or'" }
    }

    private fun validateBranch(value: Any) {
        when (value) {
            is JSONObject -> validateNode(value)
            is JSONArray -> {
                require(value.length() > 0) { "Logical array cannot be empty" }
                for (i in 0 until value.length()) {
                    validateNode(value.getJSONObject(i))
                }
            }
            else -> error("Logical branch must be a JSON object or array")
        }
    }

    // ---- condition evaluation -------------------------------------------------------------

    private fun evaluate(node: JSONObject, s: DailySignalsEntity): Boolean {
        var result = if (node.has("metric")) evaluateLeaf(node, s) else true

        if (node.has("and")) {
            result = result && allOf(node.get("and"), s)
        }
        if (node.has("or")) {
            result = result || anyOf(node.get("or"), s)
        }
        return result
    }

    private fun allOf(value: Any, s: DailySignalsEntity): Boolean = when (value) {
        is JSONObject -> evaluate(value, s)
        is JSONArray -> (0 until value.length()).all { evaluate(value.getJSONObject(it), s) }
        else -> false
    }

    private fun anyOf(value: Any, s: DailySignalsEntity): Boolean = when (value) {
        is JSONObject -> evaluate(value, s)
        is JSONArray -> (0 until value.length()).any { evaluate(value.getJSONObject(it), s) }
        else -> false
    }

    private fun evaluateLeaf(node: JSONObject, s: DailySignalsEntity): Boolean {
        val metric = node.getString("metric")
        val operator = normalizeOperator(node.getString("operator")) ?: return false
        val target = node.getDouble("value")

        val actual: Double = metricValue(metric, s) ?: return false

        return when (operator) {
            "<" -> actual < target
            "<=" -> actual <= target
            ">" -> actual > target
            ">=" -> actual >= target
            "==" -> actual == target
            "!=" -> actual != target
            else -> false
        }
    }

    private fun metricValue(metric: String, s: DailySignalsEntity): Double? =
        when (normalizeMetric(metric)) {
            "hour" -> LocalTime.now().let { it.hour + it.minute / 60.0 }
            "steps" -> s.steps?.toDouble()
            "waterml" -> s.waterMl?.toDouble()
            "kcal" -> s.kcal?.toDouble()
            "protein" -> s.proteinGrams?.toDouble()
            "carbs" -> s.carbsGrams?.toDouble()
            "fat" -> s.fatGrams?.toDouble()
            "sleepminutes" -> s.sleepMinutes?.toDouble()
            "sleephours" -> s.sleepMinutes?.let { it / 60.0 }
            "screentimeminutes" -> s.screenTimeMinutes?.toDouble()
            "restinghr" -> s.restingHr?.toDouble()
            "lastmealhour" -> s.lastMealHour?.toDouble()
            "taskspending" -> s.tasksPending.toDouble()
            "taskscompleted" -> s.tasksCompleted.toDouble()
            "workoutminutes" -> s.workoutMinutes.toDouble()
            else -> null
        }

    // ---- throttling -----------------------------------------------------------------------

    private fun nudgeType(p: ProtocolEntity) = NudgePolicy.PROTOCOL_PREFIX + p.id

    /** A protocol fires at most once per day, otherwise every 4-hour worker run would repeat it. */
    private suspend fun alreadyFiredToday(p: ProtocolEntity): Boolean {
        val last = proactiveDao.getLastNudgeOfType(nudgeType(p)) ?: return false
        return last.timestamp >= DayRange.today().first
    }

    // ---- action dispatch ------------------------------------------------------------------

    private suspend fun dispatch(protocol: ProtocolEntity) {
        when (protocol.autonomyLevel.uppercase()) {
            "SILENT_AUTO", "AUTO_EXECUTE", "AUTO-EXECUTE" -> executeAction(protocol)
            "TELL_AFTER" -> {
                val output = executeAction(protocol)
                if (protocol.actionTool != BUILTIN_NOTIFY_TOOL && protocol.actionTool != "notify") {
                    notifyUser(
                        protocol,
                        "Done: ${protocol.title}",
                        output ?: "I tried to run it, but it didn't work.",
                        askFirst = false
                    )
                }
            }
            else -> notifyUser(
                protocol,
                protocol.title,
                "Conditions met. Want me to run \"${protocol.actionTool}\"?",
                askFirst = true
            )
        }
    }

    /** Executes the protocol's tool straight from the registry (or built-in notify). Returns output, or null on failure. */
    private suspend fun executeAction(protocol: ProtocolEntity): String? {
        val payload = runCatching { JSONObject(protocol.actionPayloadJson.ifBlank { "{}" }) }
            .getOrDefault(JSONObject())

        if (protocol.actionTool.equals(BUILTIN_NOTIFY_TOOL, ignoreCase = true) ||
            protocol.actionTool.equals("notify", ignoreCase = true)
        ) {
            val title = payload.optString("title").ifBlank { protocol.title }
            val message = payload.optString("message").ifBlank { "Rule triggered: ${describeCondition(protocol.triggerConditionJson)}" }
            notifyUser(protocol, title, message, askFirst = false)
            return message
        }

        val tool = toolRegistry.getTool(protocol.actionTool)
        if (tool == null) {
            Log.w(TAG, "No tool named '${protocol.actionTool}' for protocol '${protocol.title}'")
            return null
        }

        return try {
            val args = mutableMapOf<String, String>()
            payload.keys().forEach { key -> args[key] = payload.get(key).toString() }

            val outcome = tool.executeTyped(args)
            Log.i(TAG, "Protocol '${protocol.title}' executed ${tool.name}: ${outcome.message}")
            outcome.message
        } catch (e: Exception) {
            Log.e(TAG, "Protocol '${protocol.title}' failed", e)
            null
        }
    }

    private fun notifyUser(protocol: ProtocolEntity, title: String, text: String, askFirst: Boolean) {
        if (!FridayLiveUpdateManager.hasNotificationPermission(context)) return

        val appContext = context.applicationContext ?: context
        val notificationId = NOTIFICATION_BASE_ID + protocol.id.toInt()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun action(name: String, requestCode: Int): PendingIntent {
            val i = Intent(appContext, NotificationActionReceiver::class.java).apply {
                this.action = name
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(NotificationActionReceiver.EXTRA_NUDGE_TYPE, nudgeType(protocol))
                putExtra(NotificationActionReceiver.EXTRA_PROTOCOL_ID, protocol.id)
            }
            return PendingIntent.getBroadcast(appContext, requestCode + protocol.id.toInt() * 10, i, flags)
        }

        FridayLiveUpdateManager.postPriorityAlertLiveUpdate(
            context = appContext,
            notificationId = notificationId,
            title = title,
            subtitle = if (askFirst) "Protocol Action Ready" else "Protocol Executed",
            message = text,
            shortCriticalText = "RULE",
            nudgeType = nudgeType(protocol),
            primaryActionLabel = if (askFirst) "Run it" else null,
            primaryActionIntent = if (askFirst) action(NotificationActionReceiver.ACTION_RUN_PROTOCOL, 1) else null,
            urgent = askFirst
        )

        DynamicIslandManager.postNotification(
            title = title,
            message = text,
            appLabel = "FRIDAY Protocol",
            categoryLabel = if (askFirst) "Action Ready" else "Executed",
            onOpen = {
                FridayLiveUpdateManager.cancel(appContext, notificationId)
                if (askFirst) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runProtocolById(protocol.id)
                    }
                } else {
                    appContext.startActivity(
                        Intent(appContext, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                    )
                }
            }
        )
    }

    companion object {
        private const val TAG = "FRIDAY_PROTOCOL"
        private const val NOTIFICATION_BASE_ID = 2000
        const val BUILTIN_NOTIFY_TOOL = "send_notification"

        val SUPPORTED_METRICS = listOf(
            "hour", "steps", "waterMl", "kcal", "protein", "carbs", "fat",
            "sleepMinutes", "sleepHours", "screenTimeMinutes", "restingHr",
            "lastMealHour", "tasksPending", "tasksCompleted", "workoutMinutes"
        )

        fun normalizeMetric(raw: String): String {
            return when (raw.trim().lowercase().replace("-", "_").replace(" ", "_")) {
                "hour", "time_hour", "current_hour" -> "hour"
                "steps", "step_count" -> "steps"
                "water", "waterml", "water_ml" -> "waterml"
                "kcal", "calories", "calories_kcal" -> "kcal"
                "protein", "protein_g", "protein_grams" -> "protein"
                "carbs", "carbs_g", "carbohydrates", "carbs_grams" -> "carbs"
                "fat", "fat_g", "fat_grams" -> "fat"
                "sleepminutes", "sleep_minutes", "sleep_mins" -> "sleepminutes"
                "sleephours", "sleep_hours" -> "sleephours"
                "screentimeminutes", "screen_time_minutes", "screen_time", "screen_minutes" -> "screentimeminutes"
                "restinghr", "resting_hr", "heart_rate", "rhr" -> "restinghr"
                "lastmealhour", "last_meal_hour" -> "lastmealhour"
                "taskspending", "tasks_pending", "pending_tasks" -> "taskspending"
                "taskscompleted", "tasks_completed", "completed_tasks" -> "taskscompleted"
                "workoutminutes", "workout_minutes" -> "workoutminutes"
                else -> raw.trim().lowercase()
            }
        }

        fun isSupportedMetric(raw: String): Boolean {
            return normalizeMetric(raw) in setOf(
                "hour", "steps", "waterml", "kcal", "protein", "carbs", "fat",
                "sleepminutes", "sleephours", "screentimeminutes", "restinghr",
                "lastmealhour", "taskspending", "taskscompleted", "workoutminutes"
            )
        }

        fun normalizeOperator(raw: String): String? {
            return when (raw.trim().lowercase()) {
                "<", "lt" -> "<"
                "<=", "lte" -> "<="
                ">", "gt" -> ">"
                ">=", "gte" -> ">="
                "==", "=", "eq" -> "=="
                "!=", "<>", "ne", "neq" -> "!="
                else -> null
            }
        }

        fun describeCondition(triggerJson: String): String {
            return runCatching {
                describeNode(JSONObject(triggerJson))
            }.getOrDefault(triggerJson)
        }

        private fun describeNode(node: JSONObject): String {
            val parts = mutableListOf<String>()
            if (node.has("metric")) {
                val metric = node.optString("metric")
                val op = node.optString("operator")
                val value = node.opt("value")?.toString() ?: ""
                parts += "$metric $op $value"
            }
            if (node.has("and")) {
                val branch = node.get("and")
                val desc = when (branch) {
                    is JSONObject -> describeNode(branch)
                    is JSONArray -> (0 until branch.length()).joinToString(" AND ") {
                        describeNode(branch.getJSONObject(it))
                    }
                    else -> ""
                }
                if (desc.isNotBlank()) parts += desc
            }
            if (node.has("or")) {
                val branch = node.get("or")
                val desc = when (branch) {
                    is JSONObject -> describeNode(branch)
                    is JSONArray -> (0 until branch.length()).joinToString(" OR ") {
                        describeNode(branch.getJSONObject(it))
                    }
                    else -> ""
                }
                if (desc.isNotBlank()) parts += "($desc)"
            }
            return parts.joinToString(" AND ")
        }
    }
}
