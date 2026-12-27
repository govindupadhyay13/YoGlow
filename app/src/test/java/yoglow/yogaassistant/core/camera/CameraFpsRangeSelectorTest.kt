package yoglow.yogaassistant.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraFpsRangeSelectorTest {

    @Test
    fun `prefers fixed 30 fps over variable indoor ranges on motorola device`() {
        val available = listOf(
            FpsBounds(10, 10),
            FpsBounds(10, 15),
            FpsBounds(20, 20),
            FpsBounds(5, 24),
            FpsBounds(5, 30),
            FpsBounds(24, 30),
            FpsBounds(30, 30),
            FpsBounds(60, 60),
        )
        val chosen = CameraFpsRangeSelector.selectOptimalRange(available)
        assertEquals(FpsBounds(30, 30), chosen)
    }

    @Test
    fun `prefers 24 to 30 over 5 to 30 when fixed 30 is unavailable`() {
        val available = listOf(
            FpsBounds(5, 30),
            FpsBounds(15, 30),
            FpsBounds(24, 30),
        )
        val chosen = CameraFpsRangeSelector.selectOptimalRange(available)
        assertEquals(FpsBounds(24, 30), chosen)
    }

    @Test
    fun `fps meter flags below 25 fps once sufficient frames arrive`() {
        val meter = FpsMeter()
        var ts = 1_000_000_000L
        var lastLow = false
        repeat(20) {
            ts += 50_000_000L // 20 FPS (50 ms interval)
            lastLow = meter.recordFrame(ts).second
        }
        assertTrue(lastLow)
    }

    @Test
    fun `fps meter passes steady 30 fps without low warning`() {
        val meter = FpsMeter()
        var ts = 1_000_000_000L
        var lastPair = 0.0 to false
        repeat(20) {
            ts += 33_333_333L // ~30 FPS
            lastPair = meter.recordFrame(ts)
        }
        assertFalse(lastPair.second)
        assertTrue(lastPair.first >= 28.0)
    }
}
