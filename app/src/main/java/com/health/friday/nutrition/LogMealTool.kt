
package com.health.friday.nutrition

import com.health.friday.actions.ActionInverse
import com.health.friday.actions.ActionRecorder
import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter
import com.health.friday.util.DateParser
import com.health.friday.util.DayRange
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class LogMealTool(
    private val nutritionRepository: NutritionRepository,
    private val actionRecorder: ActionRecorder,
    private val foodParser: FoodParser = FoodParser(),
    private val clockMs: () -> Long = System::currentTimeMillis
) : AiTool {

    private data class CachedResult(
        val timestampMs: Long,
        val outcome: AiToolOutcome.Success
    )

    private val recentByIdempotencyKey = LinkedHashMap<String, CachedResult>()
    private val recentByFingerprint = LinkedHashMap<String, CachedResult>()

    override val name: String = "log_meal"

    override val description: String =
        "Log foods the user has eaten using FRIDAY's local nutrition database. " +
                "Use the user's original food description as the text argument."

    override val parameters: List<AiToolParameter> = listOf(
        AiToolParameter(
            name = "text",
            description = "The food description, including quantities, such as 'I ate 2 eggs and 2 slices of toast'.",
            required = true
        ),
        AiToolParameter(
            name = "meal_type",
            description = "Optional meal type: breakfast, lunch, dinner, or snack."
        ),
        AiToolParameter(
            name = "date",
            description = "Only if the day is not today: 'yesterday', '3 days ago' or YYYY-MM-DD."
        )
    )

    override suspend fun execute(arguments: Map<String, String>): String {
        return executeTyped(arguments).message
    }

    override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome {
        val idempotencyKey = arguments["idempotency_key"]?.trim()?.takeIf { it.isNotEmpty() }
        if (idempotencyKey != null) {
            recentByIdempotencyKey[idempotencyKey]?.let { cached ->
                return cached.outcome.copy(
                    data = cached.outcome.data + ("idempotentReplay" to "true")
                )
            }
        }

        val text = arguments["text"]?.trim().orEmpty()

        if (text.isBlank()) {
            return AiToolOutcome.Failure("No food description was provided. Nothing was logged.")
        }

        val foods = foodParser.parse(text)

        if (foods.isEmpty()) {
            return AiToolOutcome.Failure("I couldn't identify any food items. Nothing was logged.")
        }

        val nowMs = clockMs()
        val mealType = MealType.resolve(
            arguments["meal_type"].orEmpty().ifEmpty { text },
            nowMs
        )

        val dateArg = arguments["date"]?.trim().orEmpty()
        val dayStart = DateParser.parseDayStart(dateArg)
            ?: return AiToolOutcome.Failure(
                "Nothing logged. I didn't understand the date \"$dateArg\", or it is in the future."
            )

        val fingerprint = "${text.lowercase()}|$mealType|$dayStart"
        recentByFingerprint[fingerprint]?.let { cached ->
            if (nowMs - cached.timestampMs <= RETRY_DEDUP_WINDOW_MS) {
                return cached.outcome.copy(
                    data = cached.outcome.data + ("idempotentReplay" to "true")
                )
            }
        }

        val isToday = dayStart == DayRange.today().first
        val timestamp = if (isToday) {
            nowMs
        } else {
            DateParser.timestampOnDay(
                dayStart,
                when (mealType) {
                    "Breakfast" -> 8
                    "Lunch" -> 13
                    "Snack" -> 17
                    "Dinner" -> 20
                    else -> 12
                }
            )
        }

        val result = nutritionRepository.logFoods(
            foods = foods,
            mealType = mealType,
            timestamp = timestamp
        )

        if (result.logged.isEmpty()) {
            val skippedNames = result.skipped.joinToString { food ->
                "${food.quantity} ${food.unit} ${food.name}"
            }

            return AiToolOutcome.Failure(
                "No foods were logged because the local nutrition database " +
                    "couldn't provide usable nutrition data for the identified items." +
                    if (skippedNames.isNotBlank()) "\nUnmatched items: $skippedNames" else ""
            )
        }

        val totalCalories = result.logged.sumOf {
            it.nutrition.calories
        }.roundToInt()

        val loggedLines = result.logged.joinToString("\n") { item ->
            "- ${item.displayName}: ${item.nutrition.calories.roundToInt()} kcal" +
                    if (abs(item.calibrationMultiplier - 1.0) > 0.02) {
                        " (adjusted x${String.format(Locale.US, "%.2f", item.calibrationMultiplier)} from your corrections)"
                    } else {
                        ""
                    }
        }

        val skippedLines = if (result.skipped.isNotEmpty()) {
            "\n\nNot logged because nutrition data was unavailable:\n" +
                    result.skipped.joinToString("\n") { food ->
                        "- ${food.quantity} ${food.unit} ${food.name}"
                    }
        } else {
            ""
        }

        val dayFormat = SimpleDateFormat("EEE dd MMM", Locale.getDefault())
        val dayLabel = if (isToday) "" else " for ${dayFormat.format(Date(dayStart))}"

        val mealIds = result.logged.map { it.mealId }
        actionRecorder.setInverse(
            summary = "Logged ${result.logged.size} food item(s) for $mealType$dayLabel, $totalCalories kcal",
            inverseTool = ActionInverse.DELETE_MEALS,
            inversePayloadJson = ActionInverse.mealsPayload(mealIds)
        )

        val outcome = AiToolOutcome.Success(
            message = "Logged ${result.logged.size} food item(s) for $mealType$dayLabel.\n" +
                "$loggedLines\n" +
                "Total logged calories: $totalCalories kcal" +
                skippedLines,
            data = mapOf(
                "mealIds" to mealIds.joinToString(","),
                "totalCalories" to totalCalories.toString()
            )
        )

        if (idempotencyKey != null) {
            if (recentByIdempotencyKey.size >= MAX_CACHE_ENTRIES) {
                recentByIdempotencyKey.remove(recentByIdempotencyKey.keys.first())
            }
            recentByIdempotencyKey[idempotencyKey] = CachedResult(nowMs, outcome)
        }
        if (recentByFingerprint.size >= MAX_CACHE_ENTRIES) {
            recentByFingerprint.remove(recentByFingerprint.keys.first())
        }
        recentByFingerprint[fingerprint] = CachedResult(nowMs, outcome)

        return outcome
    }

    private companion object {
        const val RETRY_DEDUP_WINDOW_MS = 5_000L
        const val MAX_CACHE_ENTRIES = 64
    }
}
