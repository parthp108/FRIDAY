package com.health.friday.alarms

import android.content.Context
import android.content.ContextWrapper
import com.health.friday.data.local.DailySignalsEntity
import com.health.friday.proactive.FakeDailySignalsDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class FakeAlarmDao : AlarmDao {
    private val alarms = mutableListOf<Alarm>()

    override fun getAll(): Flow<List<Alarm>> = flowOf(alarms.toList())

    override suspend fun insert(alarm: Alarm): Long {
        val newId = (alarms.size + 1).toLong()
        val saved = alarm.copy(id = newId)
        alarms.add(saved)
        return newId
    }

    override suspend fun update(alarm: Alarm) {
        val index = alarms.indexOfFirst { it.id == alarm.id }
        if (index >= 0) alarms[index] = alarm
    }

    override suspend fun delete(alarm: Alarm) {
        alarms.removeAll { it.id == alarm.id }
    }

    override suspend fun getById(id: Long): Alarm? {
        return alarms.find { it.id == id }
    }

    override suspend fun getEnabled(): List<Alarm> {
        return alarms.filter { it.enabled }
    }

    override suspend fun disable(id: Long) {
        val alarm = getById(id)
        if (alarm != null) {
            update(alarm.copy(enabled = false))
        }
    }
}

class AutonomousWakeEngineTest {

    private lateinit var fakeContext: Context
    private lateinit var fakeSignalsDao: FakeDailySignalsDao
    private lateinit var fakeAlarmDao: FakeAlarmDao
    private lateinit var alarmRepository: AlarmRepository
    private lateinit var engine: AutonomousWakeEngine

    @Before
    fun setUp() {
        fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        fakeSignalsDao = FakeDailySignalsDao()
        fakeAlarmDao = FakeAlarmDao()
        val fakeScheduler = AlarmScheduler(fakeContext)
        alarmRepository = AlarmRepository(fakeAlarmDao, fakeScheduler)
        engine = AutonomousWakeEngine(fakeSignalsDao, alarmRepository)
    }

    @Test
    fun testEarlyWakeUp_cancelsBackupAlarm() = runBlocking {
        val todayStr = LocalDate.now().toString()

        // Schedule backup alarm first
        alarmRepository.addAlarm(
            title = AutonomousWakeEngine.BACKUP_ALARM_TITLE,
            timeMillis = System.currentTimeMillis() + 3600000L,
            repeatDaily = false
        )

        // User woke up early (steps >= 50 or sleepEndEpoch recorded)
        fakeSignalsDao.insertOrUpdate(
            DailySignalsEntity(
                date = todayStr,
                sleepStartEpoch = System.currentTimeMillis() - 28000000L,
                sleepEndEpoch = System.currentTimeMillis() - 3600000L,
                steps = 120
            )
        )

        val result = engine.evaluateMorningWakeState()

        assertEquals("User awake early — cancelled 7:00 AM backup alarm.", result)
        assertEquals(0, alarmRepository.getAlarmsNow().size)
    }

    @Test
    fun testUserStillAsleep_doesNotCancelBackupAlarm() = runBlocking {
        val todayStr = LocalDate.now().toString()

        // Existing backup alarm already scheduled
        alarmRepository.addAlarm(
            title = AutonomousWakeEngine.BACKUP_ALARM_TITLE,
            timeMillis = System.currentTimeMillis() + 3600000L,
            repeatDaily = false
        )

        // User still sleeping (no sleepEndEpoch, 0 steps)
        fakeSignalsDao.insertOrUpdate(
            DailySignalsEntity(
                date = todayStr,
                sleepStartEpoch = System.currentTimeMillis() - 28000000L,
                sleepEndEpoch = null,
                steps = 0
            )
        )

        val result = engine.evaluateMorningWakeState()
        assertNull(result)
    }

    @Test
    fun sleepGuard_respectsDisabledAlreadyNudgedWindowStepsUsageAndUserAlarms() {
        val zone = java.time.ZoneId.systemDefault()
        val inWindow = java.time.ZonedDateTime.of(2026, 12, 10, 7, 32, 0, 0, zone)
            .toInstant().toEpochMilli()
        val early = java.time.ZonedDateTime.of(2026, 12, 10, 6, 45, 0, 0, zone)
            .toInstant().toEpochMilli()
        val sleepEndToday = java.time.ZonedDateTime.of(2026, 12, 10, 6, 55, 0, 0, zone)
            .toInstant().toEpochMilli()

        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = false, sleepEndMillis = null, steps = 0L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 0L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = true, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = early, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 0L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = sleepEndToday, steps = 0L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 55L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 5L,
                phoneUsageMillisToday = 3L * 60_000L, isScreenOnNow = true,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 5L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = listOf(Alarm(id = 1, title = "User Alarm", timeMillis = inWindow + 15 * 60_000L, enabled = true)),
                alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Skip
        )
        org.junit.Assert.assertTrue(
            AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = inWindow, targetHour = 7, targetMinute = 30,
                sleepGuardEnabled = true, sleepEndMillis = null, steps = 5L,
                phoneUsageMillisToday = 0L, isScreenOnNow = false,
                existingAlarms = emptyList(), alreadyTriggeredToday = false, zoneId = zone
            ) is WakeGuardDecision.Trigger
        )
    }

    @Test
    fun alarmRepository_andAlarmTool_handlePastRolloverNaturalTimesAndCrud() = runBlocking {
        val pastTime = System.currentTimeMillis() - 60_000L
        val inserted = alarmRepository.addAlarm(title = "Past check", timeMillis = pastTime, repeatDaily = true)
        org.junit.Assert.assertNotNull(inserted)
        org.junit.Assert.assertTrue(inserted!!.timeMillis > System.currentTimeMillis())

        val rescheduled = alarmRepository.rescheduleDailyFromStoredTime(inserted.id, fallbackTitle = "Past check")
        org.junit.Assert.assertNotNull(rescheduled)
        org.junit.Assert.assertTrue(rescheduled!! > System.currentTimeMillis())

        val tool = AlarmTool(alarmRepository)
        val setOutcome = tool.executeTyped(mapOf("action" to "set", "time" to "7:30 am", "date" to "tomorrow", "title" to "Morning Run"))
        org.junit.Assert.assertTrue(setOutcome is com.health.friday.ai.AiToolOutcome.Success)

        val listOutcome = tool.executeTyped(mapOf("action" to "list"))
        org.junit.Assert.assertTrue(listOutcome is com.health.friday.ai.AiToolOutcome.Success)
        org.junit.Assert.assertTrue(listOutcome.message.contains("Morning Run"))

        val invalidOutcome = tool.executeTyped(mapOf("action" to "set", "time" to "not a time"))
        org.junit.Assert.assertTrue(invalidOutcome is com.health.friday.ai.AiToolOutcome.Failure)

        val deleteOutcome = tool.executeTyped(mapOf("action" to "delete", "title" to "Morning Run"))
        org.junit.Assert.assertTrue(deleteOutcome is com.health.friday.ai.AiToolOutcome.Success)
    }
}
