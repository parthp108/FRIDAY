package com.health.friday.desktop.ui.screens

import androidx.compose.runtime.*
import com.health.friday.desktop.features.intelligence.ContextEngine
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.models.HydrationLogDto
import org.koin.core.context.GlobalContext

@Composable
fun DesktopHomeScreen(
    signals: DailySignalDto,
    meals: List<FridayMealDto>,
    tasks: List<FridayTaskDto>,
    waterEntries: List<HydrationLogDto> = emptyList(),
    messages: List<ChatMessageDto> = emptyList(),
    onAddWater: (Int) -> Unit = {},
    onAddTask: (String) -> Unit = {},
    onSendMessage: (String) -> Unit = {},
    onToggleTask: (FridayTaskDto) -> Unit
) {
    val contextEngine = remember { GlobalContext.get().get<ContextEngine>() }

    LaunchedEffect(signals, tasks) {
        contextEngine.updateTelemetry(signals, tasks)
    }

    AdaptiveDashboardGrid(
        signals = signals,
        meals = meals,
        tasks = tasks,
        waterEntries = waterEntries,
        messages = messages,
        onAddWater = onAddWater,
        onAddTask = onAddTask,
        onSendMessage = onSendMessage,
        onToggleTask = onToggleTask
    )
}
