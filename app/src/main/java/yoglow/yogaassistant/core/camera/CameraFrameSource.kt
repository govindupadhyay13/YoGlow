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
        preferredFps: Int = 30,
        minimumSustainedFps: Int = 25,
    ): FpsBounds? {
        if (available.isEmpty()) return null

        // 1. Prefer a range containing preferredFps (30) with the highest lower bound
        // (so [30, 30] beats [24, 30] beats [5, 30]), and smaller upper bound on ties.
        val containingTarget = available.filter { it.lower <= preferredFps && it.upper >= preferredFps }
        if (containingTarget.isNotEmpty()) {
            return containingTarget.maxWithOrNull(
                compareBy<FpsBounds> { it.lower }.thenBy { -it.upper },
            )
        }

        // 2. Otherwise prefer any range guaranteed >= minimumSustainedFps with lowest ceiling
        // (avoid jumping to 60+ fps indoors if a closer range exists).
        val sustainedHigh = available.filter { it.lower >= minimumSustainedFps }
        if (sustainedHigh.isNotEmpty()) {
            return sustainedHigh.minWithOrNull(
                compareBy<FpsBounds> { it.lower }.thenBy { it.upper },
            )
        }

        // 3. Fallback: pick range with highest upper then highest lower bound.
        return available.maxWithOrNull(
            compareBy<FpsBounds> { it.upper }.thenBy { it.lower },
        )
    }
}

/**
 * Rolling FPS estimator over a 2-second window. Never fabricates or clamps FPS upward.
 */
class FpsMeter(
    private val windowNs: Long = 2_000_000_000L,
    private val lowFpsThreshold: Double = 25.0,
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
        val isLow = timestampsNs.size >= 15 && fps < lowFpsThreshold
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
