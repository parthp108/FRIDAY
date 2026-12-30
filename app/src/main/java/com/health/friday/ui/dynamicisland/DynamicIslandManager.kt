package com.health.friday.ui.dynamicisland

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class DynamicIslandType {
    WATER,
    REMINDER,
    AI_NUDGE,
    NOTIFICATION,
    SYSTEM_ALERT
}

data class DynamicIslandEvent(
    val id: String = UUID.randomUUID().toString(),
    val type: DynamicIslandType,
    val title: String,
    val message: String,
    val subtitle: String? = null,
    val badgeText: String? = null,
    val currentProgress: Int? = null,
    val targetProgress: Int? = null,
    val primaryActionLabel: String? = null,
    val secondaryActionLabel: String? = null,
    val onPrimaryAction: (() -> Unit)? = null,
    val onSecondaryAction: (() -> Unit)? = null,
    val dismissOnPrimaryAction: Boolean = true,
    val dismissOnSecondaryAction: Boolean = true,
    val autoCollapseMs: Long = 7000L,
    val autoDismissMs: Long = 14000L,
    val timestampMs: Long = System.currentTimeMillis()
)

object DynamicIslandManager {
    private val _currentEvent = MutableStateFlow<DynamicIslandEvent?>(null)
    val currentEvent: StateFlow<DynamicIslandEvent?> = _currentEvent.asStateFlow()

    private val _isExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = _isExpanded.asStateFlow()

    private val _queuedCount = MutableStateFlow(0)
    val queuedCount: StateFlow<Int> = _queuedCount.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val pendingQueue = ArrayDeque<Pair<DynamicIslandEvent, Boolean>>()
    private var autoCollapseJob: Job? = null
    private var autoDismissJob: Job? = null

    fun postEvent(
        event: DynamicIslandEvent,
        startExpanded: Boolean = true,
        replaceIfBusy: Boolean = false
    ) {
        synchronized(lock) {
            val active = _currentEvent.value
            if (!replaceIfBusy && active != null && _isExpanded.value && active.id != event.id) {
                val existingIndex = pendingQueue.indexOfFirst { it.first.id == event.id }
                if (existingIndex >= 0) {
                    pendingQueue[existingIndex] = event to startExpanded
                } else {
                    if (pendingQueue.size >= 4) {
                        pendingQueue.removeFirst()
                    }
                    pendingQueue.addLast(event to startExpanded)
                }
                _queuedCount.value = pendingQueue.size
            } else {
                showEventLocked(event, startExpanded)
            }
        }
    }

    fun postWaterNudge(
        currentMl: Int,
        targetMl: Int,
        customMessage: String? = null,
        replaceIfBusy: Boolean = false,
        onLog250ml: (() -> Unit)? = null,
        onLog500ml: (() -> Unit)? = null
    ) {
        val safeTarget = targetMl.coerceAtLeast(1)
        val remaining = (safeTarget - currentMl).coerceAtLeast(0)
        val msg = customMessage ?: if (currentMl >= safeTarget) {
            "Daily goal complete ($currentMl / $safeTarget ml). Keep the momentum going."
        } else {
            "You're at $currentMl / $safeTarget ml today — $remaining ml left to reach your target."
        }

        postEvent(
            DynamicIslandEvent(
                id = "island_water",
                type = DynamicIslandType.WATER,
                title = "Hydration",
                subtitle = if (currentMl >= safeTarget) "Goal Reached" else "Daily Pacing",
                message = msg,
                badgeText = "$currentMl / $safeTarget ml",
                currentProgress = currentMl,
                targetProgress = safeTarget,
                primaryActionLabel = "+250 ml",
                secondaryActionLabel = "+500 ml",
                dismissOnPrimaryAction = false,
                dismissOnSecondaryAction = false,
                onPrimaryAction = {
                    onLog250ml?.invoke()
                    applyWaterIncrement(250)
                },
                onSecondaryAction = {
                    onLog500ml?.invoke()
                    applyWaterIncrement(500)
                }
            ),
            startExpanded = true,
            replaceIfBusy = replaceIfBusy
        )
    }

    private fun applyWaterIncrement(addedMl: Int) {
        val updated = synchronized(lock) {
            val current = _currentEvent.value ?: return@synchronized null
            if (current.type != DynamicIslandType.WATER) return@synchronized null
            val nextMl = (current.currentProgress ?: 0) + addedMl
            val target = (current.targetProgress ?: 2500).coerceAtLeast(1)
            val nextEvent = current.copy(
                subtitle = "+$addedMl ml Logged",
                message = if (nextMl >= target) {
                    "Goal complete! Now at $nextMl / $target ml."
                } else {
                    "Updated to $nextMl / $target ml — ${target - nextMl} ml remaining."
                },
                badgeText = "$nextMl / $target ml",
                currentProgress = nextMl
            )
            _currentEvent.value = nextEvent
            rescheduleTimersLocked(
                nextEvent.copy(autoCollapseMs = 2200L, autoDismissMs = 5500L),
                expanded = true
            )
            nextEvent
        }
        if (updated == null) {
            dismiss()
        }
    }

