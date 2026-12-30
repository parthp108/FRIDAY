package com.health.friday.bridge

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

data class CachedReplyHandle(
    val packageName: String,
    val senderTitle: String,
    val lastMessageText: String,
    val timestamp: Long,
    val actionIntent: PendingIntent,
    val remoteInputs: Array<RemoteInput>
)

open class FridayNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "FRIDAY_NOTIF_BRIDGE"

        // Maps normalized sender name (e.g. "mom", "rahul") -> CachedReplyHandle
        private val replyHandleCache = ConcurrentHashMap<String, CachedReplyHandle>()
        @Volatile
        private var activeListenerInstance: FridayNotificationListener? = null

        fun getActiveNotificationsSnapshot(): Array<StatusBarNotification>? {
            return runCatching { activeListenerInstance?.activeNotifications }.getOrNull()
        }

        /**
         * Attempts to reply to a contact completely headlessly in the background (<10ms)
         * using a cached Notification RemoteInput PendingIntent.
         */
        fun sendHeadlessReply(
            context: android.content.Context,
            recipientName: String,
            messageText: String,
            preferredPackage: String? = null
        ): Boolean {
            val normalizedTarget = recipientName.trim().lowercase()
            if (normalizedTarget.isBlank() || messageText.isBlank()) return false

            val handle = replyHandleCache.entries
                .filter { (_, v) ->
                    preferredPackage == null || v.packageName.equals(preferredPackage, ignoreCase = true)
                }
                .firstOrNull { (key, _) ->
                    key.contains(normalizedTarget) || normalizedTarget.contains(key)
                }?.value ?: return false

            return try {
                val fillInIntent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                val resultsBundle = Bundle()
                for (remoteInput in handle.remoteInputs) {
                    resultsBundle.putCharSequence(remoteInput.resultKey, messageText)
                }
                RemoteInput.addResultsToIntent(handle.remoteInputs, fillInIntent, resultsBundle)
                handle.actionIntent.send(context, 0, fillInIntent)

                Log.i(TAG, "Headless reply dispatched to '${handle.senderTitle}' via ${handle.packageName}")
                true
            } catch (e: PendingIntent.CanceledException) {
                replyHandleCache.remove(normalizedTarget)
                Log.w(TAG, "Cached PendingIntent expired for $recipientName, falling back to Tier 3.")
                false
            } catch (e: Exception) {
                Log.e(TAG, "Failed to dispatch headless reply", e)
                false
            }
        }

        fun getRecentConversations(): List<CachedReplyHandle> {
            return replyHandleCache.values.sortedByDescending { it.timestamp }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeListenerInstance = this
        NotificationIntelligenceStore.setListenerConnected(true)
        runCatching {
            activeNotifications?.forEach { processPostedNotification(it) }
        }
    }

    override fun onListenerDisconnected() {
        if (activeListenerInstance === this) {
            activeListenerInstance = null
        }
        NotificationIntelligenceStore.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        processPostedNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        val key = sbn.key ?: return
        NotificationIntelligenceStore.removeByKey(key)
    }

    private fun processPostedNotification(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        if (sbn.packageName == packageName) return

        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val text = if (bigText.length > plainText.length) bigText else plainText

        val actions = notification.actions
        var hasReplyAction = false
        if (actions != null) {
            for (action in actions) {
                val remoteInputs = action.remoteInputs
                val actionIntent = action.actionIntent
                if (!remoteInputs.isNullOrEmpty() && actionIntent != null) {
                    hasReplyAction = true
                    if (title.isNotBlank()) {
                        val key = title.lowercase()
                        replyHandleCache[key] = CachedReplyHandle(
                            packageName = sbn.packageName,
                            senderTitle = title,
                            lastMessageText = text,
                            timestamp = sbn.postTime,
                            actionIntent = actionIntent,
                            remoteInputs = remoteInputs
                        )
                    }
                    break
                }
            }
        }

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val captured = NotificationIntelligenceStore.record(
            key = sbn.key ?: "${sbn.packageName}:${sbn.id}",
            packageName = sbn.packageName,
            title = title,
            text = text,
            timestamp = sbn.postTime,
            isOngoing = isOngoing,
            hasReplyAction = hasReplyAction
        )
        if (captured != null) {
            NotificationBriefingHelper.maybePublishBriefing(applicationContext, captured)
        }
    }
}
