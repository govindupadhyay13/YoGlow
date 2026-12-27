package yoglow.yogaassistant.domain.vitals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VitalsPolicyTest {

    @Test
    fun `breathing rate before 30s window is COLLECTING with null validSample`() {
        val eval = VitalsPolicy.evaluate(
            metric = VitalMetric.BREATHING_RATE,
            rawValue = 15.0,
            rawConfidence = 80,
            rawStable = true,
            capturedAtMonotonicUs = 100_000L,
            receivedAtEpochMs = 10_000L,
            validationCode = "OK",
            isCaptureActive = true,
            elapsedCaptureMs = 20_000L,
            nowEpochMs = 10_500L,
        )
        assertEquals(VitalValidity.COLLECTING, eval.validity)
        assertNull(eval.validSample)
    }

    @Test
    fun `zero confidence is always COLLECTING never VALID`() {
        val eval = VitalsPolicy.evaluate(
            metric = VitalMetric.BREATHING_RATE,
            rawValue = 14.0,
            rawConfidence = 0,
            rawStable = true,
            capturedAtMonotonicUs = 100_000L,
            receivedAtEpochMs = 35_000L,
            validationCode = "OK",
            isCaptureActive = true,
            elapsedCaptureMs = 35_000L,
            nowEpochMs = 36_000L,
        )
        assertEquals(VitalValidity.COLLECTING, eval.validity)
        assertNull(eval.validSample)
    }

    @Test
    fun `unstable sample is UNAVAILABLE`() {
        val eval = VitalsPolicy.evaluate(
            metric = VitalMetric.BREATHING_RATE,
            rawValue = 14.0,
            rawConfidence = 75,
            rawStable = false,
            capturedAtMonotonicUs = 100_000L,
            receivedAtEpochMs = 35_000L,
            validationCode = "EXCESSIVE_MOTION",
            isCaptureActive = true,
            elapsedCaptureMs = 35_000L,
            nowEpochMs = 36_000L,
        )
        assertEquals(VitalValidity.UNAVAILABLE, eval.validity)
        assertNull(eval.validSample)
    }

    @Test
    fun `valid breathing reading after 30s passes with PRESAGE source`() {
        val eval = VitalsPolicy.evaluate(
            metric = VitalMetric.BREATHING_RATE,
            rawValue = 13.4,
            rawConfidence = 72,
            rawStable = true,
            capturedAtMonotonicUs = 32_000_000L,
            receivedAtEpochMs = 40_000L,
            validationCode = "OK",
            isCaptureActive = true,
            elapsedCaptureMs = 32_000L,
            nowEpochMs = 41_000L,
        )
        assertEquals(VitalValidity.VALID, eval.validity)
        assertEquals(MetricSource.PRESAGE, eval.validSample?.source)
        assertEquals(72, eval.validSample?.confidence)
    }

    @Test
    fun `stopped capture marks retained valid reading STALE never VALID`() {
        val eval = VitalsPolicy.evaluate(
            metric = VitalMetric.PULSE_RATE,
            rawValue = 68.0,
            rawConfidence = 80,
            rawStable = true,
            capturedAtMonotonicUs = 20_000_000L,
            receivedAtEpochMs = 20_000L,
            validationCode = "OK",
            isCaptureActive = false,
            elapsedCaptureMs = 20_000L,
            nowEpochMs = 25_000L,
        )
        assertEquals(VitalValidity.STALE, eval.validity)
    }
}
