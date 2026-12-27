package yoglow.yogaassistant.feature.measurement

import android.Manifest
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import yoglow.yogaassistant.core.permissions.CameraPermissionHelper
import yoglow.yogaassistant.domain.vitals.VitalDisplayState
import yoglow.yogaassistant.domain.vitals.VitalMetric
import yoglow.yogaassistant.domain.vitals.VitalValidity
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryMeasurementScreen(
    presageState: PresageStatusSnapshot,
    presageConsentEnabled: Boolean,
    isPostSessionFlow: Boolean,
    onStartCapture: (PreviewView, Boolean) -> Unit,
    onStopCapture: (finishToSummary: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(CameraPermissionHelper.hasCameraPermission(context)) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopCapture(false)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Still Recovery Breathing Check") },
                navigationIcon = {
                    IconButton(onClick = { onBack() }) {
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
                text = "Separate still check. Place your phone on a stable stand with even front lighting on your face and upper chest, sit quietly, and breathe naturally (30s minimum for breathing, 12s minimum for pulse).",
                style = MaterialTheme.typography.bodyMedium,
            )

            if (!presageConsentEnabled) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Text(
                        text = "Presage SmartSpectra measurement consent is currently disabled in Settings. No readings will be collected.",
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else if (!presageState.credentialsConfigured) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        text = "Breathing measurement unavailable on this build: Presage API key or OAuth config is missing. See README.md for setup.",
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            if (!hasPermission) {
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Grant Camera Permission")
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    tonalElevation = 2.dp,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                previewViewRef = this
                            }
                        },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = presageConsentEnabled && presageState.credentialsConfigured,
                        onClick = {
                            if (presageState.isCaptureActive) {
                                onStopCapture(false)
                            } else {
                                previewViewRef?.let { onStartCapture(it, useFrontCamera) }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (presageState.isCaptureActive) "Stop Measurement" else "Start Still Measurement")
                    }
                    OutlinedButton(
                        enabled = !presageState.isCaptureActive,
                        onClick = { useFrontCamera = !useFrontCamera },
                    ) {
                        Text(if (useFrontCamera) "Front" else "Back")
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("SDK Status: ${presageState.processingState}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = presageState.validationHint?.let { "Presage guidance: $it" }
                            ?: "Presage guidance: sit still in even front light and breathe naturally",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (presageState.errorMessage != null) {
                        Text(
                            text = "Unavailable (${presageState.errorCode}): ${presageState.errorMessage}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (presageState.errorCode == "FRAME_RATE_TOO_LOW" ||
                            presageState.errorCode == "SUSTAINED_LOW_FRAME_RATE"
                        ) {
                            Text(
                                text = "Tip: Dim indoor light slows camera exposure below 25 FPS even on 60Hz phones. Face brighter front lighting and keep the phone steady.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            VitalMetricCard(
                title = "Breathing Rate (30s minimum window)",
                displayState = presageState.breathing,
                isStartingSdk = presageState.processingState == "STARTING",
            )

            val avg = presageState.breathingAverage
            if (avg.sampleCount > 0 && avg.averageRateBpm != null && avg.averageCycleSeconds != null) {
                val avgBpm = (avg.averageRateBpm * 10.0).roundToInt() / 10.0
                val cycleSec = (avg.averageCycleSeconds * 10.0).roundToInt() / 10.0
                val halfSec = ((avg.halfCycleSeconds ?: (cycleSec * 0.5)) * 10.0).roundToInt() / 10.0
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Rolling Breathing Average (App Heuristic)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$avgBpm breaths/min • ${cycleSec}s per breath (~${halfSec}s in / ${halfSec}s out)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Computed from ${avg.sampleCount} valid Presage emissions (T = 60 / avg rate). App heuristic only, not a clinical target.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            VitalMetricCard(
                title = "Pulse Rate (12s minimum window)",
                displayState = presageState.pulse,
                isStartingSdk = presageState.processingState == "STARTING",
            )

            if (presageState.latestChestWaveform.size >= 2) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Presage Chest Trace (Live SDK output)", style = MaterialTheme.typography.titleSmall)
                        RealWaveformCanvas(
                            samples = presageState.latestChestWaveform,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .padding(top = 6.dp),
                        )
                    }
                }
            }

            if (isPostSessionFlow) {
                Button(
                    onClick = { onStopCapture(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text("Finish & View Session Summary")
                }
            }
        }
    }
}

@Composable
private fun VitalMetricCard(
    title: String,
    displayState: VitalDisplayState,
    isStartingSdk: Boolean = false,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val effectiveValidity = if (isStartingSdk && displayState.validity == VitalValidity.UNAVAILABLE) {
                VitalValidity.COLLECTING
            } else {
                displayState.validity
            }
            val stateLabel = when (effectiveValidity) {
                VitalValidity.COLLECTING -> "Collecting"
                VitalValidity.VALID -> "Valid"
                VitalValidity.STALE -> "Stale"
                VitalValidity.UNAVAILABLE -> "Unavailable"
            }
            Text("$title • [$stateLabel]", style = MaterialTheme.typography.titleSmall)

            val valueText = when (effectiveValidity) {
                VitalValidity.VALID -> {
                    val sample = displayState.validSample
                    if (sample != null) "${sample.value.roundToInt()} ${sample.unit}" else "--"
                }
                VitalValidity.STALE -> {
                    val sample = displayState.validSample
                    if (sample != null) "${sample.value.roundToInt()} ${sample.unit} (Last valid reading)" else "--"
                }
                else -> "--"
            }

            Text(valueText, style = MaterialTheme.typography.headlineMedium)

            if (effectiveValidity == VitalValidity.COLLECTING && displayState.elapsedCaptureMs > 0L) {
                val progress = (displayState.elapsedCaptureMs.toFloat() / displayState.metric.analysisWindowMs.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val friendlyStatus = when {
                isStartingSdk && displayState.validity == VitalValidity.UNAVAILABLE ->
                    "Starting Presage sensor & authenticating — sit still in even front light..."
                effectiveValidity == VitalValidity.COLLECTING ->
                    "Measuring. Stay still and breathe naturally. (${displayState.statusReason})"
                effectiveValidity == VitalValidity.VALID ->
                    "Measurement available (${displayState.statusReason})"
                effectiveValidity == VitalValidity.STALE ->
                    displayState.statusReason
                else ->
                    "A reliable reading isn't available right now. (${displayState.statusReason})"
            }
            Text(friendlyStatus, style = MaterialTheme.typography.bodyMedium)

            val ageText = displayState.sampleAgeMs?.let { "${it / 1000}s ago" } ?: "--"
            Text(
                text = "Source: Presage • Confidence: ${displayState.rawConfidence ?: "--"} • Stable: ${displayState.rawStable ?: "--"} • Age: $ageText",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RealWaveformCanvas(
    samples: List<Float>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val minVal = samples.minOrNull() ?: return@Canvas
        val maxVal = samples.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 0f } ?: 1f

        val path = Path()
        samples.forEachIndexed { idx, value ->
            val x = size.width * idx / (samples.size - 1)
            val y = size.height - ((value - minVal) / range) * size.height
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 4f))
    }
}
