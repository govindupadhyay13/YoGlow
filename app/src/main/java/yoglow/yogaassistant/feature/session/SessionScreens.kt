package yoglow.yogaassistant.feature.session

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import yoglow.yogaassistant.core.camera.CameraTelemetry
import yoglow.yogaassistant.domain.pose.CueStatus
import yoglow.yogaassistant.domain.pose.PoseFrame
import yoglow.yogaassistant.domain.session.SessionState
import yoglow.yogaassistant.domain.vitals.BreathingPacingDirection
import yoglow.yogaassistant.domain.vitals.VitalMetric
import yoglow.yogaassistant.domain.vitals.VitalValidity
import yoglow.yogaassistant.domain.yoga.SessionPlan
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot
import yoglow.yogaassistant.integration.voice.VoiceListeningState
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionBriefingScreen(
    plan: SessionPlan,
    hasPhysicalConsiderations: Boolean,
    presageConsentEnabled: Boolean,
    measureDuringPoses: Boolean,
    onToggleMeasureDuringPoses: (Boolean) -> Unit,
    onTestVoiceCoach: () -> Unit,
    onBeginPractice: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Session Briefing") },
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
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(plan.title, style = MaterialTheme.typography.headlineMedium)
            Text("Estimated duration: ~${plan.estimatedMinutes} minutes", style = MaterialTheme.typography.bodyMedium)

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("About Breathing Measurements", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Breathing and pulse measurements require a still camera, stillness, and clear face/chest framing. They may be unavailable while moving across the mat. Voice prompts automatically pause during active breathing measurement windows.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (presageConsentEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val toggleCopy = if (plan.focusMode.requiresFullBodyFraming) {
                                "Run Presage during movement (off by default to save Presage credits; still recovery check runs afterward)"
                            } else {
                                "Measure breathing & pulse via Presage during seated holds (face & chest visible; uses Presage credits and mutes TTS during holds)"
                            }
                            Text(
                                text = toggleCopy,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Switch(
                                checked = measureDuringPoses,
                                onCheckedChange = onToggleMeasureDuringPoses,
                            )
                        }
                    }
                }
            }

            if (hasPhysicalConsiderations) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Text(
                        text = "You noted physical considerations in your profile. Move only within a comfortable range, skip any pose anytime, and consult a qualified professional for personalised medical guidance.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Text("Poses in this sequence", style = MaterialTheme.typography.titleMedium)
            plan.steps.forEachIndexed { idx, step ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${idx + 1}. ${step.pose.sanskritName} (${step.pose.englishName})")
                        Text("${step.holdSeconds}s", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            OutlinedButton(
                onClick = onTestVoiceCoach,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Test App Voice Coach")
            }

            Button(
                onClick = onBeginPractice,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) {
                Text("Start Guided Practice")
            }
        }
    }
}

