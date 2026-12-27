package yoglow.yogaassistant.debug

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.presagetech.smartspectra.CameraSelection
import com.presagetech.smartspectra.ProcessingStatus
import com.presagetech.smartspectra.SmartSpectraConfig
import com.presagetech.smartspectra.SmartSpectraSdk
import yoglow.yogaassistant.BuildConfig
import yoglow.yogaassistant.app.theme.YogaAssistantTheme
import yoglow.yogaassistant.domain.vitals.VitalDisplayState
import yoglow.yogaassistant.domain.vitals.VitalMetric
import yoglow.yogaassistant.domain.vitals.VitalValidity
import yoglow.yogaassistant.domain.vitals.VitalsPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Phase 1 Spike Activity (debug builds only).
 * Verifies real Presage SmartSpectra SDK initialization, authentication, live camera preview,
 * validation status, and actual breathing/pulse outputs on a physical device.
 * Never fabricates or simulates metrics if credentials or device hardware are absent.
 */
class PresageSpikeActivity : ComponentActivity() {

    private val sdk by lazy { SmartSpectraSdk.shared }

    private var processingStatus by mutableStateOf(ProcessingStatus.IDLE)
    private var validationText by mutableStateOf("Validation: --")
    private var errorText by mutableStateOf<String?>(null)
    private var useFrontCamera by mutableStateOf(true)
    private var captureStartElapsedMs by mutableLongStateOf(0L)
    private var elapsedMs by mutableLongStateOf(0L)

    private var rawBreathingValue by mutableStateOf<Double?>(null)
    private var rawBreathingConf by mutableStateOf<Int?>(null)
    private var rawBreathingStable by mutableStateOf<Boolean?>(null)
    private var rawBreathingTsUs by mutableStateOf<Long?>(null)
    private var rawBreathingReceivedMs by mutableStateOf<Long?>(null)

    private var rawPulseValue by mutableStateOf<Double?>(null)
    private var rawPulseConf by mutableStateOf<Int?>(null)
    private var rawPulseStable by mutableStateOf<Boolean?>(null)
    private var rawPulseTsUs by mutableStateOf<Long?>(null)
    private var rawPulseReceivedMs by mutableStateOf<Long?>(null)

