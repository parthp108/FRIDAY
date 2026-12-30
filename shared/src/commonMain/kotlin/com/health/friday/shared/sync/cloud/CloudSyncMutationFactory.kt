package com.health.friday.shared.sync.cloud

import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.protocol.Ids
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

data class CloudSyncMutation(
    val entityType: String,
    val entityId: String,
    val payload: JsonObject,
    val label: String
)

/**
 * Deterministic, platform-agnostic builders for encrypted operation-log sync mutations.
 */
object CloudSyncMutationFactory {

    private val json = Json { encodeDefaults = true }

    fun createTaskOrGoalMutation(
        rawTitle: String,
        nowMs: Long,
        idGenerator: () -> String = { Ids.randomHex(16) }
    ): CloudSyncMutation? {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isEmpty()) return null

        val isGoal = cleanTitle.startsWith("[GOAL]", ignoreCase = true)
        val recordTitle = if (isGoal) {
            cleanTitle.removeRange(0, 6).trimStart(' ', ':', '-')
        } else {
            cleanTitle
        }
        if (recordTitle.isEmpty()) return null

        val id = idGenerator()
        return if (isGoal) {
            val payload = json.encodeToJsonElement(
                GoalSyncPayload.serializer(),
                GoalSyncPayload(
                    syncId = id,
                    title = recordTitle,
                    targetDate = null,
                    isDone = false,
                    createdAt = nowMs
                )
            ).jsonObject
            CloudSyncMutation(CloudSyncEntityTypes.GOAL, id, payload, "Goal")
        } else {
            val payload = json.encodeToJsonElement(
                TodoSyncPayload.serializer(),
                TodoSyncPayload(
                    syncId = id,
                    title = recordTitle,
                    isDone = false,
                    createdAt = nowMs,
                    completedAt = null,
                    dueAt = null
                )
            ).jsonObject
            CloudSyncMutation(CloudSyncEntityTypes.TODO, id, payload, "Task")
        }
    }

    fun toggleTaskMutation(task: FridayTaskDto, nowMs: Long): CloudSyncMutation? {
        if (task.id.isBlank()) return null
        val nextDone = !task.isCompleted
        val createdAt = task.createdTimestamp.takeIf { it > 0L }
            ?: task.timestamp.takeIf { it > 0L }
            ?: nowMs
        val payload = json.encodeToJsonElement(
            TodoSyncPayload.serializer(),
            TodoSyncPayload(
                syncId = task.id,
                title = task.title,
                isDone = nextDone,
                createdAt = createdAt,
                completedAt = if (nextDone) nowMs else null,
                dueAt = task.deadlineTimestamp
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.TODO, task.id, payload, "Task update")
    }

    fun toggleGoalMutation(goal: GoalSyncPayload): CloudSyncMutation? {
        if (goal.syncId.isBlank()) return null
        val updated = goal.copy(isDone = !goal.isDone)
        val payload = json.encodeToJsonElement(GoalSyncPayload.serializer(), updated).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.GOAL, goal.syncId, payload, "Goal update")
    }

    fun createMealMutation(
        name: String,
        calories: Int,
        protein: Float,
        carbs: Float,
        fat: Float,
        nowMs: Long,
        idGenerator: () -> String = { Ids.randomHex(16) }
    ): CloudSyncMutation? {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || calories <= 0) return null
        val id = idGenerator()
        val payload = json.encodeToJsonElement(
            MealSyncPayload.serializer(),
            MealSyncPayload(
                syncId = id,
                name = cleanName,
                mealType = "meal",
                calories = calories,
                protein = protein.toDouble().coerceAtLeast(0.0),
                carbohydrates = carbs.toDouble().coerceAtLeast(0.0),
                fat = fat.toDouble().coerceAtLeast(0.0),
                timestamp = nowMs,
                isEstimated = false,
                nutrientsJson = "{}"
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.MEAL, id, payload, "Meal")
    }

    fun createWaterMutation(
        amountMl: Int,
        nowMs: Long,
        idGenerator: () -> String = { Ids.randomHex(16) }
    ): CloudSyncMutation? {
        if (amountMl <= 0) return null
        val id = idGenerator()
        val payload = json.encodeToJsonElement(
            WaterSyncPayload.serializer(),
            WaterSyncPayload(syncId = id, amountMl = amountMl, timestamp = nowMs)
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.WATER_ENTRY, id, payload, "Water entry")
    }

    fun createJournalMutation(
        text: String,
        nowMs: Long,
        feedback: String? = null,
        idGenerator: () -> String = { Ids.randomHex(16) }
    ): CloudSyncMutation? {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return null
        val id = idGenerator()
        val payload = json.encodeToJsonElement(
            JournalSyncPayload.serializer(),
            JournalSyncPayload(
                syncId = id,
                text = cleanText,
                feedback = feedback?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = nowMs
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.JOURNAL_ENTRY, id, payload, "Journal entry")
    }

    fun updateJournalMutation(
        syncId: String,
        text: String,
        feedback: String?,
        createdAt: Long
    ): CloudSyncMutation? {
        val cleanId = syncId.trim()
        val cleanText = text.trim()
        if (cleanId.isEmpty() || cleanText.isEmpty()) return null
        val payload = json.encodeToJsonElement(
            JournalSyncPayload.serializer(),
            JournalSyncPayload(
                syncId = cleanId,
                text = cleanText,
                feedback = feedback?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = createdAt
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.JOURNAL_ENTRY, cleanId, payload, "Journal entry update")
    }

    fun createReminderMutation(
        title: String,
        timeMillis: Long,
        repeatDaily: Boolean = false,
        enabled: Boolean = true,
        idGenerator: () -> String = { Ids.randomHex(16) }
    ): CloudSyncMutation? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || timeMillis <= 0L) return null
        val id = idGenerator()
        val payload = json.encodeToJsonElement(
            ReminderSyncPayload.serializer(),
            ReminderSyncPayload(
                syncId = id,
                title = cleanTitle,
                timeMillis = timeMillis,
                enabled = enabled,
                repeatDaily = repeatDaily
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.REMINDER, id, payload, "Reminder")
    }

    fun updateReminderMutation(
        syncId: String,
        title: String,
        timeMillis: Long,
        enabled: Boolean,
        repeatDaily: Boolean
    ): CloudSyncMutation? {
        val cleanId = syncId.trim()
        val cleanTitle = title.trim()
        if (cleanId.isEmpty() || cleanTitle.isEmpty() || timeMillis <= 0L) return null
        val payload = json.encodeToJsonElement(
            ReminderSyncPayload.serializer(),
            ReminderSyncPayload(
                syncId = cleanId,
                title = cleanTitle,
                timeMillis = timeMillis,
                enabled = enabled,
                repeatDaily = repeatDaily
            )
        ).jsonObject
        return CloudSyncMutation(CloudSyncEntityTypes.REMINDER, cleanId, payload, "Reminder update")
    }
}
