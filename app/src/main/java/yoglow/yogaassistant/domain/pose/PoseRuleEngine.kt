package yoglow.yogaassistant.domain.pose

import yoglow.yogaassistant.domain.yoga.YogaPose
import kotlin.math.abs

enum class CueStatus {
    GOOD_VISIBILITY,
    ADJUST_GENTLY,
    CANNOT_ASSESS,
}

enum class FramingMode {
    FULL_BODY,
    SEATED_UPPER_BODY,
}

data class PoseAssessment(
    val targetPose: YogaPose,
    val detectedMatch: Boolean,
    val cueStatus: CueStatus,
    val primaryCue: String,
    val missingParts: List<String> = emptyList(),
    val measuredMetricsNote: String? = null,
)

data class FramingCheckResult(
    val allRequiredVisible: Boolean,
    val missingChecklistItems: List<String>,
    val statusMessage: String,
)

/**
 * Evaluates camera framing during setup using real MediaPipe landmark visibility/presence.
 */
object FramingEvaluator {

    fun evaluate(
        frame: PoseFrame?,
        mode: FramingMode,
        config: PoseGeometryConfig = PoseGeometryConfig(),
    ): FramingCheckResult = when (mode) {
        FramingMode.FULL_BODY -> evaluateFullBody(frame, config)
        FramingMode.SEATED_UPPER_BODY -> evaluateSeatedUpperBody(frame, config)
    }

    fun evaluateFullBody(
        frame: PoseFrame?,
        config: PoseGeometryConfig = PoseGeometryConfig(),
    ): FramingCheckResult {
        if (frame == null || frame.landmarks.isEmpty()) {
            return FramingCheckResult(
                allRequiredVisible = false,
                missingChecklistItems = listOf("Full body"),
                statusMessage = "Step back into view so your full body is visible.",
            )
        }

        val checks = listOf(
            "Head" to listOf(LandmarkIndex.NOSE),
            "Shoulders" to listOf(LandmarkIndex.LEFT_SHOULDER, LandmarkIndex.RIGHT_SHOULDER),
            "Elbows & wrists" to listOf(
                LandmarkIndex.LEFT_ELBOW,
                LandmarkIndex.RIGHT_ELBOW,
                LandmarkIndex.LEFT_WRIST,
                LandmarkIndex.RIGHT_WRIST,
            ),
            "Hips" to listOf(LandmarkIndex.LEFT_HIP, LandmarkIndex.RIGHT_HIP),
            "Knees" to listOf(LandmarkIndex.LEFT_KNEE, LandmarkIndex.RIGHT_KNEE),
            "Ankles & feet" to listOf(
                LandmarkIndex.LEFT_ANKLE,
                LandmarkIndex.RIGHT_ANKLE,
                LandmarkIndex.LEFT_FOOT_INDEX,
                LandmarkIndex.RIGHT_FOOT_INDEX,
            ),
        )

        val missing = evaluateChecklist(frame, checks, config)

        return if (missing.isEmpty()) {
            FramingCheckResult(
                allRequiredVisible = true,
                missingChecklistItems = emptyList(),
                statusMessage = "Full body clearly framed.",
            )
        } else {
            val msg = if ("Ankles & feet" in missing) {
                "Move the phone slightly back until your ankles and feet are visible."
            } else {
                "Adjust position so ${missing.joinToString(", ").lowercase()} are clearly in frame."
            }
            FramingCheckResult(
                allRequiredVisible = false,
                missingChecklistItems = missing,
                statusMessage = msg,
            )
        }
    }

