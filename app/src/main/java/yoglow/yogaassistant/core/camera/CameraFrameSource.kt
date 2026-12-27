package yoglow.yogaassistant.core.camera

import kotlinx.coroutines.flow.StateFlow

enum class CameraLens {
    FRONT,
    BACK,
}

data class FpsBounds(
    val lower: Int,
    val upper: Int,
) {
    override fun toString(): String = "[$lower, $upper]"
}

data class CameraTelemetry(
    val active: Boolean = false,
    val lens: CameraLens = CameraLens.FRONT,
    val currentFps: Double = 0.0,
    val lowFpsWarning: Boolean = false,
    val targetFpsRangeLabel: String? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val lastError: String? = null,
)

/**
 * Selects the optimal Camera2 AE target FPS range for Presage SmartSpectra (>= 25 FPS minimum,
 * 30 FPS target) so indoor auto-exposure does not lower capture cadence below 25 FPS even on
 * 60Hz/60fps phones.
 */
object CameraFpsRangeSelector {

    fun selectOptimalRange(
        available: List<FpsBounds>,
        preferredFps: Int = 60,
        minimumSustainedFps: Int = 25,
    ): FpsBounds? {
        if (available.isEmpty()) return null

        // 1. Prefer a range supporting preferredFps (60 fps for 1080p hardware) with the highest lower bound.
        val containingTarget = available.filter { it.lower <= preferredFps && it.upper >= preferredFps }
        if (containingTarget.isNotEmpty()) {
            return containingTarget.maxWithOrNull(
                compareBy<FpsBounds> { it.lower }.thenBy { -it.upper },
            )
        }

        // 2. Otherwise prefer ranges where minimum FPS never dips below 25 FPS (e.g., [30, 30]).
        val sustainedHigh = available.filter { it.lower >= minimumSustainedFps }
        if (sustainedHigh.isNotEmpty()) {
            return sustainedHigh.maxWithOrNull(
                compareBy<FpsBounds> { it.upper }.thenBy { it.lower },
            )
        }

        // 3. Otherwise among ranges reaching >= 25 FPS ceiling, pick highest lower bound (e.g., [24, 30]).
        val ceilingHigh = available.filter { it.upper >= minimumSustainedFps }
        if (ceilingHigh.isNotEmpty()) {
            return ceilingHigh.maxWithOrNull(
                compareBy<FpsBounds> { it.lower }.thenBy { it.upper },
            )
        }

        return available.maxWithOrNull(
            compareBy<FpsBounds> { it.upper }.thenBy { it.lower },
        )
    }
}

/**
 * Rolling FPS estimator over a 2-second window.
 * Ignores initial sensor/3A startup frames so HAL warmup does not pollute the rolling window
 * or flash false low-FPS warnings during the first ~2.5 seconds of capture.
 */
class FpsMeter(
    private val windowNs: Long = 2_000_000_000L,
    private val lowFpsThreshold: Double = 25.0,
    private val warmupFramesToSkip: Int = 10,
    private val minFramesForWarning: Int = 75,
) {
    private val timestampsNs = ArrayDeque<Long>()
    private var totalFramesSeen: Int = 0

    @Synchronized
    fun recordFrame(timestampNs: Long): Pair<Double, Boolean> {
        totalFramesSeen++
        if (totalFramesSeen <= warmupFramesToSkip) {
            // Keep only the last warmup frame so the first measured interval has a clean anchor.
            if (totalFramesSeen == warmupFramesToSkip) {
                timestampsNs.clear()
                timestampsNs.addLast(timestampNs)
            }
            return 0.0 to false
        }

        timestampsNs.addLast(timestampNs)
        val cutoff = timestampNs - windowNs
        while (timestampsNs.isNotEmpty() && timestampsNs.first() < cutoff) {
            timestampsNs.removeFirst()
        }
        if (timestampsNs.size < 5) {
            return 0.0 to false
        }
        val spanNs = (timestampsNs.last() - timestampsNs.first()).coerceAtLeast(1L)
        val fps = ((timestampsNs.size - 1) * 1_000_000_000.0) / spanNs.toDouble()
        val isLow = totalFramesSeen >= minFramesForWarning && timestampsNs.size >= 15 && fps < lowFpsThreshold
        return fps to isLow
    }

    @Synchronized
    fun reset() {
        timestampsNs.clear()
        totalFramesSeen = 0
    }
}

interface CameraFrameSource {
    val cameraTelemetry: StateFlow<CameraTelemetry>
    fun stopCamera()
}
