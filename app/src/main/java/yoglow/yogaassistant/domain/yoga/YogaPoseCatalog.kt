package yoglow.yogaassistant.domain.yoga

enum class SessionFocusMode(
    val title: String,
    val subtitle: String,
    val requiresFullBodyFraming: Boolean,
    val defaultMeasureVitalsDuringPoses: Boolean,
) {
    SEATED_BREATH_AND_STILLNESS(
        title = "Seated Stillness & Breathwork",
        subtitle = "Face & chest visible while sitting still — ideal for Meditation, Pranayama & Presage vitals.",
        requiresFullBodyFraming = false,
        defaultMeasureVitalsDuringPoses = true,
    ),
    STANDING_AND_MAT_FLOW(
        title = "Standing & Mat Pose Flow",
        subtitle = "Full-body camera guidance across 5 foundational poses, with optional still recovery check afterward.",
        requiresFullBodyFraming = true,
        defaultMeasureVitalsDuringPoses = false,
    ),
}

enum class YogaPose(
    val sanskritName: String,
    val englishName: String,
    val difficultyLabel: String,
    val defaultHoldSeconds: Int,
    val isSeatedStillness: Boolean,
    val targetMinBpm: Double,
    val targetMaxBpm: Double,
    val shortDescription: String,
    val cameraOrientationTip: String,
    val gentleConsiderationNote: String,
    val spokenStepCommand: String,
    val breathingCue: String,
    val coachingTips: List<String>,
) {
    // --- Standing & Mat Poses (Full-Body Framing) ---
    TADASANA(
        sanskritName = "Tadasana",
        englishName = "Mountain Pose",
        difficultyLabel = "Foundational standing",
        defaultHoldSeconds = 25,
        isSeatedStillness = false,
        targetMinBpm = 8.0,
        targetMaxBpm = 13.0,
        shortDescription = "Stand tall with feet grounded, shoulders relaxed, and weight evenly balanced.",
        cameraOrientationTip = "Face the camera with your full body from head to feet inside the frame.",
        gentleConsiderationNote = "Stand near a wall or chair for extra support if balance feels unsteady. Skip anytime.",
        spokenStepCommand = "Stand tall facing the camera with feet hip-width apart and arms relaxed by your sides.",
        breathingCue = "Inhale slowly through your nose, lifting through your spine, and exhale relaxing your shoulders.",
        coachingTips = listOf(
            "Spread your weight evenly across both heels and the balls of your feet.",
            "Let your shoulders drop down and back away from your ears.",
            "Keep a gentle micro-softness in both knees while lengthening through the crown of your head.",
        ),
    ),
    VRIKSASANA(
        sanskritName = "Vrikshasana",
        englishName = "Tree Pose",
        difficultyLabel = "Gentle balance",
        defaultHoldSeconds = 25,
        isSeatedStillness = false,
        targetMinBpm = 8.0,
        targetMaxBpm = 13.0,
        shortDescription = "Balance gently on one leg with the other foot resting low on the ankle or calf (avoiding the knee joint).",
        cameraOrientationTip = "Face the camera directly so both hips, shoulders, and feet stay visible.",
        gentleConsiderationNote = "Keep your lifted toes touching the floor as a kickstand or rest a hand on a sturdy support. Skip anytime.",
        spokenStepCommand = "Shift weight onto one leg and rest your opposite foot gently on your ankle or calf, never on the knee.",
        breathingCue = "Fix your gaze ahead and take slow, steady breaths to keep your balance calm.",
        coachingTips = listOf(
            "Rest your gaze on one calm, unmoving spot ahead to steady your balance.",
            "Place your lifted foot on your ankle or calf, avoiding pressure directly on the knee joint.",
            "Keep your hips level and breathe smoothly without holding your breath.",
        ),
    ),
    VIRABHADRASANA_II(
        sanskritName = "Virabhadrasana II",
        englishName = "Warrior II",
        difficultyLabel = "Moderate standing",
        defaultHoldSeconds = 30,
        isSeatedStillness = false,
        targetMinBpm = 10.0,
        targetMaxBpm = 15.5,
        shortDescription = "Step feet wide, bend one knee comfortably over the ankle, and reach both arms outward.",
        cameraOrientationTip = "Angle your body so both outstretched arms and wide stance fit inside the frame.",
        gentleConsiderationNote = "Shorten your stance and bend the front knee only as far as feels comfortable. Skip anytime.",
        spokenStepCommand = "Step your feet wide apart, bend your front knee comfortably over your ankle, and reach both arms out at shoulder height.",
        breathingCue = "Breathe deeply into your chest while keeping your shoulders soft away from your ears.",
        coachingTips = listOf(
            "Check that your bent front knee tracks comfortably above your ankle, not rolling inward.",
            "Keep your torso centered upright between both hips rather than leaning forward.",
            "Soften your shoulders while extending evenly through both arms.",
        ),
    ),
    BHUJANGASANA(
        sanskritName = "Bhujangasana",
        englishName = "Cobra Pose",
        difficultyLabel = "Gentle floor",
        defaultHoldSeconds = 25,
        isSeatedStillness = false,
        targetMinBpm = 8.0,
        targetMaxBpm = 13.5,
        shortDescription = "Lie prone with palms under your shoulders and lift your chest gently to a comfortable range.",
        cameraOrientationTip = "Turn sideways to the camera on your mat so shoulders, elbows, hips, and ankles are visible.",
        gentleConsiderationNote = "Stay in a gentle, low lift or rest on forearms if your back feels sensitive. Never force depth; skip anytime.",
        spokenStepCommand = "Come down onto your belly sideways to the camera, place hands under your shoulders, and gently lift your chest.",
        breathingCue = "Inhale softly as you broaden your chest, and exhale keeping your neck long and relaxed.",
        coachingTips = listOf(
            "Draw your elbows softly toward your ribs and keep your neck long.",
            "Lift your chest only as high as feels effortless in your lower back.",
            "Keep the tops of your feet resting gently on the mat.",
        ),
    ),
    TRIKONASANA(
        sanskritName = "Trikonasana",
        englishName = "Triangle Pose",
        difficultyLabel = "Moderate standing",
        defaultHoldSeconds = 30,
        isSeatedStillness = false,
        targetMinBpm = 9.0,
        targetMaxBpm = 14.5,
        shortDescription = "From a wide stance, lengthen your torso sideways and rest your lower hand comfortably on your shin or block.",
        cameraOrientationTip = "Face the camera with a wide stance so both arms and legs remain visible.",
        gentleConsiderationNote = "Rest your lower hand higher on your thigh or use a block rather than reaching toward the floor. Skip anytime.",
        spokenStepCommand = "Stand with feet wide, lengthen your torso sideways, and rest your lower hand comfortably on your shin or thigh.",
        breathingCue = "Breathe steadily along both sides of your ribcage as you open your chest gently.",
        coachingTips = listOf(
            "Lengthen both sides of your waist evenly instead of rounding downward.",
            "Rest your lower hand lightly on your shin or thigh without locking the front knee.",
            "Open your chest toward the camera and breathe steadily.",
        ),
    ),

    // --- Seated Stillness & Pranayama Poses (Face + Upper Chest Visible for Presage) ---
    SUKHASANA_MEDITATION(
        sanskritName = "Dhyana (Sukhasana)",
        englishName = "Seated Meditation",
        difficultyLabel = "Seated stillness • Chest visible",
        defaultHoldSeconds = 48,
        isSeatedStillness = true,
        targetMinBpm = 6.0,
        targetMaxBpm = 11.0,
        shortDescription = "Sit upright in a comfortable cross-legged or chair-seated posture with hands resting on your knees, jaw soft, and calm natural breathing.",
        cameraOrientationTip = "Sit facing the camera from waist up so your face, neck, and upper chest are clearly centered and evenly lit.",
        gentleConsiderationNote = "Sit on a folded cushion or sturdy chair if hips or knees feel tight. Keep torso steady and comfortable.",
        spokenStepCommand = "Sit comfortably upright facing the camera with your hands resting on your knees and your chest clearly visible.",
        breathingCue = "Let your jaw soften and follow slow, natural inhales and exhales.",
        coachingTips = listOf(
            "Rest both hands comfortably on your knees so your upper chest stays open and visible.",
            "Soften your jaw and eyelids, letting your breath flow naturally without forcing it.",
            "Stay gently upright and still for clear breathing and pulse tracking.",
        ),
    ),
    SAMA_VRITTI(
        sanskritName = "Sama Vritti",
        englishName = "Equal Seated Breathing",
        difficultyLabel = "Seated stillness • Chest visible",
        defaultHoldSeconds = 48,
        isSeatedStillness = true,
        targetMinBpm = 6.5,
        targetMaxBpm = 9.5,
        shortDescription = "Breathe in and out smoothly for equal, comfortable counts while keeping your shoulders relaxed and chest unobstructed.",
        cameraOrientationTip = "Keep both hands resting on your lap or knees so your face and upper chest remain unobstructed for Presage.",
        gentleConsiderationNote = "Never hold or strain the breath; shorten the count anytime if you feel air hunger or tension.",
        spokenStepCommand = "Stay seated tall with hands on your lap and chest clear. Prepare for slow equal breathing.",
        breathingCue = "Inhale calmly for four counts, then exhale smoothly for four counts.",
        coachingTips = listOf(
            "Inhale smoothly for 4 calm counts, then exhale evenly for 4 counts.",
            "Keep your shoulders relaxed downward so breathing stays effortless.",
            "Keep your head level and centered toward the camera.",
        ),
    ),
    ANULOM_VILOM(
        sanskritName = "Anulom Vilom",
        englishName = "Alternate Nostril Breathing",
        difficultyLabel = "Seated breathwork • Chest visible",
        defaultHoldSeconds = 48,
        isSeatedStillness = true,
        targetMinBpm = 6.0,
        targetMaxBpm = 10.0,
        shortDescription = "Sit tall and practice gentle alternate-nostril breathing at an easy, unforced pace.",
        cameraOrientationTip = "Angle your hand lightly from the side without covering your cheeks or upper chest; rest your hand down if Presage asks for a clearer face view.",
        gentleConsiderationNote = "Skip breath holds if you have breathing or cardiovascular considerations; breathe gently at your own comfort.",
        spokenStepCommand = "Sit tall and bring your right hand lightly near your nose without blocking your cheeks or chest.",
        breathingCue = "Inhale slowly through one side, switch gently, and exhale softly through the other.",
        coachingTips = listOf(
            "Keep your elbow relaxed and fingers light so your face and upper chest stay visible.",
            "Alternate sides slowly and quietly without straining the breath.",
            "Keep your spine tall instead of leaning toward your raised hand.",
        ),
    ),
    KAPALBHATI(
        sanskritName = "Kapalbhati",
        englishName = "Rhythmic Abdominal Breath",
        difficultyLabel = "Seated breathwork • Chest visible",
        defaultHoldSeconds = 45,
        isSeatedStillness = true,
        targetMinBpm = 18.0,
        targetMaxBpm = 32.0,
        shortDescription = "Sit upright with hands on knees, practicing gentle active exhalations and passive relaxed inhalations while keeping shoulders still.",
        cameraOrientationTip = "Sit facing the camera with your face and upper chest/abdomen clearly visible and evenly illuminated.",
        gentleConsiderationNote = "Keep the pace mild and pause immediately if you feel lightheaded, dizzy, or strained. Skip if pregnant or advised against rapid breathwork.",
        spokenStepCommand = "Sit tall with hands resting on your knees and shoulders relaxed for gentle Kapalbhati breathing.",
        breathingCue = "Take a calm breath in, then use gentle rhythmic exhales from the lower belly while keeping shoulders still.",
        coachingTips = listOf(
            "Keep your shoulders and chest calm while letting your lower belly move gently on each exhale.",
            "Maintain a comfortable, unhurried rhythm — slow down or rest anytime.",
            "Rest both hands lightly on your knees for steady posture.",
        ),
    ),
    BHRAMARI(
        sanskritName = "Bhramari",
        englishName = "Humming Bee Breath",
        difficultyLabel = "Seated breathwork • Chest visible",
        defaultHoldSeconds = 45,
        isSeatedStillness = true,
        targetMinBpm = 5.5,
        targetMaxBpm = 9.0,
        shortDescription = "Sit upright and exhale slowly with a soft, gentle hum, keeping your shoulders relaxed and spine tall.",
        cameraOrientationTip = "Rest hands comfortably below your shoulders or on your lap if measuring vitals so your face and chest remain visible.",
        gentleConsiderationNote = "Keep the hum soft and effortless; return to quiet natural breathing anytime.",
        spokenStepCommand = "Sit comfortably upright with shoulders soft. Keep your face unobstructed if measuring breathing.",
        breathingCue = "Inhale calmly through your nose, then exhale slowly with a gentle, relaxed hum.",
        coachingTips = listOf(
            "Inhale calmly through your nose, then let out a soft, unforced hum on the exhale.",
            "Relax your neck and shoulders while keeping your chest steady.",
            "Keep your face unobstructed if you are collecting vitals during this hold.",
        ),
    ),
    VAJRASANA_STILLNESS(
        sanskritName = "Vajrasana",
        englishName = "Thunderbolt Seated Stillness",
        difficultyLabel = "Seated stillness • Chest visible",
        defaultHoldSeconds = 48,
        isSeatedStillness = true,
        targetMinBpm = 7.0,
        targetMaxBpm = 11.5,
        shortDescription = "Sit upright kneeling on your shins (or seated tall on a cushion/chair) with palms resting on thighs and steady mindful breathing.",
        cameraOrientationTip = "Frame from hips/thighs up so your face and upper chest are clearly centered and stationary.",
        gentleConsiderationNote = "Place a cushion between calves and hips, or sit upright on a chair if knees or ankles feel sensitive.",
        spokenStepCommand = "Rest comfortably in Vajrasana or upright on a chair with palms on your thighs and spine tall.",
        breathingCue = "Keep your chest open and follow slow, even breaths.",
        coachingTips = listOf(
            "Stack your ears over your shoulders and shoulders over your hips.",
            "Rest your palms comfortably on your thighs to keep the chest completely open.",
            "Use a cushion under your ankles or hips anytime for comfort.",
        ),
    ),
}

