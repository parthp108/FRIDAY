package com.health.friday.alarms

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmRepository(
    private val alarmDao: AlarmDao,
    private val scheduler: AlarmScheduler
) {

    fun getAlarms(): Flow<List<Alarm>> =
        alarmDao.getAll()

    suspend fun getAlarmsNow(): List<Alarm> =
        alarmDao.getAll().first()

    suspend fun addAlarm(
        title: String,
        timeMillis: Long,
        repeatDaily: Boolean
    ): Alarm? {

        val cleanTitle = title.trim()

        if (cleanTitle.isEmpty()) {
            return null
        }

        val normalizedTime = normalizeFutureTrigger(
            storedMillis = timeMillis,
            nowMillis = System.currentTimeMillis()
        )

        val alarm = Alarm(
            title = cleanTitle,
            timeMillis = normalizedTime,
            enabled = true,
            repeatDaily = repeatDaily
        )

        val id = alarmDao.insert(alarm)

        val savedAlarm = alarm.copy(id = id)

        val scheduled = scheduler.scheduleAlarm(
            alarmId = savedAlarm.id,
            title = savedAlarm.title,
            triggerAtMillis = savedAlarm.timeMillis,
            repeatDaily = savedAlarm.repeatDaily
        )

        if (!scheduled) {
            alarmDao.update(
                savedAlarm.copy(
                    enabled = false
                )
            )

            return savedAlarm.copy(
                enabled = false
            )
        }

        return savedAlarm
    }

    suspend fun enableAlarm(
        alarm: Alarm
    ): Boolean {
        val nextTrigger = normalizeFutureTrigger(
            storedMillis = alarm.timeMillis,
            nowMillis = System.currentTimeMillis()
        )

        val scheduled = scheduler.scheduleAlarm(
            alarmId = alarm.id,
            title = alarm.title,
            triggerAtMillis = nextTrigger,
            repeatDaily = alarm.repeatDaily
        )

        if (!scheduled) {
            return false
        }

        alarmDao.update(
            alarm.copy(
                timeMillis = nextTrigger,
                enabled = true
            )
        )

        return true
    }

    suspend fun rescheduleDailyFromStoredTime(
        alarmId: Long,
        fallbackTitle: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val existing = alarmDao.getById(alarmId)
        if (existing != null && !existing.enabled) {
            return null
        }

        val referenceMillis = existing?.timeMillis ?: nowMillis
        val nextTrigger = nextDailyOccurrence(referenceMillis, nowMillis)
        val title = existing?.title ?: fallbackTitle

        if (existing != null) {
            alarmDao.update(existing.copy(timeMillis = nextTrigger))
        }

        scheduler.scheduleAlarm(
            alarmId = alarmId,
            title = title,
            triggerAtMillis = nextTrigger,
            repeatDaily = true
        )
        return nextTrigger
    }

    suspend fun disableAlarm(
        alarm: Alarm
    ) {
        scheduler.cancelAlarm(alarm.id, alarm.title)

        alarmDao.update(
            alarm.copy(
                enabled = false
            )
        )
    }

    suspend fun deleteAlarm(
        alarm: Alarm
    ) {
        scheduler.cancelAlarm(alarm.id, alarm.title)

        alarmDao.delete(alarm)
    }

    companion object {
        fun normalizeFutureTrigger(
            storedMillis: Long,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            if (storedMillis > nowMillis) {
                return storedMillis
            }
            return nextDailyOccurrence(storedMillis, nowMillis)
        }

        fun nextDailyOccurrence(
            storedMillis: Long,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val zone = ZoneId.systemDefault()
            val timeOfDay = Instant.ofEpochMilli(storedMillis).atZone(zone).toLocalTime()
            var candidate = ZonedDateTime.of(LocalDate.now(zone), timeOfDay, zone)
            while (candidate.toInstant().toEpochMilli() <= nowMillis) {
                candidate = candidate.plusDays(1)
            }
            return candidate.toInstant().toEpochMilli()
        }
    }
}