package com.health.friday.desktop.features.command

import com.health.friday.desktop.features.intelligence.ContextEngine
import com.health.friday.desktop.features.intelligence.PriorityLevel
import com.health.friday.desktop.features.widgets.WidgetType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CommandAction(
    val id: String,
    val title: String,
    val icon: String,
    val isPrimary: Boolean = false
)

class CommandSurfaceEngine(contextEngine: ContextEngine) {

    // Dynamically generates chips based on FRIDAY's active intelligence state
    val contextualSuggestions: Flow<List<CommandAction>> = contextEngine.widgetLayoutState.map { layout ->
        val suggestions = mutableListOf<CommandAction>()

        val healthState = layout[WidgetType.HEALTH_VITALS]
        if (healthState?.priority == PriorityLevel.CRITICAL) {
            suggestions.add(CommandAction("log_symptoms", "Log Symptoms", "Favorite", true))
            suggestions.add(CommandAction("start_breathing", "2m Breathing", "Air", true))
        }

        val taskState = layout[WidgetType.TASK_TRACKER]
        if ((taskState?.priority?.weight ?: 0) >= 2) {
            suggestions.add(CommandAction("focus_mode", "Deep Focus", "Timer"))
        }

        suggestions.add(CommandAction("add_water", "+250ml Water", "WaterDrop", true))
        suggestions.add(CommandAction("open_orb", "Toggle Orb", "BlurOn"))
        suggestions.add(CommandAction("sync_drive", "Sync Drive", "Sync"))
        suggestions.add(CommandAction("new_chat", "New Chat", "Chat"))

        suggestions
    }
}
