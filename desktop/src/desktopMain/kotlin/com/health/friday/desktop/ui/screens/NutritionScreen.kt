package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.StatCard
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.HydrationLogDto
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@Composable
fun DesktopNutritionScreen(
    meals: List<FridayMealDto>,
    waterEntries: List<HydrationLogDto> = emptyList(),
    onAddWater: (Int) -> Unit = {},
    onDeleteMeal: (String) -> Unit = {},
    onDeleteWater: (String) -> Unit = {},
    onLogMeal: (String, Int, Float, Float, Float) -> Unit
) {
    var dayOffset by remember { mutableStateOf(0) }
    var showLogMealDialog by remember { mutableStateOf(false) }

    val zone = remember { ZoneId.systemDefault() }
    val selectedDate = remember(dayOffset) { LocalDate.now().plusDays(dayOffset.toLong()) }
    val dayStart = remember(selectedDate) { selectedDate.atStartOfDay(zone).toInstant().toEpochMilli() }
    val dayEnd = remember(selectedDate) { selectedDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }

    val dayMeals = remember(meals, dayStart, dayEnd) {
        meals.filter { it.timestamp in dayStart until dayEnd }.sortedByDescending { it.timestamp }
    }
    val dayWaterEntries = remember(waterEntries, dayStart, dayEnd) {
        waterEntries.filter { it.timestamp in dayStart until dayEnd }.sortedByDescending { it.timestamp }
    }

    val weekStart = remember { LocalDate.now().minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli() }
    val weekCaloriesAvg = remember(meals, weekStart) {
        val recent = meals.filter { it.timestamp >= weekStart }
        if (recent.isEmpty()) 0 else recent.sumOf { it.calories } / 7
    }

    val calories = dayMeals.sumOf { it.calories }
    val protein = dayMeals.sumOf { it.protein.toDouble() }.toFloat()
    val carbs = dayMeals.sumOf { it.carbs.toDouble() }.toFloat()
    val fat = dayMeals.sumOf { it.fat.toDouble() }.toFloat()
    val waterMl = dayWaterEntries.sumOf { it.amountMl }

    val calorieGoal = 2000
    val proteinGoal = 150f
    val carbsGoal = 250f
    val fatGoal = 65f

    val dayLabel = when (dayOffset) {
        0 -> "Today"
        -1 -> "Yesterday"
        else -> SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date(dayStart))
    }

    if (showLogMealDialog) {
        var mealName by remember { mutableStateOf("") }
        var calText by remember { mutableStateOf("") }
        var pText by remember { mutableStateOf("25") }
        var cText by remember { mutableStateOf("40") }
        var fText by remember { mutableStateOf("12") }

        AlertDialog(
            onDismissRequest = { showLogMealDialog = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("Log Meal", color = FridayBluePalette.PureWhite) },
            containerColor = FridayBluePalette.BgElevated2,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mealName,
                        onValueChange = { mealName = it },
                        label = { Text("Meal / Food Name", color = FridayBluePalette.MutedBlue) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FridayBluePalette.PureWhite,
                            unfocusedTextColor = FridayBluePalette.PureWhite,
                            focusedBorderColor = FridayBluePalette.SkyBlue,
                            unfocusedBorderColor = FridayBluePalette.EdgeSoft
                        )
                    )
                    OutlinedTextField(
                        value = calText,
                        onValueChange = { calText = it },
                        label = { Text("Calories (kcal)", color = FridayBluePalette.MutedBlue) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FridayBluePalette.PureWhite,
                            unfocusedTextColor = FridayBluePalette.PureWhite,
                            focusedBorderColor = FridayBluePalette.SkyBlue,
                            unfocusedBorderColor = FridayBluePalette.EdgeSoft
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = pText,
                            onValueChange = { pText = it },
                            label = { Text("Protein (g)") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = FridayBluePalette.PureWhite, unfocusedTextColor = FridayBluePalette.PureWhite)
                        )
                        OutlinedTextField(
                            value = cText,
                            onValueChange = { cText = it },
                            label = { Text("Carbs (g)") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = FridayBluePalette.PureWhite, unfocusedTextColor = FridayBluePalette.PureWhite)
                        )
                        OutlinedTextField(
                            value = fText,
                            onValueChange = { fText = it },
                            label = { Text("Fat (g)") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = FridayBluePalette.PureWhite, unfocusedTextColor = FridayBluePalette.PureWhite)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cal = calText.toIntOrNull() ?: 0
                        if (mealName.isNotBlank() && cal > 0) {
                            onLogMeal(mealName, cal, pText.toFloatOrNull() ?: 0f, cText.toFloatOrNull() ?: 0f, fText.toFloatOrNull() ?: 0f)
                            showLogMealDialog = false
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    )
                ) {
                    Text("Save Meal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogMealDialog = false }) {
                    Text("Cancel", color = FridayBluePalette.MutedBlue)
                }
            }
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { dayOffset -= 1 }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Prev Day", tint = FridayBluePalette.PureWhite)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = dayLabel, color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(text = "7-day daily avg: $weekCaloriesAvg kcal", color = FridayBluePalette.MutedBlue, fontSize = 11.sp)
                    }
                    IconButton(onClick = { if (dayOffset < 0) dayOffset += 1 }) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Next Day",
                            tint = if (dayOffset < 0) FridayBluePalette.PureWhite else FridayBluePalette.PlaceholderBlue
                        )
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Energy Consumed", if (calories > 0) "$calories kcal" else "0 kcal", "Goal: $calorieGoal kcal", FridayBluePalette.SkyBlue, (calories.toFloat() / calorieGoal).coerceIn(0f, 1f), Modifier.weight(1.4f))
                StatCard("Protein", "${protein.toInt()}g", "Goal: ${proteinGoal.toInt()}g", FridayBluePalette.IceBlue, (protein / proteinGoal).coerceIn(0f, 1f), Modifier.weight(1f))
                StatCard("Carbs", "${carbs.toInt()}g", "Goal: ${carbsGoal.toInt()}g", FridayBluePalette.FrostBlue, (carbs / carbsGoal).coerceIn(0f, 1f), Modifier.weight(1f))
                StatCard("Fat", "${fat.toInt()}g", "Goal: ${fatGoal.toInt()}g", FridayBluePalette.AzureBlue, (fat / fatGoal).coerceIn(0f, 1f), Modifier.weight(1f))
                StatCard("Water", "$waterMl ml", "Goal: 2500 ml", FridayBluePalette.CloudWhiteBlue, (waterMl / 2500f).coerceIn(0f, 1f), Modifier.weight(1f))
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WaterDrop, contentDescription = null, tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hydration Log ($waterMl ml on $dayLabel)", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAddWater(250) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FridayBluePalette.RoyalBlue,
                                    contentColor = FridayBluePalette.PureWhite
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("+250 ml", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onAddWater(500) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FridayBluePalette.IceBlue),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("+500 ml", fontSize = 12.sp)
                            }
                        }
                    }

                    if (dayWaterEntries.isNotEmpty()) {
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            dayWaterEntries.take(6).forEach { entry ->
                                Surface(
                                    color = FridayBluePalette.BgElevated1,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, FridayBluePalette.EdgeDim)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${entry.amountMl}ml (${fmt.format(Date(entry.timestamp))})", color = FridayBluePalette.CloudWhiteBlue, fontSize = 11.sp)
                                        IconButton(onClick = { onDeleteWater(entry.id) }, modifier = Modifier.size(22.dp)) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete water", tint = FridayBluePalette.FrostBlue, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Meals Logged (${dayMeals.size})", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Button(
                    onClick = { showLogMealDialog = true },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Meal")
                }
            }
        }

        if (dayMeals.isEmpty()) {
            item {
                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No meals logged for $dayLabel. Click '+ Log Meal' to add.", color = FridayBluePalette.MutedBlue, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(dayMeals, key = { it.id }) { meal ->
                val timeStr = remember(meal.timestamp) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.timestamp))
                }
                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Restaurant, contentDescription = null, tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = meal.name, color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    text = "$timeStr • P: ${meal.protein.toInt()}g • C: ${meal.carbs.toInt()}g • F: ${meal.fat.toInt()}g",
                                    color = FridayBluePalette.MutedBlue,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = "${meal.calories} kcal", color = FridayBluePalette.IceBlue, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            IconButton(onClick = { onDeleteMeal(meal.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Meal", tint = FridayBluePalette.FrostBlue)
                            }
                        }
                    }
                }
            }
        }
    }
}
