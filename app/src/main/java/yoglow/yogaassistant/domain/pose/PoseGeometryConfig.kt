package yoglow.yogaassistant.domain.pose

/**
 * Heuristic coaching thresholds for rule-based yoga pose guidance.
 * These are visual 2D camera heuristics only — NOT clinical, medical, or biomechanical standards.
 */
data class PoseGeometryConfig(
    val minLandmarkVisibility: Float = 0.50f,
    val minLandmarkPresence: Float = 0.50f,
    val frameMarginMin: Float = 0.03f,
    val frameMarginMax: Float = 0.97f,

    // Tadasana heuristics
    val tadasanaMaxTorsoLeanDeg: Double = 14.0,
    val tadasanaMaxShoulderTiltDeg: Double = 10.0,
    val tadasanaMaxHipTiltDeg: Double = 10.0,
    val tadasanaMinKneeStraightDeg: Double = 158.0,

    // Vrikshasana heuristics
    val vrikshasanaMaxTorsoLeanDeg: Double = 15.0,
    val vrikshasanaMaxHipTiltDeg: Double = 14.0,
    val vrikshasanaMinFootLiftNormalized: Double = 0.05,
    val vrikshasanaMinStandingKneeDeg: Double = 155.0,

    // Virabhadrasana II heuristics
    val warriorMinArmExtensionDeg: Double = 145.0,
    val warriorFrontKneeMinDeg: Double = 80.0,
    val warriorFrontKneeMaxDeg: Double = 142.0,
    val warriorBackKneeMinDeg: Double = 150.0,
    val warriorMinStanceWidthToHipRatio: Double = 1.6,
    val warriorMaxTorsoLeanDeg: Double = 18.0,

    // Bhujangasana heuristics (never prescribes target depth)
    val cobraMinChestLiftNormalized: Double = 0.04,
    val cobraMinElbowDeg: Double = 95.0,
    val cobraMaxWristShoulderHorizontalOffset: Double = 0.22,

    // Trikonasana heuristics
    val trikonasanaMinStanceRatio: Double = 1.5,
    val trikonasanaMinKneeDeg: Double = 150.0,
    val trikonasanaMinTorsoSideTiltDeg: Double = 18.0,
    val trikonasanaMinArmSpreadDeg: Double = 135.0,

    // Seated stillness & breathwork heuristics (face + upper chest visible)
    val seatedMaxTorsoLeanDeg: Double = 13.0,
    val seatedMaxShoulderTiltDeg: Double = 10.0,
    val seatedMaxHeadTiltOffsetRatio: Double = 0.35,
    val seatedMinShoulderSpanNormalized: Double = 0.14,
)
