
package com.health.friday.reminders

import com.health.friday.data.local.Reminder
import com.health.friday.data.local.ReminderDao
import com.health.friday.shared.sync.cloud.CloudSyncEntityTypes
import com.health.friday.sync.cloud.AndroidCloudSyncWriter
import com.health.friday.sync.cloud.CloudSyncMutation
import com.health.friday.sync.cloud.toCloudSyncPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ReminderRepository(
    private val reminderDao: ReminderDao,
    private val scheduler: ReminderScheduler,
    private val cloudSyncWriter: AndroidCloudSyncWriter? = null
) {

    fun getReminders(): Flow<List<Reminder>> {
        return reminderDao.getAll()
    }

    suspend fun getRemindersNow(): List<Reminder> {
        return reminderDao.getAll().first()
    }

    suspend fun addReminder(
        title: String,
        timeMillis: Long,
        repeatDaily: Boolean
    ): Reminder? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return null
        }

        val initial = Reminder(
            title = cleanTitle,
            timeMillis = timeMillis,
            enabled = true,
            repeatDaily = repeatDaily
        )

        val savedReminder = persistNewReminder(initial)

        if (!scheduler.canScheduleExactAlarms()) {
            scheduler.openExactAlarmSettings()
            val disabled = savedReminder.copy(enabled = false)
            persistUpdatedReminder(disabled)
            return disabled
        }

        val scheduled = scheduler.scheduleReminder(
            reminderId = savedReminder.id,
            title = savedReminder.title,
            message = savedReminder.title,
            triggerAtMillis = savedReminder.timeMillis,
            repeatDaily = savedReminder.repeatDaily
        )

        if (!scheduled) {
            val disabled = savedReminder.copy(enabled = false)
            persistUpdatedReminder(disabled)
            return disabled
        }

        return savedReminder
    }

    suspend fun enableReminder(reminder: Reminder): Boolean {
        if (!scheduler.canScheduleExactAlarms()) {
            scheduler.openExactAlarmSettings()
            return false
        }

        val scheduled = scheduler.scheduleReminder(
            reminderId = reminder.id,
            title = reminder.title,
            message = reminder.title,
            triggerAtMillis = reminder.timeMillis,
            repeatDaily = reminder.repeatDaily
        )

        if (!scheduled) {
            return false
        }

        persistUpdatedReminder(reminder.copy(enabled = true))
        return true
    }

    suspend fun disableReminder(reminder: Reminder) {
        scheduler.cancelReminder(reminder.id)
        persistUpdatedReminder(reminder.copy(enabled = false))
    }

    suspend fun deleteReminder(reminder: Reminder) {
        scheduler.cancelReminder(reminder.id)
        val writer = cloudSyncWriter
        if (writer == null) {
            reminderDao.delete(reminder)
        } else {
            writer.delete(
                entityType = CloudSyncEntityTypes.REMINDER,
                entityId = reminder.syncId
            ) {
                reminderDao.delete(reminder)
            }
        }
    }

    /*
     * Called after a one-time reminder fires.
     *
     * We disable it rather than deleting it so the reminder
     * remains visible in FRIDAY's Tasks screen as completed/expired.
     */
    suspend fun completeOneTimeReminder(reminderId: Long) {
        val existing = reminderDao.getById(reminderId)
        if (existing == null) {
            reminderDao.disable(reminderId)
        } else {
            persistUpdatedReminder(existing.copy(enabled = false))
        }
    }

    private suspend fun persistNewReminder(reminder: Reminder): Reminder {
        val writer = cloudSyncWriter ?: return reminder.copy(id = reminderDao.insert(reminder))
        return writer.upsert(
            entityType = CloudSyncEntityTypes.REMINDER,
            entityId = reminder.syncId
        ) { hlc ->
            val stamped = reminder.copy(syncHlc = hlc)
            val id = reminderDao.insert(stamped)
            val saved = stamped.copy(id = id)
            CloudSyncMutation(value = saved, payload = saved.toCloudSyncPayload())
        }
    }

    private suspend fun persistUpdatedReminder(reminder: Reminder) {
        val writer = cloudSyncWriter
        if (writer == null) {
            reminderDao.update(reminder)
            return
        }
        writer.upsert(
            entityType = CloudSyncEntityTypes.REMINDER,
            entityId = reminder.syncId
        ) { hlc ->
            val stamped = reminder.copy(syncHlc = hlc)
            reminderDao.update(stamped)
            CloudSyncMutation(value = Unit, payload = stamped.toCloudSyncPayload())
        }
    }
}

