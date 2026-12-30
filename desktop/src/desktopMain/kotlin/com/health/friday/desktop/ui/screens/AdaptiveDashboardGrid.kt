package com.health.friday.desktop.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.features.intelligence.ContextEngine
import com.health.friday.desktop.features.intelligence.WidgetIntelligenceState
import com.health.friday.desktop.features.intelligence.WidgetMode
import com.health.friday.desktop.features.layout.AdaptiveLayoutState
import com.health.friday.desktop.features.widgets.*
import com.health.friday.desktop.repository.todayMeals
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.shared.models.ChatMessageDto
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.models.HydrationLogDto
import org.koin.core.context.GlobalContext

@Composable
fun AdaptiveDashboardGrid(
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
    val layoutState = remember { GlobalContext.get().get<AdaptiveLayoutState>() }

    val intelligenceMap by contextEngine.widgetLayoutState.collectAsState(initial = emptyMap())
    val pinnedWidgets by layoutState.pinnedWidgets.collectAsState()
    val isFocusMode by layoutState.isFocusMode.collectAsState()

    var quickTaskText by remember { mutableStateOf("") }
    val todayMealsList = remember(meals) { meals.todayMeals() }
    val todayKcal = remember(todayMealsList) { todayMealsList.sumOf { it.calories } }
    val pendingTasksCount = remember(tasks) { tasks.count { !it.isCompleted } }
    val waterMl = signals.waterIntakeMl ?: 0

    val sortedWidgets = remember(intelligenceMap, pinnedWidgets, isFocusMode) {
        val visibleWidgets = WidgetType.entries.mapNotNull { type ->
            val state = intelligenceMap[type] ?: return@mapNotNull null
            if (state.mode == WidgetMode.HIDDEN) null else Pair(type, state)
        }

        if (isFocusMode) {
            val focusTarget = visibleWidgets.filter { it.first in pinnedWidgets }.ifEmpty {
                listOfNotNull(visibleWidgets.maxByOrNull { it.second.priority.weight })
            }
            focusTarget
        } else {
            visibleWidgets.sortedWith(
                compareByDescending<Pair<WidgetType, WidgetIntelligenceState>> {
                    it.first in pinnedWidgets
                }.thenByDescending {
                    it.second.priority.weight
                }
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            color = FridayBluePalette.BgElevated1,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.2f)) {
                    Text(
                        text = if (isFocusMode) "Deep Focus" else "Daily Command",
                        color = FridayBluePalette.PureWhite,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "$todayKcal kcal • $waterMl ml water • $pendingTasksCount pending tasks",
                        color = FridayBluePalette.MutedBlue,
                        fontSize = 12.sp
                    )
                }

                OutlinedTextField(
                    value = quickTaskText,
                    onValueChange = { quickTaskText = it },
                    placeholder = { Text("Quick capture task...", color = FridayBluePalette.PlaceholderBlue, fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1.4f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = FridayBluePalette.PureWhite,
                        unfocusedTextColor = FridayBluePalette.PureWhite,
                        focusedBorderColor = FridayBluePalette.SkyBlue,
                        unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                        focusedContainerColor = FridayBluePalette.BgElevated2,
                        unfocusedContainerColor = FridayBluePalette.BgElevated2
                    )
                )

                Button(
                    onClick = {
                        if (quickTaskText.isNotBlank()) {
                            onAddTask(quickTaskText.trim())
                            quickTaskText = ""
                        }
                    },
                    enabled = quickTaskText.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    )
                ) {
                    Text("+Task", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = { onAddWater(250) },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft)
                ) {
                    Text("+250ml", color = FridayBluePalette.IceBlue, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = { onSendMessage("/briefing") },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft)
                ) {
                    Text("Briefing", color = FridayBluePalette.FrostBlue, fontSize = 12.sp)
                }

                IconButton(onClick = { layoutState.toggleFocusMode() }) {
                    Icon(
                        imageVector = if (isFocusMode) Icons.Filled.CenterFocusStrong else Icons.Outlined.CenterFocusWeak,
                        contentDescription = "Toggle Focus Mode",
                        tint = if (isFocusMode) FridayBluePalette.SkyBlue else FridayBluePalette.MutedBlue
                    )
                }
            }
        }

        LazyVerticalStaggeredGrid(
            columns = if (isFocusMode) StaggeredGridCells.Fixed(1) else StaggeredGridCells.Adaptive(minSize = 350.dp),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalItemSpacing = 16.dp
        ) {
            items(sortedWidgets, key = { it.first.name }) { (type, intelligence) ->
                val targetHeight = when {
                    isFocusMode -> 550.dp
                    type in pinnedWidgets -> 350.dp
                    intelligence.mode == WidgetMode.MINIMAL -> 120.dp
                    intelligence.mode == WidgetMode.EXPANDED -> 250.dp
                    intelligence.mode == WidgetMode.IMMERSIVE -> 400.dp
                    else -> 220.dp
                }

                val itemModifier = Modifier
                    .fillMaxWidth()
                    .height(targetHeight)
                    .animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        )
                    )

                val config = WidgetConfig(type.name, type, defaultHeight = targetHeight)

                when (type) {
                    WidgetType.HEALTH_VITALS -> IntelligentHealthWidget(signals, intelligence, config, itemModifier)
                    WidgetType.NUTRITION_LOG -> NutritionLogWidget(
                        meals = meals,
                        signals = signals,
                        waterEntries = waterEntries,
                        onAddWater = onAddWater,
                        config = config,
                        modifier = itemModifier
                    )
                    WidgetType.TASK_TRACKER -> TaskTrackerWidget(tasks = tasks, onToggle = onToggleTask, config = config, modifier = itemModifier)
                    WidgetType.MINI_ASSISTANT -> MiniAssistantWidget(
                        messages = messages,
                        onSendMessage = onSendMessage,
                        config = config,
                        modifier = itemModifier
                    )
                }
            }
        }
    }
}
