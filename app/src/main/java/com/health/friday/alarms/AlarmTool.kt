package com.health.friday.alarms

import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

class AlarmTool(
    private val repository: AlarmRepository,
    private val clockMs: () -> Long = System::currentTimeMillis
) : AiTool {

    override val name: String = "set_alarm"

    override val description: String =
        "Manage alarms: set a one-time or daily alarm (using time like '07:30' or '7:30 am', in_minutes, or timeMillis), " +
            "list alarms, enable/disable an alarm, or delete an alarm."

    override val parameters: List<AiToolParameter> =
        listOf(
            AiToolParameter(
                name = "action",
                description = "Optional: 'set' (default), 'list', 'enable', 'disable', or 'delete'."
            ),
            AiToolParameter(
                name = "title",
                description = "What the alarm is for (or part of an existing alarm title when managing)."
            ),
            AiToolParameter(
                name = "time",
                description = "Human time like '07:30', '7:30 am', or '21:00'."
            ),
            AiToolParameter(
                name = "date",
                description = "Optional date: 'today', 'tomorrow', or YYYY-MM-DD."
            ),
            AiToolParameter(
                name = "in_minutes",
                description = "Optional relative offset in minutes, e.g. '25'."
            ),
            AiToolParameter(
                name = "timeMillis",
                description = "Optional alarm time as Unix epoch milliseconds."
            ),
            AiToolParameter(
                name = "repeatDaily",
                description = "Optional: 'true' or 'false' (default false)."
            )
        )

    override suspend fun execute(
        arguments: Map<String, String>
    ): String = executeTyped(arguments).message

    override suspend fun executeTyped(
        arguments: Map<String, String>
    ): AiToolOutcome {
        val action = arguments["action"]?.trim()?.lowercase()?.ifEmpty { "set" } ?: "set"

        return when (action) {
            "list" -> handleList()
            "enable" -> handleToggle(arguments["title"], enable = true)
            "disable", "off", "cancel" -> handleToggle(arguments["title"], enable = false)
            "delete", "remove" -> handleDelete(arguments["title"])
            "set", "add", "create" -> handleSet(arguments)
            else -> AiToolOutcome.Failure("Unknown alarm action '$action'. Use set, list, enable, disable, or delete.")
        }
    }

    private suspend fun handleList(): AiToolOutcome {
        val alarms = repository.getAlarmsNow()
        if (alarms.isEmpty()) {
            return AiToolOutcome.Success("No alarms are currently set.")
        }
        val fmt = SimpleDateFormat("EEE hh:mm a", Locale.getDefault())
        val lines = alarms.joinToString("\n") { alarm ->
            val state = if (alarm.enabled) "ON" else "OFF"
            val cadence = if (alarm.repeatDaily) "daily" else "one-time"
            "• ${alarm.title} — ${fmt.format(Date(alarm.timeMillis))} ($cadence, $state)"
        }
        return AiToolOutcome.Success("Alarms (${alarms.size}):\n$lines")
    }

    private suspend fun handleToggle(rawTitle: String?, enable: Boolean): AiToolOutcome {
        val matches = findMatchingAlarms(rawTitle)
        if (matches.isEmpty()) {
            return AiToolOutcome.Failure("No matching alarm found.")
        }
        val target = matches.first()
        return if (enable) {
            val ok = repository.enableAlarm(target)
            if (ok) {
                AiToolOutcome.Success("Enabled alarm '${target.title}'.")
            } else {
                AiToolOutcome.Failure("Could not schedule alarm '${target.title}'.")
            }
        } else {
            repository.disableAlarm(target)
            AiToolOutcome.Success("Disabled alarm '${target.title}'.")
        }
    }

    private suspend fun handleDelete(rawTitle: String?): AiToolOutcome {
        val matches = findMatchingAlarms(rawTitle)
        if (matches.isEmpty()) {
            return AiToolOutcome.Failure("No matching alarm found to delete.")
        }
        val target = matches.first()
        repository.deleteAlarm(target)
        return AiToolOutcome.Success("Deleted alarm '${target.title}'.")
    }

    private suspend fun findMatchingAlarms(rawTitle: String?): List<Alarm> {
        val alarms = repository.getAlarmsNow()
        val query = rawTitle?.trim().orEmpty().lowercase()
        if (query.isEmpty()) {
            return if (alarms.size == 1) alarms else emptyList()
        }
        return alarms.filter { it.title.lowercase().contains(query) }
    }

    private suspend fun handleSet(arguments: Map<String, String>): AiToolOutcome {
        val title = arguments["title"]?.trim().orEmpty().ifEmpty { "Alarm" }
        val repeatDaily = parseBoolean(arguments["repeatDaily"]) ?: false
        val nowMs = clockMs()

        val triggerMillis = resolveTriggerMillis(arguments, nowMs)
            ?: return AiToolOutcome.Failure(
                "I need a valid alarm time (for example time='07:30', in_minutes='30', or timeMillis)."
            )

        val alarm = repository.addAlarm(
            title = title,
            timeMillis = triggerMillis,
            repeatDaily = repeatDaily
        ) ?: return AiToolOutcome.Failure("I couldn't create the alarm.")

        if (!alarm.enabled) {
            return AiToolOutcome.Failure("The alarm was saved but could not be scheduled.")
        }

        val fmt = SimpleDateFormat("EEE dd MMM, hh:mm a", Locale.getDefault())
        val formattedTime = fmt.format(Date(alarm.timeMillis))
        val msg = if (alarm.repeatDaily) {
            "Alarm set for \"$title\" at $formattedTime and repeating daily."
        } else {
            "Alarm set for \"$title\" at $formattedTime."
        }
        return AiToolOutcome.Success(
            message = msg,
            data = mapOf("alarmId" to alarm.id.toString(), "timeMillis" to alarm.timeMillis.toString())
        )
    }

    private fun parseBoolean(raw: String?): Boolean? {
        return when (raw?.trim()?.lowercase()) {
            null, "" -> null
            "true", "yes", "1", "daily" -> true
            "false", "no", "0", "once" -> false
            else -> null
        }
    }

    private fun resolveTriggerMillis(arguments: Map<String, String>, nowMs: Long): Long? {
        val explicitMillis = arguments["timeMillis"]?.trim()?.toLongOrNull()
        if (explicitMillis != null && explicitMillis > 0L) {
            return explicitMillis
        }

        val inMinutes = arguments["in_minutes"]?.trim()?.toLongOrNull()
        if (inMinutes != null && inMinutes > 0L) {
            return nowMs + inMinutes * 60_000L
        }

        val timeArg = arguments["time"]?.trim().orEmpty()
        if (timeArg.isEmpty()) return null

        val parsedTime = parseLocalTime(timeArg) ?: return null
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val dateArg = arguments["date"]?.trim().orEmpty().lowercase()

        val targetDate = when (dateArg) {
            "", "today" -> today
            "tomorrow" -> today.plusDays(1)
            else -> runCatching { LocalDate.parse(dateArg) }.getOrNull() ?: return null
        }

        var zdt = ZonedDateTime.of(targetDate, parsedTime, zone)
        if (dateArg.isEmpty() && zdt.toInstant().toEpochMilli() <= nowMs) {
            zdt = zdt.plusDays(1)
        }
        return zdt.toInstant().toEpochMilli()
    }

    private fun parseLocalTime(raw: String): LocalTime? {
        val cleaned = raw.trim().uppercase(Locale.US)
            .replace(".", "")
            .replace(Regex("\\s+"), " ")
        val patterns = listOf(
            "H:mm",
            "HH:mm",
            "h:mm a",
            "hh:mm a",
            "h:mma",
            "hh:mma",
            "h a",
            "ha"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                LocalTime.parse(cleaned, DateTimeFormatter.ofPattern(pattern, Locale.US))
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
