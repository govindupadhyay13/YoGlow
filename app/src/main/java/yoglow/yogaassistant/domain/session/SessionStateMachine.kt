package yoglow.yogaassistant.domain.session

import yoglow.yogaassistant.domain.yoga.SessionPlan
import yoglow.yogaassistant.domain.yoga.YogaCatalog

enum class SessionState {
    IDLE,
    CONSENT_REQUIRED,
    CAMERA_PERMISSION_REQUIRED,
    CAMERA_SETUP,
    READY,
    SESSION_BRIEFING,
    TRANSITIONING,
    POSE_HOLD,
    VITALS_CAPTURE,
    RECOVERY,
    SUMMARY,
    PAUSED,
    USER_STOPPED,
    CAMERA_ERROR,
    SDK_ERROR,
    APP_BACKGROUND,
}

sealed interface SessionEvent {
    data class StartFlow(val hasConsent: Boolean, val hasCameraPermission: Boolean, val plan: SessionPlan = YogaCatalog.buildSessionPlan(10)) : SessionEvent
    data object ConsentGranted : SessionEvent
    data object CameraPermissionGranted : SessionEvent
    data object CameraPermissionDenied : SessionEvent
    data object FramingReady : SessionEvent
    data object FramingLost : SessionEvent
    data object BeginBriefing : SessionEvent
    data object StartPractice : SessionEvent
    data object TransitionComplete : SessionEvent
    data object PoseHoldComplete : SessionEvent
    data object SkipCurrentPose : SessionEvent
    data class StartOptionalVitalsCapture(val presageAvailable: Boolean) : SessionEvent
    data object FinishVitalsCapture : SessionEvent
    data object FinishRecovery : SessionEvent
    data object Pause : SessionEvent
    data object Resume : SessionEvent
    data object StopByUser : SessionEvent
    data class CameraFailed(val reason: String) : SessionEvent
    data class PresageSdkFailed(val reason: String) : SessionEvent
    data object AppBackgrounded : SessionEvent
    data object ResetToIdle : SessionEvent
}

data class SessionSnapshot(
    val state: SessionState = SessionState.IDLE,
    val resumeTargetState: SessionState? = null,
    val plan: SessionPlan = YogaCatalog.buildSessionPlan(10),
    val currentPoseIndex: Int = 0,
    val completedPoseIndices: Set<Int> = emptySet(),
    val skippedPoseIndices: Set<Int> = emptySet(),
    val presageAvailableDuringSession: Boolean = true,
    val activeErrorMessage: String? = null,
) {
    val currentStep get() = plan.steps.getOrNull(currentPoseIndex)
}

/**
 * Pure, deterministic session state machine matching Section 12 of the build specification.
 * Guarantees that Presage unavailability or SDK errors never freeze pose coaching,
 * and backgrounding stops active sessions until explicit resume.
 */
