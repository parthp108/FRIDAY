package com.health.friday.ui.liveupdate

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.health.friday.FridayApplication
import com.health.friday.MainActivity
import com.health.friday.R
import com.health.friday.proactive.NotificationActionReceiver
import com.health.friday.proactive.ProactiveVoiceActivity
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Publishes native Android 16+ Promoted Ongoing Live Update alerts
 * (heads-up live alert + status bar chip + lock-screen/shade ProgressStyle journey tracker),
 * with spoken TTS alerts and direct ProactiveVoiceActivity handoff,
 * and graceful heads-up/progress fallback on Android 12-15.
 */
object FridayLiveUpdateManager {

    private const val TAG = "FRIDAY_LIVE_UPDATE"

    const val CHANNEL_LIVE_ALERTS = "friday_live_alerts"
    const val CHANNEL_LIVE_URGENT = "friday_live_urgent"

    const val NOTIF_ID_WATER = 1002
    const val NOTIF_ID_EVENING = 1001
    const val NOTIF_ID_MEAL = 1040
    const val NOTIF_ID_BEDTIME = 1041
    const val NOTIF_ID_WORKOUT = 1042
    const val NOTIF_ID_AI_FOCUS = 1043
    const val NOTIF_ID_SCHEDULE_CLASH = 8801

    private const val PROGRESS_SCALE = 1000
    private const val COLOR_ROYAL_BLUE = 0xFF2563EB.toInt()
    private const val COLOR_AZURE_BLUE = 0xFF3B82F6.toInt()
    private const val COLOR_SKY_BLUE = 0xFF60A5FA.toInt()
    private const val COLOR_ICE_BLUE = 0xFF93C5FD.toInt()
    private const val COLOR_DEEP_COBALT = 0xFF1E40AF.toInt()

    fun canPostPromotedNotifications(context: Context): Boolean {
        return runCatching {
            NotificationManagerCompat.from(context).canPostPromotedNotifications()
        }.getOrDefault(false)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
    }

    fun formatWaterChipText(currentMl: Int, targetMl: Int): String {
        val safeTarget = targetMl.coerceAtLeast(1)
        if (currentMl >= safeTarget) return "Goal ✓"
        return if (currentMl >= 1000) {
            String.format(Locale.US, "%.1fL", currentMl / 1000f)
        } else {
            "${currentMl}ml"
        }.take(7)
    }

    fun formatStepsChipText(steps: Int, goal: Int = 8000): String {
        val safeGoal = goal.coerceAtLeast(1)
        if (steps >= safeGoal) return "Goal ✓"
        return if (steps >= 1000) {
            String.format(Locale.US, "%.1fk", steps / 1000f)
        } else {
            "$steps"
        }.take(7)
    }

