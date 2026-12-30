package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.repository.HealthArchiveRecordSummary
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.StatCard
import com.health.friday.shared.models.DailySignalDto
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@Composable
fun DesktopHealthScreen(
    signals: DailySignalDto,
    healthArchiveRecords: List<HealthArchiveRecordSummary> = emptyList()
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    val tabs = listOf("Overview", "Activity", "Heart", "Sleep", "Vitals", "Body")
    var selectedArchiveFilter by remember { mutableStateOf("All") }
    val archiveFilters = listOf("All", "Steps", "Sleep", "Heart", "Exercise", "Nutrition")

    val filteredArchiveRecords = remember(healthArchiveRecords, selectedArchiveFilter) {
        if (selectedArchiveFilter == "All") healthArchiveRecords
        else healthArchiveRecords.filter { rec ->
            val t = rec.recordType.lowercase()
            when (selectedArchiveFilter) {
                "Steps" -> t.contains("step") || t.contains("distance")
                "Sleep" -> t.contains("sleep")
                "Heart" -> t.contains("heart") || t.contains("hrv") || t.contains("oxygen")
                "Exercise" -> t.contains("exercise") || t.contains("calorie")
                "Nutrition" -> t.contains("nutrition") || t.contains("hydration")
                else -> true
            }
        }
    }

    val archiveCounts = remember(filteredArchiveRecords) {
        filteredArchiveRecords.groupingBy { it.recordType }.eachCount().toList().sortedBy { it.first }
    }
    val dailyTrendCounts = remember(filteredArchiveRecords) {
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.getDefault())
        filteredArchiveRecords
            .groupBy { rec ->
                val ts = rec.startTimeMs ?: rec.endTimeMs ?: rec.lastModifiedTimeMs
                Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .take(7)
            .map { (date, recs) -> date.format(fmt) to recs.size }
    }
    val maxDayCount = remember(dailyTrendCounts) { (dailyTrendCounts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1) }
    val recentArchiveRecords = remember(filteredArchiveRecords) {
        filteredArchiveRecords.sortedByDescending { it.startTimeMs ?: it.endTimeMs ?: it.lastModifiedTimeMs }.take(10)
    }
    val archiveDateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    val water = signals.waterIntakeMl
    val activeMins = signals.activeMinutes
    val sleepScore = signals.sleepScore
    val sleepMins = signals.sleepDurationMinutes

    val stepsText = if (signals.stepCount > 0) "${signals.stepCount}" else "—"
    val stepsProgress = if (signals.stepCount > 0) (signals.stepCount / 10000f).coerceIn(0f, 1f) else 0f

    val distKm = if (signals.stepCount > 0) (signals.stepCount * 0.00075f) else 0f
    val distText = if (distKm > 0f) "${(distKm * 100).toInt() / 100f} km" else "—"

    val hrText = if (signals.heartRateBpm > 0) "${signals.heartRateBpm} bpm" else "—"
    val restingHrText = if (signals.restingHeartRate > 0) "${signals.restingHeartRate} bpm" else "—"

    val sleepText = when {
        sleepMins > 0 -> "${sleepMins / 60}h ${sleepMins % 60}m"
        sleepScore != null -> "$sleepScore%"
        else -> "—"
    }

    val activeCalText = if (signals.activeEnergyBurned > 0) "${signals.activeEnergyBurned} kcal" else "—"
    val spO2Text = if (signals.bloodOxygenPercentage > 0f) "${(signals.bloodOxygenPercentage * 10).toInt() / 10f}%" else "—"
    val hrvText = if (signals.hrv > 0f) "${(signals.hrv * 10).toInt() / 10f} ms" else "—"
    val stressText = if (signals.stressScore > 0f) "${signals.stressScore.toInt()} / 100" else "—"
    val recoveryText = if (signals.recoveryScore > 0f) "${signals.recoveryScore.toInt()}%" else "—"

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tabs) { index, tabName ->
                val isSelected = selectedTabIndex == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isSelected) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated2)
                        .clickable { selectedTabIndex = index }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tabName,
                        color = if (isSelected) FridayBluePalette.PureWhite else FridayBluePalette.MutedBlue,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (selectedTabIndex) {
                0 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Steps", stepsText, "Goal: 10,000 steps", FridayBluePalette.SkyBlue, stepsProgress, Modifier.weight(1f))
                            StatCard("Distance", distText, "Estimated from stride", FridayBluePalette.IceBlue, (distKm / 8f).coerceIn(0f, 1f), Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Heart Rate", hrText, "Latest bpm from phone", FridayBluePalette.FrostBlue, if (signals.heartRateBpm > 0) (signals.heartRateBpm / 200f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                            StatCard("Resting HR", restingHrText, "Resting average", FridayBluePalette.CloudWhiteBlue, if (signals.restingHeartRate > 0) (signals.restingHeartRate / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Total Sleep", sleepText, "Sleep duration & score", FridayBluePalette.AzureBlue, if (sleepMins > 0) (sleepMins / 480f).coerceIn(0f, 1f) else ((sleepScore ?: 0) / 100f).coerceIn(0f, 1f), Modifier.weight(1f))
                            StatCard("Active Workout", activeMins?.let { "$it mins" } ?: "—", "Exercise duration", FridayBluePalette.SkyBlue, ((activeMins ?: 0) / 60f).coerceIn(0f, 1f), Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Hydration", water?.let { "$it ml" } ?: "0 ml", "Goal: 2,500 ml", FridayBluePalette.IceBlue, ((water ?: 0) / 2500f).coerceIn(0f, 1f), Modifier.weight(1f))
                            StatCard("Active Calories", activeCalText, "Burned today", FridayBluePalette.FrostBlue, if (signals.activeEnergyBurned > 0) (signals.activeEnergyBurned / 800f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                        }
                    }
                }

                1 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Steps", stepsText, "Goal: 10,000", FridayBluePalette.SkyBlue, stepsProgress, Modifier.weight(1f))
                            StatCard("Distance", distText, "Today", FridayBluePalette.IceBlue, (distKm / 8f).coerceIn(0f, 1f), Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Active Calories", activeCalText, "Burned today", FridayBluePalette.FrostBlue, if (signals.activeEnergyBurned > 0) (signals.activeEnergyBurned / 800f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                            StatCard("Recovery Score", recoveryText, "Readiness", FridayBluePalette.AzureBlue, if (signals.recoveryScore > 0f) (signals.recoveryScore / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Active Time", activeMins?.let { "$it mins" } ?: "—", "Exercise duration", FridayBluePalette.SkyBlue, ((activeMins ?: 0) / 60f).coerceIn(0f, 1f), Modifier.weight(1f))
                            StatCard("Floors Climbed", "—", "Climbed today", FridayBluePalette.IceBlue, 0f, Modifier.weight(1f))
                        }
                    }
                }

                2 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Heart Rate", hrText, "Latest bpm", FridayBluePalette.SkyBlue, if (signals.heartRateBpm > 0) (signals.heartRateBpm / 200f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                            StatCard("Resting HR", restingHrText, "Resting average", FridayBluePalette.IceBlue, if (signals.restingHeartRate > 0) (signals.restingHeartRate / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Stress Index", stressText, "HRV stress metric", FridayBluePalette.FrostBlue, if (signals.stressScore > 0f) (signals.stressScore / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                            StatCard("Recovery Score", recoveryText, "Autonomic readiness", FridayBluePalette.AzureBlue, if (signals.recoveryScore > 0f) (signals.recoveryScore / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        StatCard("Heart Rate Variability (HRV)", hrvText, "RMSSD recovery metric", FridayBluePalette.SkyBlue, if (signals.hrv > 0f) (signals.hrv / 100f).coerceIn(0f, 1f) else 0f, Modifier.fillMaxWidth())
                    }
                }

                3 -> {
                    item {
                        StatCard("Total Sleep", sleepText, "Duration & recovery score", FridayBluePalette.SkyBlue, if (sleepMins > 0) (sleepMins / 480f).coerceIn(0f, 1f) else ((sleepScore ?: 0) / 100f).coerceIn(0f, 1f), Modifier.fillMaxWidth())
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Sleep Score", sleepScore?.let { "$it%" } ?: "—", "Overall sleep quality", FridayBluePalette.IceBlue, ((sleepScore ?: 0) / 100f).coerceIn(0f, 1f), Modifier.weight(1f))
                            StatCard("Daytime Naps", "0 naps", "Daytime naps", FridayBluePalette.FrostBlue, 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Sleep HR", restingHrText, "Average sleep HR", FridayBluePalette.AzureBlue, 0f, Modifier.weight(1f))
                            StatCard("Sleep HRV", hrvText, "Sleep RMSSD", FridayBluePalette.CloudWhiteBlue, 0f, Modifier.weight(1f))
                        }
                    }
                }

                4 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("SpO2 Blood Oxygen", spO2Text, "Blood oxygen %", FridayBluePalette.SkyBlue, if (signals.bloodOxygenPercentage > 0f) (signals.bloodOxygenPercentage / 100f).coerceIn(0f, 1f) else 0f, Modifier.weight(1f))
                            StatCard("Breathing Rate", "—", "Breaths per min", FridayBluePalette.IceBlue, 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Blood Pressure", "—", "systolic/diastolic mmHg", FridayBluePalette.FrostBlue, 0f, Modifier.weight(1f))
                            StatCard("Blood Glucose", "—", "mmol/L", FridayBluePalette.AzureBlue, 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        StatCard("Body Temperature", "36.2 °C", "Normal range", FridayBluePalette.CloudWhiteBlue, 0.36f, Modifier.fillMaxWidth())
                    }
                }

                else -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard("Body Weight & Fat", "—", "Weight & Fat %", FridayBluePalette.SkyBlue, 0f, Modifier.weight(1f))
                            StatCard("VO2 Max", "—", "mL/kg/min", FridayBluePalette.IceBlue, 0f, Modifier.weight(1f))
                        }
                    }
                    item {
                        StatCard("Stress Index", stressText, "HRV stress level", FridayBluePalette.FrostBlue, if (signals.stressScore > 0f) (signals.stressScore / 100f).coerceIn(0f, 1f) else 0f, Modifier.fillMaxWidth())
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
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Health Connect & Encrypted Sync", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "Health Connect records and daily metrics are synced automatically through your encrypted Google Drive vault.",
                            color = FridayBluePalette.CloudWhiteBlue, fontSize = 13.sp
                        )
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
                        Text("Multi-Day Health Trends & Archive", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${filteredArchiveRecords.size} of ${healthArchiveRecords.size} records across ${archiveCounts.size} record types",
                            color = FridayBluePalette.MutedBlue, fontSize = 12.sp
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(archiveFilters) { _, label ->
                                val active = selectedArchiveFilter == label
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) FridayBluePalette.RoyalBlue else FridayBluePalette.BgElevated1)
                                        .clickable { selectedArchiveFilter = label }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) FridayBluePalette.PureWhite else FridayBluePalette.MutedBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (filteredArchiveRecords.isEmpty()) {
                            Text("No matching Health Connect archive records synced yet.", color = FridayBluePalette.MutedBlue, fontSize = 13.sp)
                        } else {
                            if (dailyTrendCounts.isNotEmpty()) {
                                Text("7-Day Synced Activity Volume", color = FridayBluePalette.IceBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                dailyTrendCounts.forEach { (dayLabel, count) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(dayLabel, color = FridayBluePalette.CloudWhiteBlue, fontSize = 11.sp, modifier = Modifier.width(88.dp))
                                        LinearProgressIndicator(
                                            progress = { (count.toFloat() / maxDayCount.toFloat()).coerceIn(0.05f, 1f) },
                                            color = FridayBluePalette.SkyBlue,
                                            trackColor = FridayBluePalette.BgElevated1,
                                            modifier = Modifier.weight(1f).height(7.dp).clip(CircleShape)
                                        )
                                        Text("$count rec", color = FridayBluePalette.MutedBlue, fontSize = 11.sp)
                                    }
                                }
                                HorizontalDivider(color = FridayBluePalette.EdgeDim)
                            }

                            archiveCounts.forEach { (recordType, count) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(recordType, color = FridayBluePalette.CloudWhiteBlue, fontSize = 12.sp)
                                    Text(count.toString(), color = FridayBluePalette.SkyBlue, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                            HorizontalDivider(color = FridayBluePalette.EdgeDim)
                            Text("Recently updated records", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            recentArchiveRecords.forEach { record ->
                                val timestamp = record.startTimeMs ?: record.endTimeMs ?: record.lastModifiedTimeMs
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(record.recordType, color = FridayBluePalette.SnowWhite, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${archiveDateFormat.format(Date(timestamp))}  •  ${record.dataOriginPackage}",
                                        color = FridayBluePalette.MutedBlue, fontSize = 11.sp
                                    )
                                }
                            }
                            Text("Raw record payloads are kept encrypted.", color = FridayBluePalette.PlaceholderBlue, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
