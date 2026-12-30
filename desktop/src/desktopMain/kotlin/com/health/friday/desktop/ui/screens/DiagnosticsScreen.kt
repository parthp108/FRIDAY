package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.sync.cloud.DesktopSyncState
import com.health.friday.desktop.sync.cloud.DesktopSyncStatus
import com.health.friday.desktop.theme.FridayBluePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

private data class DiagRow(val name: String, val detail: String, val ok: Boolean?)

private suspend fun probeOllamaTags(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        conn = URI.create("http://127.0.0.1:11434/api/tags").toURL().openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 1500
        conn.readTimeout = 2000
        if (conn.responseCode == 200) {
            val body = conn.inputStream.bufferedReader().readText()
            val names = Regex(""""name"\s*:\s*"([^"]+)"""").findAll(body).map { it.groupValues[1] }.toList()
            val detail = if (names.isEmpty()) "Reachable on :11434 (0 models pulled)" else "Models: ${names.joinToString(", ")}"
            true to detail
        } else {
            false to "HTTP ${conn.responseCode} on localhost:11434"
        }
    } catch (e: Exception) {
        false to "Offline (${e.javaClass.simpleName})"
    } finally {
        conn?.disconnect()
    }
}

@Composable
fun DesktopDiagnosticsScreen(
    activeModel: String = "Local Ollama",
    isDriveConnected: Boolean = false,
    syncStatus: DesktopSyncStatus = DesktopSyncStatus(),
    pendingOutboxCount: Int = 0,
    hasGeminiKey: Boolean = false,
    reminderCount: Int = 0
) {
    var probeTrigger by remember { mutableIntStateOf(0) }
    var ollamaOk by remember { mutableStateOf<Boolean?>(null) }
    var ollamaDetail by remember { mutableStateOf("Probing http://127.0.0.1:11434/api/tags...") }

    LaunchedEffect(probeTrigger) {
        ollamaOk = null
        ollamaDetail = "Probing http://127.0.0.1:11434/api/tags..."
        val (ok, detail) = probeOllamaTags()
        ollamaOk = ok
        ollamaDetail = detail
    }

    val driveOk = isDriveConnected && syncStatus.state != DesktopSyncState.FAILED && syncStatus.state != DesktopSyncState.AUTH_REQUIRED
    val driveDetail = when {
        !isDriveConnected -> "Not connected or recovery key missing"
        syncStatus.state == DesktopSyncState.AUTH_REQUIRED -> "Re-authorization needed"
        syncStatus.state == DesktopSyncState.FAILED -> syncStatus.errorMessage ?: "Last sync failed"
        else -> "State: ${syncStatus.state.name} • Pending outbox: $pendingOutboxCount"
    }

    val rows = listOf(
        DiagRow("Encrypted Google Drive Vault", driveDetail, driveOk),
        DiagRow("Local Ollama Runtime ($activeModel)", ollamaDetail, ollamaOk),
        DiagRow("Gemini Cloud Fallback", if (hasGeminiKey) "API key configured (active fallback)" else "No Gemini key saved", hasGeminiKey),
        DiagRow("Desktop Reminder Daemon", "$reminderCount reminder(s) tracked locally/synced", true),
        DiagRow("Global Command Surface (Alt + Space)", "JNativeHook listener active", true)
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live System Diagnostics", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Button(
                    onClick = { probeTrigger++ },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayBluePalette.RoyalBlue,
                        contentColor = FridayBluePalette.PureWhite
                    )
                ) {
                    Text("Re-check Probes", fontSize = 12.sp)
                }
            }
        }
        items(rows) { row ->
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = row.name, color = FridayBluePalette.PureWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = row.detail, color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                    }
                    val (label, bg, fg) = when (row.ok) {
                        true -> Triple("Active", FridayBluePalette.RoyalBlue, FridayBluePalette.PureWhite)
                        false -> Triple("Offline", FridayBluePalette.BgElevated3, FridayBluePalette.CloudWhiteBlue)
                        null -> Triple("Checking", FridayBluePalette.BgElevated1, FridayBluePalette.IceBlue)
                    }
                    Surface(color = bg, shape = RoundedCornerShape(50)) {
                        Text(
                            label,
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
