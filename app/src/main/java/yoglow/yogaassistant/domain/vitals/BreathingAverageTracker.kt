package yoglow.yogaassistant.domain.vitals

import yoglow.yogaassistant.domain.yoga.YogaPose
import kotlin.math.roundToInt

enum class BreathingPacingDirection {
    WAITING_FOR_BASELINE,
    SLOW_DOWN,
    INCREASE_PACE,
    ON_TARGET,
}

data class BreathingAverageSnapshot(
    val sampleCount: Int = 0,
    val averageRateBpm: Double? = null,
    val averageCycleSeconds: Double? = null,
    val halfCycleSeconds: Double? = null,
    val latestRawRateBpm: Double? = null,
    val latestTimestampEpochMs: Long? = null,
)

data class BreathingSyncAdvice(
    val pose: YogaPose,
    val average: BreathingAverageSnapshot,
    val direction: BreathingPacingDirection,
    val targetMinBpm: Double,
    val targetMaxBpm: Double,
    val targetCycleSeconds: Double,
    val coachingCommand: String,
)

/**
 * Computes a rolling confidence-weighted average breathing rate and average breath-cycle
 * duration (T = 60 / avg_bpm) strictly from VALID Presage SmartSpectra samples.
 * Never fabricates or interpolates readings when valid Presage data is absent.
 */
class BreathingAverageTracker(
    private val rollingWindowMs: Long = 30_000L,
    private val maxSamples: Int = 30,
) {
    private val validSamples = ArrayDeque<VitalSample>()

    @Synchronized
    fun recordValidSample(sample: VitalSample) {
        if (sample.metric != VitalMetric.BREATHING_RATE) return
        if (sample.source != MetricSource.PRESAGE) return
        if (sample.validity != VitalValidity.VALID) return
        if (sample.stable != true) return
        if (sample.value <= 0.0) return

        // Avoid duplicate insertion of the exact same sample timestamp
        val last = validSamples.lastOrNull()
        if (last != null &&
            last.capturedAtMonotonicUs != null &&
            last.capturedAtMonotonicUs == sample.capturedAtMonotonicUs
        ) {
            return
        }

        validSamples.addLast(sample)
        while (validSamples.size > maxSamples) {
            validSamples.removeFirst()
        }
    }

    @Synchronized
    fun snapshot(nowEpochMs: Long): BreathingAverageSnapshot {
        val cutoff = nowEpochMs - rollingWindowMs
        while (validSamples.isNotEmpty() && validSamples.first().receivedAtEpochMs < cutoff) {
            validSamples.removeFirst()
        }
        if (validSamples.isEmpty()) {
            return BreathingAverageSnapshot()
        }

        var weightedSum = 0.0
        var weightTotal = 0.0
        for (sample in validSamples) {
            val weight = (sample.confidence ?: 50).coerceAtLeast(1).toDouble()
            weightedSum += sample.value * weight
            weightTotal += weight
        }

        val avgBpm = if (weightTotal > 0.0) weightedSum / weightTotal else validSamples.last().value
        if (avgBpm <= 0.0) return BreathingAverageSnapshot()

        val cycleSeconds = 60.0 / avgBpm
        val halfCycleSeconds = 30.0 / avgBpm
        val latest = validSamples.last()

        return BreathingAverageSnapshot(
            sampleCount = validSamples.size,
            averageRateBpm = avgBpm,
            averageCycleSeconds = cycleSeconds,
            halfCycleSeconds = halfCycleSeconds,
            latestRawRateBpm = latest.value,
            latestTimestampEpochMs = latest.receivedAtEpochMs,
        )
    }

    @Synchronized
    fun reset() {
        validSamples.clear()
    }
}

/**
 * Syncs real Presage average breathing rate & breath-cycle duration with the current yoga pose's
 * heuristic pacing range to emit calm, actionable slow-down / increase / steady commands.
 * Pacing ranges are general wellness heuristics, not clinical respiratory standards.
 */
object BreathingPoseSyncPolicy {

    fun evaluate(pose: YogaPose, average: BreathingAverageSnapshot): BreathingSyncAdvice {
        val targetMidBpm = (pose.targetMinBpm + pose.targetMaxBpm) * 0.5
        val targetCycleSec = 60.0 / targetMidBpm
        val targetHalfSec = (targetCycleSec * 0.5).let { (it * 10.0).roundToInt() / 10.0 }

        val avgBpm = average.averageRateBpm
        val avgCycle = average.averageCycleSeconds
        if (avgBpm == null || avgCycle == null || average.sampleCount == 0) {
            return BreathingSyncAdvice(
                pose = pose,
                average = average,
                direction = BreathingPacingDirection.WAITING_FOR_BASELINE,
                targetMinBpm = pose.targetMinBpm,
                targetMaxBpm = pose.targetMaxBpm,
                targetCycleSeconds = targetCycleSec,
                coachingCommand = "Collecting 30s Presage breathing baseline — ${pose.breathingCue}",
            )
        }

        val avgRounded = (avgBpm * 10.0).roundToInt() / 10.0
        val cycleRounded = (avgCycle * 10.0).roundToInt() / 10.0

        return when {
            avgBpm > pose.targetMaxBpm -> {
                val cmd = "Average breathing is $avgRounded br/min (${cycleRounded}s per breath). Slow down gently toward ${targetHalfSec}s inhale and ${targetHalfSec}s exhale for ${pose.englishName}."
                BreathingSyncAdvice(
                    pose = pose,
                    average = average,
                    direction = BreathingPacingDirection.SLOW_DOWN,
                    targetMinBpm = pose.targetMinBpm,
                    targetMaxBpm = pose.targetMaxBpm,
                    targetCycleSeconds = targetCycleSec,
                    coachingCommand = cmd,
                )
            }

            avgBpm < pose.targetMinBpm -> {
                val cmd = if (pose == YogaPose.KAPALBHATI) {
                    "Average breathing is $avgRounded br/min (${cycleRounded}s per breath). Gently quicken your rhythmic exhales if comfortable for Kapalbhati."
                } else {
                    "Average breathing is $avgRounded br/min (${cycleRounded}s per breath). Keep breaths smooth and slightly fuller (${targetHalfSec}s in, ${targetHalfSec}s out) if comfortable."
                }
                BreathingSyncAdvice(
                    pose = pose,
                    average = average,
                    direction = BreathingPacingDirection.INCREASE_PACE,
                    targetMinBpm = pose.targetMinBpm,
                    targetMaxBpm = pose.targetMaxBpm,
                    targetCycleSeconds = targetCycleSec,
                    coachingCommand = cmd,
                )
            }

            else -> {
                val cmd = "Average breathing is $avgRounded br/min (${cycleRounded}s per breath) — synced well with ${pose.englishName}."
                BreathingSyncAdvice(
                    pose = pose,
                    average = average,
                    direction = BreathingPacingDirection.ON_TARGET,
                    targetMinBpm = pose.targetMinBpm,
                    targetMaxBpm = pose.targetMaxBpm,
                    targetCycleSeconds = targetCycleSec,
                    coachingCommand = cmd,
                )
            }
        }
    }
}
