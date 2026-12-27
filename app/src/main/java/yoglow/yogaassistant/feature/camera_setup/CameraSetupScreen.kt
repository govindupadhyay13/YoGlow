package yoglow.yogaassistant.feature.camera_setup

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import yoglow.yogaassistant.core.camera.CameraLens
import yoglow.yogaassistant.core.camera.CameraTelemetry
import yoglow.yogaassistant.core.permissions.CameraPermissionHelper
import yoglow.yogaassistant.domain.pose.FramingCheckResult
import yoglow.yogaassistant.domain.pose.FramingMode
import yoglow.yogaassistant.domain.pose.PoseFrame
import yoglow.yogaassistant.feature.session.SkeletonOverlay
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraSetupScreen(
    framingMode: FramingMode,
    poseFrame: PoseFrame?,
    framingCheck: FramingCheckResult,
    cameraTelemetry: CameraTelemetry,
    presageSnapshot: PresageStatusSnapshot,
    selectedLens: CameraLens,
    onSwitchLens: () -> Unit,
    onStartCameraPreview: (androidx.lifecycle.LifecycleOwner, PreviewView, CameraLens) -> Unit,
    onStopCameraPreview: () -> Unit,
    onContinueToBriefing: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember { mutableStateOf(CameraPermissionHelper.hasCameraPermission(context)) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var consecutiveFramedSinceMs by remember { mutableLongStateOf(0L) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    LaunchedEffect(framingCheck.allRequiredVisible) {
        if (framingCheck.allRequiredVisible) {
            if (consecutiveFramedSinceMs == 0L) {
                consecutiveFramedSinceMs = System.currentTimeMillis()
            }
        } else {
            consecutiveFramedSinceMs = 0L
        }
    }

    LaunchedEffect(hasPermission, selectedLens, previewViewRef) {
        val pv = previewViewRef
        if (hasPermission && pv != null) {
            onStartCameraPreview(lifecycleOwner, pv, selectedLens)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopCameraPreview()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Camera Setup & Framing") },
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
                text = if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                    "Place your phone on a stable surface. Move closer so your face and upper chest are in view."
                } else {
                    "Place your phone on a stable surface. Step back until your full body is visible."
                },
                style = MaterialTheme.typography.titleMedium,
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Camera distance & measurement windows", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                            "Seated distance lets MediaPipe observe shoulder/torso alignment while giving Presage SmartSpectra a closer stationary face and upper-chest view (30s breathing window, 12s pulse window)."
                        } else {
                            "Full-body distance lets MediaPipe observe 2D joint alignment across your mat. Presage may be unavailable this far back, so an optional closer still recovery check is offered afterward."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (!hasPermission) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Camera permission needed",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Camera frames are analysed locally for pose geometry and, if enabled, Presage measurements. Camera-dependent guidance cannot run without permission.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!permissionDeniedOnce) {
                                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                    Text("Allow camera")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null),
                                        )
                                        context.startActivity(intent)
                                    },
                                ) {
                                    Text("Open App Settings")
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp),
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
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(
                            width = 4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)),
                        )
                        val guideColor = if (framingCheck.allRequiredVisible) {
                            Color(0xFF2D6A4F)
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        }
                        if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                            drawRoundRect(
                                color = guideColor,
                                topLeft = Offset(size.width * 0.16f, size.height * 0.10f),
                                size = Size(size.width * 0.68f, size.height * 0.72f),
                                cornerRadius = CornerRadius(28f, 28f),
                                style = stroke,
                            )
                        } else {
                            drawRoundRect(
                                color = guideColor,
                                topLeft = Offset(size.width * 0.14f, size.height * 0.06f),
                                size = Size(size.width * 0.72f, size.height * 0.88f),
                                cornerRadius = CornerRadius(24f, 24f),
                                style = stroke,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onSwitchLens) {
                        Text(if (selectedLens == CameraLens.FRONT) "Switch to Back Camera" else "Switch to Front Camera")
                    }
                    val fpsLabel = if (cameraTelemetry.currentFps > 0.0) {
                        val resTag = if (cameraTelemetry.frameWidth > 0 && cameraTelemetry.frameHeight > 0) {
                            "${cameraTelemetry.frameWidth}x${cameraTelemetry.frameHeight} • "
                        } else {
                            ""
                        }
                        val targetTag = cameraTelemetry.targetFpsRangeLabel?.let { " • AE $it" } ?: ""
                        "$resTag%.1f FPS%s".format(cameraTelemetry.currentFps, targetTag)
                    } else {
                        "Measuring FPS..."
                    }
                    Text(
                        text = fpsLabel,
                        color = if (cameraTelemetry.lowFpsWarning) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (cameraTelemetry.lowFpsWarning) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Text(
                            text = "Camera feed is below 25 FPS (%.1f FPS). Dim indoor lighting causes camera exposure to slow down even on 60Hz/60fps phones. Add bright front light so Presage keeps >=25 FPS.".format(cameraTelemetry.currentFps),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val title = if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                            "Seated Face & Chest Checklist (MediaPipe)"
                        } else {
                            "Full-Body Framing Checklist (MediaPipe)"
                        }
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(framingCheck.statusMessage, style = MaterialTheme.typography.bodyMedium)
                        val checklist = if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                            listOf("Face / head", "Shoulders", "Upper chest & torso", "Arms / hands")
                        } else {
                            listOf("Head", "Shoulders", "Elbows & wrists", "Hips", "Knees", "Ankles & feet")
                        }
                        checklist.forEach { item ->
                            val ok = poseFrame != null && poseFrame.landmarks.isNotEmpty() && item !in framingCheck.missingChecklistItems
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(item, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Presage Sensor Readiness", style = MaterialTheme.typography.titleMedium)
                        val presageNote = when {
                            !presageSnapshot.credentialsConfigured ->
                                "Presage credentials not configured. Posture coaching stays active; readings will show unavailable."
                            presageSnapshot.validationHint != null ->
                                "Presage guidance: ${presageSnapshot.validationHint}"
                            else ->
                                if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                                    "Ready for stationary seated capture when face & upper chest stay clear (30s breathing, 12s pulse, >=25 FPS camera stream)."
                                } else {
                                    "Presage is typically unavailable at full-body distance. Posture coaching continues normally; take the still recovery check afterward if desired."
                                }
                        }
                        Text(presageNote, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Lighting tip: Face even front light and keep camera steady so exposure stays >=25–30 FPS.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Button(
                    onClick = onContinueToBriefing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        if (framingCheck.allRequiredVisible) {
                            if (framingMode == FramingMode.SEATED_UPPER_BODY) {
                                "Face & chest ready — Continue"
                            } else {
                                "Full body ready — Continue"
                            }
                        } else {
                            "Continue to Session Briefing"
                        },
                    )
                }
            }
        }
    }
}