    fun scaleProgress(current: Int, target: Int, maxScale: Int = PROGRESS_SCALE): Int {
        val safeTarget = target.coerceAtLeast(1)
        val ratio = (current.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
        return (ratio * maxScale).roundToInt().coerceIn(0, maxScale)
    }

    fun postWaterLiveUpdate(
        context: Context,
        currentMl: Int,
        targetMl: Int,
        nudgeId: Long = -1L,
        customMessage: String? = null,
        silentUpdate: Boolean = false,
        speakText: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        val appContext = context.applicationContext ?: context
        val safeTarget = targetMl.coerceAtLeast(1)
        val remaining = (safeTarget - currentMl).coerceAtLeast(0)
        val pct = ((currentMl.toFloat() / safeTarget.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        val chipText = formatWaterChipText(currentMl, safeTarget)
        val scaledProgress = scaleProgress(currentMl, safeTarget)

        val title = if (currentMl >= safeTarget) {
            "Hydration Goal Reached ($currentMl ml)"
        } else {
            "Hydration • $currentMl / $safeTarget ml ($pct%)"
        }
        val body = customMessage ?: if (currentMl >= safeTarget) {
            "Daily hydration target complete. Keep sipping steady!"
        } else {
            "$remaining ml remaining today • Tap +250 ml or +500 ml to update live."
        }

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = CHANNEL_LIVE_ALERTS,
            notificationId = NOTIF_ID_WATER,
            title = title,
            message = body,
            subText = "Hydration Live",
            shortCriticalText = chipText,
            nudgeType = "water_reminder",
            nudgeId = nudgeId,
            category = NotificationCompat.CATEGORY_PROGRESS,
            silentUpdate = silentUpdate
        )
            .setContentIntent(
                proactiveVoicePendingIntent(
                    context = appContext,
                    requestCode = NOTIF_ID_WATER,
                    message = body,
                    nudgeType = "water_reminder",
                    nudgeId = nudgeId
                )
            )
            .setStyle(buildWaterProgressStyle(appContext, scaledProgress))
            .addAction(
                0,
                "+250 ml",
                actionBroadcastIntent(
                    context = appContext,
                    action = NotificationActionReceiver.ACTION_ADD_WATER_250,
                    notificationId = NOTIF_ID_WATER,
                    requestCode = NOTIF_ID_WATER * 10 + 1,
                    nudgeType = "water_reminder",
                    nudgeId = nudgeId
                ) {
                    putExtra(NotificationActionReceiver.EXTRA_TARGET_WATER_ML, safeTarget)
                }
            )
            .addAction(
                0,
                "+500 ml",
                actionBroadcastIntent(
                    context = appContext,
                    action = NotificationActionReceiver.ACTION_ADD_WATER_500,
                    notificationId = NOTIF_ID_WATER,
                    requestCode = NOTIF_ID_WATER * 10 + 2,
                    nudgeType = "water_reminder",
                    nudgeId = nudgeId
                ) {
                    putExtra(NotificationActionReceiver.EXTRA_TARGET_WATER_ML, safeTarget)
                }
            )
            .addAction(
                0,
                "Dismiss",
                dismissPendingIntent(appContext, NOTIF_ID_WATER, "water_reminder", nudgeId)
            )

        notifySafe(appContext, NOTIF_ID_WATER, builder.build())
        if (!silentUpdate && !speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
    }

    fun postReminderLiveUpdate(
        context: Context,
        reminderId: Long,
        title: String,
        message: String,
        dueAtMillis: Long,
        repeatDaily: Boolean,
        isPreAlert: Boolean,
        silentUpdate: Boolean = false,
        speakText: String? = null,
    ): Int {
        val notificationId = if (reminderId > 0L) reminderId.toInt() else (System.currentTimeMillis() and 0x7FFF).toInt()
        if (!hasNotificationPermission(context)) return notificationId
        val appContext = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val hasCountdown = isPreAlert && dueAtMillis > now + 5_000L

        val progress = if (hasCountdown) {
            val totalWindowMs = 30 * 60 * 1000L
            val remainingMs = (dueAtMillis - now).coerceIn(0L, totalWindowMs)
            (((totalWindowMs - remainingMs).toFloat() / totalWindowMs.toFloat()) * PROGRESS_SCALE)
                .roundToInt()
                .coerceIn(40, PROGRESS_SCALE - 40)
        } else {
            PROGRESS_SCALE
        }

        val cleanTitle = title.ifBlank { "FRIDAY Reminder" }
        val displayTitle = if (hasCountdown) "Upcoming • $cleanTitle" else cleanTitle
        val displayBody = if (hasCountdown) {
            "Starts soon • ${message.ifBlank { cleanTitle }}"
        } else {
            message.ifBlank { "Scheduled for now" }
        }
        val voicePrompt = if (isPreAlert) {
            "Upcoming reminder in 30 minutes: $cleanTitle. ${message.ifBlank { "" }}".trim()
        } else {
            "Reminder: $cleanTitle. ${message.ifBlank { "" }}".trim()
        }

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = CHANNEL_LIVE_URGENT,
            notificationId = notificationId,
            title = displayTitle,
            message = displayBody,
            subText = if (hasCountdown) "Reminder ETA" else "Reminder Due",
            shortCriticalText = if (hasCountdown) null else "DUE",
            nudgeType = if (isPreAlert) "reminder_pre_alert" else "reminder_due",
            nudgeId = reminderId,
            category = NotificationCompat.CATEGORY_REMINDER,
            silentUpdate = silentUpdate
        )
            .setContentIntent(
                proactiveVoicePendingIntent(
                    context = appContext,
                    requestCode = notificationId,
                    message = voicePrompt,
                    nudgeType = "reminder",
                    nudgeId = reminderId
                )
            )
            .setStyle(buildCountdownProgressStyle(appContext, progress, R.drawable.ic_live_tracker_timer))

        if (hasCountdown) {
            builder
                .setWhen(dueAtMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        builder
            .addAction(
                0,
                "Complete",
                actionBroadcastIntent(
                    context = appContext,
                    action = NotificationActionReceiver.ACTION_COMPLETE_REMINDER,
                    notificationId = notificationId,
                    requestCode = notificationId * 10 + 1,
                    nudgeType = "reminder",
                    nudgeId = reminderId
                ) {
                    putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                    putExtra(NotificationActionReceiver.EXTRA_REPEAT_DAILY, repeatDaily)
                    putExtra(NotificationActionReceiver.EXTRA_IS_PRE_ALERT, isPreAlert)
                }
            )
            .addAction(
                0,
                "Snooze 10m",
                actionBroadcastIntent(
                    context = appContext,
                    action = NotificationActionReceiver.ACTION_SNOOZE_REMINDER_10M,
                    notificationId = notificationId,
                    requestCode = notificationId * 10 + 2,
                    nudgeType = "reminder",
                    nudgeId = reminderId
                ) {
                    putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                    putExtra(NotificationActionReceiver.EXTRA_TITLE, cleanTitle)
                    putExtra(NotificationActionReceiver.EXTRA_MESSAGE, message)
                    putExtra(NotificationActionReceiver.EXTRA_REPEAT_DAILY, repeatDaily)
                }
            )
            .addAction(
                0,
                "Dismiss",
                dismissPendingIntent(appContext, notificationId, "reminder", reminderId)
            )

        notifySafe(appContext, notificationId, builder.build())
        if (!silentUpdate && !speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
        return notificationId
    }

    fun postScheduleTransitLiveUpdate(
        context: Context,
        title: String,
        message: String,
        eventStartEpochMs: Long,
        estimatedTravelMinutes: Int,
        pushLabel: String,
        rescheduleIntent: Intent,
        speakText: String? = message,
    ) {
        if (!hasNotificationPermission(context)) return
        val appContext = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val hasCountdown = eventStartEpochMs > now + 5_000L

        val progress = if (hasCountdown) {
            val horizonWindowMs = 90 * 60 * 1000L
            val remainingMs = (eventStartEpochMs - now).coerceIn(0L, horizonWindowMs)
            (((horizonWindowMs - remainingMs).toFloat() / horizonWindowMs.toFloat()) * PROGRESS_SCALE)
                .roundToInt()
                .coerceIn(80, PROGRESS_SCALE - 50)
        } else {
            PROGRESS_SCALE
        }

        val pendingReschedule = PendingIntent.getBroadcast(
            appContext,
            NOTIF_ID_SCHEDULE_CLASH,
            rescheduleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = CHANNEL_LIVE_URGENT,
            notificationId = NOTIF_ID_SCHEDULE_CLASH,
            title = title,
            message = message,
            subText = if (estimatedTravelMinutes > 1) "Route & Schedule (${estimatedTravelMinutes}m)" else "Schedule Horizon",
            shortCriticalText = if (hasCountdown) null else "CLASH",
            nudgeType = "SCHEDULE_CLASH",
            nudgeId = -1L,
            category = NotificationCompat.CATEGORY_NAVIGATION,
            silentUpdate = false
        )
            .setContentIntent(
                proactiveVoicePendingIntent(
                    context = appContext,
                    requestCode = NOTIF_ID_SCHEDULE_CLASH,
                    message = message,
                    nudgeType = "SCHEDULE_CLASH",
                    nudgeId = -1L
                )
            )
            .setStyle(buildRouteProgressStyle(appContext, progress))
            .addAction(0, pushLabel, pendingReschedule)
            .addAction(
                0,
                "Speak",
                proactiveVoicePendingIntent(
                    context = appContext,
                    requestCode = NOTIF_ID_SCHEDULE_CLASH + 100,
                    message = message,
                    nudgeType = "SCHEDULE_CLASH",
                    nudgeId = -1L
                )
            )
            .addAction(0, "Dismiss", dismissPendingIntent(appContext, NOTIF_ID_SCHEDULE_CLASH, "SCHEDULE_CLASH", -1L))

        if (hasCountdown) {
            builder
                .setWhen(eventStartEpochMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        notifySafe(appContext, NOTIF_ID_SCHEDULE_CLASH, builder.build())
        if (!speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
    }

    fun postActivityLiveUpdate(
        context: Context,
        steps: Int,
        stepGoal: Int = 8000,
        message: String,
        nudgeId: Long = -1L,
        speakText: String? = message,
    ) {
        if (!hasNotificationPermission(context)) return
        val appContext = context.applicationContext ?: context
        val scaledProgress = scaleProgress(steps, stepGoal)
        val chipText = formatStepsChipText(steps, stepGoal)

        val voiceIntent = proactiveVoicePendingIntent(
            context = appContext,
            requestCode = NOTIF_ID_WORKOUT,
            message = message,
            nudgeType = "workout_reminder",
            nudgeId = nudgeId
        )

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = CHANNEL_LIVE_ALERTS,
            notificationId = NOTIF_ID_WORKOUT,
            title = "Activity Pacing • ${String.format(Locale.US, "%,d", steps)} steps",
            message = message,
            subText = "Movement Live",
            shortCriticalText = chipText,
            nudgeType = "workout_reminder",
            nudgeId = nudgeId,
            category = NotificationCompat.CATEGORY_WORKOUT,
            silentUpdate = false
        )
            .setContentIntent(voiceIntent)
            .setStyle(buildCountdownProgressStyle(appContext, scaledProgress, R.drawable.ic_live_tracker_spark))
            .addAction(0, "Speak", voiceIntent)
            .addAction(0, "Dismiss", dismissPendingIntent(appContext, NOTIF_ID_WORKOUT, "workout_reminder", nudgeId))

        notifySafe(appContext, NOTIF_ID_WORKOUT, builder.build())
        if (!speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
    }

    fun postAiFocusLiveUpdate(
        context: Context,
        notificationId: Int = NOTIF_ID_AI_FOCUS,
        title: String,
        subtitle: String,
        message: String,
        shortCriticalText: String? = "FOCUS",
        targetEpochMs: Long? = null,
        progress: Int? = 320,
        nudgeType: String = "general_nudge",
        nudgeId: Long = -1L,
        silentUpdate: Boolean = false,
        speakText: String? = message,
    ) {
        if (!hasNotificationPermission(context)) return
        val appContext = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val hasCountdown = targetEpochMs != null && targetEpochMs > now + 5_000L

        val voiceIntent = proactiveVoicePendingIntent(
            context = appContext,
            requestCode = notificationId,
            message = message,
            nudgeType = nudgeType,
            nudgeId = nudgeId
        )

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = CHANNEL_LIVE_ALERTS,
            notificationId = notificationId,
            title = title,
            message = message,
            subText = subtitle,
            shortCriticalText = if (hasCountdown) null else shortCriticalText?.take(7),
            nudgeType = nudgeType,
            nudgeId = nudgeId,
            category = NotificationCompat.CATEGORY_STATUS,
            silentUpdate = silentUpdate
        )
            .setContentIntent(voiceIntent)
            .addAction(0, "Speak", voiceIntent)
            .addAction(0, "Dismiss", dismissPendingIntent(appContext, notificationId, nudgeType, nudgeId))

        if (progress != null) {
            builder.setStyle(buildCountdownProgressStyle(appContext, progress.coerceIn(0, PROGRESS_SCALE), R.drawable.ic_live_tracker_spark))
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(message))
        }

        if (hasCountdown) {
            builder
                .setWhen(targetEpochMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        notifySafe(appContext, notificationId, builder.build())
        if (!silentUpdate && !speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
    }

    fun postPriorityAlertLiveUpdate(
        context: Context,
        notificationId: Int,
        title: String,
        subtitle: String,
        message: String,
        shortCriticalText: String,
        nudgeType: String,
        primaryActionLabel: String? = null,
        primaryActionIntent: PendingIntent? = null,
        urgent: Boolean = false,
        speakText: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        val appContext = context.applicationContext ?: context

        val voiceIntent = proactiveVoicePendingIntent(
            context = appContext,
            requestCode = notificationId + 200,
            message = "$title. $message",
            nudgeType = nudgeType,
            nudgeId = -1L
        )

        val builder = basePromotedBuilder(
            context = appContext,
            channelId = if (urgent) CHANNEL_LIVE_URGENT else CHANNEL_LIVE_ALERTS,
            notificationId = notificationId,
            title = title,
            message = message,
            subText = subtitle,
            shortCriticalText = shortCriticalText.take(7),
            nudgeType = nudgeType,
            nudgeId = -1L,
            category = NotificationCompat.CATEGORY_STATUS,
            silentUpdate = false
        )
            .setContentIntent(voiceIntent)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))

        if (primaryActionLabel != null && primaryActionIntent != null) {
            builder.addAction(0, primaryActionLabel, primaryActionIntent)
        }
        builder.addAction(0, "Speak", voiceIntent)
        builder.addAction(0, "Dismiss", dismissPendingIntent(appContext, notificationId, nudgeType, -1L))

        notifySafe(appContext, notificationId, builder.build())
        if (!speakText.isNullOrBlank()) {
            speakIfReady(appContext, speakText)
        }
    }

    fun cancel(context: Context, notificationId: Int) {
        runCatching {
            val nm = context.applicationContext?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notificationId)
        }
    }

    fun speakIfReady(context: Context, speechText: String) {
        if (speechText.isBlank()) return
        runCatching {
            val app = context.applicationContext as? FridayApplication ?: return
            val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
            ) {
                return
            }
            app.container.ttsEngine.speak(speechText)
        }.onFailure { e ->
            Log.w(TAG, "Failed to speak live alert", e)
        }
    }

    private fun basePromotedBuilder(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String,
        subText: String,
        shortCriticalText: String?,
        nudgeType: String,
        nudgeId: Long,
        category: String,
        silentUpdate: Boolean,
    ): NotificationCompat.Builder {
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_friday_live_status)
            .setContentTitle(title.ifBlank { "FRIDAY Live" })
            .setContentText(message)
            .setSubText(subText)
            .setColor(COLOR_ROYAL_BLUE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setCategory(category)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(dismissPendingIntent(context, notificationId, nudgeType, nudgeId))

        if (silentUpdate) {
            builder.setOnlyAlertOnce(true).setSilent(true)
        }

        shortCriticalText?.let { builder.setShortCriticalText(it) }
        return builder
    }

    private fun buildWaterProgressStyle(context: Context, scaledProgress: Int): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(scaledProgress)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(250).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Segment(250).setColor(COLOR_AZURE_BLUE),
                    NotificationCompat.ProgressStyle.Segment(250).setColor(COLOR_SKY_BLUE),
                    NotificationCompat.ProgressStyle.Segment(250).setColor(COLOR_ICE_BLUE)
                )
            )
            .setProgressPoints(
                listOf(
                    NotificationCompat.ProgressStyle.Point(250).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Point(500).setColor(COLOR_AZURE_BLUE),
                    NotificationCompat.ProgressStyle.Point(750).setColor(COLOR_SKY_BLUE)
                )
            )

        loadIconCompat(context, R.drawable.ic_live_tracker_water)?.let { style.setProgressTrackerIcon(it) }
        loadIconCompat(context, R.drawable.ic_live_goal_check)?.let { style.setProgressEndIcon(it) }
        return style
    }

    private fun buildCountdownProgressStyle(
        context: Context,
        scaledProgress: Int,
        trackerDrawableRes: Int
    ): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(scaledProgress)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(333).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Segment(333).setColor(COLOR_AZURE_BLUE),
                    NotificationCompat.ProgressStyle.Segment(334).setColor(COLOR_SKY_BLUE)
                )
            )
            .setProgressPoints(
                listOf(
                    NotificationCompat.ProgressStyle.Point(333).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Point(666).setColor(COLOR_AZURE_BLUE)
                )
            )

