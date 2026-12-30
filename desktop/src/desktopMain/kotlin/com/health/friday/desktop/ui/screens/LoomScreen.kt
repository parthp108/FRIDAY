package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.models.HydrationLogDto
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

private val LoomBg = FridayBluePalette.BgPrimary
private val LoomSurface = FridayBluePalette.BgElevated2
private val LoomSky = FridayBluePalette.SkyBlue
private val LoomRoyal = FridayBluePalette.RoyalBlue
private val LoomIce = FridayBluePalette.IceBlue
private val LoomFrost = FridayBluePalette.FrostBlue
private val LoomCloud = FridayBluePalette.CloudWhiteBlue
private val LoomMuted = FridayBluePalette.MutedBlue
private val LoomGrid = FridayBluePalette.EdgeSoft

enum class LoomZoom(val hourWidthDp: Float, val label: String) {
    FULL_DAY(40f, "24h"),
    STANDARD(80f, "12h"),
    FOCUS(160f, "4h")
}

data class LoomTimelineEvent(
    val id: String,
    val title: String,
    val subtitle: String,
    val lane: String,
    val startHour: Float,
    val durationHours: Float,
    val color: Color,
    val icon: ImageVector
)

@Composable
fun DesktopLoomScreen(
    signals: DailySignalDto,
    meals: List<FridayMealDto> = emptyList(),
    tasks: List<FridayTaskDto> = emptyList(),
    reminders: List<FridayReminderDto> = emptyList(),
    waterEntries: List<HydrationLogDto> = emptyList()
) {
    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var zoomMode by remember { mutableStateOf(LoomZoom.STANDARD) }
    var selectedEvent by remember { mutableStateOf<LoomTimelineEvent?>(null) }

    val zone = remember { ZoneId.systemDefault() }
    val dayStart = remember(currentDate) { currentDate.atStartOfDay(zone).toInstant().toEpochMilli() }
    val dayEnd = remember(currentDate) { currentDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }

    val isToday = currentDate == LocalDate.now()
    val dateLabel = currentDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))

    val currentHourFloat = remember {
        val now = LocalTime.now()
        now.hour + now.minute / 60f
    }

    val dayMeals = remember(meals, dayStart, dayEnd) {
        meals.filter { it.timestamp in dayStart until dayEnd }
    }
    val dayWater = remember(waterEntries, dayStart, dayEnd) {
        waterEntries.filter { it.timestamp in dayStart until dayEnd }
    }
    val dayReminders = remember(reminders, dayStart, dayEnd) {
        reminders.filter { it.timeMillis in dayStart until dayEnd }
    }
    val dayTasks = remember(tasks, dayStart, dayEnd, isToday) {
        tasks.filter { task ->
            val stamp = task.completedTimestamp ?: task.deadlineTimestamp ?: task.createdTimestamp
            (stamp in dayStart until dayEnd) || (isToday && !task.isCompleted)
        }
    }

    val dayWaterTotal = remember(dayWater, signals, isToday) {
        if (dayWater.isNotEmpty()) dayWater.sumOf { it.amountMl }
        else if (isToday) signals.waterIntakeMl ?: 0
        else 0
    }

    val timelineEvents = remember(dayMeals, dayWater, dayReminders, dayTasks, signals, isToday) {
        buildList {
            dayMeals.forEach { m ->
                val c = Calendar.getInstance().apply { timeInMillis = m.timestamp }
                val hour = (c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f).coerceAtMost(23.2f)
                add(LoomTimelineEvent("meal_${m.id}", m.name, "${m.calories} kcal", "Nutrition", hour, 0.8f, LoomSky, Icons.Default.Restaurant))
            }

            dayWater.forEach { w ->
                val c = Calendar.getInstance().apply { timeInMillis = w.timestamp }
                val hour = (c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f).coerceAtMost(23.4f)
                add(LoomTimelineEvent("water_${w.id}", "Water ${w.amountMl}ml", "Hydration", "Nutrition", hour, 0.5f, LoomIce, Icons.Default.WaterDrop))
            }

            dayReminders.forEach { r ->
                val c = Calendar.getInstance().apply { timeInMillis = r.timeMillis }
                val hour = (c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f).coerceAtMost(23.2f)
                add(LoomTimelineEvent("rem_${r.id}", r.message, if (r.isRecurring) "Daily Reminder" else "Reminder", "Reminders", hour, 0.75f, LoomFrost, Icons.Default.Alarm))
            }

            dayTasks.take(6).forEachIndexed { idx, t ->
                val stamp = (t.completedTimestamp ?: t.deadlineTimestamp ?: t.createdTimestamp).takeIf { it in dayStart until dayEnd }
                val hour = if (stamp != null) {
                    val c = Calendar.getInstance().apply { timeInMillis = stamp }
                    (c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f).coerceAtMost(23.0f)
                } else {
                    (9f + idx * 1.2f).coerceAtMost(22f)
                }
                add(LoomTimelineEvent("task_${t.id}", t.title, if (t.isCompleted) "Completed" else "Pending Task", "Tasks", hour, 1.0f, LoomRoyal, Icons.Default.CheckCircle))
            }

            if (isToday && signals.activeMinutes != null && signals.activeMinutes!! > 0) {
                add(LoomTimelineEvent("workout_1", "Active Workout", "${signals.activeMinutes} mins", "Activity", 17f, 1.0f, LoomIce, Icons.Default.FitnessCenter))
            }

            if (isToday && signals.phoneUsageMinutes != null && signals.phoneUsageMinutes!! > 0) {
                add(LoomTimelineEvent("screen_1", "Phone Usage", "${signals.phoneUsageMinutes} mins screen time", "Focus", 14f, 1.2f, LoomCloud, Icons.Default.Phonelink))
            }

            if (isToday && signals.sleepScore != null && signals.sleepScore!! > 0) {
                add(LoomTimelineEvent("sleep_1", "Sleep Recovery", "Score ${signals.sleepScore}%", "Rest", 0f, 7f, LoomSky, Icons.Default.NightsStay))
            }
        }
    }

    val hourWidthPx = zoomMode.hourWidthDp
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LoomBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "The Loom — Day Builder",
                    color = FridayBluePalette.PureWhite,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
                Text(
                    text = "Current Time: ${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))} • ${timelineEvents.size} blocks",
                    color = LoomIce,
                    fontSize = 12.sp
                )
            }

            Surface(
                color = LoomSurface,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { currentDate = currentDate.minusDays(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("‹", color = LoomSky, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }

                    Text(
                        text = if (isToday) "Today ($dateLabel)" else dateLabel,
                        color = FridayBluePalette.PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isToday) { currentDate = currentDate.plusDays(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("›", color = if (isToday) LoomMuted else LoomSky, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Zoom:", color = LoomMuted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
                LoomZoom.entries.forEach { z ->
                    val isSel = z == zoomMode
                    Button(
                        onClick = { zoomMode = z },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSel) LoomRoyal else LoomSurface,
                            contentColor = FridayBluePalette.PureWhite
                        ),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(z.label, fontSize = 11.sp)
                    }
                }
            }
        }

        Surface(
            color = LoomSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LoomSummaryBadge("Calories", "${dayMeals.sumOf { it.calories }} kcal", LoomSky, Icons.Default.LocalFireDepartment)
                LoomSummaryBadge("Water", "$dayWaterTotal ml", LoomIce, Icons.Default.WaterDrop)
                LoomSummaryBadge("Tasks", "${dayTasks.count { it.isCompleted }}/${dayTasks.size}", LoomCloud, Icons.Default.CheckCircle)
                LoomSummaryBadge("Reminders", "${dayReminders.size}", LoomFrost, Icons.Default.Alarm)
                LoomSummaryBadge("Sleep", if (isToday) signals.sleepScore?.let { "$it%" } ?: "—" else "—", LoomSky, Icons.Default.NightsStay)
            }
        }

        Surface(
            color = LoomSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(scrollState)
            ) {
                val totalWidthDp = hourWidthPx * 24f + 80f

                Column(
                    modifier = Modifier
                        .width(totalWidthDp.dp)
                        .fillMaxHeight()
                        .padding(16.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        (0..23).forEach { hour ->
                            Text(
                                text = String.format(Locale.getDefault(), "%02d:00", hour),
                                color = LoomMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.width(hourWidthPx.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val heightPx = size.height

                            (0..24).forEach { hour ->
                                val x = hour * hourWidthPx * density
                                drawLine(
                                    color = LoomGrid,
                                    start = Offset(x, 0f),
                                    end = Offset(x, heightPx),
                                    strokeWidth = 1f
                                )
                            }

                            if (isToday) {
                                val currentX = currentHourFloat * hourWidthPx * density
                                drawLine(
                                    color = LoomSky,
                                    start = Offset(currentX, 0f),
                                    end = Offset(currentX, heightPx),
                                    strokeWidth = 3f
                                )
                                drawCircle(
                                    color = FridayBluePalette.PureWhite,
                                    radius = 6f,
                                    center = Offset(currentX, 0f)
                                )
                            }
                        }

                        if (timelineEvents.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                Text(
                                    text = "No timeline blocks recorded for $dateLabel.",
                                    color = LoomMuted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(start = 24.dp)
                                )
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                timelineEvents.forEach { event ->
                                    val startOffsetDp = event.startHour * hourWidthPx
                                    val blockWidthDp = event.durationHours * hourWidthPx
                                    val isSelected = selectedEvent?.id == event.id
                                    val blockShape = RoundedCornerShape(14.dp)

                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.width(startOffsetDp.dp))
                                        Surface(
                                            color = FridayBluePalette.BgElevated3.copy(alpha = if (isSelected) 0.95f else 0.72f),
                                            shape = blockShape,
                                            modifier = Modifier
                                                .width(blockWidthDp.coerceAtLeast(72f).dp)
                                                .height(46.dp)
                                                .border(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) FridayBluePalette.PureWhite else FridayBluePalette.EdgeSoft,
                                                    shape = blockShape
                                                )
                                                .clickable { selectedEvent = event }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = event.icon,
                                                    contentDescription = null,
                                                    tint = event.color,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column {
                                                    Text(
                                                        text = event.title,
                                                        color = FridayBluePalette.PureWhite,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 11.sp,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = event.subtitle,
                                                        color = FridayBluePalette.IceBlue,
                                                        fontSize = 9.sp,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        selectedEvent?.let { event ->
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = LoomSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(FridayBluePalette.BgElevated3, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(event.icon, contentDescription = null, tint = event.color, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(text = event.title, color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(text = "${event.subtitle} • ${event.lane} • ${String.format(Locale.getDefault(), "%.1f", event.startHour)}h", color = LoomMuted, fontSize = 12.sp)
                        }
                    }

                    IconButton(onClick = { selectedEvent = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = LoomMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoomSummaryBadge(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(text = value, color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(text = label, color = LoomMuted, fontSize = 10.sp)
        }
    }
}
