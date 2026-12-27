package yoglow.yogaassistant.core.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import yoglow.yogaassistant.domain.pose.LandmarkIndex
import yoglow.yogaassistant.domain.pose.PoseAnalyzer
import yoglow.yogaassistant.integration.presage.VitalsProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Single CameraX pipeline fanning out full, uncropped YUV_420_888 frames to:
 *  1) Presage SmartSpectra CustomInput (at locked >= 25-30 FPS target via Camera2Interop)
 *  2) MediaPipe Pose Landmarker (throttled so YUV->Bitmap conversion never starves Presage cadence)
 * Preserves ImageProxy ownership: closed strictly after active consumers finish.
 */
class CameraXFramePipeline(
    private val context: Context,
    private val poseAnalyzer: PoseAnalyzer,
    private val vitalsProvider: VitalsProvider,
) : CameraFrameSource {

    private companion object {
        const val TAG = "CameraXFramePipeline"
        const val MIN_ROI_DIMENSION_PX = 160
        const val POSE_WARMUP_MS = 2_500L
        const val POSE_INTERVAL_DURING_WARMUP_MS = 200L // ~5 Hz while 3A + Presage initialize
        const val POSE_INTERVAL_WITH_PRESAGE_MS = 110L   // ~9 Hz: keeps serial worker free for 30 FPS Presage
        const val POSE_INTERVAL_POSE_ONLY_MS = 45L       // ~22 Hz during framing & non-Presage flow
        val TARGET_ANALYSIS_SIZE = Size(720, 1280)
    }

    private val serialExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "YogaCameraSerialWorker")
    }
    private val fpsMeter = FpsMeter()

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var preview: Preview? = null

    @Volatile
    var forwardFramesToPresage: Boolean = false

    @Volatile
    var experimentalRoiMode: Boolean = false

    @Volatile
    private var activeLens: CameraLens = CameraLens.FRONT

    @Volatile
    private var lastPoseSampleMs: Long = 0L

    @Volatile
    private var pipelineStartedUptimeMs: Long = 0L

    @Volatile
    private var activeFpsRangeLabel: String? = null

    private val _cameraTelemetry = MutableStateFlow(CameraTelemetry())
    override val cameraTelemetry: StateFlow<CameraTelemetry> = _cameraTelemetry.asStateFlow()

    fun startCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: CameraLens,
    ) {
        activeLens = lens
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    bindUseCases(provider, lifecycleOwner, previewView, lens)
                } catch (t: Throwable) {
                    Log.e(TAG, "Camera initialization failed", t)
                    _cameraTelemetry.value = _cameraTelemetry.value.copy(
                        active = false,
                        lastError = t.message ?: "Camera initialization failed",
                    )
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: CameraLens,
    ) {
        provider.unbindAll()
        fpsMeter.reset()
        lastPoseSampleMs = 0L
        pipelineStartedUptimeMs = SystemClock.uptimeMillis()

        val selector = when (lens) {
            CameraLens.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
            CameraLens.BACK -> CameraSelector.DEFAULT_BACK_CAMERA
        }

        val optimalFpsRange = resolveTargetFpsRange(provider, selector)
        activeFpsRangeLabel = optimalFpsRange?.toString()
        Log.i(TAG, "Binding $lens camera with AE target FPS range: ${activeFpsRangeLabel ?: "default"}")

        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    TARGET_ANALYSIS_SIZE,
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                ),
            )
            .build()

        val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val previewBuilder = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .setTargetRotation(rotation)
        Camera2Interop.Extender(previewBuilder).apply {
            setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            if (optimalFpsRange != null) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, optimalFpsRange)
            }
        }
        val previewUseCase = previewBuilder
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val analysisBuilder = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setTargetRotation(rotation)
            .setOutputImageRotationEnabled(true)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setImageQueueDepth(6)
        Camera2Interop.Extender(analysisBuilder).apply {
            setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            if (optimalFpsRange != null) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, optimalFpsRange)
            }
        }
        val analysisUseCase = analysisBuilder.build()

        serialExecutor.execute { poseAnalyzer.initialize() }

        analysisUseCase.setAnalyzer(serialExecutor) { imageProxy ->
            processFrame(imageProxy)
        }

        preview = previewUseCase
        imageAnalysis = analysisUseCase
        provider.bindToLifecycle(lifecycleOwner, selector, previewUseCase, analysisUseCase)
        _cameraTelemetry.value = CameraTelemetry(
            active = true,
            lens = lens,
            targetFpsRangeLabel = activeFpsRangeLabel,
            lastError = null,
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun resolveTargetFpsRange(
        provider: ProcessCameraProvider,
        selector: CameraSelector,
    ): Range<Int>? {
        val camInfo = runCatching {
            selector.filter(provider.availableCameraInfos).firstOrNull()
        }.getOrNull() ?: return Range(30, 30)

        val rawRanges = runCatching {
            Camera2CameraInfo.from(camInfo)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        }.getOrNull() ?: return Range(30, 30)

        val bounds = rawRanges.map { FpsBounds(it.lower, it.upper) }
        val chosen = CameraFpsRangeSelector.selectOptimalRange(bounds)
        return chosen?.let { Range(it.lower, it.upper) }
    }

    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val timestampNs = imageProxy.imageInfo.timestamp
            val (fps, lowFps) = fpsMeter.recordFrame(timestampNs)
            val isMirrored = activeLens == CameraLens.FRONT

            if (forwardFramesToPresage && !experimentalRoiMode) {
                vitalsProvider.submitFullCameraFrame(imageProxy)
            }

            val nowUptimeMs = SystemClock.uptimeMillis()
            val inStartupWarmup = (nowUptimeMs - pipelineStartedUptimeMs) < POSE_WARMUP_MS
            val poseIntervalMs = when {
                inStartupWarmup -> POSE_INTERVAL_DURING_WARMUP_MS
                forwardFramesToPresage -> POSE_INTERVAL_WITH_PRESAGE_MS
                else -> POSE_INTERVAL_POSE_ONLY_MS
            }
            val shouldSamplePose =
                (!poseAnalyzer.isBusy() && (nowUptimeMs - lastPoseSampleMs) >= poseIntervalMs) ||
                    (forwardFramesToPresage && experimentalRoiMode)

            if (shouldSamplePose) {
                lastPoseSampleMs = nowUptimeMs
                val upright = toUprightBitmap(imageProxy, mirrorX = isMirrored)
                if (upright != null) {
                    _cameraTelemetry.value = _cameraTelemetry.value.copy(
                        active = true,
                        lens = activeLens,
                        currentFps = fps,
                        lowFpsWarning = lowFps,
                        targetFpsRangeLabel = activeFpsRangeLabel,
                        frameWidth = upright.width,
                        frameHeight = upright.height,
                    )

                    if (forwardFramesToPresage && experimentalRoiMode) {
                        submitExperimentalFaceChestRoi(upright, timestampNs / 1_000L)
                    }

                    if (!poseAnalyzer.isBusy()) {
                        poseAnalyzer.analyzeBitmap(
                            bitmap = upright,
                            timestampMs = nowUptimeMs,
                            mirrored = isMirrored,
                        )
                    }
                    upright.recycle()
                }
            } else {
                _cameraTelemetry.value = _cameraTelemetry.value.copy(
                    active = true,
                    lens = activeLens,
                    currentFps = fps,
                    lowFpsWarning = lowFps,
                    targetFpsRangeLabel = activeFpsRangeLabel,
                    frameWidth = imageProxy.width,
                    frameHeight = imageProxy.height,
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Frame processing failed", t)
            _cameraTelemetry.value = _cameraTelemetry.value.copy(
                lastError = t.message ?: "Camera frame error",
            )
        } finally {
            imageProxy.close()
        }
    }

    private fun toUprightBitmap(imageProxy: ImageProxy, mirrorX: Boolean): Bitmap? {
        val base = runCatching { imageProxy.toBitmap() }.getOrNull() ?: return null
        val rotation = imageProxy.imageInfo.rotationDegrees
        if (rotation == 0 && !mirrorX) return base

        val matrix = Matrix().apply {
            if (rotation != 0) postRotate(rotation.toFloat())
            if (mirrorX) postScale(-1f, 1f)
        }
        val transformed = Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
        if (transformed !== base) base.recycle()
        return transformed
    }

    /**
     * Experimental branch only (disabled by default). Crops face + neck + upper chest from the
     * full-resolution upright frame without upscaling and submits via VideoFrame.Packed.
     */
    private fun submitExperimentalFaceChestRoi(upright: Bitmap, timestampUs: Long) {
        val pose = poseAnalyzer.latestPoseFrame.value ?: return
        val nose = pose.landmarkOrNull(LandmarkIndex.NOSE) ?: return
        val lShoulder = pose.landmarkOrNull(LandmarkIndex.LEFT_SHOULDER) ?: return
        val rShoulder = pose.landmarkOrNull(LandmarkIndex.RIGHT_SHOULDER) ?: return
        if (!nose.isReliable() || !lShoulder.isReliable() || !rShoulder.isReliable()) return

        val shoulderSpan = kotlin.math.abs(lShoulder.x - rShoulder.x).coerceAtLeast(0.12f)
        val centerX = ((lShoulder.x + rShoulder.x) * 0.5f + nose.x) * 0.5f
        val topNorm = (nose.y - shoulderSpan * 0.7f).coerceIn(0f, 1f)
        val bottomNorm = (maxOf(lShoulder.y, rShoulder.y) + shoulderSpan * 0.45f).coerceIn(0f, 1f)
        val halfW = (shoulderSpan * 0.85f).coerceAtLeast(0.15f)
        val leftNorm = (centerX - halfW).coerceIn(0f, 1f)
        val rightNorm = (centerX + halfW).coerceIn(0f, 1f)

        val x = (leftNorm * upright.width).roundToInt().coerceIn(0, upright.width - 1)
        val y = (topNorm * upright.height).roundToInt().coerceIn(0, upright.height - 1)
        val w = ((rightNorm - leftNorm) * upright.width).roundToInt().coerceAtMost(upright.width - x)
        val h = ((bottomNorm - topNorm) * upright.height).roundToInt().coerceAtMost(upright.height - y)
        if (w < MIN_ROI_DIMENSION_PX || h < MIN_ROI_DIMENSION_PX) return

        val crop = Bitmap.createBitmap(upright, x, y, w, h)
        val directBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        crop.copyPixelsToBuffer(directBuf)
        directBuf.rewind()
        crop.recycle()

        vitalsProvider.submitExperimentalRoiPackedRgba(directBuf, w, h, timestampUs)
    }

    override fun stopCamera() {
        forwardFramesToPresage = false
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        preview = null
        runCatching { cameraProvider?.unbindAll() }
        fpsMeter.reset()
        _cameraTelemetry.value = CameraTelemetry(active = false, lens = activeLens)
    }

    fun release() {
        stopCamera()
        poseAnalyzer.close()
        serialExecutor.shutdown()
    }
}
