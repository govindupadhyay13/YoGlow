package yoglow.yogaassistant.integration.mediapipe

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import yoglow.yogaassistant.domain.pose.PoseAnalyzer
import yoglow.yogaassistant.domain.pose.PoseFrame
import yoglow.yogaassistant.domain.pose.PoseLandmark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MediaPipe Pose Landmarker adapter configured for single-person LIVE_STREAM inference.
 * Keeps segmentation masks disabled to preserve CPU/GPU headroom for Presage SmartSpectra.
 */
class MediaPipePoseAnalyzer(
    private val context: Context,
    private val modelAssetPath: String = "pose_landmarker_lite.task",
) : PoseAnalyzer {

    private companion object {
        const val TAG = "MediaPipePoseAnalyzer"
        const val MIN_DETECTION_CONFIDENCE = 0.5f
        const val MIN_TRACKING_CONFIDENCE = 0.5f
        const val MIN_PRESENCE_CONFIDENCE = 0.5f
    }

    private var poseLandmarker: PoseLandmarker? = null
    private val inferenceInFlight = AtomicBoolean(false)

    @Volatile
    private var lastFrameWidth: Int = 0

    @Volatile
    private var lastFrameHeight: Int = 0

    @Volatile
    private var lastMirrored: Boolean = false

    @Volatile
    private var lastSubmittedStartMs: Long = 0L

    private val _latestPoseFrame = MutableStateFlow<PoseFrame?>(null)
    override val latestPoseFrame: StateFlow<PoseFrame?> = _latestPoseFrame.asStateFlow()

    private val _analyzerError = MutableStateFlow<String?>(null)
    override val analyzerError: StateFlow<String?> = _analyzerError.asStateFlow()

    @Synchronized
    override fun initialize(): Boolean {
        if (poseLandmarker != null) return true
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(modelAssetPath)
                .setDelegate(Delegate.CPU)
                .build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(MIN_DETECTION_CONFIDENCE)
                .setMinTrackingConfidence(MIN_TRACKING_CONFIDENCE)
                .setMinPosePresenceConfidence(MIN_PRESENCE_CONFIDENCE)
                .setOutputSegmentationMasks(false)
                .setResultListener(::onResult)
                .setErrorListener(::onError)
                .build()

            poseLandmarker = PoseLandmarker.createFromOptions(context, options)
            _analyzerError.value = null
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize MediaPipe PoseLandmarker", t)
            _analyzerError.value = "Pose model initialization failed: ${t.message ?: "unknown error"}"
            false
        }
    }

    override fun isBusy(): Boolean = inferenceInFlight.get()

    override fun analyzeBitmap(bitmap: Bitmap, timestampMs: Long, mirrored: Boolean) {
        val landmarker = poseLandmarker ?: return
        if (!inferenceInFlight.compareAndSet(false, true)) {
            return
        }
        try {
            lastFrameWidth = bitmap.width
            lastFrameHeight = bitmap.height
            lastMirrored = mirrored
            lastSubmittedStartMs = SystemClock.uptimeMillis()
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, timestampMs)
        } catch (t: Throwable) {
            inferenceInFlight.set(false)
            _analyzerError.value = "Pose inference failed: ${t.message ?: "unknown error"}"
        }
    }

    private fun onResult(result: PoseLandmarkerResult, @Suppress("UNUSED_PARAMETER") input: com.google.mediapipe.framework.image.MPImage) {
        inferenceInFlight.set(false)
        val inferenceTime = (SystemClock.uptimeMillis() - lastSubmittedStartMs).coerceAtLeast(0L)
        val person = result.landmarks().firstOrNull()
        if (person == null) {
            _latestPoseFrame.value = PoseFrame(
                landmarks = emptyList(),
                frameWidth = lastFrameWidth,
                frameHeight = lastFrameHeight,
                timestampMs = result.timestampMs(),
                inferenceTimeMs = inferenceTime,
                mirrored = lastMirrored,
            )
            return
        }

        val mapped = person.mapIndexed { idx, lm ->
            PoseLandmark(
                index = idx,
                x = lm.x(),
                y = lm.y(),
                z = lm.z(),
                visibility = lm.visibility().orElse(0f),
                presence = lm.presence().orElse(0f),
            )
        }
        _latestPoseFrame.value = PoseFrame(
            landmarks = mapped,
            frameWidth = lastFrameWidth,
            frameHeight = lastFrameHeight,
            timestampMs = result.timestampMs(),
            inferenceTimeMs = inferenceTime,
            mirrored = lastMirrored,
        )
    }

    private fun onError(error: RuntimeException) {
        inferenceInFlight.set(false)
        _analyzerError.value = error.message ?: "MediaPipe runtime error"
    }

    @Synchronized
    override fun close() {
        inferenceInFlight.set(false)
        runCatching { poseLandmarker?.close() }
        poseLandmarker = null
        _latestPoseFrame.value = null
    }
}
