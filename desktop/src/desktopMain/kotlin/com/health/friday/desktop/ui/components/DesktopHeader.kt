package com.health.friday.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.sync.cloud.DesktopSyncState
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.desktop.theme.FridayBluePalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun relativeTime(ms: Long): String {
    if (ms <= 0L) return "Never"
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        else -> "${diff / 3_600_000}h ago"
    }
}

@Composable
fun DesktopSyncStatusChip(
    status: DesktopSyncStatus,
    onClick: () -> Unit = {}
) {
    val (icon, label, tint) = when (status.state) {
        DesktopSyncState.SUCCESS -> Triple("✓", "Synced ${relativeTime(status.lastSyncMs)}", FridayBluePalette.IceBlue)
        DesktopSyncState.SYNCING -> Triple("↑", "Syncing...", FridayBluePalette.SkyBlue)
        DesktopSyncState.AUTH_REQUIRED -> Triple("!", "Reconnect Drive", FridayBluePalette.FrostBlue)
        DesktopSyncState.FAILED -> Triple("!", "Sync retry needed", FridayBluePalette.CloudWhiteBlue)
        DesktopSyncState.IDLE -> if (status.lastSyncMs > 0) Triple("✓", "Synced ${relativeTime(status.lastSyncMs)}", FridayBluePalette.IceBlue) else return
    }

    Surface(
        color = FridayBluePalette.BgElevated2,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
        modifier = Modifier.clickable(enabled = status.state == DesktopSyncState.AUTH_REQUIRED || status.state == DesktopSyncState.FAILED, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(icon, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun DesktopHeader(
    selectedTabTitle: String,
    personaStyle: String,
    activeModel: String,
    syncStatus: DesktopSyncStatus = DesktopSyncStatus(),
    isHudOverlayMode: Boolean = false,
    isOverlayVisible: Boolean = false,
    onAddWater: (Int) -> Unit,
    onOpenAssistant: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onToggleFloatingOrb: () -> Unit = {},
    onToggleHudMode: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedTabTitle,
                    color = FridayBluePalette.PureWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date()) + " • $personaStyle • $activeModel",
                    color = FridayBluePalette.MutedBlue,
                    fontSize = 12.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DesktopSyncStatusChip(syncStatus, onClick = onOpenSettings)

                Button(
                    onClick = onOpenAssistant,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Assistant", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = { onAddWater(250) },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.BgElevated2,
                        contentColor = FridayBluePalette.IceBlue
                    ),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("+250ml", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onToggleFloatingOrb,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (isOverlayVisible) FridayBluePalette.SkyBlue else FridayBluePalette.EdgeSoft
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isOverlayVisible) FridayBluePalette.BgElevated3 else FridayBluePalette.BgElevated1,
                        contentColor = if (isOverlayVisible) FridayBluePalette.PureWhite else FridayBluePalette.IceBlue
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.BlurOn, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (isOverlayVisible) "Orb On" else "Orb", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onToggleHudMode,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (isHudOverlayMode) FridayBluePalette.SkyBlue else FridayBluePalette.EdgeSoft
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isHudOverlayMode) FridayBluePalette.BgElevated3 else FridayBluePalette.BgElevated1,
                        contentColor = if (isHudOverlayMode) FridayBluePalette.PureWhite else FridayBluePalette.IceBlue
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (isHudOverlayMode) "Pinned" else "Pin Top", fontSize = 12.sp)
                }
            }
        }

        HorizontalDivider(color = FridayBluePalette.EdgeDim, modifier = Modifier.padding(bottom = 16.dp))
    }
}