class SessionStateMachine(
    initialSnapshot: SessionSnapshot = SessionSnapshot(),
) {
    var snapshot: SessionSnapshot = initialSnapshot
        private set

    fun dispatch(event: SessionEvent): SessionSnapshot {
        snapshot = reduce(snapshot, event)
        return snapshot
    }

    private fun reduce(current: SessionSnapshot, event: SessionEvent): SessionSnapshot {
        return when (event) {
            is SessionEvent.StartFlow -> {
                val base = SessionSnapshot(
                    plan = event.plan,
                    currentPoseIndex = 0,
                )
                when {
                    !event.hasConsent -> base.copy(state = SessionState.CONSENT_REQUIRED)
                    !event.hasCameraPermission -> base.copy(state = SessionState.CAMERA_PERMISSION_REQUIRED)
                    else -> base.copy(state = SessionState.CAMERA_SETUP)
                }
            }

            SessionEvent.ConsentGranted -> {
                if (current.state == SessionState.CONSENT_REQUIRED) {
                    current.copy(state = SessionState.CAMERA_PERMISSION_REQUIRED)
                } else current
            }

            SessionEvent.CameraPermissionGranted -> {
                if (current.state == SessionState.CAMERA_PERMISSION_REQUIRED) {
                    current.copy(state = SessionState.CAMERA_SETUP, activeErrorMessage = null)
                } else current
            }

            SessionEvent.CameraPermissionDenied -> {
                current.copy(
                    state = SessionState.CAMERA_PERMISSION_REQUIRED,
                    activeErrorMessage = "Camera permission is required for live pose guidance.",
                )
            }

            SessionEvent.FramingReady -> {
                if (current.state == SessionState.CAMERA_SETUP) {
                    current.copy(state = SessionState.READY)
                } else current
            }

            SessionEvent.FramingLost -> {
                if (current.state == SessionState.READY) {
                    current.copy(state = SessionState.CAMERA_SETUP)
                } else current
            }

            SessionEvent.BeginBriefing -> {
                if (current.state == SessionState.READY || current.state == SessionState.CAMERA_SETUP) {
                    current.copy(state = SessionState.SESSION_BRIEFING)
                } else current
            }

            SessionEvent.StartPractice -> {
                if (current.state == SessionState.SESSION_BRIEFING || current.state == SessionState.READY) {
                    current.copy(
                        state = SessionState.TRANSITIONING,
                        currentPoseIndex = 0,
                        completedPoseIndices = emptySet(),
                        skippedPoseIndices = emptySet(),
                    )
                } else current
            }

            SessionEvent.TransitionComplete -> {
                if (current.state == SessionState.TRANSITIONING) {
                    current.copy(state = SessionState.POSE_HOLD)
                } else current
            }

            SessionEvent.PoseHoldComplete -> {
                if (current.state == SessionState.POSE_HOLD) {
                    val updatedCompleted = current.completedPoseIndices + current.currentPoseIndex
                    advanceAfterPose(current.copy(completedPoseIndices = updatedCompleted))
                } else current
            }

            SessionEvent.SkipCurrentPose -> {
                if (current.state == SessionState.POSE_HOLD || current.state == SessionState.TRANSITIONING || current.state == SessionState.VITALS_CAPTURE) {
                    val updatedSkipped = current.skippedPoseIndices + current.currentPoseIndex
                    advanceAfterPose(current.copy(skippedPoseIndices = updatedSkipped))
                } else current
            }

            is SessionEvent.StartOptionalVitalsCapture -> {
                if (!event.presageAvailable) {
                    // Never freeze pose coaching when Presage is unavailable.
                    current.copy(presageAvailableDuringSession = false)
                } else if (current.state == SessionState.POSE_HOLD || current.state == SessionState.RECOVERY) {
                    current.copy(
                        state = SessionState.VITALS_CAPTURE,
                        resumeTargetState = current.state,
                        presageAvailableDuringSession = true,
                    )
                } else current
            }

            SessionEvent.FinishVitalsCapture -> {
                if (current.state == SessionState.VITALS_CAPTURE) {
                    val returnTo = current.resumeTargetState ?: SessionState.RECOVERY
                    if (returnTo == SessionState.RECOVERY) {
                        current.copy(state = SessionState.SUMMARY, resumeTargetState = null)
                    } else {
                        current.copy(state = returnTo, resumeTargetState = null)
                    }
                } else current
            }

            SessionEvent.FinishRecovery -> {
                if (current.state == SessionState.RECOVERY || current.state == SessionState.VITALS_CAPTURE) {
                    current.copy(state = SessionState.SUMMARY, resumeTargetState = null)
                } else current
            }

            SessionEvent.Pause -> {
                if (current.state in setOf(
                        SessionState.TRANSITIONING,
                        SessionState.POSE_HOLD,
                        SessionState.VITALS_CAPTURE,
                        SessionState.RECOVERY,
                    )
                ) {
                    current.copy(state = SessionState.PAUSED, resumeTargetState = current.state)
                } else current
            }

            SessionEvent.Resume -> {
                if (current.state == SessionState.PAUSED || current.state == SessionState.APP_BACKGROUND) {
                    val target = current.resumeTargetState ?: SessionState.POSE_HOLD
                    current.copy(state = target, resumeTargetState = null)
                } else current
            }

            SessionEvent.StopByUser -> {
                if (current.state != SessionState.IDLE && current.state != SessionState.SUMMARY) {
                    current.copy(state = SessionState.USER_STOPPED, resumeTargetState = null)
                } else current
            }

            is SessionEvent.CameraFailed -> {
                current.copy(
                    state = SessionState.CAMERA_ERROR,
                    activeErrorMessage = event.reason,
                    resumeTargetState = null,
                )
            }

            is SessionEvent.PresageSdkFailed -> {
                // If actively capturing vitals only, transition cleanly or mark SDK unavailable without breaking pose flow.
                if (current.state == SessionState.VITALS_CAPTURE) {
                    current.copy(
                        state = current.resumeTargetState ?: SessionState.POSE_HOLD,
                        resumeTargetState = null,
                        presageAvailableDuringSession = false,
                        activeErrorMessage = event.reason,
                    )
                } else {
                    current.copy(
                        presageAvailableDuringSession = false,
                        activeErrorMessage = event.reason,
                    )
                }
            }

            SessionEvent.AppBackgrounded -> {
                if (current.state in setOf(
                        SessionState.CAMERA_SETUP,
                        SessionState.READY,
                        SessionState.SESSION_BRIEFING,
                        SessionState.TRANSITIONING,
                        SessionState.POSE_HOLD,
                        SessionState.VITALS_CAPTURE,
                        SessionState.RECOVERY,
                    )
                ) {
                    val resumeState = when (current.state) {
                        SessionState.VITALS_CAPTURE -> current.resumeTargetState ?: SessionState.POSE_HOLD
                        else -> current.state
                    }
                    current.copy(
                        state = SessionState.APP_BACKGROUND,
                        resumeTargetState = resumeState,
                    )
                } else current
            }

            SessionEvent.ResetToIdle -> SessionSnapshot(state = SessionState.IDLE)
        }
    }

    private fun advanceAfterPose(current: SessionSnapshot): SessionSnapshot {
        val nextIndex = current.currentPoseIndex + 1
        return if (nextIndex < current.plan.steps.size) {
            current.copy(
                state = SessionState.TRANSITIONING,
                currentPoseIndex = nextIndex,
                resumeTargetState = null,
            )
        } else if (current.plan.includeRecoveryBreathingPrompt) {
            current.copy(
                state = SessionState.RECOVERY,
                resumeTargetState = null,
            )
        } else {
            current.copy(
                state = SessionState.SUMMARY,
                resumeTargetState = null,
            )
        }
    }
}