@Composable
fun LiveSessionScreen(
    uiState: LiveSessionUiState,
    poseFrame: PoseFrame?,
    cameraTelemetry: CameraTelemetry,
    presageState: PresageStatusSnapshot,
    voiceListeningState: VoiceListeningState,
    voiceEnabled: Boolean,
    voiceCommandsEnabled: Boolean,
    hasPhysicalConsiderations: Boolean,
    onStartSharedPipeline: (androidx.lifecycle.LifecycleOwner, PreviewView) -> Unit,
    onStopPipeline: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleVoiceCommands: (Boolean) -> Unit,
    onRequestNextTip: () -> Unit,
    onSkipPose: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEndSession: () -> Unit,
    onGoToRecovery: () -> Unit,
    onGoToSummary: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onToggleVoiceCommands(granted)
    }

    LaunchedEffect(previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        onStartSharedPipeline(lifecycleOwner, pv)
    }

    LaunchedEffect(uiState.session.state) {
        when (uiState.session.state) {
            SessionState.RECOVERY -> onGoToRecovery()
            SessionState.SUMMARY -> onGoToSummary()
            else -> Unit
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopPipeline()
        }
    }

    val currentStep = uiState.session.currentStep
    val nextStep = uiState.session.plan.steps.getOrNull(uiState.session.currentPoseIndex + 1)

    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                        previewViewRef = this
                    }
                },
            )

            SkeletonOverlay(
                poseFrame = poseFrame,
                modifier = Modifier.fillMaxSize(),
            )

            // Top overlay bar: Pose header, timer, FPS & voice/mic toggles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xD9281D18),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentStep?.let { "${it.pose.sanskritName} • ${it.pose.englishName}" } ?: "Guided Practice",
                                color = Color(0xFFFDF3E9),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val timerLabel = when (uiState.session.state) {
                                SessionState.TRANSITIONING -> "Ready in ${uiState.transitionRemainingSec}s — take your posture"
                                SessionState.POSE_HOLD -> "Time remaining: ${uiState.poseTimerRemainingSec}s"
                                SessionState.PAUSED -> "Paused"
                                SessionState.APP_BACKGROUND -> "Paused while app was in background"
                                else -> uiState.session.state.name
                            }
                            val fpsBadge = if (cameraTelemetry.currentFps > 0.0) {
                                val resTag = if (cameraTelemetry.frameWidth > 0 && cameraTelemetry.frameHeight > 0) {
                                    "${cameraTelemetry.frameWidth}x${cameraTelemetry.frameHeight} • "
                                } else {
                                    ""
                                }
                                " • $resTag%.0f FPS".format(cameraTelemetry.currentFps)
                            } else {
                                ""
                            }
                            Text(
                                text = "$timerLabel$fpsBadge",
                                color = if (cameraTelemetry.lowFpsWarning) Color(0xFFF6BD60) else Color(0xFFE8D8CA),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    if (!voiceCommandsEnabled) {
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
                            ) {
                                Icon(
                                    imageVector = if (voiceCommandsEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                                    contentDescription = if (voiceCommandsEnabled) "Disable voice commands" else "Enable voice commands",
                                    tint = if (voiceListeningState.isListening) Color(0xFF95D5B2) else Color.White,
                                )
                            }
                            IconButton(onClick = onToggleVoice) {
                                Icon(
                                    imageVector = if (voiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = if (voiceEnabled) "Mute" else "Unmute",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }

                // Trustworthy Presage Breathing & Pulse Panel (Collecting / Valid / Stale / Unavailable)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xCC281D18),
                ) {
                    val breathing = presageState.breathing
                    val pulse = presageState.pulse
                    val isFpsError = presageState.errorCode == "FRAME_RATE_TOO_LOW" ||
                        presageState.errorCode == "SUSTAINED_LOW_FRAME_RATE" ||
                        cameraTelemetry.lowFpsWarning
                    val vitalsLine = when {
                        !uiState.measureVitalsDuringPoses ->
                            "Breathing sensor: Standby during full-body flow (posture guidance active; optional recovery check follows)."
                        !presageState.credentialsConfigured ->
                            "Breathing sensor [Unavailable]: API key or OAuth not set. Posture coaching continues."
                        presageState.errorMessage != null -> buildString {
                            append("Breathing sensor [Unavailable]: A reliable reading isn't available right now. You can continue your practice.")
                            append("\nDetail: ${presageState.errorMessage}")
                            if (isFpsError) {
                                append("\nFix FPS (<25): Face bright even light so camera shutter stays fast.")
                            }
                        }
                        presageState.processingState == "STARTING" ->
                            "Breathing [Collecting]: Starting Presage sensor & authenticating (keep face and upper chest clear)..."
                        else -> {
                            val bLine = when (breathing.validity) {
                                VitalValidity.VALID -> {
                                    val s = breathing.validSample
                                    if (s != null) {
                                        val ageSec = (breathing.sampleAgeMs ?: 0L) / 1000L
                                        val ts = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.receivedAtEpochMs))
                                        "Breathing [Valid]: ${s.value.roundToInt()} br/min (conf ${s.confidence} • ${ageSec}s ago at $ts)"
                                    } else {
                                        "Breathing [Unavailable]: Waiting for valid emission."
                                    }
                                }
                                VitalValidity.COLLECTING -> {
                                    val remSec = ((VitalMetric.BREATHING_RATE.analysisWindowMs - breathing.elapsedCaptureMs + 999L) / 1000L)
                                        .coerceAtLeast(1L)
                                    "Breathing [Collecting]: Stay still and breathe naturally (${remSec}s left in 30s window)."
                                }
                                VitalValidity.STALE -> {
                                    val s = breathing.validSample
                                    val ageSec = (breathing.sampleAgeMs ?: 0L) / 1000L
                                    if (s != null) {
                                        "Breathing [Stale]: Last valid ${s.value.roundToInt()} br/min (${ageSec}s ago) — waiting for new emission."
                                    } else {
                                        "Breathing [Stale]: Reading aged out — waiting for new valid Presage sample."
                                    }
                                }
                                VitalValidity.UNAVAILABLE ->
                                    "Breathing [Unavailable]: A reliable breathing reading isn't available right now. You can continue your practice."
                            }

                            val avg = presageState.breathingAverage
                            val sync = uiState.breathingSyncAdvice
                            val avgLine = if (avg.averageRateBpm != null && avg.averageCycleSeconds != null) {
                                val avgRounded = (avg.averageRateBpm * 10.0).roundToInt() / 10.0
                                val cycleRounded = (avg.averageCycleSeconds * 10.0).roundToInt() / 10.0
                                val paceLabel = when (sync?.direction) {
                                    BreathingPacingDirection.SLOW_DOWN -> "Slow down gently"
                                    BreathingPacingDirection.INCREASE_PACE -> "Increase pace gently"
                                    BreathingPacingDirection.ON_TARGET -> "Within pace band"
                                    else -> "Waiting for baseline"
                                }
                                val targetRange = sync?.let { "${it.targetMinBpm.toInt()}–${it.targetMaxBpm.toInt()} br/min" } ?: ""
                                "\nRolling avg: $avgRounded br/min (${cycleRounded}s/breath) • App heuristic band $targetRange • $paceLabel"
                            } else {
                                ""
                            }

                            val pLine = when (pulse.validity) {
                                VitalValidity.VALID -> {
                                    val s = pulse.validSample
                                    if (s != null) {
                                        val ageSec = (pulse.sampleAgeMs ?: 0L) / 1000L
                                        "Pulse [Valid • 12s window]: ${s.value.roundToInt()} bpm (conf ${s.confidence} • ${ageSec}s ago)"
                                    } else {
                                        "Pulse [Unavailable]: Waiting for valid sample."
                                    }
                                }
                                VitalValidity.COLLECTING ->
                                    "Pulse [Collecting • 12s window]: ${pulse.statusReason}"
                                VitalValidity.STALE ->
                                    "Pulse [Stale]: ${pulse.statusReason}"
                                VitalValidity.UNAVAILABLE ->
                                    "Pulse [Unavailable]: ${pulse.statusReason}"
                            }

                            val hintLine = presageState.validationHint?.let { "\nSensor guide: $it" } ?: ""
                            val fpsWarningLine = if (isFpsError) {
                                "\nCamera FPS below 25: Increase room/front light so exposure stays fast."
                            } else {
                                ""
                            }
                            "$bLine$avgLine\n$pLine$hintLine$fpsWarningLine"
                        }
                    }
                    Text(
                        text = vitalsLine,
                        color = Color(0xFFFDF3E9),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                // Spoken instructor cue indicator
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xBF281D18),
                ) {
                    val coachLine = uiState.lastCoachPrompt?.let { "Coach: \"$it\"" }
                        ?: "Coach: ${if (voiceEnabled) "Spoken coaching active" else "Muted"}"
                    Text(
                        text = coachLine,
                        color = Color(0xFFFCE2CE),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Bottom live instructor card: Single clear cue + Ready / Adjust / Hold / Cannot assess
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xE6281D18),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val assessment = uiState.latestAssessment
                        val isTransitioning = uiState.session.state == SessionState.TRANSITIONING
                        val stateLabel = when {
                            isTransitioning -> "Ready"
                            assessment?.cueStatus == CueStatus.GOOD_VISIBILITY -> "Hold"
                            assessment?.cueStatus == CueStatus.ADJUST_GENTLY -> "Adjust"
                            else -> "Cannot assess"
                        }
                        val stateColor = when (stateLabel) {
                            "Ready" -> Color(0xFFF6BD60)
                            "Hold" -> Color(0xFF95D5B2)
                            "Adjust" -> Color(0xFFFFB076)
                            else -> Color(0xFFE5989B)
                        }
                        val primaryMessage = when {
                            isTransitioning ->
                                currentStep?.pose?.spokenStepCommand ?: "Take your position smoothly."
                            assessment?.cueStatus == CueStatus.CANNOT_ASSESS || assessment == null ->
                                assessment?.primaryCue
                                    ?: "I can't assess this angle yet. Adjust your position so your body is visible."
                            else ->
                                assessment.primaryCue
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stateLabel,
                                color = stateColor,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            if (stateLabel == "Hold") {
                                Text(
                                    text = "Within alignment heuristic",
                                    color = Color(0xFFD9C7B8),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        Text(
                            text = primaryMessage,
                            color = Color(0xFFFDF3E9),
                            style = MaterialTheme.typography.bodyLarge,
                        )

                        val activeTip = uiState.currentImprovementTip.ifBlank {
                            currentStep?.pose?.coachingTips?.firstOrNull().orEmpty()
                        }
                        if (activeTip.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Tip: $activeTip",
                                    color = Color(0xFFFCE2CE),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onRequestNextTip) {
                                    Text("Next tip", color = Color(0xFFFFB076))
                                }
                            }
                        }
                        if (hasPhysicalConsiderations && currentStep != null) {
                            Text(
                                text = currentStep.pose.gentleConsiderationNote,
                                color = Color(0xFFE8D8CA),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (nextStep != null) {
                            Text(
                                text = "Next: ${nextStep.pose.sanskritName} (${nextStep.pose.englishName})",
                                color = Color(0xFFD2BFB0),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                if (uiState.session.state == SessionState.PAUSED || uiState.session.state == SessionState.APP_BACKGROUND) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Resume Practice")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onSkipPose,
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xDDFDF3E9), RoundedCornerShape(24.dp)),
                    ) {
                        Text("Skip")
                    }
                    OutlinedButton(
                        onClick = {
                            if (uiState.session.state == SessionState.PAUSED) onResume() else onPause()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xDDFDF3E9), RoundedCornerShape(24.dp)),
                    ) {
                        Text(if (uiState.session.state == SessionState.PAUSED) "Resume" else "Pause")
                    }
                    Button(
                        onClick = onEndSession,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Stop")
                    }
                }

                Text(
                    text = "Stop immediately if you feel pain, dizziness, or discomfort.",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .background(Color(0x88000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
