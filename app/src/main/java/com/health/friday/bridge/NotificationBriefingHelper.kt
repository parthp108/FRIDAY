package com.health.friday.bridge

import android.content.Context
import android.content.Intent
import com.health.friday.MainActivity
import com.health.friday.ui.dynamicisland.DynamicIslandManager
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap

object NotificationBriefingHelper {
    private const val MIN_GAP_MS = 25_000L
    private val lastAlertByKey = ConcurrentHashMap<String, Long>()

    fun maybePublishBriefing(context: Context, item: CapturedNotification) {
        if (item.importance != NotificationImportance.HIGH) return
        val shouldSurface = item.category == NotificationCategory.FINANCE ||
            item.category == NotificationCategory.CALENDAR_ALERT ||
            item.text.contains("urgent", ignoreCase = true) ||
            item.text.contains("missed call", ignoreCase = true) ||
            item.text.contains("emergency", ignoreCase = true)
        if (!shouldSurface) return

        val hour = LocalTime.now().hour
        if (hour >= 23 || hour < 7) {
            if (item.category != NotificationCategory.FINANCE) return
        }

        val dedupKey = "${item.packageName}:${item.title}"
        val now = System.currentTimeMillis()
        val prev = lastAlertByKey[dedupKey] ?: 0L
        if (now - prev < MIN_GAP_MS) return
        lastAlertByKey[dedupKey] = now

        if (!FridayLiveUpdateManager.hasNotificationPermission(context)) {
            return
        }

        runCatching {
            val summaryTitle = when (item.category) {
                NotificationCategory.FINANCE -> "FRIDAY Finance Alert (${item.appLabel})"
                NotificationCategory.CALENDAR_ALERT -> "FRIDAY Schedule Alert (${item.appLabel})"
                else -> "FRIDAY Priority Alert (${item.appLabel})"
            }
            val chipText = when (item.category) {
                NotificationCategory.FINANCE -> "BANK"
                NotificationCategory.CALENDAR_ALERT -> "EVENT"
                else -> "ALERT"
            }
            val body = "${item.title}: ${item.text.take(160)}"
            val notificationId = 8400 + (dedupKey.hashCode() and 0xFF)
            val appContext = context.applicationContext

            FridayLiveUpdateManager.postPriorityAlertLiveUpdate(
                context = appContext,
                notificationId = notificationId,
                title = summaryTitle,
                subtitle = item.appLabel,
                message = body,
                shortCriticalText = chipText,
                nudgeType = "priority_briefing",
                urgent = true
            )

            DynamicIslandManager.postNotification(
                title = summaryTitle,
                message = body,
                appLabel = item.appLabel,
                categoryLabel = item.category.name.lowercase().replace('_', ' '),
                onOpen = {
                    FridayLiveUpdateManager.cancel(appContext, notificationId)
                    appContext.startActivity(
                        Intent(appContext, MainActivity::class.java).apply {
                            putExtra("open_assistant", true)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                    )
                }
            )
        }
    }
}
