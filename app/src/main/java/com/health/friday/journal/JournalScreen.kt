
package com.health.friday.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.data.local.JournalEntry
import com.health.friday.ui.components.ScreenHeader
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.theme.FridayBackground
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun JournalScreen(
    repository: JournalRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSendWithFeedback: (suspend (String) -> Unit)? = null,
    onEditEntry: (suspend (JournalEntry, String) -> Unit)? = null,
    onRequestFeedbackForEntry: (suspend (JournalEntry) -> Unit)? = null
) {

    val scope = rememberCoroutineScope()

    val entriesFlow = remember(repository) {
        repository.getEntries()
    }

    val entries by entriesFlow.collectAsState(initial = emptyList())

    var text by remember {
        mutableStateOf("")
    }

    var searchQuery by remember {
        mutableStateOf("")
    }

    var feedbackBusy by remember {
        mutableStateOf(false)
    }

    var activeFeedbackEntryId by remember {
        mutableStateOf<Long?>(null)
    }

    var feedbackError by remember {
        mutableStateOf<String?>(null)
    }

    val dateFormat = remember {
        SimpleDateFormat(
            "dd MMM yyyy, HH:mm",
            Locale.getDefault()
        )
    }

    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) entries
        else entries.filter { entry ->
            entry.text.lowercase().contains(q) ||
                (entry.feedback?.lowercase()?.contains(q) == true)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .fridayGlassBackdrop(),
        contentPadding = PaddingValues(
            start = 18.dp,
            top = 8.dp,
            end = 18.dp,
            bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onBack
                ) {
                    Text(
                        text = "‹ Back",
                        color = FridayCyan
                    )
                }
            }
        }

        item {
            ScreenHeader(
                title = "Journal",
                subtitle = "Encrypted sync enabled across your devices."
            )
        }

        item {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    feedbackError = null
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                placeholder = {
                    Text("What's on your mind?")
                },
                minLines = 5,
                enabled = !feedbackBusy,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FridayCyan,
                    unfocusedBorderColor = FridayBorder,
                    focusedContainerColor = FridayCard,
                    unfocusedContainerColor = FridayCard,
                    focusedTextColor = FridayText,
                    unfocusedTextColor = FridayText,
                    cursorColor = FridayCyan
                )
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Button(
                    onClick = {
                        val entryText = text
                        text = ""

                        scope.launch {
                            repository.saveEntry(entryText)
                        }
                    },
                    enabled =
                        text.isNotBlank() &&
                                !feedbackBusy,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FridayRoyalBlue,
                        contentColor = FridayPureWhite
                    )
                ) {
                    Text("Send")
                }

                OutlinedButton(
                    onClick = {

                        val entryText = text.trim()

                        scope.launch {

                            feedbackBusy = true
                            feedbackError = null

                            try {

                                onSendWithFeedback?.invoke(entryText)

                                text = ""

                            } catch (e: Exception) {

                                feedbackError =
                                    e.message
                                        ?: "Could not generate feedback."

                            } finally {

                                feedbackBusy = false
                            }
                        }
                    },
                    enabled =
                        onSendWithFeedback != null &&
                                text.isNotBlank() &&
                                !feedbackBusy,
                    shape = RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, FridayBorderBright),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = FridayCyan,
                        disabledContentColor = FridayMuted
                    )
                ) {
                    Text(
                        if (feedbackBusy) {
                            "Thinking..."
                        } else {
                            "Send with feedback"
                        }
                    )
                }
            }
        }

        if (feedbackError != null) {
            item {
                Text(
                    text = feedbackError!!,
                    color = FridayMuted,
                    fontSize = 12.sp
                )
            }
        }

        if (entries.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    placeholder = { Text("Search reflections & AI feedback...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FridayCyan,
                        unfocusedBorderColor = FridayBorder,
                        focusedContainerColor = FridayCard,
                        unfocusedContainerColor = FridayCard,
                        focusedTextColor = FridayText,
                        unfocusedTextColor = FridayText,
                        cursorColor = FridayCyan
                    )
                )
            }
        }

        if (entries.isEmpty()) {
            item {
                Text(
                    text = "No entries yet.",
                    color = FridayMuted,
                    fontSize = 14.sp
                )
            }
        } else if (filteredEntries.isEmpty()) {
            item {
                Text(
                    text = "No entries match \"$searchQuery\".",
                    color = FridayMuted,
                    fontSize = 14.sp
                )
            }
        }

        items(
            items = filteredEntries,
            key = { it.id }
        ) { entry ->

            JournalEntryCard(
                entry = entry,
                dateText = dateFormat.format(Date(entry.createdAt)),
                isGeneratingFeedback = activeFeedbackEntryId == entry.id,
                canRequestFeedback = onRequestFeedbackForEntry != null && entry.feedback == null,
                onRequestFeedback = {
                    scope.launch {
                        activeFeedbackEntryId = entry.id
                        feedbackError = null
                        try {
                            onRequestFeedbackForEntry?.invoke(entry)
                        } catch (e: Exception) {
                            feedbackError = e.message ?: "Could not generate feedback."
                        } finally {
                            activeFeedbackEntryId = null
                        }
                    }
                },
                onSaveEdit = if (onEditEntry != null) { newText ->
                    scope.launch {
                        onEditEntry.invoke(entry, newText)
                    }
                } else null,
                onDelete = {
                    scope.launch {
                        repository.deleteEntry(entry)
                    }
                }
            )
        }
    }
}

@Composable
private fun JournalEntryCard(
    entry: JournalEntry,
    dateText: String,
    isGeneratingFeedback: Boolean,
    canRequestFeedback: Boolean,
    onRequestFeedback: () -> Unit,
    onSaveEdit: ((String) -> Unit)?,
    onDelete: () -> Unit
) {
    var isEditing by remember(entry.id) { mutableStateOf(false) }
    var draftText by remember(entry.id, entry.text) { mutableStateOf(entry.text) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FridayBorder, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = FridayCard
        )
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    top = 8.dp,
                    end = 8.dp,
                    bottom = 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = dateText,
                    color = FridayMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )

                if (canRequestFeedback) {
                    TextButton(
                        onClick = onRequestFeedback,
                        enabled = !isGeneratingFeedback
                    ) {
                        Text(
                            text = if (isGeneratingFeedback) "Thinking..." else "AI Feedback",
                            color = FridayCyan,
                            fontSize = 12.sp
                        )
                    }
                }

                if (onSaveEdit != null && !isEditing) {
                    TextButton(
                        onClick = {
                            draftText = entry.text
                            isEditing = true
                        }
                    ) {
                        Text(
                            text = "Edit",
                            color = FridayMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                TextButton(
                    onClick = onDelete
                ) {
                    Text(
                        text = "✕",
                        color = FridayMuted
                    )
                }
            }

            if (isEditing) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    minLines = 3
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val trimmed = draftText.trim()
                            if (trimmed.isNotEmpty()) {
                                onSaveEdit?.invoke(trimmed)
                            }
                            isEditing = false
                        },
                        enabled = draftText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FridayRoyalBlue,
                            contentColor = FridayPureWhite
                        ),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Save")
                    }
                    TextButton(onClick = { isEditing = false }) {
                        Text("Cancel", color = FridayMuted)
                    }
                }
            } else {
                Text(
                    text = entry.text,
                    color = FridayText,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            if (entry.feedback != null) {

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = FridayCardLight
                    )
                ) {

                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {

                        Text(
                            text = "FRIDAY",
                            color = FridayCyan,
                            fontSize = 12.sp
                        )

                        Text(
                            text = entry.feedback,
                            color = FridayText,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

