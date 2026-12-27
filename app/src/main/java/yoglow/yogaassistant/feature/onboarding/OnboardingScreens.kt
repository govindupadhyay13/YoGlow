package yoglow.yogaassistant.feature.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import yoglow.yogaassistant.R
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.CueVerbosity
import yoglow.yogaassistant.core.privacy.PhysicalConsideration
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.core.privacy.YogaExperience
import yoglow.yogaassistant.core.privacy.YogaGoal

@Composable
fun WelcomeScreen(
    onStart: () -> Unit,
    onContinueAsGuest: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_yoglow_logo),
                        contentDescription = "YoGlow logo",
                        modifier = Modifier.size(64.dp),
                    )
                    Column {
                        Text(
                            text = "YoGlow",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Your personal yoga instructor, powered by your phone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = "A video demonstrates a pose; YoGlow observes your practice across 11 standing, mat, and seated breathwork practices, with optional Presage SmartSpectra breathing and pulse insights.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "General Wellness Only",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "This app provides general exercise guidance and wellness information. It is not a medical device, does not diagnose or treat any condition, and cannot judge whether a pose is medically safe for you. Stop immediately if you feel pain, dizziness, or shortness of breath.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text("Get started")
                }
                OutlinedButton(
                    onClick = onContinueAsGuest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text("Continue as guest")
                }
            }
        }
    }
}

@Composable
fun ConsentScreen(
    initialConsent: ConsentState,
    onContinue: (ConsentState) -> Unit,
    onBack: () -> Unit,
) {
    // Never prechecked by default; preserves explicit user choice.
    var cameraConsent by remember(initialConsent) { mutableStateOf(initialConsent.cameraProcessingConsent) }
    var presageConsent by remember(initialConsent) { mutableStateOf(initialConsent.presageMeasurementConsent) }
    var historyConsent by remember(initialConsent) { mutableStateOf(initialConsent.localHistoryConsent) }
    var telemetryOptIn by remember(initialConsent) { mutableStateOf(initialConsent.presageTelemetryOptIn) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Privacy & Consent",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "All toggles start off unless you choose them. No raw video or camera frames are recorded, logged, or uploaded by this app.",
                style = MaterialTheme.typography.bodyMedium,
            )

            ConsentToggleCard(
                title = "On-device camera & pose guidance",
                description = "Processes live camera frames locally on your phone with MediaPipe Pose Landmarker to show a skeleton guide and posture cues.",
                checked = cameraConsent,
                onCheckedChange = { cameraConsent = it },
            )

            ConsentToggleCard(
                title = "Presage SmartSpectra measurement",
                description = "Processes camera frames on-device via Presage SmartSpectra for breathing and pulse when framing allows. Presage contacts Presage servers to authenticate your app/API key.",
                checked = presageConsent,
                onCheckedChange = { presageConsent = it },
            )

            ConsentToggleCard(
                title = "Local session history",
                description = "Saves session duration, completed poses, and valid Presage readings locally in Room on this device. You can export or delete anytime.",
                checked = historyConsent,
                onCheckedChange = { historyConsent = it },
            )

            ConsentToggleCard(
                title = "Optional Presage SDK telemetry (default OFF)",
                description = "When enabled, Presage sends aggregate session summaries and device readiness diagnostic reports (which may include technical error text, paths, and device/platform metadata correlated with account auth; never raw video or vitals).",
                checked = telemetryOptIn,
                onCheckedChange = { telemetryOptIn = it },
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onContinue(
                        ConsentState(
                            cameraProcessingConsent = cameraConsent,
                            presageMeasurementConsent = presageConsent,
                            localHistoryConsent = historyConsent,
                            presageTelemetryOptIn = telemetryOptIn,
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(if (cameraConsent) "Save choices & continue" else "Continue without camera")
            }

            TextButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Back")
            }
        }
    }
}

@Composable
private fun ConsentToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileCurationScreen(
    initialProfile: UserProfile,
    onSave: (UserProfile) -> Unit,
    onSkip: () -> Unit,
) {
    var displayName by remember(initialProfile) { mutableStateOf(initialProfile.displayName) }
    var experience by remember(initialProfile) { mutableStateOf(initialProfile.experience) }
    var durationMinutes by remember(initialProfile) { mutableIntStateOf(initialProfile.preferredDurationMinutes) }
    var goals by remember(initialProfile) { mutableStateOf(initialProfile.goals) }
    var considerations by remember(initialProfile) { mutableStateOf(initialProfile.considerations) }
    var cueVerbosity by remember(initialProfile) { mutableStateOf(initialProfile.cueVerbosity) }
    var voiceEnabled by remember(initialProfile) { mutableStateOf(initialProfile.voiceEnabled) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Personalise Practice",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                TextButton(onClick = onSkip) {
                    Text("Skip all")
                }
            }

            Text(
                text = "Every question below is optional and stored only on this device. This is not medical screening; we do not collect diagnoses or assess medical safety.",
                style = MaterialTheme.typography.bodyMedium,
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Nickname (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Experience", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YogaExperience.entries.forEach { option ->
                    FilterChip(
                        selected = experience == option,
                        onClick = { experience = option },
                        label = { Text(option.label) },
                    )
                }
            }

            Text("Preferred session length", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { minutes ->
                    FilterChip(
                        selected = durationMinutes == minutes,
                        onClick = { durationMinutes = minutes },
                        label = { Text("$minutes min") },
                    )
                }
            }

            Text("Practice focus (optional)", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YogaGoal.entries.forEach { goal ->
                    FilterChip(
                        selected = goal in goals,
                        onClick = {
                            goals = if (goal in goals) goals - goal else goals + goal
                        },
                        label = { Text(goal.label) },
                    )
                }
            }

            Text("Physical considerations (optional — skip anytime)", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "If you select a consideration, we remind you to take gentle options and skip any pose freely. Please consult a qualified professional for personalised medical advice.",
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhysicalConsideration.entries.forEach { item ->
                    FilterChip(
                        selected = item in considerations,
                        onClick = {
                            considerations = if (item == PhysicalConsideration.PREFER_NOT_TO_DISCLOSE) {
                                setOf(PhysicalConsideration.PREFER_NOT_TO_DISCLOSE)
                            } else {
                                (considerations - PhysicalConsideration.PREFER_NOT_TO_DISCLOSE).let { base ->
                                    if (item in base) base - item else base + item
                                }
                            }
                        },
                        label = { Text(item.label) },
                    )
                }
            }

            Text("Guidance preference", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CueVerbosity.entries.forEach { option ->
                    FilterChip(
                        selected = cueVerbosity == option,
                        onClick = { cueVerbosity = option },
                        label = { Text(option.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Spoken voice cues (TextToSpeech)", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = voiceEnabled, onCheckedChange = { voiceEnabled = it })
            }

            Button(
                onClick = {
                    onSave(
                        initialProfile.copy(
                            displayName = displayName.trim(),
                            experience = experience,
                            preferredDurationMinutes = durationMinutes,
                            goals = goals,
                            considerations = considerations,
                            cueVerbosity = cueVerbosity,
                            voiceEnabled = voiceEnabled,
                            onboardingCompleted = true,
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Continue to Home")
            }
        }
    }
}
