package yoglow.yogaassistant.core.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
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
 * Single CameraX pipeline fanning out the original full, uncropped YUV_420_888 frame to:
 *  1) Presage SmartSpectra CustomInput (when active)
 *  2) MediaPipe Pose Landmarker (throttled when idle)
 * Preserves ImageProxy ownership: closed strictly after both consumers complete.
 */
class CameraXFramePipeline(
    private val context: Context,
    private val poseAnalyzer: PoseAnalyzer,
    private val vitalsProvider: VitalsProvider,
) : CameraFrameSource {

    private companion object {
        const val TAG = "CameraXFramePipeline"
        const val MIN_ROI_DIMENSION_PX = 160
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

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: CameraLens,
    ) {
        provider.unbindAll()
        fpsMeter.reset()

        val selector = when (lens) {
            CameraLens.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
            CameraLens.BACK -> CameraSelector.DEFAULT_BACK_CAMERA
        }

        val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val previewUseCase = Preview.Builder()
            .setTargetRotation(rotation)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val analysisUseCase = ImageAnalysis.Builder()
            .setTargetRotation(rotation)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        poseAnalyzer.initialize()

        analysisUseCase.setAnalyzer(serialExecutor) { imageProxy ->
            processFrame(imageProxy)
        }

        preview = previewUseCase
        imageAnalysis = analysisUseCase
        provider.bindToLifecycle(lifecycleOwner, selector, previewUseCase, analysisUseCase)
        _cameraTelemetry.value = CameraTelemetry(
            active = true,
            lens = lens,
            lastError = null,
        )
    }

    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val timestampNs = imageProxy.imageInfo.timestamp
            val (fps, lowFps) = fpsMeter.recordFrame(timestampNs)
            val isMirrored = activeLens == CameraLens.FRONT

            if (forwardFramesToPresage) {
                if (!experimentalRoiMode) {
                    vitalsProvider.submitFullCameraFrame(imageProxy)
                }
            }

            if (!poseAnalyzer.isBusy() || (forwardFramesToPresage && experimentalRoiMode)) {
                val upright = toUprightBitmap(imageProxy, mirrorX = isMirrored)
                if (upright != null) {
                    _cameraTelemetry.value = _cameraTelemetry.value.copy(
                        active = true,
                        lens = activeLens,
                        currentFps = fps,
                        lowFpsWarning = lowFps,
                        frameWidth = upright.width,
                        frameHeight = upright.height,
                    )

                    if (forwardFramesToPresage && experimentalRoiMode) {
                        submitExperimentalFaceChestRoi(upright, timestampNs / 1_000L)
                    }

                    if (!poseAnalyzer.isBusy()) {
                        poseAnalyzer.analyzeBitmap(
                            bitmap = upright,
                            timestampMs = android.os.SystemClock.uptimeMillis(),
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