        loadIconCompat(context, trackerDrawableRes)?.let { style.setProgressTrackerIcon(it) }
        loadIconCompat(context, R.drawable.ic_live_goal_check)?.let { style.setProgressEndIcon(it) }
        return style
    }

    private fun buildRouteProgressStyle(context: Context, scaledProgress: Int): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(false)
            .setProgress(scaledProgress)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(350).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Segment(350).setColor(COLOR_SKY_BLUE),
                    NotificationCompat.ProgressStyle.Segment(300).setColor(COLOR_DEEP_COBALT)
                )
            )
            .setProgressPoints(
                listOf(
                    NotificationCompat.ProgressStyle.Point(350).setColor(COLOR_ROYAL_BLUE),
                    NotificationCompat.ProgressStyle.Point(700).setColor(COLOR_DEEP_COBALT)
                )
            )

        loadIconCompat(context, R.drawable.ic_live_tracker_route)?.let { style.setProgressTrackerIcon(it) }
        loadIconCompat(context, R.drawable.ic_live_goal_check)?.let { style.setProgressEndIcon(it) }
        return style
    }

    private fun loadIconCompat(context: Context, resId: Int): IconCompat? {
        return runCatching { IconCompat.createWithResource(context, resId) }.getOrNull()
    }

    private fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_LIVE_ALERTS) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_LIVE_ALERTS,
                    "FRIDAY Live Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Heads-up Live Alerts, status bar pills, and progress trackers for hydration, meals, focus, and activity."
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(true)
                    setShowBadge(false)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_LIVE_URGENT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_LIVE_URGENT,
                    "FRIDAY Live Timers & Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Time-sensitive live countdowns for reminders, schedule conflicts, and priority alerts."
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(true)
                    setShowBadge(false)
                }
            )
        }
    }

    private fun proactiveVoicePendingIntent(
        context: Context,
        requestCode: Int,
        message: String,
        nudgeType: String,
        nudgeId: Long
    ): PendingIntent {
        val intent = Intent(context, ProactiveVoiceActivity::class.java).apply {
            putExtra(ProactiveVoiceActivity.EXTRA_MESSAGE, message)
            putExtra(ProactiveVoiceActivity.EXTRA_NUDGE_TYPE, nudgeType)
            putExtra(ProactiveVoiceActivity.EXTRA_NUDGE_ID, nudgeId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dismissPendingIntent(
        context: Context,
        notificationId: Int,
        nudgeType: String,
        nudgeId: Long
    ): PendingIntent {
        return actionBroadcastIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_DISMISS,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 9,
            nudgeType = nudgeType,
            nudgeId = nudgeId
        )
    }

    private fun actionBroadcastIntent(
        context: Context,
        action: String,
        notificationId: Int,
        requestCode: Int,
        nudgeType: String,
        nudgeId: Long,
        extrasBlock: Intent.() -> Unit = {}
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_NUDGE_TYPE, nudgeType)
            putExtra(NotificationActionReceiver.EXTRA_NUDGE_ID, nudgeId)
            extrasBlock()
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifySafe(context: Context, notificationId: Int, notification: Notification) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val promotable = NotificationCompat.hasPromotableCharacteristics(notification)
            if (!promotable) {
                Log.w(TAG, "Notification $notificationId missing promotable characteristics")
            }
            nm.notify(notificationId, notification)
        }.onFailure { e ->
            Log.w(TAG, "Failed to post live update notification $notificationId", e)
        }
    }
}
