
package com.health.friday.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.health.friday.FridayApplication
import com.health.friday.data.local.FridayDatabase
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {

        val pendingResult =
            goAsync()

        CoroutineScope(
            SupervisorJob() +
                    Dispatchers.IO
        ).launch {

            try {

                handleReminder(
                    context =
                        context,

                    intent =
                        intent
                )

            } finally {

                pendingResult.finish()
            }
        }
    }

    private suspend fun handleReminder(
        context: Context,
        intent: Intent
    ) {

        val title =
            intent.getStringExtra(
                EXTRA_TITLE
            ) ?: "FRIDAY reminder"

        val message =
            intent.getStringExtra(
                EXTRA_MESSAGE
            ) ?: title

        val repeatDaily =
            intent.getBooleanExtra(
                EXTRA_REPEAT_DAILY,
                false
            )

        val reminderId =
            intent.getLongExtra(
                EXTRA_REMINDER_ID,
                -1L
            )

        val isPreAlert =
            intent.getBooleanExtra(
                EXTRA_IS_PRE_ALERT,
                false
            )

        val database =
            FridayDatabase.getDatabase(
                context
            )

        val reminder =
            if (reminderId > 0L) {
                database
                    .reminderDao()
                    .getById(
                        reminderId
                    )
            } else {
                null
            }

        /*
         * If the reminder was deleted or disabled before the
         * receiver executed, do nothing.
         */
        if (
            reminderId > 0L &&
            (
                    reminder == null ||
                            !reminder.enabled
                    )
        ) {
            return
        }

        val dueAtMillis = reminder?.timeMillis
            ?: (System.currentTimeMillis() + if (isPreAlert) 30 * 60 * 1000L else 0L)

        val speakPrompt = if (isPreAlert) {
            "Upcoming reminder in 30 minutes: $title. ${message.ifBlank { "" }}".trim()
        } else {
            "Reminder: $title. ${message.ifBlank { "" }}".trim()
        }

        FridayLiveUpdateManager.postReminderLiveUpdate(
            context = context,
            reminderId = reminderId,
            title = title,
            message = message,
            dueAtMillis = dueAtMillis,
            repeatDaily = repeatDaily,
            isPreAlert = isPreAlert,
            speakText = speakPrompt
        )

        val appContext = context.applicationContext
        val container = (appContext as? FridayApplication)?.container
        val reminderRepo = container?.reminderRepository ?: ReminderRepository(
            reminderDao = database.reminderDao(),
            scheduler = ReminderScheduler(appContext)
        )

        /*
         * One-time reminder:
         *
         * Only complete it when the actual due alarm fires (not the 30m pre-alert),
         * keeping it in Room as completed/disabled so it won't resurrect after reboot.
         */
        if (!repeatDaily && !isPreAlert) {

            if (reminderId > 0L) {
                reminderRepo.completeOneTimeReminder(reminderId)
            }

            return
        }

        /*
         * Daily reminder:
         *
         * Schedule the next occurrence at the same local
         * clock time tomorrow.
         */
        scheduleNextDay(
            context =
                context,

            intent =
                intent,

            reminderId =
                reminderId
        )
    }

    private fun scheduleNextDay(
        context: Context,
        intent: Intent,
        reminderId: Long
    ) {

        val now =
            Calendar.getInstance()

        val nextTrigger =
            Calendar.getInstance().apply {

                set(
                    Calendar.HOUR_OF_DAY,
                    now.get(
                        Calendar.HOUR_OF_DAY
                    )
                )

                set(
                    Calendar.MINUTE,
                    now.get(
                        Calendar.MINUTE
                    )
                )

                set(
                    Calendar.SECOND,
                    0
                )

                set(
                    Calendar.MILLISECOND,
                    0
                )

                add(
                    Calendar.DAY_OF_YEAR,
                    1
                )
            }.timeInMillis

        val title =
            intent.getStringExtra(
                EXTRA_TITLE
            ) ?: "FRIDAY reminder"

        val message =
            intent.getStringExtra(
                EXTRA_MESSAGE
            ) ?: title

        ReminderScheduler(
            context
        ).scheduleReminder(
            reminderId =
                reminderId,

            title =
                title,

            message =
                message,

            triggerAtMillis =
                nextTrigger,

            repeatDaily =
                true
        )
    }

    companion object {

        const val CHANNEL_ID =
            "friday_reminders"

        const val EXTRA_TITLE =
            "extra_title"

        const val EXTRA_MESSAGE =
            "extra_message"

        const val EXTRA_REPEAT_DAILY =
            "extra_repeat_daily"

        const val EXTRA_REMINDER_ID =
            "extra_reminder_id"

        const val EXTRA_IS_PRE_ALERT =
            "extra_is_pre_alert"
    }
}

