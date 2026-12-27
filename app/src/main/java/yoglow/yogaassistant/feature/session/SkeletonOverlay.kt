package yoglow.yogaassistant.feature.session

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import yoglow.yogaassistant.core.camera.CoordinateMapper
import yoglow.yogaassistant.domain.pose.LandmarkIndex
import yoglow.yogaassistant.domain.pose.PoseFrame

private val SKELETON_CONNECTIONS = listOf(
    LandmarkIndex.LEFT_SHOULDER to LandmarkIndex.RIGHT_SHOULDER,
    LandmarkIndex.LEFT_SHOULDER to LandmarkIndex.LEFT_ELBOW,
    LandmarkIndex.LEFT_ELBOW to LandmarkIndex.LEFT_WRIST,
    LandmarkIndex.RIGHT_SHOULDER to LandmarkIndex.RIGHT_ELBOW,
    LandmarkIndex.RIGHT_ELBOW to LandmarkIndex.RIGHT_WRIST,
    LandmarkIndex.LEFT_SHOULDER to LandmarkIndex.LEFT_HIP,
    LandmarkIndex.RIGHT_SHOULDER to LandmarkIndex.RIGHT_HIP,
    LandmarkIndex.LEFT_HIP to LandmarkIndex.RIGHT_HIP,
    LandmarkIndex.LEFT_HIP to LandmarkIndex.LEFT_KNEE,
    LandmarkIndex.LEFT_KNEE to LandmarkIndex.LEFT_ANKLE,
    LandmarkIndex.RIGHT_HIP to LandmarkIndex.RIGHT_KNEE,
    LandmarkIndex.RIGHT_KNEE to LandmarkIndex.RIGHT_ANKLE,
    LandmarkIndex.LEFT_ANKLE to LandmarkIndex.LEFT_HEEL,
    LandmarkIndex.LEFT_ANKLE to LandmarkIndex.LEFT_FOOT_INDEX,
    LandmarkIndex.RIGHT_ANKLE to LandmarkIndex.RIGHT_HEEL,
    LandmarkIndex.RIGHT_ANKLE to LandmarkIndex.RIGHT_FOOT_INDEX,
)

@Composable
fun SkeletonOverlay(
    poseFrame: PoseFrame?,
    modifier: Modifier = Modifier,
    lineColor: Color = Color(0xFF81B29A),
    jointColor: Color = Color(0xFFF4F1DE),
) {
    Canvas(modifier = modifier) {
        val frame = poseFrame ?: return@Canvas
        if (frame.landmarks.isEmpty() || frame.frameWidth <= 0 || frame.frameHeight <= 0) return@Canvas

        // Frame coordinates are already screen-oriented (upright & mirrored for front camera in pipeline).
        val mapped = mutableMapOf<Int, Offset>()
        frame.landmarks.forEach { lm ->
            if (lm.isReliable(minVisibility = 0.4f, minPresence = 0.4f)) {
                val pt = CoordinateMapper.mapNormalizedToViewport(
                    normX = lm.x,
                    normY = lm.y,
                    frameWidth = frame.frameWidth,
                    frameHeight = frame.frameHeight,
                    viewportWidth = size.width,
                    viewportHeight = size.height,
                    mirrorHorizontally = false,
                )
                mapped[lm.index] = Offset(pt.x, pt.y)
            }
        }

        SKELETON_CONNECTIONS.forEach { (startIdx, endIdx) ->
            val a = mapped[startIdx]
            val b = mapped[endIdx]
            if (a != null && b != null) {
                drawLine(
                    color = lineColor.copy(alpha = 0.85f),
                    start = a,
                    end = b,
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
            }
        }

        mapped.values.forEach { point ->
            drawCircle(
                color = jointColor,
                radius = 7f,
                center = point,
            )
        }
    }
}
