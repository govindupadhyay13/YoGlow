package yoglow.yogaassistant.domain.pose

import yoglow.yogaassistant.core.camera.CoordinateMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AngleMathAndMapperTest {

    private fun lm(x: Float, y: Float, idx: Int = 0) = PoseLandmark(
        index = idx,
        x = x,
        y = y,
        z = 0f,
        visibility = 0.99f,
        presence = 0.99f,
    )

    @Test
    fun `right angle on portrait aspect ratio computes 90 degrees`() {
        // Aspect 1080x1920 -> x is scaled by 9/16 = 0.5625
        // To make equal physical delta, dx = 0.16, dy = 0.09 -> (0.16*9/16 = 0.09)
        val a = lm(0.5f + 0.16f, 0.5f)
        val b = lm(0.5f, 0.5f)
        val c = lm(0.5f, 0.5f - 0.09f)

        val angle = AngleMath.calculateAngleDegrees(a, b, c, 1080, 1920)!!
        assertEquals(90.0, angle, 0.5)
    }

    @Test
    fun `collinear opposite rays compute 180 degrees`() {
        val a = lm(0.2f, 0.5f)
        val b = lm(0.5f, 0.5f)
        val c = lm(0.8f, 0.5f)

        val angle = AngleMath.calculateAngleDegrees(a, b, c, 1000, 1000)!!
        assertEquals(180.0, angle, 0.01)
    }

    @Test
    fun `zero length segment returns null safely`() {
        val a = lm(0.5f, 0.5f)
        val b = lm(0.5f, 0.5f)
        val c = lm(0.7f, 0.5f)

        assertNull(AngleMath.calculateAngleDegrees(a, b, c, 1080, 1920))
    }

    @Test
    fun `coordinate mapper applies FILL_CENTER and mirroring accurately`() {
        // Frame 1080x1920 mapped onto square 1080x1080 viewport -> scale = 1.0, offsetY = -420
        val pt = CoordinateMapper.mapNormalizedToViewport(
            normX = 0.25f,
            normY = 0.5f,
            frameWidth = 1080,
            frameHeight = 1920,
            viewportWidth = 1080f,
            viewportHeight = 1080f,
            mirrorHorizontally = true,
        )
        assertEquals(810f, pt.x, 0.5f)
        assertEquals(540f, pt.y, 0.5f)
    }
}
