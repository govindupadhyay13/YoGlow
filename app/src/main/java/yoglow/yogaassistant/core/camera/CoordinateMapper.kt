package yoglow.yogaassistant.core.camera

import kotlin.math.max

data class ScreenPoint(
    val x: Float,
    val y: Float,
)

/**
 * Maps normalized [0f, 1f] pose landmark coordinates from an upright analysis frame
 * onto a CameraX PreviewView viewport using FILL_CENTER scaling semantics.
 */
object CoordinateMapper {

    fun mapNormalizedToViewport(
        normX: Float,
        normY: Float,
        frameWidth: Int,
        frameHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        mirrorHorizontally: Boolean = false,
    ): ScreenPoint {
        if (frameWidth <= 0 || frameHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return ScreenPoint(0f, 0f)
        }

        val scale = max(
            viewportWidth / frameWidth.toFloat(),
            viewportHeight / frameHeight.toFloat(),
        )
        val scaledWidth = frameWidth * scale
        val scaledHeight = frameHeight * scale
        val offsetX = (viewportWidth - scaledWidth) / 2f
        val offsetY = (viewportHeight - scaledHeight) / 2f

        val adjustedX = if (mirrorHorizontally) 1f - normX else normX
        return ScreenPoint(
            x = adjustedX * scaledWidth + offsetX,
            y = normY * scaledHeight + offsetY,
        )
    }

    /**
     * Converts normalized [0f, 1f] coordinates into aspect-ratio-corrected Euclidean space
     * before computing 2D joint angles.
     */
    fun toAspectCorrected(
        normX: Float,
        normY: Float,
        frameWidth: Int,
        frameHeight: Int,
    ): Pair<Float, Float> {
        if (frameWidth <= 0 || frameHeight <= 0) return normX to normY
        val aspect = frameWidth.toFloat() / frameHeight.toFloat()
        return (normX * aspect) to normY
    }
}
