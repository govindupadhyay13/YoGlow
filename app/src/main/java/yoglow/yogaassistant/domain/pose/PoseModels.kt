package yoglow.yogaassistant.domain.pose

/**
 * Canonical MediaPipe 33-landmark indices used by the rule-based yoga geometry engine.
 */
object LandmarkIndex {
    const val NOSE = 0
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13
    const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29
    const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31
    const val RIGHT_FOOT_INDEX = 32
}

data class PoseLandmark(
    val index: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val visibility: Float,
    val presence: Float,
) {
    fun isReliable(minVisibility: Float = 0.5f, minPresence: Float = 0.5f): Boolean =
        visibility >= minVisibility && presence >= minPresence
}

data class PoseFrame(
    val landmarks: List<PoseLandmark>,
    val frameWidth: Int,
    val frameHeight: Int,
    val timestampMs: Long,
    val inferenceTimeMs: Long,
    val mirrored: Boolean,
) {
    fun landmarkOrNull(index: Int): PoseLandmark? = landmarks.getOrNull(index)
}

interface PoseAnalyzer {
    val latestPoseFrame: kotlinx.coroutines.flow.StateFlow<PoseFrame?>
    val analyzerError: kotlinx.coroutines.flow.StateFlow<String?>
    fun initialize(): Boolean
    fun isBusy(): Boolean
    fun analyzeBitmap(bitmap: android.graphics.Bitmap, timestampMs: Long, mirrored: Boolean)
    fun close()
}
