package yoglow.yogaassistant.core.camera

import kotlinx.coroutines.flow.StateFlow

enum class CameraLens {
    FRONT,
    BACK,
}

data class CameraTelemetry(
    val active: Boolean = false,
    val lens: CameraLens = CameraLens.FRONT,
    val currentFps: Double = 0.0,
    val lowFpsWarning: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val lastError: String? = null,
)

/**
 * Rolling FPS estimator over a 2-second window. Never fabricates or clamps FPS upward.
 */
class FpsMeter(
    private val windowNs: Long = 2_000_000_000L,
    private val lowFpsThreshold: Double = 24.0,
) {
    private val timestampsNs = ArrayDeque<Long>()

    @Synchronized
    fun recordFrame(timestampNs: Long): Pair<Double, Boolean> {
        timestampsNs.addLast(timestampNs)
        val cutoff = timestampNs - windowNs
        while (timestampsNs.isNotEmpty() && timestampsNs.first() < cutoff) {
            timestampsNs.removeFirst()
        }
        if (timestampsNs.size < 2) {
            return 0.0 to false
        }
        val spanNs = (timestampsNs.last() - timestampsNs.first()).coerceAtLeast(1L)
        val fps = ((timestampsNs.size - 1) * 1_000_000_000.0) / spanNs.toDouble()
        val isLow = timestampsNs.size >= 10 && fps < lowFpsThreshold
        return fps to isLow
    }

    @Synchronized
    fun reset() {
        timestampsNs.clear()
    }
}

interface CameraFrameSource {
    val cameraTelemetry: StateFlow<CameraTelemetry>
    fun stopCamera()
}
