package yoglow.yogaassistant.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import yoglow.yogaassistant.BuildConfig
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    consent: ConsentState,
    profile: UserProfile,
    presageState: PresageStatusSnapshot,
    experimentalRoiEnabled: Boolean,
    onUpdateConsent: (ConsentState) -> Unit,
    onToggleVoice: () -> Unit,
    onToggleVoiceCommands: (Boolean) -> Unit,
    onEditProfile: () -> Unit,
    onToggleExperimentalRoi: (Boolean) -> Unit,
    onExportData: () -> Unit,
    onDeleteAllData: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onToggleVoiceCommands(granted)
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all local data?") },
            text = { Text("This erases your local profile, consent choices, and all saved session records on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAll = false
                        onDeleteAllData()
                    },
                ) { Text("Delete everything") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings, Privacy & Safety") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Profile & Voice", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = onEditProfile,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Edit Wellness Profile & Cue Preferences")
            }

            SettingSwitchRow(
                title = "Spoken voice guidance (TextToSpeech)",
                subtitle = "Provides posture feedback and periodic improvement tips. Suppressed during silent breathing measurement windows.",
                checked = profile.voiceEnabled,
                onCheckedChange = { onToggleVoice() },
            )

            SettingSwitchRow(
                title = "Hands-free voice commands (Microphone)",
                subtitle = "Say \"Next\", \"Pause\", \"Resume\", \"Tip\", \"Mute\", \"Status\", or \"Stop\" during practice. Automatically pauses during silent Presage breathing checks.",
                checked = profile.voiceCommandsEnabled,
                onCheckedChange = { enable ->
                    if (enable) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            onToggleVoiceCommands(true)
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    } else {
                        onToggleVoiceCommands(false)
                    }
                },
            )

            Text("Privacy & Consent Controls", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow(
                title = "Camera & MediaPipe pose processing",
                subtitle = "Required for live skeleton overlay and heuristic posture cues.",
                checked = consent.cameraProcessingConsent,
                onCheckedChange = { onUpdateConsent(consent.copy(cameraProcessingConsent = it)) },
            )
            SettingSwitchRow(
                title = "Presage SmartSpectra vitals",
                subtitle = "Requests breathing and pulse estimates on-device; authenticates key/OAuth with Presage.",
                checked = consent.presageMeasurementConsent,
                onCheckedChange = { onUpdateConsent(consent.copy(presageMeasurementConsent = it)) },
            )
            SettingSwitchRow(
                title = "Local session history",
                subtitle = "Stores session duration, pose names, and valid Presage values locally in Room.",
                checked = consent.localHistoryConsent,
                onCheckedChange = { onUpdateConsent(consent.copy(localHistoryConsent = it)) },
            )
            SettingSwitchRow(
                title = "Presage SDK telemetry (default OFF)",
                subtitle = "Sends aggregate session summaries and device readiness diagnostic reports (may include free-text diagnostics/paths and account correlation). No raw frames or vitals.",
                checked = consent.presageTelemetryOptIn,
                onCheckedChange = { onUpdateConsent(consent.copy(presageTelemetryOptIn = it)) },
            )

            if (BuildConfig.ALLOW_DEBUG_SPIKE) {
                SettingSwitchRow(
                    title = "Debug experiment: Face+Chest ROI VideoFrame",
                    subtitle = "Experimental crop branch only; keep OFF unless benchmarking against full-frame baseline.",
                    checked = experimentalRoiEnabled,
                    onCheckedChange = onToggleExperimentalRoi,
                )
            }

            Text("Your Data", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = onExportData,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Export Local Data (JSON)")
            }
            OutlinedButton(
                onClick = { confirmDeleteAll = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Delete All Local Data")
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Privacy & Safety Notice", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "• Raw video and camera frames are never recorded, uploaded, or logged.\n" +
                            "• General wellness tool only: not cleared for medical diagnosis, treatment, or exercise clearance.\n" +
                            "• Stop immediately if you feel pain, dizziness, or shortness of breath.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "App ${BuildConfig.VERSION_NAME} • Presage SDK ${presageState.sdkVersion} • Credentials configured: ${presageState.credentialsConfigured}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