    private var lastValidationCode: String? = null
    private var previewViewRef: PreviewView? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startSdkCapture()
        } else {
            errorText = "Camera permission denied. Cannot start Presage capture."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val apiKey = BuildConfig.SMARTSPECTRA_API_KEY
        val hasOAuth = resources.getIdentifier("oauth_enabled", "string", packageName) != 0

        if (apiKey.isNotBlank()) {
            sdk.config.apiKey = apiKey
        }
        sdk.config.enableTelemetry = false
        sdk.config.imageOutputEnabled = false
        sdk.config.requestedMetrics =
            SmartSpectraConfig.breathingMetrics + SmartSpectraConfig.cardioMetrics
        sdk.useCamera(CameraSelection.Front)

        bindObservers()

        lifecycleScope.launch {
            while (isActive) {
                if (processingStatus == ProcessingStatus.RUNNING && captureStartElapsedMs > 0L) {
                    elapsedMs = SystemClock.elapsedRealtime() - captureStartElapsedMs
                }
                delay(1_000L)
            }
        }

        setContent {
            YogaAssistantTheme {
                SpikeScreen(
                    sdkVersion = sdk.version,
                    hasCredentialsConfigured = apiKey.isNotBlank() || hasOAuth,
                    processingStatus = processingStatus,
                    validationText = validationText,
                    errorText = errorText,
                    useFrontCamera = useFrontCamera,
                    breathingState = VitalsPolicy.evaluate(
                        metric = VitalMetric.BREATHING_RATE,
                        rawValue = rawBreathingValue,
                        rawConfidence = rawBreathingConf,
                        rawStable = rawBreathingStable,
                        capturedAtMonotonicUs = rawBreathingTsUs,
                        receivedAtEpochMs = rawBreathingReceivedMs,
                        validationCode = lastValidationCode,
                        isCaptureActive = processingStatus == ProcessingStatus.RUNNING,
                        elapsedCaptureMs = elapsedMs,
                        nowEpochMs = System.currentTimeMillis(),
                    ),
                    pulseState = VitalsPolicy.evaluate(
                        metric = VitalMetric.PULSE_RATE,
                        rawValue = rawPulseValue,
                        rawConfidence = rawPulseConf,
                        rawStable = rawPulseStable,
                        capturedAtMonotonicUs = rawPulseTsUs,
                        receivedAtEpochMs = rawPulseReceivedMs,
                        validationCode = lastValidationCode,
                        isCaptureActive = processingStatus == ProcessingStatus.RUNNING,
                        elapsedCaptureMs = elapsedMs,
                        nowEpochMs = System.currentTimeMillis(),
                    ),
                    onAttachPreview = { pv ->
                        previewViewRef = pv
                        sdk.config.previewSurfaceProvider = pv.surfaceProvider
                    },
                    onToggleCamera = {
                        if (processingStatus == ProcessingStatus.IDLE || processingStatus == ProcessingStatus.ERROR) {
                            useFrontCamera = !useFrontCamera
                            sdk.useCamera(if (useFrontCamera) CameraSelection.Front else CameraSelection.Back)
                        }
                    },
                    onStartStop = {
                        when (processingStatus) {
                            ProcessingStatus.RUNNING -> stopSdkCapture()
                            ProcessingStatus.STARTING, ProcessingStatus.STOPPING -> Unit
                            else -> startSdkCapture()
                        }
                    },
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        stopSdkCapture()
    }

    private fun bindObservers() {
        sdk.processingStatus.observe(this) { status ->
            if (status != null) {
                processingStatus = status
                if (status == ProcessingStatus.RUNNING && captureStartElapsedMs == 0L) {
                    captureStartElapsedMs = SystemClock.elapsedRealtime()
                } else if (status == ProcessingStatus.IDLE || status == ProcessingStatus.ERROR) {
                    captureStartElapsedMs = 0L
                }
            }
        }
        sdk.validationStatus.observe(this) { status ->
            lastValidationCode = status?.code?.name
            validationText = if (status == null) {
                "Validation: --"
            } else {
                "Validation: ${status.code.name} (${status.hint})"
            }
        }
        sdk.error.observe(this) { error ->
            errorText = error?.let { "${it.code.name}: ${it.message}" }
        }
        lifecycleScope.launch {
            sdk.metricsFlow.collect { metrics ->
                val now = System.currentTimeMillis()
                if (metrics.hasBreathing()) {
                    metrics.breathing.rateList.lastOrNull()?.let { sample ->
                        rawBreathingValue = sample.value.toDouble()
                        rawBreathingConf = sample.confidence.roundToInt()
                        rawBreathingStable = sample.stable
                        rawBreathingTsUs = sample.timestamp
                        rawBreathingReceivedMs = now
                    }
                }
                if (metrics.hasCardio()) {
                    metrics.cardio.pulseRateList.lastOrNull()?.let { sample ->
                        rawPulseValue = sample.value.toDouble()
                        rawPulseConf = sample.confidence.roundToInt()
                        rawPulseStable = sample.stable
                        rawPulseTsUs = sample.timestamp
                        rawPulseReceivedMs = now
                    }
                }
            }
        }
    }

    private fun startSdkCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        errorText = null
        rawBreathingValue = null
        rawBreathingConf = null
        rawBreathingStable = null
        rawPulseValue = null
        rawPulseConf = null
        rawPulseStable = null
        elapsedMs = 0L
        captureStartElapsedMs = 0L
        previewViewRef?.let { sdk.config.previewSurfaceProvider = it.surfaceProvider }

        lifecycleScope.launch {
            runCatching { sdk.start() }
                .onFailure { t ->
                    errorText = t.message ?: "SmartSpectra start() failed"
                }
        }
    }

    private fun stopSdkCapture() {
        lifecycleScope.launch {
            when (sdk.processingStatus.value) {
                ProcessingStatus.RUNNING,
                ProcessingStatus.STARTING,
                ProcessingStatus.STOPPING,
                -> runCatching { sdk.stop() }
                else -> Unit
            }
        }
    }
}

@Composable
private fun SpikeScreen(
    sdkVersion: String,
    hasCredentialsConfigured: Boolean,
    processingStatus: ProcessingStatus,
    validationText: String,
    errorText: String?,
    useFrontCamera: Boolean,
    breathingState: VitalDisplayState,
    pulseState: VitalDisplayState,
    onAttachPreview: (PreviewView) -> Unit,
    onToggleCamera: () -> Unit,
    onStartStop: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Phase 1: Presage SmartSpectra Spike",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "SDK $sdkVersion • Telemetry OFF by default • No simulated vitals",
                style = MaterialTheme.typography.bodySmall,
            )

            if (!hasCredentialsConfigured) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = "Missing credentials: Add SMARTSPECTRA_API_KEY in local.properties (for debug) or res/xml/presage_services.xml (OAuth).",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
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
                            onAttachPreview(this)
                        }
                    },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartStop,
                    enabled = hasCredentialsConfigured &&
                        processingStatus != ProcessingStatus.STARTING &&
                        processingStatus != ProcessingStatus.STOPPING,
                ) {
                    Text(if (processingStatus == ProcessingStatus.RUNNING) "Stop" else "Start Capture")
                }
                OutlinedButton(
                    onClick = onToggleCamera,
                    enabled = processingStatus == ProcessingStatus.IDLE || processingStatus == ProcessingStatus.ERROR,
                ) {
                    Text(if (useFrontCamera) "Camera: Front" else "Camera: Back")
                }
            }

            Text("Processing: ${processingStatus.name}", style = MaterialTheme.typography.bodyMedium)
            Text(validationText, style = MaterialTheme.typography.bodyMedium)
            if (errorText != null) {
                Text(
                    text = "Error: $errorText",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            SpikeVitalCard("Breathing Rate (30s window)", breathingState)
            SpikeVitalCard("Pulse Rate (12s window)", pulseState)
        }
    }
}

@Composable
private fun SpikeVitalCard(title: String, state: VitalDisplayState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            val displayValue = if (state.validity == VitalValidity.VALID && state.validSample != null) {
                "${state.validSample.value.roundToInt()} ${state.validSample.unit}"
            } else {
                "--"
            }
            Text(displayValue, style = MaterialTheme.typography.headlineMedium)
            Text("Validity: ${state.validity.name} — ${state.statusReason}")
            Text(
                "Confidence: ${state.rawConfidence ?: "--"} | Stable: ${state.rawStable ?: "--"} | Elapsed: ${state.elapsedCaptureMs / 1000}s",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