    fun evaluateSeatedUpperBody(
        frame: PoseFrame?,
        config: PoseGeometryConfig = PoseGeometryConfig(),
    ): FramingCheckResult {
        if (frame == null || frame.landmarks.isEmpty()) {
            return FramingCheckResult(
                allRequiredVisible = false,
                missingChecklistItems = listOf("Upper body"),
                statusMessage = "Sit facing the camera so your face, shoulders, and upper chest are clearly visible.",
            )
        }

        val checks = listOf(
            "Face / head" to listOf(LandmarkIndex.NOSE),
            "Shoulders" to listOf(LandmarkIndex.LEFT_SHOULDER, LandmarkIndex.RIGHT_SHOULDER),
            "Upper chest & torso" to listOf(LandmarkIndex.LEFT_HIP, LandmarkIndex.RIGHT_HIP),
            "Arms / hands" to listOf(LandmarkIndex.LEFT_ELBOW, LandmarkIndex.RIGHT_ELBOW),
        )

        val missing = evaluateChecklist(frame, checks, config)
        val ls = frame.landmarkOrNull(LandmarkIndex.LEFT_SHOULDER)
        val rs = frame.landmarkOrNull(LandmarkIndex.RIGHT_SHOULDER)
        val tooFar = ls != null && rs != null &&
            abs(ls.x - rs.x) < config.seatedMinShoulderSpanNormalized

        return when {
            missing.isNotEmpty() -> FramingCheckResult(
                allRequiredVisible = false,
                missingChecklistItems = missing,
                statusMessage = "Center your seated posture so ${missing.joinToString(", ").lowercase()} stay inside the guide.",
            )
            tooFar -> FramingCheckResult(
                allRequiredVisible = false,
                missingChecklistItems = listOf("Closer chest framing"),
                statusMessage = "Move slightly closer so your face and upper chest fill the center for Presage.",
            )
            else -> FramingCheckResult(
                allRequiredVisible = true,
                missingChecklistItems = emptyList(),
                statusMessage = "Seated face & chest framing ready.",
            )
        }
    }

    private fun evaluateChecklist(
        frame: PoseFrame,
        checks: List<Pair<String, List<Int>>>,
        config: PoseGeometryConfig,
    ): List<String> {
        val missing = mutableListOf<String>()
        for ((label, indices) in checks) {
            val ok = indices.all { idx ->
                val lm = frame.landmarkOrNull(idx) ?: return@all false
                lm.isReliable(config.minLandmarkVisibility, config.minLandmarkPresence) &&
                    lm.x in config.frameMarginMin..config.frameMarginMax &&
                    lm.y in config.frameMarginMin..config.frameMarginMax
            }
            if (!ok) missing.add(label)
        }
        return missing
    }
}

/**
 * Transparent rule-based pose geometry evaluator for standing/mat and seated stillness poses.
 * Never fabricates pose alignment when landmarks are missing or low visibility.
 */
