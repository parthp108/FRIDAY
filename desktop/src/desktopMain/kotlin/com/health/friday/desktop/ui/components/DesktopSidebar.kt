package com.health.friday.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette

enum class DesktopNavTab(val title: String, val icon: ImageVector) {
    HOME("Home Dashboard", Icons.Default.Home),
    LOOM("Loom Day Builder", Icons.Default.Timeline),
    HEALTH("Health & Vitals", Icons.Default.Favorite),
    NUTRITION("Nutrition & Meals", Icons.Default.Restaurant),
    TASKS("Tasks & Checklist", Icons.Default.CheckCircle),
    JOURNAL("Journal & Reflection", Icons.Default.MenuBook),
    ASSISTANT("AI Assistant", Icons.Default.SmartToy),
    DIAGNOSTICS("Diagnostics", Icons.Default.Biotech),
    SETTINGS("Settings & Persona", Icons.Default.Settings)
}

@Composable
fun DesktopSidebar(
    selectedTab: DesktopNavTab,
    onTabSelected: (DesktopNavTab) -> Unit
) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .fillMaxHeight()
            .background(FridayBluePalette.BgElevated1)
            .border(1.dp, FridayBluePalette.EdgeDim)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            // Header Logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 24.dp, start = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(FridayBluePalette.SkyBlue, FridayBluePalette.RoyalBlue)
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = "FRIDAY",
                        tint = FridayBluePalette.PureWhite,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "FRIDAY",
                        color = FridayBluePalette.PureWhite,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Personal OS",
                        color = FridayBluePalette.IceBlue,
                        fontSize = 11.sp
                    )
                }
            }

            // Nav Tabs
            DesktopNavTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val pillShape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(pillShape)
                        .background(
                            color = if (isSelected) FridayBluePalette.RoyalBlue else Color.Transparent,
                            shape = pillShape
                        )
                        .clickable { onTabSelected(tab) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = if (isSelected) FridayBluePalette.PureWhite else FridayBluePalette.MutedBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = tab.title,
                        color = if (isSelected) FridayBluePalette.PureWhite else FridayBluePalette.CloudWhiteBlue,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