data class SessionStepPlan(
    val pose: YogaPose,
    val holdSeconds: Int,
)

data class SessionPlan(
    val id: String,
    val title: String,
    val subtitle: String,
    val focusMode: SessionFocusMode,
    val steps: List<SessionStepPlan>,
    val includeRecoveryBreathingPrompt: Boolean = true,
) {
    val estimatedMinutes: Int
        get() = ((steps.sumOf { it.holdSeconds + 8 } + if (includeRecoveryBreathingPrompt) 40 else 0) / 60).coerceAtLeast(1)
}

object YogaCatalog {
    val standingAndMatPoses: List<YogaPose> = YogaPose.entries.filter { !it.isSeatedStillness }
    val seatedStillnessPoses: List<YogaPose> = YogaPose.entries.filter { it.isSeatedStillness }
    val allPoses: List<YogaPose> = YogaPose.entries

    fun buildSessionPlan(
        preferredMinutes: Int,
        mode: SessionFocusMode = SessionFocusMode.SEATED_BREATH_AND_STILLNESS,
    ): SessionPlan {
        return when (mode) {
            SessionFocusMode.SEATED_BREATH_AND_STILLNESS -> {
                val holdSeconds = when {
                    preferredMinutes <= 5 -> 40
                    preferredMinutes >= 15 -> 60
                    else -> 48
                }
                SessionPlan(
                    id = "seated_stillness_breath_flow",
                    title = mode.title,
                    subtitle = mode.subtitle,
                    focusMode = mode,
                    steps = seatedStillnessPoses.map { pose ->
                        SessionStepPlan(pose = pose, holdSeconds = holdSeconds)
                    },
                    includeRecoveryBreathingPrompt = false,
                )
            }

            SessionFocusMode.STANDING_AND_MAT_FLOW -> {
                val holdSeconds = when {
                    preferredMinutes <= 5 -> 20
                    preferredMinutes >= 15 -> 35
                    else -> 25
                }
                SessionPlan(
                    id = "mvp_five_pose_flow",
                    title = mode.title,
                    subtitle = mode.subtitle,
                    focusMode = mode,
                    steps = standingAndMatPoses.map { pose ->
                        SessionStepPlan(pose = pose, holdSeconds = holdSeconds)
                    },
                    includeRecoveryBreathingPrompt = true,
                )
            }
        }
    }
}
