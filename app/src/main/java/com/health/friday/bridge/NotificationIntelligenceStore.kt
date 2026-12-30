package com.health.friday.bridge

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class NotificationCategory {
    MESSAGE,
    FINANCE,
    CALENDAR_ALERT,
    WORK_EMAIL,
    DELIVERY,
    SYSTEM,
    GENERAL
}

enum class NotificationImportance {
    HIGH,
    NORMAL,
    LOW
}

data class CapturedNotification(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val category: NotificationCategory,
    val importance: NotificationImportance,
    val timestamp: Long,
    val hasReplyAction: Boolean,
    val isRead: Boolean = false
)

object NotificationClassifier {
    private val messagePackages = setOf(
        "com.whatsapp",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.google.android.apps.messaging",
        "com.Slack",
        "com.discord",
        "com.facebook.orca"
    )
    private val emailPackages = setOf(
        "com.google.android.gm",
        "com.microsoft.office.outlook"
    )
    private val calendarPackages = setOf(
        "com.google.android.calendar",
        "com.android.calendar"
    )
    private val deliveryPackages = setOf(
        "in.swiggy.android",
        "com.application.zomato",
        "in.amazon.mShop.android.shopping",
        "com.flipkart.android",
        "com.ubercab"
    )

    private val financeRegex = Regex("""(?i)\b(upi|credited|debited|payment|paid|received|rs\.?|inr|bank|txn|transaction|otp|spent)\b""")
    private val urgentRegex = Regex("""(?i)\b(urgent|asap|emergency|missed call|calling|otp|verification code|alert|overdue|meeting starting)\b""")
    private val promoRegex = Regex("""(?i)\b(off|% discount|sale|offer|cashback|newsletter|promo|deals)\b""")

    fun resolveAppLabel(packageName: String): String = when (packageName) {
        "com.whatsapp" -> "WhatsApp"
        "org.telegram.messenger" -> "Telegram"
        "com.instagram.android" -> "Instagram"
        "com.google.android.apps.messaging" -> "Messages"
        "com.google.android.gm" -> "Gmail"
        "com.microsoft.office.outlook" -> "Outlook"
        "com.google.android.calendar" -> "Calendar"
        "com.Slack" -> "Slack"
        "com.discord" -> "Discord"
        "in.swiggy.android" -> "Swiggy"
        "com.application.zomato" -> "Zomato"
        "com.ubercab" -> "Uber"
        else -> packageName.substringAfterLast('.').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }.ifBlank { packageName }
    }

    fun classify(
        packageName: String,
        title: String,
        text: String,
        isOngoing: Boolean,
        hasReplyAction: Boolean
    ): Pair<NotificationCategory, NotificationImportance> {
        val combined = "$title $text"
        val category = when {
            financeRegex.containsMatchIn(combined) -> NotificationCategory.FINANCE
            packageName in calendarPackages || combined.contains("calendar", ignoreCase = true) || combined.contains("meeting", ignoreCase = true) -> NotificationCategory.CALENDAR_ALERT
            packageName in messagePackages || hasReplyAction -> NotificationCategory.MESSAGE
            packageName in emailPackages -> NotificationCategory.WORK_EMAIL
            packageName in deliveryPackages -> NotificationCategory.DELIVERY
            packageName == "android" || packageName.startsWith("com.android.systemui") -> NotificationCategory.SYSTEM
            else -> NotificationCategory.GENERAL
        }

        val importance = when {
            isOngoing -> NotificationImportance.LOW
            urgentRegex.containsMatchIn(combined) -> NotificationImportance.HIGH
            category == NotificationCategory.FINANCE -> NotificationImportance.HIGH
            category == NotificationCategory.CALENDAR_ALERT -> NotificationImportance.HIGH
            category == NotificationCategory.MESSAGE && hasReplyAction -> NotificationImportance.HIGH
            promoRegex.containsMatchIn(combined) -> NotificationImportance.LOW
            category == NotificationCategory.WORK_EMAIL || category == NotificationCategory.DELIVERY -> NotificationImportance.NORMAL
            else -> NotificationImportance.NORMAL
        }
        return category to importance
    }
}

object NotificationIntelligenceStore {
    private const val MAX_ITEMS = 100
    private val items = ConcurrentHashMap<String, CapturedNotification>()

    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    private val _highPriorityAlerts = MutableSharedFlow<CapturedNotification>(extraBufferCapacity = 16)
    val highPriorityAlerts: SharedFlow<CapturedNotification> = _highPriorityAlerts.asSharedFlow()

