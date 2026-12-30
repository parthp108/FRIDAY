package com.health.friday.alarms

import android.util.Log
import com.health.friday.data.local.DailySignalsDao
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

sealed class WakeGuardDecision {
    data class Skip(val reason: String) : WakeGuardDecision()
    data class Trigger(val targetEpochMillis: Long, val title: String) : WakeGuardDecision()
}

class AutonomousWakeEngine(
    private val signalsDao: DailySignalsDao,
    private val alarmRepository: AlarmRepository
) {

    companion object {
        private const val TAG = "AutonomousWakeEngine"
        const val BACKUP_ALARM_TITLE = "FRIDAY Backup Morning Alarm"
        private const val EARLY_WINDOW_TOLERANCE_MS = 2L * 60 * 1000L
        private const val LATE_WINDOW_TOLERANCE_MS = 20L * 60 * 1000L
        private const val NEARBY_ALARM_CONFLICT_MS = 45L * 60 * 1000L
        private const val AWAKE_STEP_THRESHOLD = 40L
        private const val ACTIVE_PHONE_USAGE_THRESHOLD_MS = 2L * 60 * 1000L

        fun evaluateSleepGuard(
            nowMillis: Long,
            targetHour: Int,
            targetMinute: Int,
            sleepGuardEnabled: Boolean,
            sleepEndMillis: Long?,
            steps: Long?,
            phoneUsageMillisToday: Long,
            isScreenOnNow: Boolean,
            existingAlarms: List<Alarm>,
            alreadyTriggeredToday: Boolean,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): WakeGuardDecision {
            if (!sleepGuardEnabled) {
                return WakeGuardDecision.Skip("Smart Morning Wake Guard is disabled in Settings")
            }

            if (alreadyTriggeredToday) {
                return WakeGuardDecision.Skip("Smart Wake Guard already ran today")
            }

            val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val targetTime = LocalTime.of(targetHour.coerceIn(0, 23), targetMinute.coerceIn(0, 59))
            val targetEpoch = ZonedDateTime.of(today, targetTime, zoneId).toInstant().toEpochMilli()

            if (nowMillis < targetEpoch - EARLY_WINDOW_TOLERANCE_MS ||
                nowMillis > targetEpoch + LATE_WINDOW_TOLERANCE_MS
            ) {
                return WakeGuardDecision.Skip("Outside configured morning wake window")
            }

            if (sleepEndMillis != null && sleepEndMillis <= targetEpoch) {
                return WakeGuardDecision.Skip("Health Connect already recorded wake-up before target time")
            }

            if ((steps ?: 0L) >= AWAKE_STEP_THRESHOLD) {
                return WakeGuardDecision.Skip("User already active with ${steps ?: 0L} steps today")
            }

            if (isScreenOnNow && phoneUsageMillisToday >= ACTIVE_PHONE_USAGE_THRESHOLD_MS) {
                return WakeGuardDecision.Skip("Phone already actively in use this morning")
            }

            val nearbyAlarm = existingAlarms.firstOrNull { alarm ->
                alarm.enabled && abs(alarm.timeMillis - targetEpoch) <= NEARBY_ALARM_CONFLICT_MS
            }
            if (nearbyAlarm != null) {
                return WakeGuardDecision.Skip("User already has active alarm '${nearbyAlarm.title}' nearby")
            }

            val formatted = targetTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
            return WakeGuardDecision.Trigger(
                targetEpochMillis = targetEpoch,
                title = "$formatted Wake Up Call — Time to get out of bed"
            )
        }
    }

    /**
     * Evaluates morning sleep state.
     * - If sleep end is NOT recorded by 6:00–6:50 AM and user went to sleep, pushes 7:00 AM backup alarm.
     * - If sleep end IS recorded or user takes steps before 7:00 AM, automatically cancels the backup alarm.
     */
    suspend fun evaluateMorningWakeState(): String? {
        val nowCal = Calendar.getInstance()
        val hour = nowCal.get(Calendar.HOUR_OF_DAY)
        val minute = nowCal.get(Calendar.MINUTE)

        val todayStr = LocalDate.now().toString()
        val signal = signalsDao.getSignalForDate(todayStr) ?: return null

        val activeAlarms = alarmRepository.getAlarmsNow()
        val existingBackup = activeAlarms.find { it.title == BACKUP_ALARM_TITLE }

        val hasAwoken = signal.sleepEndEpoch != null || (signal.steps ?: 0) >= 50

        // 1. Early Wake Cancellation: If user already woke up or walked 50+ steps, cancel backup alarm
        if (hasAwoken) {
            if (existingBackup != null && existingBackup.enabled) {
                alarmRepository.deleteAlarm(existingBackup)
                Log.i(TAG, "User awoken early (steps: ${signal.steps}, sleepEnd: ${signal.sleepEndEpoch}). Cancelled 7:00 AM backup alarm.")
                return "User awake early — cancelled 7:00 AM backup alarm."
            }
            return null
        }

        // 2. Morning Check Window: 6:00 AM to 6:50 AM
        val isMorningWindow = hour == 6 || (hour == 5 && minute >= 45)

        if (isMorningWindow && existingBackup == null) {
            val targetCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 7)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Ensure target time is in the future
            if (targetCal.timeInMillis > System.currentTimeMillis()) {
                val created = alarmRepository.addAlarm(
                    title = BACKUP_ALARM_TITLE,
                    timeMillis = targetCal.timeInMillis,
                    repeatDaily = false
                )
                if (created != null) {
                    Log.i(TAG, "Sleep end not recorded by ${hour}:${minute}. Pushed 7:00 AM Backup Morning Alarm.")
                    return "Pushed 7:00 AM Backup Morning Alarm."
                }
            }
        }

        return null
    }
}
