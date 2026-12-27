package yoglow.yogaassistant.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import yoglow.yogaassistant.data.local.SessionRecordEntity
import yoglow.yogaassistant.data.repository.SessionSummaryRecord
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionSummaryScreen(
    summary: SessionSummaryRecord?,
    localHistorySaved: Boolean,
    onDoneHome: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Session Summary") })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (summary == null) {
                Text("No active session summary available.", style = MaterialTheme.typography.bodyLarge)
            } else {
                Text("Practice Complete", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Duration: ${summary.durationSeconds / 60}m ${summary.durationSeconds % 60}s",
                    style = MaterialTheme.typography.titleMedium,
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Poses", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Completed: ${summary.completedPoses.ifEmpty { listOf("None") }.joinToString(", ")}",
                        )
                        if (summary.skippedPoses.isNotEmpty()) {
                            Text("Skipped: ${summary.skippedPoses.joinToString(", ")}")
                        }
                        if (summary.notableCues.isNotEmpty()) {
                            Text("Posture notes:", style = MaterialTheme.typography.titleSmall)
                            summary.notableCues.take(4).forEach { cue ->
                                Text("• $cue", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Measured Vitals (Presage SmartSpectra)", style = MaterialTheme.typography.titleMedium)
                        val b = summary.breathingSample
                        val p = summary.pulseSample
                        if (b != null) {
                            val ts = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(b.receivedAtEpochMs))
                            Text("Breathing rate: ${b.value.roundToInt()} ${b.unit} (confidence ${b.confidence ?: "--"}, $ts)")
                        } else {
                            Text("Breathing rate: Unavailable (${summary.vitalsUnavailableReason ?: "Not measured"})")
                        }
                        if (p != null) {
                            val ts = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(p.receivedAtEpochMs))
                            Text("Pulse rate: ${p.value.roundToInt()} ${p.unit} (confidence ${p.confidence ?: "--"}, $ts)")
                        } else {
                            Text("Pulse rate: Unavailable")
                        }
                    }
                }

                Text(
                    text = if (localHistorySaved) {
                        "Saved locally on this device (no video or camera frames stored)."
                    } else {
                        "Not saved because local session history consent is off."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = onDoneHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Return Home")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    sessions: List<SessionRecordEntity>,
    onDeleteSession: (Long) -> Unit,
    onDeleteAll: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmClearAll by remember { mutableStateOf(false) }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Delete all local data?") },
            text = { Text("This deletes all saved local sessions and profile preferences from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onDeleteAll()
                    },
                ) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Local Session History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (sessions.isNotEmpty()) {
                        TextButton(onClick = { confirmClearAll = true }) {
                            Text("Clear all")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sessions.isEmpty()) {
                Text(
                    text = "No local sessions saved. Enable Local Session History in Settings if you want summaries stored on-device.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                sessions.forEach { item ->
                    val dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(item.endedAtEpochMs))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(dateStr, style = MaterialTheme.typography.titleSmall)
                                Text("Duration: ${item.durationSeconds / 60}m ${item.durationSeconds % 60}s")
                                val completed = item.completedPosesCsv.split("|").filter { it.isNotBlank() }
                                Text("Completed: ${completed.ifEmpty { listOf("None") }.joinToString(", ")}")
                                if (item.breathingRateValue != null) {
                                    Text(
                                        "Presage breathing: ${item.breathingRateValue.roundToInt()} breaths/min (conf ${item.breathingConfidence ?: "--"})",
                                    )
                                } else {
                                    Text(
                                        "Breathing: ${item.vitalsUnavailableReason ?: "Unavailable"}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (item.pulseRateValue != null) {
                                    Text("Presage pulse: ${item.pulseRateValue.roundToInt()} bpm (conf ${item.pulseConfidence ?: "--"})")
                                }
                            }
                            IconButton(onClick = { onDeleteSession(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete session")
                            }
                        }
                    }
                }
            }
        }
    }
}