    fun setListenerConnected(connected: Boolean) {
        _isListenerConnected.value = connected
    }

    fun record(
        key: String,
        packageName: String,
        title: String,
        text: String,
        timestamp: Long,
        isOngoing: Boolean,
        hasReplyAction: Boolean
    ): CapturedNotification? {
        if (packageName == "com.health.friday") return null
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isBlank() && cleanText.isBlank()) return null

        val dedupId = "$key@$timestamp"
        items[dedupId]?.let { return it }

        val (category, importance) = NotificationClassifier.classify(
            packageName = packageName,
            title = cleanTitle,
            text = cleanText,
            isOngoing = isOngoing,
            hasReplyAction = hasReplyAction
        )

        // Drop noisy ongoing non-actionable notifications (media players, download progress, foreground badges)
        if (isOngoing && !hasReplyAction && importance == NotificationImportance.LOW) {
            return null
        }

        // Remove older entry with same notification key if updated
        items.keys.filter { it.startsWith("$key@") }.forEach { items.remove(it) }

        val entry = CapturedNotification(
            id = dedupId,
            packageName = packageName,
            appLabel = NotificationClassifier.resolveAppLabel(packageName),
            title = cleanTitle.ifBlank { NotificationClassifier.resolveAppLabel(packageName) },
            text = cleanText,
            category = category,
            importance = importance,
            timestamp = timestamp,
            hasReplyAction = hasReplyAction,
            isRead = false
        )
        items[dedupId] = entry
        trimAndPublish()

        if (importance == NotificationImportance.HIGH) {
            _highPriorityAlerts.tryEmit(entry)
        }
        return entry
    }

    fun removeByKey(key: String) {
        items.keys.filter { it.startsWith("$key@") }.forEach { items.remove(it) }
        trimAndPublish()
    }

    fun markAllRead() {
        items.replaceAll { _, v -> v.copy(isRead = true) }
        trimAndPublish()
    }

    fun clearAll() {
        items.clear()
        trimAndPublish()
    }

    fun query(
        category: NotificationCategory? = null,
        unreadOnly: Boolean = false,
        highPriorityOnly: Boolean = false,
        limit: Int = 20
    ): List<CapturedNotification> {
        return _notifications.value
            .asSequence()
            .filter { category == null || it.category == category }
            .filter { !unreadOnly || !it.isRead }
            .filter { !highPriorityOnly || it.importance == NotificationImportance.HIGH }
            .take(limit.coerceIn(1, MAX_ITEMS))
            .toList()
    }

    fun buildSummaryDigest(unreadOnly: Boolean = true): String {
        val list = query(unreadOnly = unreadOnly, limit = 30)
        if (list.isEmpty()) {
            return if (unreadOnly) "No unread notifications captured." else "No recent notifications captured."
        }
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val high = list.filter { it.importance == NotificationImportance.HIGH }
        val grouped = list.groupBy { it.category }

        return buildString {
            appendLine("Notifications (${list.size} total, ${high.size} high priority):")
            if (high.isNotEmpty()) {
                appendLine("High priority:")
                high.take(8).forEach { n ->
                    val replyTag = if (n.hasReplyAction) " [reply available]" else ""
                    appendLine("- [${n.appLabel}] ${n.title}: ${n.text.take(120)} (${fmt.format(Date(n.timestamp))})$replyTag")
                }
            }
            grouped.forEach { (cat, entries) ->
                if (cat != NotificationCategory.SYSTEM) {
                    val others = entries.filter { it.importance != NotificationImportance.HIGH }
                    if (others.isNotEmpty()) {
                        appendLine("${cat.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }} (${others.size}):")
                        others.take(5).forEach { n ->
                            appendLine("- [${n.appLabel}] ${n.title}: ${n.text.take(100)}")
                        }
                    }
                }
            }
        }.trim()
    }

    private fun trimAndPublish() {
        val sorted = items.values.sortedByDescending { it.timestamp }
        if (sorted.size > MAX_ITEMS) {
            sorted.drop(MAX_ITEMS).forEach { items.remove(it.id) }
        }
        _notifications.value = items.values.sortedByDescending { it.timestamp }
    }
}
