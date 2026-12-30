package com.health.friday.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.sync.cloud.DriveSyncState
import com.health.friday.sync.cloud.DriveSyncStatus
import com.health.friday.sync.drive.DriveConnectionActivity
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayGreen
import com.health.friday.ui.theme.FridayRed
import com.health.friday.ui.theme.FridaySurfaceHighlight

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
fun DriveSyncStatusChip(status: DriveSyncStatus) {
    val context = LocalContext.current
    val (icon, label, tint) = when (status.state) {
        DriveSyncState.SUCCESS -> Triple("✓", relativeTime(status.lastSyncTimeMs), FridayGreen)
        DriveSyncState.SYNCING -> Triple("↑", "Syncing...", FridayBlue)
        DriveSyncState.AUTH_REQUIRED -> Triple("!", "Reconnect Drive", FridayCyan)
        DriveSyncState.FAILED -> Triple("✗", "Sync failed", FridayRed)
        DriveSyncState.IDLE -> if (status.lastSyncTimeMs > 0) Triple("✓", relativeTime(status.lastSyncTimeMs), FridayGreen) else return
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(FridaySurfaceHighlight.copy(alpha = 0.8f))
            .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(50))
            .clickable {
                context.startActivity(Intent(context, DriveConnectionActivity::class.java))
            }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(icon, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
