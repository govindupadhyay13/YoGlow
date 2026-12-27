package yoglow.yogaassistant.domain.vitals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yoglow.yogaassistant.domain.yoga.YogaPose

class BreathingAverageTrackerTest {

    private fun validBreathingSample(
        value: Double,
        confidence: Int,
        epochMs: Long,
        tsUs: Long,
    ) = VitalSample(
        metric = VitalMetric.BREATHING_RATE,
        value = value,
        unit = "breaths/min",
        source = MetricSource.PRESAGE,
        capturedAtMonotonicUs = tsUs,
        receivedAtEpochMs = epochMs,
        confidence = confidence,
        stable = true,
        validationCode = "OK",
        validity = VitalValidity.VALID,
    )

    @Test
    fun `empty or non-valid samples return null average and WAITING_FOR_BASELINE`() {
        val tracker = BreathingAverageTracker()
        val unstable = validBreathingSample(15.0, 80, 10_000L, 100L).copy(
            stable = false,
            validity = VitalValidity.UNAVAILABLE,
        )
        tracker.recordValidSample(unstable)

        val snap = tracker.snapshot(10_500L)
        assertEquals(0, snap.sampleCount)
        assertNull(snap.averageRateBpm)
        assertNull(snap.averageCycleSeconds)

        val advice = BreathingPoseSyncPolicy.evaluate(YogaPose.SAMA_VRITTI, snap)
        assertEquals(BreathingPacingDirection.WAITING_FOR_BASELINE, advice.direction)
    }

    @Test
    fun `computes confidence weighted average and 60 over rate breath cycle time`() {
        val tracker = BreathingAverageTracker(rollingWindowMs = 30_000L)
        // Weighted average: (12 * 50 + 18 * 50) / 100 = 15.0 br/min -> T = 60 / 15 = 4.0s
        tracker.recordValidSample(validBreathingSample(12.0, 50, 20_000L, 200L))
        tracker.recordValidSample(validBreathingSample(18.0, 50, 25_000L, 250L))

        val snap = tracker.snapshot(26_000L)
        assertEquals(2, snap.sampleCount)
        assertEquals(15.0, snap.averageRateBpm!!, 0.01)
        assertEquals(4.0, snap.averageCycleSeconds!!, 0.01)
        assertEquals(2.0, snap.halfCycleSeconds!!, 0.01)
    }

    @Test
    fun `prunes samples older than rolling window`() {
        val tracker = BreathingAverageTracker(rollingWindowMs = 30_000L)
        tracker.recordValidSample(validBreathingSample(20.0, 80, 10_000L, 100L))
        tracker.recordValidSample(validBreathingSample(10.0, 80, 45_000L, 450L))

        val snap = tracker.snapshot(46_000L)
        assertEquals(1, snap.sampleCount)
        assertEquals(10.0, snap.averageRateBpm!!, 0.01)
        assertEquals(6.0, snap.averageCycleSeconds!!, 0.01)
    }

    @Test
    fun `sync policy commands slow down or increase according to pose target`() {
        val tracker = BreathingAverageTracker()
        tracker.recordValidSample(validBreathingSample(15.0, 80, 35_000L, 350L))
        val snap = tracker.snapshot(36_000L)

        // 15 br/min in Meditation (target 6..11) -> SLOW_DOWN
        val meditationAdvice = BreathingPoseSyncPolicy.evaluate(YogaPose.SUKHASANA_MEDITATION, snap)
        assertEquals(BreathingPacingDirection.SLOW_DOWN, meditationAdvice.direction)
        assertTrue(meditationAdvice.coachingCommand.contains("Slow down", ignoreCase = true))

        // 15 br/min in Warrior II (target 10..15.5) -> ON_TARGET
        val warriorAdvice = BreathingPoseSyncPolicy.evaluate(YogaPose.VIRABHADRASANA_II, snap)
        assertEquals(BreathingPacingDirection.ON_TARGET, warriorAdvice.direction)

        // 15 br/min in Kapalbhati (target 18..32) -> INCREASE_PACE
        val kapalbhatiAdvice = BreathingPoseSyncPolicy.evaluate(YogaPose.KAPALBHATI, snap)
        assertEquals(BreathingPacingDirection.INCREASE_PACE, kapalbhatiAdvice.direction)
        assertTrue(kapalbhatiAdvice.coachingCommand.contains("quicken", ignoreCase = true))
    }
}
