package com.health.friday.proactive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.health.friday.FridayApplication
import com.health.friday.nutrition.NutritionGoals
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class EveningCheckinWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (context.applicationContext as FridayApplication).container

        if (!container.nudgePolicy.canNudge(NUDGE_TYPE)) {
            return Result.success()
        }

        // Notifications are disabled / permission denied: don't burn a nudge slot.
        if (!FridayLiveUpdateManager.hasNotificationPermission(context)) {
            return Result.success()
        }

        // Rebuild signals for today
        container.signalsBuilder.buildSignalsForDate(System.currentTimeMillis())

        // ISO date, always ASCII digits (matches SignalsBuilder; Locale-formatted dates can break lookups).
        val todayStr = LocalDate.now().toString()
        val signal = container.signalsDao.getSignalForDate(todayStr)
        val water = signal?.waterMl ?: 0
        val kcal = signal?.kcal ?: 0

        if (kcal == 0 || water < 1000) {
            val nudgeId = container.nudgePolicy.recordNudge(NUDGE_TYPE)
            val appContext = context.applicationContext

            if (kcal == 0) {
                val mealPrompt = "You haven't logged any meals today. Take a second to update your log."
                FridayLiveUpdateManager.postAiFocusLiveUpdate(
                    context = appContext,
                    notificationId = FridayLiveUpdateManager.NOTIF_ID_EVENING,
                    title = "Evening Check-in",
                    subtitle = "Meal Log",
                    message = mealPrompt,
                    shortCriticalText = "MEAL",
                    progress = null,
                    nudgeType = NUDGE_TYPE,
                    nudgeId = nudgeId,
                    speakText = mealPrompt
                )
            } else {
                val waterPrompt = "You're only at ${water}ml of water today. Have a glass before bed?"
                FridayLiveUpdateManager.postWaterLiveUpdate(
                    context = appContext,
                    currentMl = water,
                    targetMl = NutritionGoals.WATER_ML,
                    nudgeId = nudgeId,
                    customMessage = waterPrompt,
                    speakText = waterPrompt
                )
            }
        }

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "friday_evening_checkin"
        const val NUDGE_TYPE = "evening_checkin"
        private val CHECKIN_TIME: LocalTime = LocalTime.of(20, 0)

        /** Milliseconds from now until the next 8:00 PM local time. */
        fun delayUntilNextCheckinMillis(now: LocalDateTime = LocalDateTime.now()): Long {
            var target = now.toLocalDate().atTime(CHECKIN_TIME)
            if (!target.isAfter(now)) target = target.plusDays(1)
            return Duration.between(now, target).toMillis()
        }

        /**
         * Enqueues a one-time run for immediate testing.
         * WorkManager will run EveningCheckinWorker immediately.
         */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<EveningCheckinWorker>()
                .addTag("friday_evening_checkin_debug")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueue(request)
        }

        /** Daily job whose first run is at the next 8 PM. KEEP preserves an existing schedule. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<EveningCheckinWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayUntilNextCheckinMillis(), TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
