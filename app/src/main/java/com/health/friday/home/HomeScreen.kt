package com.health.friday.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.health.friday.data.local.TodoItem
import com.health.friday.device.HealthConnectRepository
import com.health.friday.device.HealthSummary
import com.health.friday.nutrition.NutritionGoals
import com.health.friday.nutrition.NutritionRepository
import com.health.friday.nutrition.WaterRepository
import com.health.friday.tasks.TodoRepository
import com.health.friday.ui.components.FridayAtmosphereBox
import com.health.friday.ui.components.FridayGlassCard
import com.health.friday.ui.components.FridayRadialGauge
import com.health.friday.ui.components.FridayWaveFill
import com.health.friday.ui.components.ScreenHeader
import com.health.friday.ui.liveupdate.FridayLiveUpdateManager
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayIce
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayNavy
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridaySurfaceHighlight
import com.health.friday.ui.theme.FridayText
import com.health.friday.ui.theme.LocalDarkTheme
import com.health.friday.util.DayRange
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    repository: NutritionRepository,
    waterRepository: WaterRepository,
    todoRepository: TodoRepository,
    healthConnectRepository: HealthConnectRepository,
    modifier: Modifier = Modifier,
    onOpenAssistant: () -> Unit = {},
    onOpenVoice: () -> Unit = {},
    onNavigateToNutrition: (String?) -> Unit = {},
    onNavigateToHealth: (Int) -> Unit = {},
    onNavigateToTasks: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mealsFlow = remember(repository) { repository.observeTodayMeals() }
    val waterFlow = remember(waterRepository) { waterRepository.observeTodayEntries() }
    val todosFlow = remember(todoRepository) { todoRepository.getTodos() }
    val dayStartFlow = remember { DayRange.todayFlow().map { it.first } }

    val meals by mealsFlow.collectAsState(initial = emptyList())
    val waterEntries by waterFlow.collectAsState(initial = emptyList())
    val todos by todosFlow.collectAsState(initial = emptyList())
    val dayStart by dayStartFlow.collectAsState(initial = DayRange.today().first)

    var healthSummary by remember { mutableStateOf<HealthSummary?>(null) }
    var healthAvailable by remember { mutableStateOf(false) }
    var healthAccess by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    suspend fun refreshHealth() {
        healthAvailable = healthConnectRepository.isAvailable()
        if (!healthAvailable) {
            healthAccess = false
            healthSummary = null
            return
        }
        healthAccess = healthConnectRepository.hasAccess()
        if (!healthAccess) {
            healthSummary = null
            return
        }
        healthSummary = healthConnectRepository.getTodayHealth()
    }

    LaunchedEffect(Unit) { refreshHealth() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { refreshHealth() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pendingTodos = todos.filter { !it.isDone }
    val calories = meals.sumOf { it.calories }
    val waterMl = waterEntries.sumOf { it.amountMl }

    val calorieProgress = (calories.toFloat() / NutritionGoals.CALORIES).coerceIn(0f, 1f)
    val waterProgress = (waterMl.toFloat() / NutritionGoals.WATER_ML).coerceIn(0f, 1f)

    val dateText = remember(dayStart) {
        SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date(dayStart))
    }
    val isDark = LocalDarkTheme.current

    FridayAtmosphereBox(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                top = 18.dp,
                end = 18.dp,
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Airy Header + FRIDAY Orb Pill
            item {
                ScreenHeader(
                    title = "Home",
                    subtitle = dateText,
                    trailing = {
                        Surface(
                            modifier = Modifier
                                .padding(end = 42.dp)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(50),
                                    ambientColor = FridayBlue.copy(alpha = 0.2f),
                                    spotColor = FridayRoyalBlue.copy(alpha = 0.2f)
                                )
                                .clip(RoundedCornerShape(50))
                                .clickable { onOpenAssistant() },
                            shape = RoundedCornerShape(50),
                            color = FridayCard,
                            border = BorderStroke(1.dp, FridayBorderBright.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Open FRIDAY",
                                    tint = FridayRoyalBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "FRIDAY",
                                    color = FridayText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                )
            }

            // 2. Hero Frosted AI Command Card + Inline Dynamic Island Pills
            item {
                FridayGlassCard(
                    cornerRadius = 28.dp,
                    elevation = 12.dp,
                    borderColor = FridayBorderBright.copy(alpha = 0.65f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = if (isDark) {
                                        listOf(
                                            FridayCard,
                                            FridayCardLight,
                                            FridaySurfaceHighlight.copy(alpha = 0.72f)
                                        )
                                    } else {
                                        listOf(
                                            FridayPureWhite,
                                            Color(0xFFF0F6FF),
                                            Color(0xFFE6F0FF)
                                        )
                                    }
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Badge + Prompt Bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = FridaySurfaceHighlight.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, FridayBorderBright.copy(alpha = 0.55f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = FridayRoyalBlue,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "FRIDAY AI",
                                            color = FridayCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Text(
                                    text = "Ready to assist",
                                    color = FridayMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Interactive Prompt Pill + Voice Launch Orb
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        if (isDark) FridayNavy.copy(alpha = 0.85f)
                                        else FridayPureWhite.copy(alpha = 0.9f)
                                    )
                                    .border(1.dp, FridayBorder, RoundedCornerShape(22.dp))
                                    .clickable { onOpenAssistant() }
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Ask FRIDAY anything...",
                                    color = FridayMuted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .shadow(
                                            elevation = 6.dp,
                                            shape = CircleShape,
                                            ambientColor = FridayRoyalBlue.copy(alpha = 0.35f),
                                            spotColor = FridayRoyalBlue.copy(alpha = 0.35f)
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(FridayRoyalBlue, FridaySky)
                                            )
                                        )
                                        .clickable { onOpenVoice() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Voice chat with FRIDAY",
                                        tint = FridayPureWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Native Phone Live Alert Quick Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OverlayGlassPill(
                                    icon = Icons.Rounded.WaterDrop,
                                    label = "Live Water",
                                    tint = FridayBlue,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val speakMsg = if (waterMl >= NutritionGoals.WATER_ML) {
                                            "Hydration goal reached at $waterMl milliliters today."
                                        } else {
                                            "You are at $waterMl out of ${NutritionGoals.WATER_ML} milliliters of water today."
                                        }
                                        FridayLiveUpdateManager.postWaterLiveUpdate(
                                            context = context,
                                            currentMl = waterMl,
                                            targetMl = NutritionGoals.WATER_ML,
                                            speakText = speakMsg
                                        )
                                    }
                                )

                                OverlayGlassPill(
                                    icon = Icons.Rounded.AutoAwesome,
                                    label = "Live Focus",
                                    tint = FridayRoyalBlue,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val nudgeMessage = "Optimal focus window starts now! Ready to tackle your top task?"
                                        FridayLiveUpdateManager.postAiFocusLiveUpdate(
                                            context = context,
                                            title = "FRIDAY Focus Window",
                                            subtitle = "25m Deep Focus",
                                            message = nudgeMessage,
                                            targetEpochMs = System.currentTimeMillis() + 25 * 60 * 1000L,
                                            progress = 180,
                                            nudgeType = "general_nudge",
                                            speakText = nudgeMessage
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Primary Bento Row: Calories Radial Gauge + Water Animated Liquid Wave
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Calories Ring Vessel
                    FridayGlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .height(198.dp),
                        cornerRadius = 26.dp,
                        elevation = 10.dp,
                        onClick = { onNavigateToNutrition("calories") }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Calories",
                                    color = FridayText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(FridayRoyalBlue)
                                )
                            }

                            Box(
                                modifier = Modifier.size(116.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                FridayRadialGauge(
                                    progress = calorieProgress,
                                    modifier = Modifier.fillMaxSize(),
                                    strokeWidth = 9.dp
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$calories",
                                        color = FridayText,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "kcal",
                                        color = FridayMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Text(
                                text = "of ${NutritionGoals.CALORIES} goal",
                                color = FridayMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Water Fluid Wave Vessel
                    FridayGlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .height(198.dp),
                        cornerRadius = 26.dp,
                        elevation = 10.dp,
                        onClick = { onNavigateToNutrition("water") }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            FridayWaveFill(
                                progress = waterProgress,
                                modifier = Modifier.fillMaxSize(),
                                primaryWaveColor = FridaySky.copy(alpha = 0.28f),
                                secondaryWaveColor = FridayIce.copy(alpha = 0.22f)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Water",
                                        color = FridayText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.WaterDrop,
                                        contentDescription = null,
                                        tint = FridayBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = String.format(
                                            Locale.getDefault(),
                                            "%.1f L",
                                            waterMl / 1000f
                                        ),
                                        color = FridayText,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "of ${NutritionGoals.WATER_ML / 1000f} L goal",
                                        color = FridayMuted,
                                        fontSize = 12.sp
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (isDark) FridayNavy.copy(alpha = 0.82f)
                                            else FridayPureWhite.copy(alpha = 0.78f)
                                        )
                                        .border(1.dp, FridayBorder, RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${(waterProgress * 100).toInt()}% hydrated",
                                        color = FridayCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Unified Secondary Vitals Capsule (Steps • Heart • Gym)
            item {
                val stepsValue = if (healthAccess && healthSummary != null) {
                    String.format(Locale.getDefault(), "%,d", healthSummary!!.steps)
                } else {
                    "—"
                }
                val stepsDetail = when {
                    !healthAvailable -> "Unavailable"
                    !healthAccess -> "Connect"
                    else -> "Today"
                }

                val heartValue = if (healthAccess && healthSummary?.heartRate != null) {
                    "${healthSummary!!.heartRate}"
                } else {
                    "—"
                }
                val heartDetail = when {
                    !healthAvailable -> "Unavailable"
                    !healthAccess -> "Connect"
                    healthSummary?.heartRate != null -> "Latest bpm"
                    else -> "No data"
                }

                val activeTimeValue = if (healthAccess && (healthSummary?.activeTimeMinutes ?: 0L) > 0L) {
                    val mins = healthSummary!!.activeTimeMinutes
                    val h = mins / 60
                    val m = mins % 60
                    if (h > 0) "${h}h ${m}m" else "${m}m"
                } else {
                    "—"
                }
                val activeTimeDetail = when {
                    !healthAvailable -> "Unavailable"
                    !healthAccess -> "Connect"
                    (healthSummary?.activeTimeMinutes ?: 0L) > 0L -> "Active today"
                    else -> "No exercise"
                }

                FridayGlassCard(
                    cornerRadius = 26.dp,
                    elevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VitalCapsuleColumn(
                            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                            label = "Steps",
                            value = stepsValue,
                            detail = stepsDetail,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onNavigateToHealth(1) }
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(46.dp)
                                .background(FridayBorder)
                        )

                        VitalCapsuleColumn(
                            icon = Icons.Rounded.Favorite,
                            label = "Heart",
                            value = heartValue,
                            detail = heartDetail,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onNavigateToHealth(2) }
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(46.dp)
                                .background(FridayBorder)
                        )

                        VitalCapsuleColumn(
                            icon = Icons.Rounded.FitnessCenter,
                            label = "Active",
                            value = activeTimeValue,
                            detail = activeTimeDetail,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onNavigateToHealth(1) }
                        )
                    }
                }
            }

            // 5. Todo Glass Card
            item {
                FridayGlassCard(
                    cornerRadius = 26.dp,
                    elevation = 8.dp,
                    onClick = { onNavigateToTasks() }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Todo",
                                color = FridayText,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = FridaySurfaceHighlight.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = "${pendingTodos.size} open",
                                    color = FridayCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (pendingTodos.isNotEmpty()) {
                            Text(
                                text = "Keep going, you've got this!",
                                color = FridayMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pendingTodos.forEach { todo ->
                                    TodoRow(
                                        todo = todo,
                                        onChecked = {
                                            scope.launch {
                                                todoRepository.setDone(todo, true)
                                            }
                                        }
                                    )
                                }
                            }
                        } else if (todos.isNotEmpty()) {
                            Text(
                                text = "Way to go! All done today.",
                                color = FridayMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            Text(
                                text = "Hey, it's always good to start something.",
                                color = FridayMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayGlassPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (isDark) FridayCardLight.copy(alpha = 0.92f) else FridayPureWhite.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, FridayBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = FridayText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VitalCapsuleColumn(
    icon: ImageVector,
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = FridayRoyalBlue,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = FridayMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = value,
            color = FridayText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = detail,
            color = FridayMuted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TodoRow(
    todo: TodoItem,
    onChecked: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FridayCardLight)
            .border(1.dp, FridayBorder, RoundedCornerShape(18.dp))
            .clickable { onChecked() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    when {
                        todo.isDone -> FridayRoyalBlue
                        isDark -> FridayNavy
                        else -> FridayPureWhite
                    }
                )
                .border(
                    width = 1.6.dp,
                    color = if (todo.isDone) FridayRoyalBlue else FridayBorderBright,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (todo.isDone) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = FridayPureWhite,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = todo.title,
            color = FridayText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}
