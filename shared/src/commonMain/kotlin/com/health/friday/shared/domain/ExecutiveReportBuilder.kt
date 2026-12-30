package com.health.friday.shared.domain

import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayTaskDto

/**
 * Pure, platform-agnostic executive summaries built from synchronized FRIDAY DTOs.
 */
object ExecutiveReportBuilder {

    const val DEFAULT_KCAL_GOAL = 2000
    const val DEFAULT_WATER_GOAL_ML = 2500

    fun filterMealsInRange(
        meals: List<FridayMealDto>,
        startInclusiveMs: Long,
        endExclusiveMs: Long
    ): List<FridayMealDto> = meals.filter { it.timestamp in startInclusiveMs until endExclusiveMs }

    fun analyzeNutrition(
        todayMeals: List<FridayMealDto>,
        calorieGoal: Int = DEFAULT_KCAL_GOAL
    ): String {
        val kcal = todayMeals.sumOf { it.calories }
        val protein = todayMeals.sumOf { it.protein.toDouble() }.toInt()
        val carbs = todayMeals.sumOf { it.carbs.toDouble() }.toInt()
        val fat = todayMeals.sumOf { it.fat.toDouble() }.toInt()
        return """
            NUTRITION (today, from your phone)
            • Calories: $kcal kcal (reference goal $calorieGoal is a default, not your setting)
            • Macros: Protein ${protein}g | Carbs ${carbs}g | Fat ${fat}g
            • Meals logged today: ${todayMeals.size}
        """.trimIndent()
    }

    fun analyzeHealth(
        signals: DailySignalDto,
        waterGoalMl: Int = DEFAULT_WATER_GOAL_ML
    ): String {
        val water = signals.waterIntakeMl?.let { "$it ml (reference $waterGoalMl ml)" } ?: "unknown"
        val screen = signals.phoneUsageMinutes?.let { "${it / 60}h ${it % 60}m" } ?: "unknown"
        return """
            HEALTH (only what the phone has sent)
            • Water today: $water
            • Phone screen time: $screen
            • Sleep, heart rate, steps, workouts: not sent by the phone yet
        """.trimIndent()
    }

    fun analyzeProductivity(tasks: List<FridayTaskDto>): String {
        val pending = tasks.count { !it.isCompleted }
        val completed = tasks.count { it.isCompleted }
        val total = tasks.size
        return """
            TASKS (from your phone)
            • Pending: $pending
            • Completed: $completed of $total
        """.trimIndent()
    }

    fun buildExecutiveStatus(
        todayMeals: List<FridayMealDto>,
        signals: DailySignalDto,
        tasks: List<FridayTaskDto>
    ): String {
        val kcal = todayMeals.sumOf { it.calories }
        val pending = tasks.count { !it.isCompleted }
        return """
            STATUS
            • Encrypted Cloud Vault: Ready
            • Calories today: $kcal kcal
            • Water today: ${signals.waterIntakeMl?.let { "$it ml" } ?: "unknown"}
            • Pending tasks: $pending
        """.trimIndent()
    }
}
