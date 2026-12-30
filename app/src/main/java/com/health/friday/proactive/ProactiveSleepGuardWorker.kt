package com.health.friday.proactive

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.health.friday.FridayApplication
import com.health.friday.alarms.AlarmActivity
import com.health.friday.alarms.AlarmReceiver
import com.health.friday.alarms.AlarmRingingService
import com.health.friday.alarms.AlarmScheduler
import com.health.friday.alarms.AutonomousWakeEngine
import com.health.friday.alarms.WakeGuardDecision
import com.health.friday.settings.SettingsRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class ProactiveSleepGuardWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching {
            evaluateAndTriggerIfNeeded(context.applicationContext)
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "friday_proactive_sleep_guard"
        const val NUDGE_TYPE = "sleep_guard_alert"
        private const val TAG = "SleepGuardWorker"

        suspend fun evaluateAndTriggerIfNeeded(context: Context): WakeGuardDecision {
            val app = context.applicationContext as? FridayApplication
                ?: return WakeGuardDecision.Skip("Application container unavailable")
            val container = app.container
            val settings = container.settingsRepository

            val nowMillis = System.currentTimeMillis()
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val startOfDay = today.atStartOfDay(zoneId).toInstant().toEpochMilli()

            val alreadyTriggeredToday = container.nudgePolicy.hasNudgedToday(NUDGE_TYPE)
            val dayHealth = runCatching { container.healthConnectRepository.getDayHealth(startOfDay) }.getOrNull()

            val phoneUsageMillis = runCatching {
                if (container.usageRepository.hasAccess()) {
                    container.usageRepository.getTodayUsage().totalMillis
                } else {
                    0L
                }
            }.getOrDefault(0L)

            val isScreenOnNow = runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isInteractive == true
            }.getOrDefault(false)

            val existingAlarms = runCatching { container.alarmRepository.getAlarmsNow() }.getOrDefault(emptyList())

            val decision = AutonomousWakeEngine.evaluateSleepGuard(
                nowMillis = nowMillis,
                targetHour = settings.getSleepGuardHour(),
                targetMinute = settings.getSleepGuardMinute(),
                sleepGuardEnabled = settings.isSleepGuardEnabled(),
                sleepEndMillis = dayHealth?.sleepEndMillis,
                steps = dayHealth?.steps,
                phoneUsageMillisToday = phoneUsageMillis,
                isScreenOnNow = isScreenOnNow,
                existingAlarms = existingAlarms,
                alreadyTriggeredToday = alreadyTriggeredToday,
                zoneId = zoneId
            )

            when (decision) {
                is WakeGuardDecision.Skip -> {
                    Log.i(TAG, "Skipping Smart Wake Guard: ${decision.reason}")
                }
                is WakeGuardDecision.Trigger -> {
                    container.nudgePolicy.recordNudge(NUDGE_TYPE)
                    Log.i(TAG, "Triggering Smart Wake Guard: ${decision.title}")

                    AlarmRingingService.startService(
                        context,
                        AlarmScheduler.SLEEP_GUARD_ALARM_ID,
                        decision.title,
                        true
                    )

                    val alarmActivityIntent = Intent(context, AlarmActivity::class.java).apply {
                        putExtra(AlarmScheduler.EXTRA_ALARM_ID, AlarmScheduler.SLEEP_GUARD_ALARM_ID)
                        putExtra(AlarmScheduler.EXTRA_TITLE, decision.title)
                        putExtra(AlarmScheduler.EXTRA_REPEAT_DAILY, true)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }

                    try {
                        context.startActivity(alarmActivityIntent)
                    } catch (_: Exception) {
                        AlarmReceiver.showAlarmNotification(
                            context,
                            AlarmScheduler.SLEEP_GUARD_ALARM_ID,
                            decision.title,
                            true
                        )
                    }
                }
            }

            return decision
        }

        fun scheduleExactAlarm(context: Context) {
            val appContext = context.applicationContext
            val settings = SettingsRepository(appContext)
            val scheduler = AlarmScheduler(appContext)

            if (!settings.isSleepGuardEnabled()) {
                scheduler.cancelSleepGuardAlarm()
                Log.i(TAG, "Smart Wake Guard disabled; cancelled exact alarm")
                return
            }

            val hour = settings.getSleepGuardHour()
            val minute = settings.getSleepGuardMinute()
            val zone = ZoneId.systemDefault()
            var targetTime = ZonedDateTime.of(LocalDate.now(zone), LocalTime.of(hour, minute), zone)
            if (targetTime.toInstant().toEpochMilli() <= System.currentTimeMillis()) {
                targetTime = targetTime.plusDays(1)
            }
            scheduler.scheduleAlarm(
                alarmId = AlarmScheduler.SLEEP_GUARD_ALARM_ID,
                title = "Smart Morning Wake Guard",
                triggerAtMillis = targetTime.toInstant().toEpochMilli(),
                repeatDaily = true
            )
            Log.i(TAG, "Scheduled exact Smart Wake Guard alarm for $targetTime")
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<ProactiveSleepGuardWorker>()
                .addTag("friday_sleep_guard_debug")
                .build()
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }

        fun schedule(context: Context) {
            // 1. Schedule exact alarm for the user-configured wake time (or cancel if disabled)
            scheduleExactAlarm(context)

            // 2. Schedule periodic fallback worker using the same smart wake guard evaluator
            val request = PeriodicWorkRequestBuilder<ProactiveSleepGuardWorker>(1, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }
    }
}
