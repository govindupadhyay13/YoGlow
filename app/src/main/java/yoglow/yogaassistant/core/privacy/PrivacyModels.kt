package yoglow.yogaassistant.core.privacy

/**
 * Separate, non-prechecked user consent flags.
 * Presage telemetry defaults to false and requires explicit opt-in after disclosure.
 */
data class ConsentState(
    val cameraProcessingConsent: Boolean = false,
    val presageMeasurementConsent: Boolean = false,
    val localHistoryConsent: Boolean = false,
    val presageTelemetryOptIn: Boolean = false,
) {
    val canStartCameraSession: Boolean
        get() = cameraProcessingConsent
}

enum class YogaExperience(val label: String) {
    NEW("New to yoga"),
    SOME("Some experience"),
    REGULAR("Regular practice"),
}

enum class YogaGoal(val label: String) {
    MOBILITY("Mobility"),
    BALANCE("Balance practice"),
    RELAXATION("Relaxation"),
    GENERAL_MOVEMENT("General movement"),
    LEARN_BASIC_POSES("Learn basic poses"),
}

enum class PhysicalConsideration(val label: String) {
    JOINT_OR_BACK("Joint or back injury"),
    MOBILITY_RESTRICTION("Mobility restriction"),
    BALANCE_DIFFICULTY("Balance difficulty"),
    BREATHING("Breathing-related consideration"),
    CARDIOVASCULAR("Cardiovascular consideration"),
    PREGNANCY_POSTPARTUM("Pregnancy or postpartum consideration"),
    OTHER("Other limitation"),
    PREFER_NOT_TO_DISCLOSE("Prefer not to disclose"),
}

enum class CueVerbosity(val label: String) {
    MINIMAL("Minimal cues"),
    GENTLE("Gentle cues"),
    DETAILED("Detailed cues"),
}

data class UserProfile(
    val displayName: String = "",
    val experience: YogaExperience = YogaExperience.NEW,
    val preferredDurationMinutes: Int = 10,
    val goals: Set<YogaGoal> = setOf(YogaGoal.LEARN_BASIC_POSES),
    val considerations: Set<PhysicalConsideration> = emptySet(),
    val cueVerbosity: CueVerbosity = CueVerbosity.GENTLE,
    val voiceEnabled: Boolean = true,
    val voiceCommandsEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
)
