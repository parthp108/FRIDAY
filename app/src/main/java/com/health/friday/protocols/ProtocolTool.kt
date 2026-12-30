package com.health.friday.protocols

import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter
import com.health.friday.proactive.ProactiveDao
import com.health.friday.proactive.ProtocolEntity
import org.json.JSONObject

class ProtocolTool(
    private val proactiveDao: ProactiveDao,
    private val engineProvider: () -> ProtocolEngine
) : AiTool {

    override val name: String = "manage_protocols"

    override val description: String =
        "Create, list, enable, disable, run, or delete If-This-Then-That automation protocols. " +
            "Metrics: hour, steps, waterMl, kcal, protein, carbs, fat, sleepMinutes, sleepHours, " +
            "screenTimeMinutes, restingHr, lastMealHour, tasksPending, tasksCompleted, workoutMinutes."

    override val parameters: List<AiToolParameter> = listOf(
        AiToolParameter(
            name = "action",
            description = "'list', 'create', 'enable', 'disable', 'delete', or 'run_now'.",
            required = true
        ),
        AiToolParameter(
            name = "title",
            description = "Protocol name (for create, enable, disable, delete, or run_now)."
        ),
        AiToolParameter(
            name = "trigger_condition_json",
            description = "Optional JSON trigger rule e.g. {\"metric\":\"hour\",\"operator\":\">=\",\"value\":22}."
        ),
        AiToolParameter(
            name = "metric",
            description = "Simple trigger metric e.g. 'hour', 'waterMl', 'steps', 'screenTimeMinutes', 'sleepHours'."
        ),
        AiToolParameter(
            name = "operator",
            description = "Simple trigger operator: '<', '<=', '>', '>=', '==', '!='."
        ),
        AiToolParameter(
            name = "value",
            description = "Numeric threshold for simple trigger metric."
        ),
        AiToolParameter(
            name = "and_metric",
            description = "Optional second AND metric."
        ),
        AiToolParameter(
            name = "and_operator",
            description = "Optional second AND operator."
        ),
        AiToolParameter(
            name = "and_value",
            description = "Optional second AND threshold."
        ),
        AiToolParameter(
            name = "action_tool",
            description = "Tool to run: 'send_notification' (default), 'start_focus_mode', 'set_alarm', etc."
        ),
        AiToolParameter(
            name = "action_payload_json",
            description = "Optional JSON payload for the action tool, e.g. {\"state\":\"on\"} or {\"message\":\"Drink water\"}."
        ),
        AiToolParameter(
            name = "message",
            description = "Shortcut notification message when action_tool is 'send_notification'."
        ),
        AiToolParameter(
            name = "autonomy_level",
            description = "'ASK_FIRST' (default), 'TELL_AFTER', or 'SILENT_AUTO'."
        )
    )

    override suspend fun execute(arguments: Map<String, String>): String =
        executeTyped(arguments).message

    override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome {
        val action = arguments["action"]?.trim()?.lowercase().orEmpty()
        return when (action) {
            "list", "show", "get" -> handleList()
            "create", "add", "new" -> handleCreate(arguments)
            "enable", "on" -> handleToggle(arguments["title"], enabled = true)
            "disable", "off" -> handleToggle(arguments["title"], enabled = false)
            "delete", "remove" -> handleDelete(arguments["title"])
            "run", "run_now", "execute", "test" -> handleRunNow(arguments["title"])
            else -> AiToolOutcome.Failure(
                "Unknown protocol action '$action'. Use list, create, enable, disable, delete, or run_now."
            )
        }
    }

    private suspend fun handleList(): AiToolOutcome {
        val protocols = proactiveDao.getAllProtocolsNow()
        if (protocols.isEmpty()) {
            return AiToolOutcome.Success("No automation protocols are configured yet.")
        }
        val lines = protocols.joinToString("\n") { p ->
            val status = if (p.isEnabled) "ON" else "OFF"
            val condition = ProtocolEngine.describeCondition(p.triggerConditionJson)
            "• [${p.id}] ${p.title} ($status, ${p.autonomyLevel}): IF $condition THEN ${p.actionTool}"
        }
        return AiToolOutcome.Success("Protocols (${protocols.size}):\n$lines")
    }

    private suspend fun handleCreate(arguments: Map<String, String>): AiToolOutcome {
        val title = arguments["title"]?.trim().orEmpty()
        if (title.isEmpty()) {
            return AiToolOutcome.Failure("I need a title for the protocol.")
        }

        val triggerJson = buildTriggerJson(arguments)
            ?: return AiToolOutcome.Failure(
                "Provide trigger_condition_json or metric + operator + value (e.g. metric='hour', operator='>=', value='22')."
            )

        val engine = engineProvider()
        val validation = engine.validateConditionJson(triggerJson)
        if (validation.isFailure) {
            return AiToolOutcome.Failure(
                "Invalid protocol condition: ${validation.exceptionOrNull()?.message ?: "unknown error"}"
            )
        }

        val actionTool = arguments["action_tool"]?.trim()?.ifEmpty { ProtocolEngine.BUILTIN_NOTIFY_TOOL }
            ?: ProtocolEngine.BUILTIN_NOTIFY_TOOL

        val rawPayload = arguments["action_payload_json"]?.trim().orEmpty()
        val messageShortcut = arguments["message"]?.trim().orEmpty()
        val actionPayloadJson = when {
            rawPayload.isNotEmpty() -> {
                val parsed = runCatching { JSONObject(rawPayload) }.getOrNull()
                    ?: return AiToolOutcome.Failure("action_payload_json must be valid JSON.")
                parsed.toString()
            }
            messageShortcut.isNotEmpty() -> JSONObject().put("message", messageShortcut).toString()
            actionTool == "start_focus_mode" -> """{"state":"on"}"""
            else -> "{}"
        }

        val autonomy = when (arguments["autonomy_level"]?.trim()?.uppercase()) {
            "SILENT_AUTO", "AUTO_EXECUTE", "AUTO" -> "SILENT_AUTO"
            "TELL_AFTER" -> "TELL_AFTER"
            else -> "ASK_FIRST"
        }

        val id = proactiveDao.insertProtocol(
            ProtocolEntity(
                title = title,
                triggerConditionJson = triggerJson,
                actionTool = actionTool,
                actionPayloadJson = actionPayloadJson,
                autonomyLevel = autonomy,
                isEnabled = true
            )
        )

        return AiToolOutcome.Success(
            message = "Created protocol '$title' (#$id): IF ${validation.getOrNull()} THEN $actionTool ($autonomy).",
            data = mapOf("protocolId" to id.toString())
        )
    }

    private fun buildTriggerJson(arguments: Map<String, String>): String? {
        val explicit = arguments["trigger_condition_json"]?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit

        val metric = arguments["metric"]?.trim().orEmpty()
        val operator = arguments["operator"]?.trim().orEmpty()
        val value = arguments["value"]?.trim()?.toDoubleOrNull() ?: return null
        if (metric.isEmpty() || operator.isEmpty()) return null

        val root = JSONObject()
            .put("metric", metric)
            .put("operator", operator)
            .put("value", value)

        val andMetric = arguments["and_metric"]?.trim().orEmpty()
        val andOp = arguments["and_operator"]?.trim().orEmpty()
        val andValue = arguments["and_value"]?.trim()?.toDoubleOrNull()
        if (andMetric.isNotEmpty() && andOp.isNotEmpty() && andValue != null) {
            root.put(
                "and",
                JSONObject()
                    .put("metric", andMetric)
                    .put("operator", andOp)
                    .put("value", andValue)
            )
        }
        return root.toString()
    }

    private suspend fun findMatch(title: String?): ProtocolEntity? {
        val protocols = proactiveDao.getAllProtocolsNow()
        val query = title?.trim().orEmpty().lowercase()
        if (query.isEmpty()) {
            return if (protocols.size == 1) protocols.first() else null
        }
        val byId = query.toLongOrNull()
        if (byId != null) {
            return protocols.firstOrNull { it.id == byId }
        }
        return protocols.firstOrNull { it.title.lowercase().contains(query) }
    }

    private suspend fun handleToggle(title: String?, enabled: Boolean): AiToolOutcome {
        val target = findMatch(title)
            ?: return AiToolOutcome.Failure("No matching protocol found.")
        proactiveDao.updateProtocol(target.copy(isEnabled = enabled))
        val state = if (enabled) "enabled" else "disabled"
        return AiToolOutcome.Success("Protocol '${target.title}' $state.")
    }

    private suspend fun handleDelete(title: String?): AiToolOutcome {
        val target = findMatch(title)
            ?: return AiToolOutcome.Failure("No matching protocol found to delete.")
        proactiveDao.deleteProtocol(target)
        return AiToolOutcome.Success("Deleted protocol '${target.title}'.")
    }

    private suspend fun handleRunNow(title: String?): AiToolOutcome {
        val target = findMatch(title)
            ?: return AiToolOutcome.Failure("No matching protocol found to run.")
        val ok = engineProvider().runProtocolById(target.id)
        return if (ok) {
            AiToolOutcome.Success("Executed protocol '${target.title}'.")
        } else {
            AiToolOutcome.Failure("Protocol '${target.title}' failed to run.")
        }
    }
}
