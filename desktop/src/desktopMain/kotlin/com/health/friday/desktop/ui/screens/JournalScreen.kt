package com.health.friday.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.desktop.theme.FridayBluePalette
import com.health.friday.shared.models.JournalEntryDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopJournalScreen(
    entries: List<JournalEntryDto> = emptyList(),
    onAddJournalEntry: (String) -> Unit = {},
    onAddJournalEntryWithFeedback: (String) -> Unit = {},
    onRequestFeedback: (JournalEntryDto) -> Unit = {},
    onEditEntry: (JournalEntryDto, String) -> Unit = { _, _ -> },
    onDeleteEntry: (String) -> Unit = {}
) {
    var entryText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val allEntries = remember(entries, searchQuery) {
        val sorted = entries.sortedByDescending { it.timestamp }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) sorted
        else sorted.filter { e ->
            e.content.lowercase().contains(q) ||
                (e.feedback?.lowercase()?.contains(q) == true)
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Surface(
                color = FridayBluePalette.BgElevated2,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Daily Mind Reflection & Journaling", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text("Journal entries and AI reflections sync through encrypted Google Drive.", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = entryText,
                        onValueChange = { entryText = it },
                        placeholder = { Text("What's on your mind today? (Press Enter to save entry, Shift+Enter for newline)", color = FridayBluePalette.PlaceholderBlue) },
                        minLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Enter) {
                                    if (keyEvent.isShiftPressed) {
                                        false
                                    } else {
                                        if (entryText.isNotBlank()) {
                                            onAddJournalEntry(entryText.trim())
                                            entryText = ""
                                        }
                                        true
                                    }
                                } else {
                                    false
                                }
                            },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FridayBluePalette.PureWhite,
                            unfocusedTextColor = FridayBluePalette.PureWhite,
                            focusedBorderColor = FridayBluePalette.SkyBlue,
                            unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                            focusedContainerColor = FridayBluePalette.BgElevated1,
                            unfocusedContainerColor = FridayBluePalette.BgElevated1
                        )
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (entryText.isNotBlank()) {
                                    onAddJournalEntry(entryText.trim())
                                    entryText = ""
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayBluePalette.RoyalBlue,
                                contentColor = FridayBluePalette.PureWhite
                            ),
                            enabled = entryText.isNotBlank()
                        ) {
                            Text("Save Entry")
                        }

                        Button(
                            onClick = {
                                if (entryText.isNotBlank()) {
                                    onAddJournalEntryWithFeedback(entryText.trim())
                                    entryText = ""
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FridayBluePalette.BgElevated3,
                                contentColor = FridayBluePalette.PureWhite
                            ),
                            enabled = entryText.isNotBlank()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save with AI Feedback")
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
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = FridayBluePalette.SkyBlue, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Journal & Reflection Feed", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("${entries.size} entr${if (entries.size == 1) "y" else "ies"} synced", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                        }
                    }
                    if (entries.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search reflections & AI feedback...", color = FridayBluePalette.PlaceholderBlue) },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = FridayBluePalette.PureWhite,
                                unfocusedTextColor = FridayBluePalette.PureWhite,
                                focusedBorderColor = FridayBluePalette.SkyBlue,
                                unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                                focusedContainerColor = FridayBluePalette.BgElevated1,
                                unfocusedContainerColor = FridayBluePalette.BgElevated1
                            )
                        )
                    }
                }
            }
        }

        item {
            Text("Past Reflections (${allEntries.size})", color = FridayBluePalette.PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }

        if (allEntries.isEmpty()) {
            item {
                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (entries.isEmpty()) {
                                "No journal entries logged yet. Type a reflection above to save."
                            } else {
                                "No journal entries match \"$searchQuery\"."
                            },
                            color = FridayBluePalette.MutedBlue,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else {
            items(allEntries, key = { it.id }) { entry ->
                var isEditing by remember(entry.id) { mutableStateOf(false) }
                var draftText by remember(entry.id, entry.content) { mutableStateOf(entry.content) }

                Surface(
                    color = FridayBluePalette.BgElevated2,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, FridayBluePalette.EdgeSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateFormat.format(Date(entry.timestamp)),
                                color = FridayBluePalette.IceBlue,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (entry.feedback.isNullOrBlank()) {
                                    TextButton(onClick = { onRequestFeedback(entry) }) {
                                        Text("AI Feedback", color = FridayBluePalette.SkyBlue, fontSize = 12.sp)
                                    }
                                }
                                if (!isEditing) {
                                    TextButton(onClick = {
                                        draftText = entry.content
                                        isEditing = true
                                    }) {
                                        Text("Edit", color = FridayBluePalette.MutedBlue, fontSize = 12.sp)
                                    }
                                }
                                TextButton(onClick = { onDeleteEntry(entry.id) }) {
                                    Text("Delete", color = FridayBluePalette.FrostBlue, fontSize = 12.sp)
                                }
                            }
                        }

                        if (isEditing) {
                            OutlinedTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                minLines = 3,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = FridayBluePalette.PureWhite,
                                    unfocusedTextColor = FridayBluePalette.PureWhite,
                                    focusedBorderColor = FridayBluePalette.SkyBlue,
                                    unfocusedBorderColor = FridayBluePalette.EdgeSoft,
                                    focusedContainerColor = FridayBluePalette.BgElevated1,
                                    unfocusedContainerColor = FridayBluePalette.BgElevated1
                                )
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (draftText.isNotBlank()) {
                                            onEditEntry(entry, draftText.trim())
                                        }
                                        isEditing = false
                                    },
                                    enabled = draftText.isNotBlank(),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FridayBluePalette.RoyalBlue,
                                        contentColor = FridayBluePalette.PureWhite
                                    )
                                ) {
                                    Text("Save")
                                }
                                TextButton(onClick = { isEditing = false }) {
                                    Text("Cancel", color = FridayBluePalette.MutedBlue)
                                }
                            }
                        } else {
                            Text(text = entry.content, color = FridayBluePalette.PureWhite, fontSize = 14.sp)
                        }

                        if (!entry.feedback.isNullOrBlank()) {
                            Surface(
                                color = FridayBluePalette.BgElevated1,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, FridayBluePalette.EdgeDim),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("FRIDAY", color = FridayBluePalette.SkyBlue, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                    Text(entry.feedback!!, color = FridayBluePalette.CloudWhiteBlue, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
