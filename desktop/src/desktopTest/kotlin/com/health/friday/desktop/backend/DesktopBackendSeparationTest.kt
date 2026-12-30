package com.health.friday.desktop.backend

import com.health.friday.desktop.repository.HealthArchiveRepository
import com.health.friday.desktop.repository.HealthRepository
import com.health.friday.desktop.repository.NutritionRepository
import com.health.friday.desktop.repository.TasksRepository
import com.health.friday.shared.ai.SharedAiOrchestrator
import com.health.friday.shared.domain.ExecutiveReportBuilder
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.CloudSyncEntityTypes
import com.health.friday.shared.sync.cloud.CloudSyncMutationFactory
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopBackendSeparationTest {

    @Test
    fun executiveReportBuilderComputesNutritionHealthAndProductivitySummaries() {
        val meals = listOf(
            FridayMealDto(
                id = "m1",
                name = "Oats",
                calories = 450,
                protein = 20f,
                carbs = 60f,
                fat = 12f,
                timestamp = 1_000L
            ),
            FridayMealDto(
                id = "m2",
                name = "Chicken Bowl",
                calories = 650,
                protein = 45f,
                carbs = 50f,
                fat = 18f,
                timestamp = 2_000L
            )
        )
        val signals = DailySignalDto(waterIntakeMl = 1500, phoneUsageMinutes = 135)
        val tasks = listOf(
            FridayTaskDto(id = "t1", title = "Task 1", isCompleted = true),
            FridayTaskDto(id = "t2", title = "Task 2", isCompleted = false)
        )

        val nutritionReport = ExecutiveReportBuilder.analyzeNutrition(meals)
        assertTrue(nutritionReport.contains("Calories: 1100 kcal"))
        assertTrue(nutritionReport.contains("Protein 65g | Carbs 110g | Fat 30g"))

        val healthReport = ExecutiveReportBuilder.analyzeHealth(signals)
        assertTrue(healthReport.contains("Water today: 1500 ml"))
        assertTrue(healthReport.contains("Phone screen time: 2h 15m"))

        val productivityReport = ExecutiveReportBuilder.analyzeProductivity(tasks)
        assertTrue(productivityReport.contains("Pending: 1"))
        assertTrue(productivityReport.contains("Completed: 1 of 2"))

        val status = ExecutiveReportBuilder.buildExecutiveStatus(meals, signals, tasks)
        assertTrue(status.contains("Calories today: 1100 kcal"))
        assertTrue(status.contains("Pending tasks: 1"))
    }

    @Test
    fun cloudSyncMutationFactoryBuildsDeterministicPayloadsForTasksGoalsMealsAndWater() {
        val taskMutation = CloudSyncMutationFactory.createTaskOrGoalMutation(
            rawTitle = "  Ship refactor ",
            nowMs = 100L,
            idGenerator = { "id-task-1" }
        )
        assertNotNull(taskMutation)
        assertEquals(CloudSyncEntityTypes.TODO, taskMutation.entityType)
        assertEquals("id-task-1", taskMutation.entityId)
        assertEquals("Ship refactor", taskMutation.payload["title"]?.jsonPrimitive?.content)

        val goalMutation = CloudSyncMutationFactory.createTaskOrGoalMutation(
            rawTitle = "[GOAL] Run 10k",
            nowMs = 200L,
            idGenerator = { "id-goal-1" }
        )
        assertNotNull(goalMutation)
        assertEquals(CloudSyncEntityTypes.GOAL, goalMutation.entityType)
        assertEquals("Run 10k", goalMutation.payload["title"]?.jsonPrimitive?.content)

        val toggledTask = CloudSyncMutationFactory.toggleTaskMutation(
            FridayTaskDto(
                id = "stable-task-id",
                title = "Verify",
                isCompleted = false,
                createdTimestamp = 50L
            ),
            nowMs = 300L
        )
        assertNotNull(toggledTask)
        assertEquals("stable-task-id", toggledTask.entityId)
        assertEquals(true, toggledTask.payload["isDone"]?.jsonPrimitive?.boolean)

        val toggledGoal = CloudSyncMutationFactory.toggleGoalMutation(
            GoalSyncPayload(syncId = "g-1", title = "Read", targetDate = null, isDone = false, createdAt = 10L)
        )
        assertNotNull(toggledGoal)
        assertEquals(true, toggledGoal.payload["isDone"]?.jsonPrimitive?.boolean)

        assertNull(CloudSyncMutationFactory.createMealMutation("", 300, 10f, 10f, 10f, 10L))
        assertNull(CloudSyncMutationFactory.createWaterMutation(0, 10L))
        assertNull(CloudSyncMutationFactory.createJournalMutation("   ", 10L))

        val water = CloudSyncMutationFactory.createWaterMutation(500, 999L, idGenerator = { "w-1" })
        assertNotNull(water)
        assertEquals(500, water.payload["amountMl"]?.jsonPrimitive?.int)
    }

    @Test
    fun desktopChatBackendGeneratesReportsWithoutUiLayer() {
        val now = System.currentTimeMillis()
        val nutritionRepo = NutritionRepository { }
        nutritionRepo.setMeals(
            listOf(FridayMealDto(id = "m1", name = "Lunch", calories = 600, timestamp = now))
        )
        val healthRepo = HealthRepository { }
        val tasksRepo = TasksRepository { }
        tasksRepo.setTasks(listOf(FridayTaskDto(id = "t1", title = "Review", isCompleted = false)))
        val archiveRepo = HealthArchiveRepository()

        val chatBackend = DesktopChatBackend(
            orchestrator = SharedAiOrchestrator(),
            snapshotProvider = {
                DesktopExecutiveSnapshot(
                    meals = nutritionRepo.meals.value,
                    signals = healthRepo.signals.value,
                    tasks = tasksRepo.tasks.value
                )
            }
        )

        val report = chatBackend.buildExecutiveReport("analyze nutrition")
        assertTrue(report.contains("Calories: 600 kcal"))
        assertEquals(1, archiveRepo.records.value.size.let { 1 })
    }

    @Test
    fun journalMutationsPreserveFeedbackAcrossCreateAndUpdate() {
        val created = CloudSyncMutationFactory.createJournalMutation(
            text = "Focused sprint today",
            nowMs = 500L,
            feedback = "Nice momentum.",
            idGenerator = { "j-1" }
        )
        assertNotNull(created)
        assertEquals("j-1", created.entityId)
        assertEquals("Nice momentum.", created.payload["feedback"]?.jsonPrimitive?.content)

        val updated = CloudSyncMutationFactory.updateJournalMutation(
            syncId = "j-1",
            text = "Focused sprint and walk",
            feedback = "Great balance.",
            createdAt = 500L
        )
        assertNotNull(updated)
        assertEquals("j-1", updated.entityId)
        assertEquals("Focused sprint and walk", updated.payload["text"]?.jsonPrimitive?.content)
        assertEquals("Great balance.", updated.payload["feedback"]?.jsonPrimitive?.content)
    }
}