    fun postReminder(
        title: String,
        message: String,
        reminderId: Long = -1L,
        isPreAlert: Boolean = false,
        onComplete: (() -> Unit)? = null,
        onSnooze: (() -> Unit)? = null
    ) {
        val cleanTitle = title.ifBlank { "Reminder" }
        val cleanBody = if (message.isBlank() || message.equals(cleanTitle, ignoreCase = true)) {
            if (isPreAlert) "Starting in 30 minutes" else "Scheduled for right now"
        } else {
            message
        }
        postEvent(
            DynamicIslandEvent(
                id = "island_reminder_${if (reminderId > 0) reminderId else cleanTitle.hashCode()}",
                type = DynamicIslandType.REMINDER,
                title = if (isPreAlert) "Upcoming Reminder" else "Reminder",
                subtitle = cleanTitle,
                message = cleanBody,
                badgeText = cleanTitle,
                primaryActionLabel = "Complete",
                secondaryActionLabel = "Snooze 10m",
                onPrimaryAction = onComplete,
                onSecondaryAction = onSnooze,
                autoCollapseMs = 9000L,
                autoDismissMs = 18000L
            ),
            startExpanded = true
        )
    }

    fun postAiNudge(
        message: String,
        title: String = "FRIDAY AI",
        subtitle: String? = "Smart Nudge",
        nudgeType: String = "general",
        primaryLabel: String = "Talk to FRIDAY",
        secondaryLabel: String = "Dismiss",
        replaceIfBusy: Boolean = false,
        onTalk: (() -> Unit)? = null,
        onSecondary: (() -> Unit)? = null
    ) {
        postEvent(
            DynamicIslandEvent(
                id = "island_ai_$nudgeType",
                type = DynamicIslandType.AI_NUDGE,
                title = title,
                subtitle = subtitle,
                message = message,
                badgeText = subtitle ?: title,
                primaryActionLabel = primaryLabel,
                secondaryActionLabel = secondaryLabel,
                onPrimaryAction = onTalk,
                onSecondaryAction = onSecondary
            ),
            startExpanded = true,
            replaceIfBusy = replaceIfBusy
        )
    }

    fun postNotification(
        title: String,
        message: String,
        appLabel: String? = null,
        categoryLabel: String? = null,
        onOpen: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        val subtitleText = listOfNotNull(
            appLabel?.takeIf { it.isNotBlank() },
            categoryLabel?.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { "Priority Alert" }

        postEvent(
            DynamicIslandEvent(
                id = "island_notif_${title.hashCode()}_${message.hashCode()}",
                type = DynamicIslandType.NOTIFICATION,
                title = title.ifBlank { "Notification" },
                subtitle = subtitleText,
                message = message,
                badgeText = title.ifBlank { appLabel ?: "Alert" },
                primaryActionLabel = if (onOpen != null) "Open FRIDAY" else "Got it",
                secondaryActionLabel = if (onOpen != null) "Dismiss" else null,
                onPrimaryAction = onOpen,
                onSecondaryAction = onDismiss
            ),
            startExpanded = true
        )
    }

    fun postSystemAlert(
        title: String,
        message: String,
        subtitle: String? = "Health & System",
        actionLabel: String? = "View",
        onAction: (() -> Unit)? = null
    ) {
        postEvent(
            DynamicIslandEvent(
                id = "island_alert_${title.hashCode()}",
                type = DynamicIslandType.SYSTEM_ALERT,
                title = title,
                subtitle = subtitle,
                message = message,
                badgeText = title,
                primaryActionLabel = actionLabel,
                secondaryActionLabel = "Dismiss",
                onPrimaryAction = onAction
            ),
            startExpanded = true
        )
    }

    fun expand() {
        synchronized(lock) {
            val active = _currentEvent.value ?: return
            _isExpanded.value = true
            rescheduleTimersLocked(active, expanded = true)
        }
    }

    fun collapse() {
        synchronized(lock) {
            val active = _currentEvent.value ?: return
            _isExpanded.value = false
            rescheduleTimersLocked(active, expanded = false)
        }
    }

    fun pauseTimers() {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            autoDismissJob?.cancel()
        }
    }

    fun resumeTimers() {
        synchronized(lock) {
            val active = _currentEvent.value ?: return
            rescheduleTimersLocked(active, expanded = _isExpanded.value)
        }
    }

    fun dismiss() {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            autoDismissJob?.cancel()
            val next = pendingQueue.removeFirstOrNull()
            _queuedCount.value = pendingQueue.size
            if (next != null) {
                showEventLocked(next.first, next.second)
            } else {
                _isExpanded.value = false
                _currentEvent.value = null
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            autoCollapseJob?.cancel()
            autoDismissJob?.cancel()
            pendingQueue.clear()
            _queuedCount.value = 0
            _isExpanded.value = false
            _currentEvent.value = null
        }
    }

    private fun showEventLocked(event: DynamicIslandEvent, startExpanded: Boolean) {
        autoCollapseJob?.cancel()
        autoDismissJob?.cancel()
        _currentEvent.value = event
        _isExpanded.value = startExpanded
        rescheduleTimersLocked(event, startExpanded)
    }

    private fun rescheduleTimersLocked(event: DynamicIslandEvent, expanded: Boolean) {
        autoCollapseJob?.cancel()
        autoDismissJob?.cancel()

        if (expanded && event.autoCollapseMs > 0L) {
            autoCollapseJob = scope.launch {
                delay(event.autoCollapseMs)
                synchronized(lock) {
                    if (_currentEvent.value?.id == event.id) {
                        _isExpanded.value = false
                    }
                }
            }
        }

        if (event.autoDismissMs > 0L) {
            autoDismissJob = scope.launch {
                delay(event.autoDismissMs)
                dismiss()
            }
        }
    }
}
