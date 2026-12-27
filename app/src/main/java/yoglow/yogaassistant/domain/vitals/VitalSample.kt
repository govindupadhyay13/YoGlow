package yoglow.yogaassistant.domain.vitals

/**
 * Physiological metrics requested from Presage SmartSpectra.
 * Breathing is the primary metric for this wellness app; pulse is secondary.
 */
enum class VitalMetric(
    val displayName: String,
    val unit: String,
    val analysisWindowMs: Long,
    val defaultConfidenceThreshold: Int,
) {
    BREATHING_RATE(
        displayName = "Breathing rate",
        unit = "breaths/min",
        analysisWindowMs = 30_000L,
        defaultConfidenceThreshold = 45,
    ),
    PULSE_RATE(
        displayName = "Pulse rate",
        unit = "bpm",
        analysisWindowMs = 12_000L,
        defaultConfidenceThreshold = 40,
    ),
}

enum class MetricSource {
    PRESAGE,
}

enum class VitalValidity {
    COLLECTING,
    VALID,
    UNAVAILABLE,
    STALE,
}

/**
 * Single physiological sample strictly traceable to a Presage SDK metric payload.
 * Production code must never instantiate this from synthetic, interpolated, or cached estimates.
 */
data class VitalSample(
    val metric: VitalMetric,
    val value: Double,
    val unit: String,
    val source: MetricSource,
    val capturedAtMonotonicUs: Long?,
    val receivedAtEpochMs: Long,
    val confidence: Int?,
    val stable: Boolean?,
    val validationCode: String?,
    val validity: VitalValidity,
)
