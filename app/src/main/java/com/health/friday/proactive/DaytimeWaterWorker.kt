package com.health.friday.proactive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.health.friday.FridayApplication
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class DaytimeWaterWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (context.applicationContext as FridayApplication).container

        // 1. Daytime restriction: 8 AM to 8 PM (hours 8..19)
        val currentHour = LocalTime.now().hour
        if (currentHour < 8 || currentHour >= 20) {
            return Result.success()
        }

        val todayStr = LocalDate.now().toString()
        val signal = container.signalsDao.getSignalForDate(todayStr)
        val water = signal?.waterMl ?: 0

        // Dynamic Hydration Pacing Calculation (Function of past value, current time & remaining daylight)
        val pacing = DynamicHydrationCalculator.calculatePacing(water)

        // DYNAMIC PACING CHECK: If user is ahead of pace or met goal, SUPPRESS ALL NOTIFICATIONS!
        if (pacing.isAheadOfPace || pacing.promptMessage == null) {
            return Result.success()
        }

        // Adaptive Nudge Policy check
        if (!container.nudgePolicy.canNudgeWater(water, pacing.expectedTargetMl)) {
            return Result.success()
        }

        // Check notifications permission
        if (!FridayLiveUpdateManager.hasNotificationPermission(context)) {
            return Result.success()
        }

        val speechMessage = pacing.promptMessage
        val nudgeId = container.nudgePolicy.recordNudge(NUDGE_TYPE)
        val appContext = context.applicationContext

        FridayLiveUpdateManager.postWaterLiveUpdate(
            context = appContext,
            currentMl = water,
            targetMl = pacing.expectedTargetMl,
            nudgeId = nudgeId,
            customMessage = speechMessage,
            speakText = speechMessage
        )

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "friday_daytime_water_reminder"
        const val NUDGE_TYPE = NudgePolicy.WATER_REMINDER_TYPE

        /** Enqueues an adaptive 5-minute follow-up check when water intake is low (< 700ml). */
        fun scheduleAdaptive5Min(context: Context) {
            val request = OneTimeWorkRequestBuilder<DaytimeWaterWorker>()
                .setInitialDelay(5, TimeUnit.MINUTES)
                .addTag("friday_water_adaptive_5m")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueue(request)
        }

        /** Enqueues a one-time run for immediate testing. */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<DaytimeWaterWorker>()
                .addTag("friday_water_reminder_debug")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueue(request)
        }

        /** Schedules recurring 2-hour periodic work for daytime water checks. KEEP preserves existing schedule. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DaytimeWaterWorker>(2, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
        }
    }
}