class PoseRuleEngine(
    private val config: PoseGeometryConfig = PoseGeometryConfig(),
) {

    fun assess(targetPose: YogaPose, frame: PoseFrame?): PoseAssessment {
        if (frame == null || frame.landmarks.isEmpty()) {
            return PoseAssessment(
                targetPose = targetPose,
                detectedMatch = false,
                cueStatus = CueStatus.CANNOT_ASSESS,
                primaryCue = if (targetPose.isSeatedStillness) {
                    "I can't clearly see your face and upper body. Adjust the camera view."
                } else {
                    "I can't clearly see your full body. Adjust the camera view."
                },
                missingParts = listOf("Body framing"),
            )
        }

        return when (targetPose) {
            YogaPose.TADASANA -> assessTadasana(frame)
            YogaPose.VRIKSASANA -> assessVrikshasana(frame)
            YogaPose.VIRABHADRASANA_II -> assessWarriorTwo(frame)
            YogaPose.BHUJANGASANA -> assessCobra(frame)
            YogaPose.TRIKONASANA -> assessTriangle(frame)
            YogaPose.SUKHASANA_MEDITATION,
            YogaPose.SAMA_VRITTI,
            YogaPose.KAPALBHATI,
            YogaPose.BHRAMARI,
            YogaPose.VAJRASANA_STILLNESS,
            -> assessSeatedChestVisibleStillness(targetPose, frame)
            YogaPose.ANULOM_VILOM -> assessAnulomVilom(frame)
        }
    }

    private fun requireLandmarks(
        frame: PoseFrame,
        namedIndices: List<Pair<String, Int>>,
    ): Pair<Map<Int, PoseLandmark>?, List<String>> {
        val map = mutableMapOf<Int, PoseLandmark>()
        val missing = mutableListOf<String>()
        for ((name, index) in namedIndices) {
            val lm = frame.landmarkOrNull(index)
            if (lm == null || !lm.isReliable(config.minLandmarkVisibility, config.minLandmarkPresence)) {
                missing.add(name)
            } else {
                map[index] = lm
            }
        }
        return if (missing.isEmpty()) map to emptyList() else null to missing
    }

    private fun assessSeatedChestVisibleStillness(pose: YogaPose, frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "face" to LandmarkIndex.NOSE,
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
            ),
        )
        if (pts == null) return cannotAssess(pose, missing)

        val nose = pts.getValue(LandmarkIndex.NOSE)
        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)

        val midShoulder = midpoint(ls, rs)
        val midHip = midpoint(lh, rh)
        val shoulderSpan = abs(ls.x - rs.x).toDouble().coerceAtLeast(0.05)

        val torsoLean = AngleMath.verticalDeviationDegrees(midShoulder, midHip, frame.frameWidth, frame.frameHeight)
        val shoulderTilt = AngleMath.horizontalTiltDegrees(ls, rs, frame.frameWidth, frame.frameHeight)
        val headCenterOffset = abs(nose.x - midShoulder.x).toDouble() / shoulderSpan

        if (torsoLean == null || shoulderTilt == null) {
            return cannotAssess(pose, listOf("upper torso"))
        }

        // Check if wrists appear raised in front of the chest/face (may block Presage chest signal)
        val lw = frame.landmarkOrNull(LandmarkIndex.LEFT_WRIST)
        val rw = frame.landmarkOrNull(LandmarkIndex.RIGHT_WRIST)
        val wristNearUpperChest = listOfNotNull(lw, rw).any { w ->
            w.isReliable(config.minLandmarkVisibility, config.minLandmarkPresence) &&
                w.y < (midShoulder.y + 0.12f) &&
                abs(w.x - midShoulder.x) < shoulderSpan * 0.6f
        }

        return when {
            shoulderSpan < config.seatedMinShoulderSpanNormalized -> adjust(
                pose,
                "Move slightly closer so your face and upper chest fill the frame clearly.",
            )
            torsoLean > config.seatedMaxTorsoLeanDeg -> adjust(
                pose,
                "Sit tall and align your shoulders gently over your hips.",
            )
            shoulderTilt > config.seatedMaxShoulderTiltDeg -> adjust(
                pose,
                "Soften and level both shoulders evenly.",
            )
            headCenterOffset > config.seatedMaxHeadTiltOffsetRatio -> adjust(
                pose,
                "Face the camera squarely so Presage can track clearly.",
            )
            wristNearUpperChest && pose != YogaPose.BHRAMARI -> adjust(
                pose,
                "Rest your hands comfortably on your knees or lap so your chest stays unobstructed.",
            )
            else -> {
                val steadyMsg = when (pose) {
                    YogaPose.SUKHASANA_MEDITATION -> "Steady meditation posture. Stay still and breathe naturally."
                    YogaPose.SAMA_VRITTI -> "Chest and posture clear. Breathe smoothly in equal counts."
                    YogaPose.KAPALBHATI -> "Upright seated posture. Keep your shoulders still and pace gentle."
                    YogaPose.BHRAMARI -> "Steady seated alignment. Exhale softly without tension."
                    YogaPose.VAJRASANA_STILLNESS -> "Calm Vajrasana posture. Stay still for clear chest & pulse tracking."
                    else -> "Steady seated posture."
                }
                PoseAssessment(
                    targetPose = pose,
                    detectedMatch = true,
                    cueStatus = CueStatus.GOOD_VISIBILITY,
                    primaryCue = steadyMsg,
                )
            }
        }
    }

    private fun assessAnulomVilom(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "face" to LandmarkIndex.NOSE,
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.ANULOM_VILOM, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)

        val midShoulder = midpoint(ls, rs)
        val midHip = midpoint(lh, rh)
        val torsoLean = AngleMath.verticalDeviationDegrees(midShoulder, midHip, frame.frameWidth, frame.frameHeight)
        val shoulderTilt = AngleMath.horizontalTiltDegrees(ls, rs, frame.frameWidth, frame.frameHeight)

        if (torsoLean == null || shoulderTilt == null) {
            return cannotAssess(YogaPose.ANULOM_VILOM, listOf("upper torso"))
        }

        return when {
            torsoLean > config.seatedMaxTorsoLeanDeg -> adjust(
                YogaPose.ANULOM_VILOM,
                "Keep your spine upright without leaning toward your raised arm.",
            )
            shoulderTilt > config.seatedMaxShoulderTiltDeg -> adjust(
                YogaPose.ANULOM_VILOM,
                "Relax both shoulders down away from your ears.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.ANULOM_VILOM,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Upright Anulom Vilom posture. Keep fingers light so your face & chest remain visible.",
            )
        }
    }

    private fun assessTadasana(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
                "knees" to LandmarkIndex.LEFT_KNEE,
                "knees" to LandmarkIndex.RIGHT_KNEE,
                "ankles" to LandmarkIndex.LEFT_ANKLE,
                "ankles" to LandmarkIndex.RIGHT_ANKLE,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.TADASANA, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)
        val lk = pts.getValue(LandmarkIndex.LEFT_KNEE)
        val rk = pts.getValue(LandmarkIndex.RIGHT_KNEE)
        val la = pts.getValue(LandmarkIndex.LEFT_ANKLE)
        val ra = pts.getValue(LandmarkIndex.RIGHT_ANKLE)

        val midShoulder = midpoint(ls, rs)
        val midHip = midpoint(lh, rh)
        val torsoLean = AngleMath.verticalDeviationDegrees(midShoulder, midHip, frame.frameWidth, frame.frameHeight)
        val shoulderTilt = AngleMath.horizontalTiltDegrees(ls, rs, frame.frameWidth, frame.frameHeight)
        val hipTilt = AngleMath.horizontalTiltDegrees(lh, rh, frame.frameWidth, frame.frameHeight)
        val leftKneeAngle = AngleMath.calculateAngleDegrees(lh, lk, la, frame.frameWidth, frame.frameHeight)
        val rightKneeAngle = AngleMath.calculateAngleDegrees(rh, rk, ra, frame.frameWidth, frame.frameHeight)

        if (torsoLean == null || shoulderTilt == null || hipTilt == null || leftKneeAngle == null || rightKneeAngle == null) {
            return cannotAssess(YogaPose.TADASANA, listOf("body alignment"))
        }

        return when {
            torsoLean > config.tadasanaMaxTorsoLeanDeg -> adjust(
                YogaPose.TADASANA,
                "Stack your shoulders gently over your hips if comfortable.",
            )
            shoulderTilt > config.tadasanaMaxShoulderTiltDeg -> adjust(
                YogaPose.TADASANA,
                "Relax and level both shoulders gently.",
            )
            hipTilt > config.tadasanaMaxHipTiltDeg -> adjust(
                YogaPose.TADASANA,
                "Balance weight evenly through both hips and feet.",
            )
            leftKneeAngle < config.tadasanaMinKneeStraightDeg || rightKneeAngle < config.tadasanaMinKneeStraightDeg -> adjust(
                YogaPose.TADASANA,
                "Stand tall with knees softly lengthened, not locked.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.TADASANA,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Steady Mountain alignment. Breathe comfortably.",
            )
        }
    }

    private fun assessVrikshasana(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
                "knees" to LandmarkIndex.LEFT_KNEE,
                "knees" to LandmarkIndex.RIGHT_KNEE,
                "ankles" to LandmarkIndex.LEFT_ANKLE,
                "ankles" to LandmarkIndex.RIGHT_ANKLE,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.VRIKSASANA, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)
        val lk = pts.getValue(LandmarkIndex.LEFT_KNEE)
        val rk = pts.getValue(LandmarkIndex.RIGHT_KNEE)
        val la = pts.getValue(LandmarkIndex.LEFT_ANKLE)
        val ra = pts.getValue(LandmarkIndex.RIGHT_ANKLE)

        val ankleHeightDiff = abs(la.y - ra.y).toDouble()
        if (ankleHeightDiff < config.vrikshasanaMinFootLiftNormalized) {
            return adjust(
                YogaPose.VRIKSASANA,
                "Lift one foot gently onto your opposite ankle or calf when ready.",
            )
        }

        val leftIsStanding = la.y > ra.y
        val standingKneeAngle = if (leftIsStanding) {
            AngleMath.calculateAngleDegrees(lh, lk, la, frame.frameWidth, frame.frameHeight)
        } else {
            AngleMath.calculateAngleDegrees(rh, rk, ra, frame.frameWidth, frame.frameHeight)
        }
        val hipTilt = AngleMath.horizontalTiltDegrees(lh, rh, frame.frameWidth, frame.frameHeight)
        val torsoLean = AngleMath.verticalDeviationDegrees(
            midpoint(ls, rs),
            midpoint(lh, rh),
            frame.frameWidth,
            frame.frameHeight,
        )

        if (standingKneeAngle == null || hipTilt == null || torsoLean == null) {
            return cannotAssess(YogaPose.VRIKSASANA, listOf("standing leg"))
        }

        return when {
            standingKneeAngle < config.vrikshasanaMinStandingKneeDeg -> adjust(
                YogaPose.VRIKSASANA,
                "Lengthen gently through your standing leg without locking the knee.",
            )
            hipTilt > config.vrikshasanaMaxHipTiltDeg -> adjust(
                YogaPose.VRIKSASANA,
                "Keep your hips level; lower the lifted foot if helpful.",
            )
            torsoLean > config.vrikshasanaMaxTorsoLeanDeg -> adjust(
                YogaPose.VRIKSASANA,
                "Keep your torso upright and steady.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.VRIKSASANA,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Tree Pose detected. Find a comfortable, steady position.",
            )
        }
    }

    private fun assessWarriorTwo(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "elbows" to LandmarkIndex.LEFT_ELBOW,
                "elbows" to LandmarkIndex.RIGHT_ELBOW,
                "wrists" to LandmarkIndex.LEFT_WRIST,
                "wrists" to LandmarkIndex.RIGHT_WRIST,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
                "knees" to LandmarkIndex.LEFT_KNEE,
                "knees" to LandmarkIndex.RIGHT_KNEE,
                "ankles" to LandmarkIndex.LEFT_ANKLE,
                "ankles" to LandmarkIndex.RIGHT_ANKLE,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.VIRABHADRASANA_II, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val le = pts.getValue(LandmarkIndex.LEFT_ELBOW)
        val re = pts.getValue(LandmarkIndex.RIGHT_ELBOW)
        val lw = pts.getValue(LandmarkIndex.LEFT_WRIST)
        val rw = pts.getValue(LandmarkIndex.RIGHT_WRIST)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)
        val lk = pts.getValue(LandmarkIndex.LEFT_KNEE)
        val rk = pts.getValue(LandmarkIndex.RIGHT_KNEE)
        val la = pts.getValue(LandmarkIndex.LEFT_ANKLE)
        val ra = pts.getValue(LandmarkIndex.RIGHT_ANKLE)

        val hipWidth = AngleMath.distance(lh, rh, frame.frameWidth, frame.frameHeight).coerceAtLeast(0.02)
        val ankleSpread = AngleMath.distance(la, ra, frame.frameWidth, frame.frameHeight)
        if (ankleSpread / hipWidth < config.warriorMinStanceWidthToHipRatio) {
            return adjust(
                YogaPose.VIRABHADRASANA_II,
                "Step your feet slightly wider apart if comfortable.",
            )
        }

        val leftKnee = AngleMath.calculateAngleDegrees(lh, lk, la, frame.frameWidth, frame.frameHeight)
        val rightKnee = AngleMath.calculateAngleDegrees(rh, rk, ra, frame.frameWidth, frame.frameHeight)
        val leftArm = AngleMath.calculateAngleDegrees(ls, le, lw, frame.frameWidth, frame.frameHeight)
        val rightArm = AngleMath.calculateAngleDegrees(rs, re, rw, frame.frameWidth, frame.frameHeight)
        val torsoLean = AngleMath.verticalDeviationDegrees(
            midpoint(ls, rs),
            midpoint(lh, rh),
            frame.frameWidth,
            frame.frameHeight,
        )

        if (leftKnee == null || rightKnee == null || leftArm == null || rightArm == null || torsoLean == null) {
            return cannotAssess(YogaPose.VIRABHADRASANA_II, listOf("arms or legs"))
        }

        val frontKnee = minOf(leftKnee, rightKnee)
        val backKnee = maxOf(leftKnee, rightKnee)

        return when {
            frontKnee > config.warriorFrontKneeMaxDeg -> adjust(
                YogaPose.VIRABHADRASANA_II,
                "Gently bend your front knee toward a comfortable lunge.",
            )
            frontKnee < config.warriorFrontKneeMinDeg -> adjust(
                YogaPose.VIRABHADRASANA_II,
                "Ease your front knee slightly back over your ankle if comfortable.",
            )
            backKnee < config.warriorBackKneeMinDeg -> adjust(
                YogaPose.VIRABHADRASANA_II,
                "Extend gently through your back leg.",
            )
            leftArm < config.warriorMinArmExtensionDeg || rightArm < config.warriorMinArmExtensionDeg -> adjust(
                YogaPose.VIRABHADRASANA_II,
                "Reach both arms softly out at shoulder level.",
            )
            torsoLean > config.warriorMaxTorsoLeanDeg -> adjust(
                YogaPose.VIRABHADRASANA_II,
                "Keep your torso upright between both hips.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.VIRABHADRASANA_II,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Warrior II looks balanced. Keep shoulders relaxed.",
            )
        }
    }

    private fun assessCobra(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "elbows" to LandmarkIndex.LEFT_ELBOW,
                "elbows" to LandmarkIndex.RIGHT_ELBOW,
                "wrists" to LandmarkIndex.LEFT_WRIST,
                "wrists" to LandmarkIndex.RIGHT_WRIST,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.BHUJANGASANA, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val le = pts.getValue(LandmarkIndex.LEFT_ELBOW)
        val re = pts.getValue(LandmarkIndex.RIGHT_ELBOW)
        val lw = pts.getValue(LandmarkIndex.LEFT_WRIST)
        val rw = pts.getValue(LandmarkIndex.RIGHT_WRIST)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)

        val midShoulder = midpoint(ls, rs)
        val midHip = midpoint(lh, rh)
        val midWrist = midpoint(lw, rw)

        val chestLift = (midHip.y - midShoulder.y).toDouble()
        val avgElbow = listOfNotNull(
            AngleMath.calculateAngleDegrees(ls, le, lw, frame.frameWidth, frame.frameHeight),
            AngleMath.calculateAngleDegrees(rs, re, rw, frame.frameWidth, frame.frameHeight),
        ).average().takeIf { !it.isNaN() }

        val wristOffset = abs(midWrist.x - midShoulder.x).toDouble()

        return when {
            chestLift < config.cobraMinChestLiftNormalized -> adjust(
                YogaPose.BHUJANGASANA,
                "Lift your chest only as high as feels gentle and comfortable.",
            )
            wristOffset > config.cobraMaxWristShoulderHorizontalOffset -> adjust(
                YogaPose.BHUJANGASANA,
                "Keep your hands close under your shoulders.",
            )
            avgElbow != null && avgElbow < config.cobraMinElbowDeg -> adjust(
                YogaPose.BHUJANGASANA,
                "Keep elbows softly close to your sides at a comfortable height.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.BHUJANGASANA,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Gentle Cobra alignment. Stay only in a comfortable range.",
            )
        }
    }

    private fun assessTriangle(frame: PoseFrame): PoseAssessment {
        val (pts, missing) = requireLandmarks(
            frame,
            listOf(
                "shoulders" to LandmarkIndex.LEFT_SHOULDER,
                "shoulders" to LandmarkIndex.RIGHT_SHOULDER,
                "wrists" to LandmarkIndex.LEFT_WRIST,
                "wrists" to LandmarkIndex.RIGHT_WRIST,
                "hips" to LandmarkIndex.LEFT_HIP,
                "hips" to LandmarkIndex.RIGHT_HIP,
                "knees" to LandmarkIndex.LEFT_KNEE,
                "knees" to LandmarkIndex.RIGHT_KNEE,
                "ankles" to LandmarkIndex.LEFT_ANKLE,
                "ankles" to LandmarkIndex.RIGHT_ANKLE,
            ),
        )
        if (pts == null) return cannotAssess(YogaPose.TRIKONASANA, missing)

        val ls = pts.getValue(LandmarkIndex.LEFT_SHOULDER)
        val rs = pts.getValue(LandmarkIndex.RIGHT_SHOULDER)
        val lw = pts.getValue(LandmarkIndex.LEFT_WRIST)
        val rw = pts.getValue(LandmarkIndex.RIGHT_WRIST)
        val lh = pts.getValue(LandmarkIndex.LEFT_HIP)
        val rh = pts.getValue(LandmarkIndex.RIGHT_HIP)
        val lk = pts.getValue(LandmarkIndex.LEFT_KNEE)
        val rk = pts.getValue(LandmarkIndex.RIGHT_KNEE)
        val la = pts.getValue(LandmarkIndex.LEFT_ANKLE)
        val ra = pts.getValue(LandmarkIndex.RIGHT_ANKLE)

        val hipWidth = AngleMath.distance(lh, rh, frame.frameWidth, frame.frameHeight).coerceAtLeast(0.02)
        val ankleSpread = AngleMath.distance(la, ra, frame.frameWidth, frame.frameHeight)
        val leftKnee = AngleMath.calculateAngleDegrees(lh, lk, la, frame.frameWidth, frame.frameHeight)
        val rightKnee = AngleMath.calculateAngleDegrees(rh, rk, ra, frame.frameWidth, frame.frameHeight)
        val torsoSideTilt = AngleMath.verticalDeviationDegrees(
            midpoint(ls, rs),
            midpoint(lh, rh),
            frame.frameWidth,
            frame.frameHeight,
        )
        val midShoulder = midpoint(ls, rs)
        val armSpread = AngleMath.calculateAngleDegrees(lw, midShoulder, rw, frame.frameWidth, frame.frameHeight)

        if (leftKnee == null || rightKnee == null || torsoSideTilt == null || armSpread == null) {
            return cannotAssess(YogaPose.TRIKONASANA, listOf("limbs or torso"))
        }

        return when {
            ankleSpread / hipWidth < config.trikonasanaMinStanceRatio -> adjust(
                YogaPose.TRIKONASANA,
                "Widen your stance gently before hinging sideways.",
            )
            leftKnee < config.trikonasanaMinKneeDeg || rightKnee < config.trikonasanaMinKneeDeg -> adjust(
                YogaPose.TRIKONASANA,
                "Keep both legs long with a soft micro-bend if needed.",
            )
            torsoSideTilt < config.trikonasanaMinTorsoSideTiltDeg -> adjust(
                YogaPose.TRIKONASANA,
                "Hinge gently to the side, resting your lower hand comfortably.",
            )
            armSpread < config.trikonasanaMinArmSpreadDeg -> adjust(
                YogaPose.TRIKONASANA,
                "Open your chest and extend both arms gently in line.",
            )
            else -> PoseAssessment(
                targetPose = YogaPose.TRIKONASANA,
                detectedMatch = true,
                cueStatus = CueStatus.GOOD_VISIBILITY,
                primaryCue = "Triangle alignment looks steady. Breathe smoothly.",
            )
        }
    }

    private fun cannotAssess(pose: YogaPose, missingParts: List<String>): PoseAssessment {
        val uniqueMissing = missingParts.distinct()
        return PoseAssessment(
            targetPose = pose,
            detectedMatch = false,
            cueStatus = CueStatus.CANNOT_ASSESS,
            primaryCue = "I can't assess this angle from the current camera view (${uniqueMissing.joinToString(", ")} not clearly visible).",
            missingParts = uniqueMissing,
        )
    }

    private fun adjust(pose: YogaPose, cue: String): PoseAssessment = PoseAssessment(
        targetPose = pose,
        detectedMatch = false,
        cueStatus = CueStatus.ADJUST_GENTLY,
        primaryCue = cue,
    )

    private fun midpoint(a: PoseLandmark, b: PoseLandmark): PoseLandmark = PoseLandmark(
        index = -1,
        x = (a.x + b.x) * 0.5f,
        y = (a.y + b.y) * 0.5f,
        z = (a.z + b.z) * 0.5f,
        visibility = minOf(a.visibility, b.visibility),
        presence = minOf(a.presence, b.presence),
    )
}

/**
 * Temporal smoothing for posture cues: prevents frame-to-frame flicker of coaching cues
 * while NEVER smoothing over CANNOT_ASSESS / missing-landmark frames.
 */
class TemporalCueSmoother(
    private val requiredStableSamples: Int = 3,
) {
    private var stableAssessment: PoseAssessment? = null
    private var candidateKey: String? = null
    private var candidateCount: Int = 0

    fun update(raw: PoseAssessment): PoseAssessment {
        if (raw.cueStatus == CueStatus.CANNOT_ASSESS) {
            stableAssessment = raw
            candidateKey = null
            candidateCount = 0
            return raw
        }

        val key = "${raw.targetPose.name}:${raw.cueStatus.name}:${raw.primaryCue}"
        if (key == candidateKey) {
            candidateCount++
        } else {
            candidateKey = key
            candidateCount = 1
        }

        if (stableAssessment == null ||
            stableAssessment?.cueStatus == CueStatus.CANNOT_ASSESS ||
            candidateCount >= requiredStableSamples
        ) {
            stableAssessment = raw
        }
        return stableAssessment ?: raw
    }

    fun reset() {
        stableAssessment = null
        candidateKey = null
        candidateCount = 0
    }
}
