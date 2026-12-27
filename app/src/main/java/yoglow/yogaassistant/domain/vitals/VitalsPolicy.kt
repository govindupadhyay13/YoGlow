package yoglow.yogaassistant.domain.vitals

/**
 * Product quality gate applied to real Presage SDK samples.
 * Confidence thresholds are heuristic product quality gates aligned with
 * SmartSpectra model cards, NOT clinical validation claims.
 */
data class VitalsQualityConfig(
    val breathingConfidenceThreshold: Int = VitalMetric.BREATHING_RATE.defaultConfidenceThreshold,
    val pulseConfidenceThreshold: Int = VitalMetric.PULSE_RATE.defaultConfidenceThreshold,
    val staleAfterMs: Long = 15_000L,
)

data class VitalDisplayState(
    val metric: VitalMetric,
    val validity: VitalValidity,
    val validSample: VitalSample?,
    val statusReason: String,
    val elapsedCaptureMs: Long,
    val sampleAgeMs: Long?,
    val rawConfidence: Int?,
    val rawStable: Boolean?,
)

object VitalsPolicy {

    fun evaluate(
        metric: VitalMetric,
        rawValue: Double?,
        rawConfidence: Int?,
        rawStable: Boolean?,
        capturedAtMonotonicUs: Long?,
        receivedAtEpochMs: Long?,
        validationCode: String?,
        isCaptureActive: Boolean,
        elapsedCaptureMs: Long,
        nowEpochMs: Long,
        config: VitalsQualityConfig = VitalsQualityConfig(),
    ): VitalDisplayState {
        val threshold = when (metric) {
            VitalMetric.BREATHING_RATE -> config.breathingConfidenceThreshold
            VitalMetric.PULSE_RATE -> config.pulseConfidenceThreshold
        }
        val sampleAgeMs = receivedAtEpochMs?.let { (nowEpochMs - it).coerceAtLeast(0L) }

        if (!isCaptureActive) {
            if (rawValue != null &&
                receivedAtEpochMs != null &&
                rawStable == true &&
                (rawConfidence ?: 0) >= threshold
            ) {
                val retained = VitalSample(
                    metric = metric,
                    value = rawValue,
                    unit = metric.unit,
                    source = MetricSource.PRESAGE,
                    capturedAtMonotonicUs = capturedAtMonotonicUs,
                    receivedAtEpochMs = receivedAtEpochMs,
                    confidence = rawConfidence,
                    stable = rawStable,
                    validationCode = validationCode,
                    validity = VitalValidity.STALE,
                )
                return VitalDisplayState(
                    metric = metric,
                    validity = VitalValidity.STALE,
                    validSample = retained,
                    statusReason = "Last valid reading (capture stopped)",
                    elapsedCaptureMs = elapsedCaptureMs,
                    sampleAgeMs = sampleAgeMs,
                    rawConfidence = rawConfidence,
                    rawStable = rawStable,
                )
            }
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.UNAVAILABLE,
                validSample = null,
                statusReason = "Measurement not running",
                elapsedCaptureMs = 0L,
                sampleAgeMs = null,
                rawConfidence = null,
                rawStable = null,
            )
        }

        if (elapsedCaptureMs < metric.analysisWindowMs) {
            val remainingSec = ((metric.analysisWindowMs - elapsedCaptureMs + 999L) / 1000L).coerceAtLeast(1L)
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.COLLECTING,
                validSample = null,
                statusReason = "Collecting signal (${remainingSec}s remaining in ${metric.analysisWindowMs / 1000}s window)",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = sampleAgeMs,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        if (rawValue == null || receivedAtEpochMs == null) {
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.COLLECTING,
                validSample = null,
                statusReason = "Waiting for Presage measurement",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = null,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        if (rawConfidence == null || rawConfidence <= 0) {
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.COLLECTING,
                validSample = null,
                statusReason = "Collecting signal",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = sampleAgeMs,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        if (sampleAgeMs != null && sampleAgeMs > config.staleAfterMs) {
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.STALE,
                validSample = null,
                statusReason = "Reading timed out — waiting for new Presage sample",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = sampleAgeMs,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        if (rawStable != true) {
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.UNAVAILABLE,
                validSample = null,
                statusReason = "Signal unstable — keep camera and body still",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = sampleAgeMs,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        if (rawConfidence < threshold) {
            return VitalDisplayState(
                metric = metric,
                validity = VitalValidity.UNAVAILABLE,
                validSample = null,
                statusReason = "Signal quality insufficient",
                elapsedCaptureMs = elapsedCaptureMs,
                sampleAgeMs = sampleAgeMs,
                rawConfidence = rawConfidence,
                rawStable = rawStable,
            )
        }

        val validSample = VitalSample(
            metric = metric,
            value = rawValue,
            unit = metric.unit,
            source = MetricSource.PRESAGE,
            capturedAtMonotonicUs = capturedAtMonotonicUs,
            receivedAtEpochMs = receivedAtEpochMs,
            confidence = rawConfidence,
            stable = true,
            validationCode = validationCode,
            validity = VitalValidity.VALID,
        )
        return VitalDisplayState(
            metric = metric,
            validity = VitalValidity.VALID,
            validSample = validSample,
            statusReason = "Measured by Presage SmartSpectra",
            elapsedCaptureMs = elapsedCaptureMs,
            sampleAgeMs = sampleAgeMs,
            rawConfidence = rawConfidence,
            rawStable = true,
        )
    }
}

/**
 * Coalesces repeated identical Presage validation hints to prevent rapid frame-to-frame flicker.
 */
class ValidationHintDebouncer(
    private val minRepeatIntervalMs: Long = 2_000L,
) {
    private var lastCode: String? = null
    private var lastEmitMs: Long = Long.MIN_VALUE

    fun accept(code: String?, hint: String?, nowMs: Long): Pair<String, String>? {
        if (code == null) return null
        val normalizedHint = hint?.takeIf { it.isNotBlank() } ?: code.replace('_', ' ')
        val changed = code != lastCode
        val cooldownElapsed = lastEmitMs == Long.MIN_VALUE || (nowMs - lastEmitMs) >= minRepeatIntervalMs
        if (changed || cooldownElapsed) {
            lastCode = code
            lastEmitMs = nowMs
            return code to normalizedHint
        }
        return null
    }

    fun reset() {
        lastCode = null
        lastEmitMs = Long.MIN_VALUE
    }
}
