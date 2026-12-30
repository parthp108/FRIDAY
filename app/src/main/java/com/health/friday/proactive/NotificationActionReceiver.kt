package com.health.friday.proactive

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.health.friday.FridayApplication
import com.health.friday.nutrition.NutritionGoals
import com.health.friday.reminders.ReminderScheduler
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import com.health.friday.util.DayRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val nudgeType = intent.getStringExtra(EXTRA_NUDGE_TYPE) ?: "unknown"
        val nudgeId = intent.getLongExtra(EXTRA_NUDGE_ID, -1L)
        val protocolId = intent.getLongExtra(EXTRA_PROTOCOL_ID, -1L)
        val targetWaterMl = intent.getIntExtra(EXTRA_TARGET_WATER_ML, NutritionGoals.WATER_ML)
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val repeatDaily = intent.getBooleanExtra(EXTRA_REPEAT_DAILY, false)
        val isPreAlert = intent.getBooleanExtra(EXTRA_IS_PRE_ALERT, false)
        val titleExtra = intent.getStringExtra(EXTRA_TITLE) ?: "FRIDAY Reminder"
        val messageExtra = intent.getStringExtra(EXTRA_MESSAGE) ?: titleExtra

        val container = (context.applicationContext as FridayApplication).container

        // goAsync keeps the process alive until the background work below has finished.
        val pending = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var keepLiveNotificationUpdated = false
            try {
                // Any tap on a button teaches the Anti-Annoyance system the nudge was seen.
                if (action != ACTION_DISMISS) {
                    if (nudgeId != -1L) {
                        container.nudgePolicy.markInteracted(nudgeId)
                    } else {
                        container.nudgePolicy.markInteracted(nudgeType)
                    }
                }

                when (action) {
                    ACTION_ADD_WATER_250, ACTION_ADD_WATER_500 -> {
                        val addedMl = if (action == ACTION_ADD_WATER_500) 500 else 250
                        container.waterRepository.addWater(addedMl)
                        val (dayStart, dayEnd) = DayRange.today()
                        val updatedTotalMl = container.waterRepository
                            .getEntriesBetween(dayStart, dayEnd)
                            .sumOf { it.amountMl }

                        keepLiveNotificationUpdated = true
                        FridayLiveUpdateManager.postWaterLiveUpdate(
                            context = context.applicationContext,
                            currentMl = updatedTotalMl,
                            targetMl = targetWaterMl,
                            nudgeId = nudgeId,
                            silentUpdate = true
                        )
                    }
                    ACTION_COMPLETE_REMINDER -> {
                        if (reminderId > 0L && !repeatDaily) {
                            container.reminderRepository.completeOneTimeReminder(reminderId)
                            if (isPreAlert) {
                                ReminderScheduler(context.applicationContext).cancelReminder(reminderId)
                            }
                        }
                    }
                    ACTION_SNOOZE_REMINDER_10M -> {
                        val snoozeAtMs = System.currentTimeMillis() + 10 * 60 * 1000L
                        val targetId = if (reminderId > 0L) reminderId else System.currentTimeMillis()
                        ReminderScheduler(context.applicationContext).scheduleReminder(
                            reminderId = targetId,
                            title = titleExtra,
                            message = messageExtra,
                            triggerAtMillis = snoozeAtMs,
                            repeatDaily = false
                        )
                        keepLiveNotificationUpdated = true
                        FridayLiveUpdateManager.postReminderLiveUpdate(
                            context = context.applicationContext,
                            reminderId = targetId,
                            title = titleExtra,
                            message = "Snoozed for 10 minutes",
                            dueAtMillis = snoozeAtMs,
                            repeatDaily = false,
                            isPreAlert = true,
                            silentUpdate = true
                        )
                    }
                    ACTION_RUN_PROTOCOL -> {
                        if (protocolId != -1L) {
                            container.protocolEngine.runProtocolById(protocolId)
                        }
                    }
                    ACTION_SNOOZE_15M, ACTION_DISMISS -> {
                        // Dismiss is deliberately NOT counted as interaction.
                    }
                    ACTION_MARK_TASKS_DONE -> {
                        val todos = container.todoRepository.getTodosNow().filter { !it.isDone }
                        todos.forEach { container.todoRepository.setDone(it, true) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Notification action failed: $action", e)
            } finally {
                if (notificationId != -1 && !keepLiveNotificationUpdated) {
                    val manager =
                        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    manager?.cancel(notificationId)
                }
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "NotificationAction"

        const val ACTION_ADD_WATER_250 = "ACTION_ADD_WATER_250"
        const val ACTION_ADD_WATER_500 = "ACTION_ADD_WATER_500"
        const val ACTION_COMPLETE_REMINDER = "ACTION_COMPLETE_REMINDER"
        const val ACTION_SNOOZE_REMINDER_10M = "ACTION_SNOOZE_REMINDER_10M"
        const val ACTION_SNOOZE_15M = "ACTION_SNOOZE_15M"
        const val ACTION_MARK_TASKS_DONE = "ACTION_MARK_TASKS_DONE"
        const val ACTION_RUN_PROTOCOL = "ACTION_RUN_PROTOCOL"
        const val ACTION_DISMISS = "ACTION_DISMISS"

        const val EXTRA_NOTIFICATION_ID = "NOTIFICATION_ID"
        const val EXTRA_NUDGE_TYPE = "NUDGE_TYPE"
        const val EXTRA_NUDGE_ID = "NUDGE_ID"
        const val EXTRA_PROTOCOL_ID = "PROTOCOL_ID"
        const val EXTRA_TARGET_WATER_ML = "TARGET_WATER_ML"
        const val EXTRA_REMINDER_ID = "REMINDER_ID"
        const val EXTRA_REPEAT_DAILY = "REPEAT_DAILY"
        const val EXTRA_IS_PRE_ALERT = "IS_PRE_ALERT"
        const val EXTRA_TITLE = "TITLE"
        const val EXTRA_MESSAGE = "MESSAGE"
    }
}
