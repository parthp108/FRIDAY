package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.StatCard
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayReminderDto
import com.health.friday.shared.models.FridayTaskDto
import com.health.friday.shared.sync.cloud.GoalSyncPayload
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@Composable
fun DesktopTasksScreen(
    tasks: List<FridayTaskDto>,
    reminders: List<FridayReminderDto>,
    signals: DailySignalDto,
    goals: List<GoalSyncPayload> = emptyList(),
    onAddTask: (String) -> Unit,
    onToggleTask: (FridayTaskDto) -> Unit,
    onDeleteTask: (String) -> Unit = {},
    onAddGoal: (String) -> Unit = { onAddTask("[GOAL] $it") },
    onToggleGoal: (GoalSyncPayload) -> Unit = {},
    onAddReminder: (String, Long, Boolean) -> Unit,
    onToggleReminder: (FridayReminderDto) -> Unit = {},
    onDeleteReminder: (String) -> Unit = {}
) {
    var todoInput by remember { mutableStateOf("") }
    var goalInput by remember { mutableStateOf("") }
    var reminderTitle by remember { mutableStateOf("") }
    var reminderTimeInput by remember { mutableStateOf("21:00") }
    var reminderRepeatDaily by remember { mutableStateOf(false) }

    val pendingTasks = tasks.filter { !it.isCompleted }
    val completedTasks = tasks.filter { it.isCompleted }
    val screenMin = signals.phoneUsageMinutes

    fun parseClockTimeToNextEpoch(hhMm: String): Long {
        val parts = hhMm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 21
        val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        var target = LocalDate.now().atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
        if (target <= now) {
            target = LocalDate.now().plusDays(1).atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
        }
        return target
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = FridayBluePalette.PureWhite,
        unfocusedTextColor = FridayBluePalette.PureWhite,
        focusedBorderColor = FridayBluePalette.SkyBlue,
        unfocusedBorderColor = FridayBluePalette.EdgeSoft,
        focusedContainerColor = FridayBluePalette.BgElevated1,
        unfocusedContainerColor = FridayBluePalette.BgElevated1
    )

    val checkboxColors = CheckboxDefaults.colors(
        checkedColor = FridayBluePalette.RoyalBlue,
        uncheckedColor = FridayBluePalette.IceBlue,
        checkmarkColor = FridayBluePalette.PureWhite
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            StatCard(
                label = "Phone Screen Time & Focus Usage",
                value = screenMin?.let { "${it / 60}h ${it % 60}m" } ?: "—",
                detail = "Daily phone usage synced via encrypted vault",
                accent = FridayBluePalette.SkyBlue,
                progress = ((screenMin ?: 0) / 360f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Add New Todo Item", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = todoInput,
                            onValueChange = { todoInput = it },
                            placeholder = { Text("What needs to be done?", color = FridayBluePalette.PlaceholderBlue) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = fieldColors
                        )
                        Button(
                            onClick = {
                                if (todoInput.isNotBlank()) {
                                    onAddTask(todoInput)
                                    todoInput = ""
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayBluePalette.RoyalBlue,
                                contentColor = FridayBluePalette.PureWhite
                            ),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Todo")
                        }
                    }
                }
            }
        }

        item {
            Text("Pending TODOs (${pendingTasks.size})", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }

        if (pendingTasks.isEmpty()) {
            item {
                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                        Text("No pending TODOs. You are all caught up.", color = FridayBluePalette.MutedBlue, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(pendingTasks, key = { it.id }) { t ->
                val shape = RoundedCornerShape(18.dp)
                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = shape,
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth().clip(shape)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onToggleTask(t) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(checked = false, onCheckedChange = { onToggleTask(t) }, colors = checkboxColors)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = t.title, color = FridayBluePalette.PureWhite, fontSize = 14.sp)
                        }
                        IconButton(onClick = { onDeleteTask(t.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Task", tint = FridayBluePalette.FrostBlue)
                        }
                    }
                }
            }
        }

        if (completedTasks.isNotEmpty()) {
            item {
                Text("Completed (${completedTasks.size})", color = FridayBluePalette.MutedBlue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            items(completedTasks, key = { "done_${it.id}" }) { t ->
                val shape = RoundedCornerShape(18.dp)
                Surface(
                    color = FridayBluePalette.BgElevated1,
                    shape = shape,
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeDim),
                    modifier = Modifier.fillMaxWidth().clip(shape)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onToggleTask(t) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(checked = true, onCheckedChange = { onToggleTask(t) }, colors = checkboxColors)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = t.title, color = FridayBluePalette.MutedBlue, fontSize = 14.sp, textDecoration = TextDecoration.LineThrough)
                        }
                        IconButton(onClick = { onDeleteTask(t.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Task", tint = FridayBluePalette.PlaceholderBlue)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Long-Term Goals & Milestones", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = goalInput,
                            onValueChange = { goalInput = it },
                            placeholder = { Text("e.g. Run 10k Marathon in November", color = FridayBluePalette.PlaceholderBlue) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = fieldColors
                        )
                        Button(
                            onClick = {
                                if (goalInput.isNotBlank()) {
                                    onAddGoal(goalInput)
                                    goalInput = ""
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayBluePalette.RoyalBlue,
                                contentColor = FridayBluePalette.PureWhite
                            ),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("Set Goal")
                        }
                    }
                    if (goals.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Saved Goals (${goals.size})", color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        goals.forEach { goal ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = goal.isDone,
                                    onCheckedChange = { onToggleGoal(goal) },
                                    colors = checkboxColors
                                )
                                Text(
                                    text = goal.title,
                                    color = if (goal.isDone) FridayBluePalette.MutedBlue else FridayBluePalette.PureWhite,
                                    fontSize = 13.sp,
                                    textDecoration = if (goal.isDone) TextDecoration.LineThrough else TextDecoration.None
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Alarm, contentDescription = null, tint = FridayBluePalette.IceBlue, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Synced Reminders (${reminders.size})", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = reminderTitle,
                            onValueChange = { reminderTitle = it },
                            placeholder = { Text("Reminder title (e.g. Take creatine)", color = FridayBluePalette.PlaceholderBlue) },
                            modifier = Modifier.weight(1.4f),
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = fieldColors
                        )
                        OutlinedTextField(
                            value = reminderTimeInput,
                            onValueChange = { reminderTimeInput = it },
                            label = { Text("Time (HH:mm)", color = FridayBluePalette.MutedBlue) },
                            modifier = Modifier.weight(0.6f),
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = fieldColors
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = reminderRepeatDaily,
                                onCheckedChange = { reminderRepeatDaily = it },
                                colors = checkboxColors
                            )
                            Text("Daily", color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                if (reminderTitle.isNotBlank()) {
                                    onAddReminder(
                                        reminderTitle,
                                        parseClockTimeToNextEpoch(reminderTimeInput),
                                        reminderRepeatDaily
                                    )
                                    reminderTitle = ""
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayBluePalette.RoyalBlue,
                                contentColor = FridayBluePalette.PureWhite
                            ),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("Schedule")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("In 15m" to 15L, "In 30m" to 30L, "In 1h" to 60L, "In 2h" to 120L).forEach { (label, mins) ->
                            OutlinedButton(
                                enabled = reminderTitle.isNotBlank(),
                                onClick = {
                                    if (reminderTitle.isNotBlank()) {
                                        onAddReminder(
                                            reminderTitle,
                                            System.currentTimeMillis() + mins * 60_000L,
                                            reminderRepeatDaily
                                        )
                                        reminderTitle = ""
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FridayBluePalette.IceBlue),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }

                    if (reminders.isEmpty()) {
                        Text("No active reminders synced yet.", color = FridayBluePalette.MutedBlue, fontSize = 13.sp)
                    } else {
                        val fmt = remember { SimpleDateFormat("HH:mm, dd MMM", Locale.getDefault()) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            reminders.forEach { r ->
                                val isEnabled = !r.isTriggered
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(FridayBluePalette.BgElevated1, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.message,
                                            color = if (isEnabled) FridayBluePalette.PureWhite else FridayBluePalette.MutedBlue,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${fmt.format(Date(r.timeMillis))} • ${if (r.isRecurring) "Repeats daily" else "One-time"}",
                                            color = FridayBluePalette.SkyBlue,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Switch(
                                            checked = isEnabled,
                                            onCheckedChange = { onToggleReminder(r) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = FridayBluePalette.PureWhite,
                                                checkedTrackColor = FridayBluePalette.RoyalBlue,
                                                uncheckedThumbColor = FridayBluePalette.IceBlue,
                                                uncheckedTrackColor = FridayBluePalette.BgElevated2
                                            )
                                        )
                                        IconButton(onClick = { onDeleteReminder(r.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Reminder", tint = FridayBluePalette.FrostBlue)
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
