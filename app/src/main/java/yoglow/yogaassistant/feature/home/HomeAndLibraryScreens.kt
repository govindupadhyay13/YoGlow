package yoglow.yogaassistant.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import yoglow.yogaassistant.BuildConfig
import yoglow.yogaassistant.R
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.data.local.SessionRecordEntity
import yoglow.yogaassistant.domain.yoga.SessionFocusMode
import yoglow.yogaassistant.domain.yoga.YogaCatalog
import yoglow.yogaassistant.domain.yoga.YogaPose
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    profile: UserProfile,
    consent: ConsentState,
    latestSession: SessionRecordEntity?,
    onStartSession: (SessionFocusMode) -> Unit,
    onOpenRecoveryCheck: () -> Unit,
    onOpenPoseLibrary: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDebugSpike: () -> Unit,
) {
    val greeting = if (profile.displayName.isNotBlank()) {
        "Welcome back, ${profile.displayName}"
    } else {
        "Mindful Practice"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_yoglow_logo),
                            contentDescription = "YoGlow logo",
                            modifier = Modifier.size(32.dp),
                        )
                        Text("YoGlow")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, contentDescription = "Session history")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings and privacy")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Seated stillness & pranayama (chest visible for Presage breathing & pulse) plus standing/mat pose guidance.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Button(
                onClick = { onStartSession(SessionFocusMode.SEATED_BREATH_AND_STILLNESS) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("  Seated Stillness & Breathwork (Chest Visible)")
            }

            OutlinedButton(
                onClick = { onStartSession(SessionFocusMode.STANDING_AND_MAT_FLOW) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) {
                Icon(Icons.Default.SelfImprovement, contentDescription = null)
                Text("  Standing & Mat Flow (5 Full-Body Poses)")
            }

            OutlinedButton(
                onClick = onOpenRecoveryCheck,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(Icons.Default.FavoriteBorder, contentDescription = null)
                Text("  Quick Still Breathing & Pulse Check (Presage)")
            }

            OutlinedButton(
                onClick = onOpenPoseLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(Icons.Default.SelfImprovement, contentDescription = null)
                Text("  Browse All ${YogaCatalog.allPoses.size} Poses & Breath Practices")
            }

            if (!consent.cameraProcessingConsent) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Text(
                        text = "Camera processing consent is currently off. You can review all ${YogaCatalog.allPoses.size} pose cards anytime or enable camera consent when starting a guided session.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Last Session Summary", style = MaterialTheme.typography.titleMedium)
                    if (latestSession == null) {
                        Text(
                            text = if (consent.localHistoryConsent) {
                                "No completed local sessions yet."
                            } else {
                                "Local history storage is currently off (can be enabled in Settings)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        val dateText = DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM,
                            DateFormat.SHORT,
                        ).format(Date(latestSession.endedAtEpochMs))
                        Text("Recorded: $dateText • ${latestSession.durationSeconds / 60}m ${latestSession.durationSeconds % 60}s")
                        val completedCount = latestSession.completedPosesCsv.split("|").count { it.isNotBlank() }
                        Text("Poses completed: $completedCount")
                        if (latestSession.breathingRateValue != null) {
                            Text(
                                "Last valid Presage breathing: ${latestSession.breathingRateValue.roundToInt()} breaths/min (confidence ${latestSession.breathingConfidence ?: "--"})",
                            )
                        } else {
                            Text(
                                "Breathing reading: ${latestSession.vitalsUnavailableReason ?: "Not measured in this session"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            if (BuildConfig.ALLOW_DEBUG_SPIKE) {
                OutlinedButton(
                    onClick = onOpenDebugSpike,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Debug: Launch Phase 1 Presage Spike")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoseLibraryScreen(
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pose & Breath Library (${YogaCatalog.allPoses.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            Text(
                text = "Difficulty labels reflect general beginner-friendly guidance, not clinical assessment. Skip any pose or breath practice that does not feel comfortable.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Seated Stillness & Breathwork (Chest Visible • Presage-Ready)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            YogaCatalog.seatedStillnessPoses.forEach { pose ->
                PoseLibraryCard(pose = pose)
            }

            Text(
                text = "Standing & Mat Poses (Full-Body Camera)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
            YogaCatalog.standingAndMatPoses.forEach { pose ->
                PoseLibraryCard(pose = pose)
            }
        }
    }
}

@Composable
private fun PoseLibraryCard(pose: YogaPose) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "${pose.sanskritName} (${pose.englishName})",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "${pose.difficultyLabel} • Default hold ~${pose.defaultHoldSeconds}s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(pose.shortDescription, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Camera setup: ${pose.cameraOrientationTip}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Gentle option: ${pose.gentleConsiderationNote}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
