package yoglow.yogaassistant.domain.pose

import yoglow.yogaassistant.core.camera.CoordinateMapper
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Tested 2D geometric utilities operating on normalized MediaPipe coordinates
 * adjusted for frame aspect ratio.
 */
object AngleMath {

    private const val EPSILON = 1e-6

    fun calculateAngleDegrees(
        a: PoseLandmark,
        b: PoseLandmark,
        c: PoseLandmark,
        frameWidth: Int,
        frameHeight: Int,
    ): Double? {
        val (ax, ay) = CoordinateMapper.toAspectCorrected(a.x, a.y, frameWidth, frameHeight)
        val (bx, by) = CoordinateMapper.toAspectCorrected(b.x, b.y, frameWidth, frameHeight)
        val (cx, cy) = CoordinateMapper.toAspectCorrected(c.x, c.y, frameWidth, frameHeight)

        val v1x = (ax - bx).toDouble()
        val v1y = (ay - by).toDouble()
        val v2x = (cx - bx).toDouble()
        val v2y = (cy - by).toDouble()

        val mag1 = hypot(v1x, v1y)
        val mag2 = hypot(v2x, v2y)
        if (mag1 < EPSILON || mag2 < EPSILON) return null

        val cosine = ((v1x * v2x + v1y * v2y) / (mag1 * mag2)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosine))
    }

    fun verticalDeviationDegrees(
        top: PoseLandmark,
        bottom: PoseLandmark,
        frameWidth: Int,
        frameHeight: Int,
    ): Double? {
        val (tx, ty) = CoordinateMapper.toAspectCorrected(top.x, top.y, frameWidth, frameHeight)
        val (bx, by) = CoordinateMapper.toAspectCorrected(bottom.x, bottom.y, frameWidth, frameHeight)
        val dx = (tx - bx).toDouble()
        val dy = (by - ty).toDouble() // positive when top is above bottom (y grows downward)
        val mag = hypot(dx, dy)
        if (mag < EPSILON) return null
        return Math.toDegrees(atan2(abs(dx), abs(dy)))
    }

    fun horizontalTiltDegrees(
        left: PoseLandmark,
        right: PoseLandmark,
        frameWidth: Int,
        frameHeight: Int,
    ): Double? {
        val (lx, ly) = CoordinateMapper.toAspectCorrected(left.x, left.y, frameWidth, frameHeight)
        val (rx, ry) = CoordinateMapper.toAspectCorrected(right.x, right.y, frameWidth, frameHeight)
        val dx = abs((rx - lx).toDouble())
        val dy = abs((ry - ly).toDouble())
        if (hypot(dx, dy) < EPSILON) return null
        return Math.toDegrees(atan2(dy, dx))
    }

    fun distance(
        a: PoseLandmark,
        b: PoseLandmark,
        frameWidth: Int,
        frameHeight: Int,
    ): Double {
        val (ax, ay) = CoordinateMapper.toAspectCorrected(a.x, a.y, frameWidth, frameHeight)
        val (bx, by) = CoordinateMapper.toAspectCorrected(b.x, b.y, frameWidth, frameHeight)
        return hypot((ax - bx).toDouble(), (ay - by).toDouble())
    }
}
