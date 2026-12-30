package com.health.friday.bridge

import android.content.Context
import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter
import com.health.friday.execution.ExecutionRequest
import com.health.friday.execution.ExecutionRouter
import com.health.friday.os.bridge.FridayAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationTool(
    private val context: Context,
    private val executionRouter: ExecutionRouter? = null
) : AiTool {

    override val name = "notifications"

    override val description =
        "Reads, filters, summarizes, or replies to recent Android notifications captured by FRIDAY. " +
            "Actions: list, summarize, reply, mark_read, clear. " +
            "For reply: first call previews the reply; call again with confirmed=true after user approval."

    override val parameters = listOf(
        AiToolParameter("action", "One of: list, summarize, reply, mark_read, clear.", required = true),
        AiToolParameter("category", "Optional filter for list: MESSAGE, FINANCE, CALENDAR_ALERT, WORK_EMAIL, DELIVERY, GENERAL."),
        AiToolParameter("unread_only", "Optional 'true' or 'false' (default false for list, true for summarize)."),
        AiToolParameter("recipient", "Sender or title to reply to when action=reply."),
        AiToolParameter("message", "Reply body text when action=reply."),
        AiToolParameter("confirmed", "'true' only after user confirms the reply preview.")
    )

    private data class PendingReply(
        val recipient: String,
        val message: String,
        val createdAtMs: Long
    )

    @Volatile
    private var pendingReply: PendingReply? = null

    override suspend fun execute(arguments: Map<String, String>): String =
        executeTyped(arguments).message

    override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome {
        val action = arguments["action"]?.trim()?.lowercase().orEmpty()

        return when (action) {
            "list" -> listNotifications(arguments)
            "summarize" -> summarizeNotifications(arguments)
            "reply" -> replyToNotification(arguments)
            "mark_read" -> {
                NotificationIntelligenceStore.markAllRead()
                AiToolOutcome.Success("Marked all captured notifications as read.")
            }
            "clear" -> {
                NotificationIntelligenceStore.clearAll()
                AiToolOutcome.Success("Cleared notification history.")
            }
            else -> AiToolOutcome.Failure("Invalid notifications action '$action'. Use list, summarize, reply, mark_read, or clear.")
        }
    }

    private fun listNotifications(arguments: Map<String, String>): AiToolOutcome {
        if (!NotificationIntelligenceStore.isListenerConnected.value &&
            NotificationIntelligenceStore.notifications.value.isEmpty()
        ) {
            return AiToolOutcome.Failure(
                "Notification access is not enabled for FRIDAY yet. Enable Notification Access in Settings > OS Bridges & Permissions."
            )
        }

        val categoryArg = arguments["category"]?.trim()?.uppercase()
        val category = if (!categoryArg.isNullOrBlank()) {
            runCatching { NotificationCategory.valueOf(categoryArg) }.getOrNull()
        } else null
        val unreadOnly = arguments["unread_only"]?.trim().equals("true", ignoreCase = true)

        val rows = NotificationIntelligenceStore.query(
            category = category,
            unreadOnly = unreadOnly,
            limit = 15
        )
        if (rows.isEmpty()) {
            return AiToolOutcome.Success("No matching notifications right now.")
        }
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val text = buildString {
            appendLine("Recent notifications (${rows.size}):")
            rows.forEach { n ->
                val badge = buildList {
                    if (n.importance == NotificationImportance.HIGH) add("HIGH")
                    if (!n.isRead) add("UNREAD")
                    if (n.hasReplyAction) add("CAN_REPLY")
                }.joinToString(",")
                val suffix = if (badge.isNotEmpty()) " [$badge]" else ""
                appendLine("- [${n.appLabel}/${n.category.name}] ${n.title}: ${n.text.take(140)} (${fmt.format(Date(n.timestamp))})$suffix")
            }
        }.trim()
        return AiToolOutcome.Success(text, mapOf("count" to rows.size.toString()))
    }

    private fun summarizeNotifications(arguments: Map<String, String>): AiToolOutcome {
        if (!NotificationIntelligenceStore.isListenerConnected.value &&
            NotificationIntelligenceStore.notifications.value.isEmpty()
        ) {
            return AiToolOutcome.Failure(
                "Notification access is not enabled for FRIDAY yet. Enable Notification Access in Settings > OS Bridges & Permissions."
            )
        }
        val unreadOnly = !arguments["unread_only"]?.trim().equals("false", ignoreCase = true)
        val digest = NotificationIntelligenceStore.buildSummaryDigest(unreadOnly = unreadOnly)
        return AiToolOutcome.Success(digest)
    }

    private suspend fun replyToNotification(arguments: Map<String, String>): AiToolOutcome {
        val recipient = arguments["recipient"]?.trim().orEmpty()
        val message = arguments["message"]?.trim().orEmpty()
        if (recipient.isBlank() || message.isBlank()) {
            return AiToolOutcome.Failure("Both recipient and message are required to reply to a notification.")
        }
        val confirmed = arguments["confirmed"]?.trim().equals("true", ignoreCase = true)
        val p = pendingReply
        val matchesPreview = p != null &&
            p.recipient.equals(recipient, ignoreCase = true) &&
            p.message == message &&
            System.currentTimeMillis() - p.createdAtMs <= 120_000L

        if (!(confirmed && matchesPreview)) {
            pendingReply = PendingReply(recipient, message, System.currentTimeMillis())
            return AiToolOutcome.Success(
                "PREVIEW ONLY - nothing sent. Reply to '$recipient': \"$message\". Ask the user to confirm, then call notifications(action=reply, recipient='$recipient', message='$message', confirmed=true)."
            )
        }

        pendingReply = null

        val cachedSent = FridayNotificationListener.sendHeadlessReply(
            context = context,
            recipientName = recipient,
            messageText = message
        )
        if (cachedSent) {
            return AiToolOutcome.Success("Replied headlessly to '$recipient' via notification quick reply.")
        }

        val matching = NotificationIntelligenceStore.query(limit = 30)
            .firstOrNull { it.title.contains(recipient, ignoreCase = true) }

        if (executionRouter != null && matching != null) {
            val result = executionRouter.routeAndExecute(
                request = ExecutionRequest(
                    actionName = "SEND_MESSAGE",
                    packageName = matching.packageName,
                    queryParams = mapOf("recipient" to recipient),
                    textPayload = message
                ),
                activeNotifications = FridayNotificationListener.getActiveNotificationsSnapshot(),
                accessibilityService = FridayAccessibilityService.getInstance(),
                replyText = message
            )
            return if (result.success) {
                AiToolOutcome.Success(result.message, mapOf("tier" to result.tierUsed.name))
            } else {
                AiToolOutcome.Failure(result.message)
            }
        }

        return AiToolOutcome.Failure("No active replyable notification found for '$recipient'. Try send_message instead.")
    }
}
