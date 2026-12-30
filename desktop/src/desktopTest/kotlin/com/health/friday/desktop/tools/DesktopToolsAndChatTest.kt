package com.health.friday.desktop.tools

import com.health.friday.desktop.backend.DesktopChatBackend
import com.health.friday.desktop.backend.DesktopExecutiveSnapshot
import com.health.friday.desktop.repository.HealthArchiveRecordSummary
import com.health.friday.shared.ai.SharedAiOrchestrator
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import com.health.friday.shared.sync.cloud.JournalSyncPayload
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopToolsAndChatTest {

    @Test
    fun deterministicSlashAndNaturalCommandsRouteToRegisteredDesktopTools() = runBlocking {
        val addedTasks = mutableListOf<String>()
        val loggedWater = mutableListOf<Int>()
        val addedReminders = mutableListOf<Triple<String, Long, Boolean>>()
        val addedGoals = mutableListOf<String>()
        val addedJournals = mutableListOf<String>()

        val orchestrator = SharedAiOrchestrator().apply {
            registerTool(
                DesktopTasksTool(
                    getTasks = { listOf(FridayTaskDto(id = "t1", title = "Existing task", isCompleted = false)) },
                    onAddTask = { addedTasks.add(it) },
                    onToggleTask = {}
                )
            )
            registerTool(
                DesktopNutritionTool(
                    getTodayMeals = { listOf(FridayMealDto(id = "m1", name = "Oats", calories = 350, timestamp = System.currentTimeMillis())) },
                    getSignals = { DailySignalDto(waterIntakeMl = 500) },
                    onLogMeal = { _, _, _, _, _ -> },
                    onAddWater = { loggedWater.add(it) }
                )
            )
            registerTool(
                DesktopReminderTool(
                    getReminders = {
                        listOf(FridayReminderDto(id = "r1", message = "Stand up", timeMillis = System.currentTimeMillis() + 60_000L))
                    },
                    onAddReminder = { title, ms, daily -> addedReminders.add(Triple(title, ms, daily)) }
                )
            )
            registerTool(DesktopSystemInfoTool())
            registerTool(
                DesktopGoalsTool(
                    getGoals = { listOf(GoalSyncPayload("g1", "Run 5k", null, false, 1000L)) },
                    onAddGoal = { addedGoals.add(it) },
                    onToggleGoal = {}
                )
            )
            registerTool(
                DesktopJournalTool(
                    getEntries = {
                        listOf(JournalSyncPayload("j1", "Slept well after evening walk", null, 2000L))
                    },
                    onAddEntry = { addedJournals.add(it) }
                )
            )
            registerTool(
                DesktopHealthSummaryTool(
                    getSignals = { DailySignalDto(stepCount = 6200, sleepDurationMinutes = 430, heartRateBpm = 68, waterIntakeMl = 1200) },
                    getArchiveRecords = {
                        listOf(
                            HealthArchiveRecordSummary(
                                archiveId = "a1",
                                recordType = "StepsRecord",
                                dataOriginPackage = "com.health",
                                startTimeMs = 1000L,
                                endTimeMs = 2000L,
                                lastModifiedTimeMs = 1000L
                            )
                        )
                    }
                )
            )
        }

        val backend = DesktopChatBackend(
            orchestrator = orchestrator,
            snapshotProvider = {
                DesktopExecutiveSnapshot(
                    meals = listOf(FridayMealDto(id = "m1", name = "Oats", calories = 350, timestamp = System.currentTimeMillis())),
                    signals = DailySignalDto(stepCount = 6200, waterIntakeMl = 1200),
                    tasks = listOf(FridayTaskDto(id = "t1", title = "Existing task", isCompleted = false))
                )
            }
        )

        val taskRes = backend.tryExecuteDeterministicTool("/task Review PR")
        assertNotNull(taskRes)
        assertTrue(taskRes.contains("Review PR"))
        assertEquals(listOf("Review PR"), addedTasks)

        val waterRes = backend.tryExecuteDeterministicTool("/water 300")
        assertNotNull(waterRes)
        assertTrue(waterRes.contains("300 ml"))
        assertEquals(listOf(300), loggedWater)

        val remRes = backend.tryExecuteDeterministicTool("remind me to drink tea in 15 minutes")
        assertNotNull(remRes)
        assertTrue(remRes.contains("drink tea"))
        assertEquals(1, addedReminders.size)
        assertEquals("drink tea", addedReminders.first().first)

        val sysRes = backend.tryExecuteDeterministicTool("/sys")
        assertNotNull(sysRes)
        assertTrue(sysRes.contains("CPU cores:"))

        val goalAddRes = backend.tryExecuteDeterministicTool("/goal Read 12 books")
        assertNotNull(goalAddRes)
        assertTrue(goalAddRes.contains("Read 12 books"))
        assertEquals(listOf("Read 12 books"), addedGoals)

        val goalListRes = backend.tryExecuteDeterministicTool("/goals")
        assertNotNull(goalListRes)
        assertTrue(goalListRes.contains("Run 5k"))

        val journalSearchRes = backend.tryExecuteDeterministicTool("/journal search evening walk")
        assertNotNull(journalSearchRes)
        assertTrue(journalSearchRes.contains("Slept well"))

        val journalAddRes = backend.tryExecuteDeterministicTool("/journal Feeling focused today")
        assertNotNull(journalAddRes)
        assertEquals(listOf("Feeling focused today"), addedJournals)

        val healthRes = backend.tryExecuteDeterministicTool("/health")
        assertNotNull(healthRes)
        assertTrue(healthRes.contains("6200"))
        assertTrue(healthRes.contains("StepsRecord: 1"))

        val briefingRes = backend.tryExecuteDeterministicTool("/briefing")
        assertNotNull(briefingRes)
        assertTrue(briefingRes.isNotBlank())
    }
}
