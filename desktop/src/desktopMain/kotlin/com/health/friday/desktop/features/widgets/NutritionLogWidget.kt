package com.health.friday.desktop.features.widgets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.repository.todayMeals
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.desktop.ui.components.WidgetContainer
import com.health.friday.shared.models.DailySignalDto
import com.health.friday.shared.models.FridayMealDto
import com.health.friday.shared.models.HydrationLogDto
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun NutritionLogWidget(
    meals: List<FridayMealDto>,
    signals: DailySignalDto,
    waterEntries: List<HydrationLogDto> = emptyList(),
    onAddWater: (Int) -> Unit = {},
    config: WidgetConfig? = null,
    modifier: Modifier = Modifier
) {
    val todayMeals = meals.todayMeals()
    val totalCalories = todayMeals.sumOf { it.calories }
    val protein = todayMeals.sumOf { it.protein.toDouble() }.toInt()
    val zone = ZoneId.systemDefault()
    val dayStart = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val waterMl = waterEntries.filter { it.timestamp in dayStart until dayEnd }.sumOf { it.amountMl }
        .takeIf { it > 0 } ?: signals.waterIntakeMl ?: 0

    WidgetContainer(title = "Nutrition & Hydration", config = config, widgetType = WidgetType.NUTRITION_LOG, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("$totalCalories kcal", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Protein: ${protein}g • ${todayMeals.size} meal(s) today", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Water: $waterMl ml", color = FridayBluePalette.IceBlue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Button(
                    onClick = { onAddWater(250) },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    ),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("+250 ml", fontSize = 11.sp)
                }
            }
        }
    }
}
