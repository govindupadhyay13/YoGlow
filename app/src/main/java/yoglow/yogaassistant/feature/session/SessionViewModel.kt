package yoglow.yogaassistant.feature.session

import android.content.Context
import android.content.Intent
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import yoglow.yogaassistant.app.AppContainer
import yoglow.yogaassistant.core.camera.CameraLens
import yoglow.yogaassistant.core.camera.CameraTelemetry
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.CueVerbosity
import yoglow.yogaassistant.core.privacy.PhysicalConsideration
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.data.local.SessionRecordEntity
import yoglow.yogaassistant.data.repository.SessionSummaryRecord
import yoglow.yogaassistant.domain.pose.CueStatus
import yoglow.yogaassistant.domain.pose.FramingCheckResult
import yoglow.yogaassistant.domain.pose.FramingEvaluator
import yoglow.yogaassistant.domain.pose.FramingMode
import yoglow.yogaassistant.domain.pose.PoseAssessment
import yoglow.yogaassistant.domain.pose.PoseFrame
import yoglow.yogaassistant.domain.pose.TemporalCueSmoother
import yoglow.yogaassistant.domain.session.SessionEvent
import yoglow.yogaassistant.domain.session.SessionSnapshot
import yoglow.yogaassistant.domain.session.SessionState
import yoglow.yogaassistant.domain.session.SessionStateMachine
import yoglow.yogaassistant.domain.vitals.BreathingPacingDirection
import yoglow.yogaassistant.domain.vitals.BreathingPoseSyncPolicy
import yoglow.yogaassistant.domain.vitals.BreathingSyncAdvice
import yoglow.yogaassistant.domain.vitals.VitalSample
import yoglow.yogaassistant.domain.vitals.VitalValidity
import yoglow.yogaassistant.domain.yoga.SessionFocusMode
import yoglow.yogaassistant.domain.yoga.YogaCatalog
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot
import yoglow.yogaassistant.integration.tts.VoicePriority
import yoglow.yogaassistant.integration.voice.VoiceCommand
import yoglow.yogaassistant.integration.voice.VoiceListeningState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveSessionUiState(
    val session: SessionSnapshot = SessionSnapshot(),
    val selectedLens: CameraLens = CameraLens.FRONT,
    val poseTimerRemainingSec: Int = 0,
    val transitionRemainingSec: Int = 0,
    val latestAssessment: PoseAssessment? = null,
    val framingCheck: FramingCheckResult = FramingEvaluator.evaluateFullBody(null),
    val notableCues: List<String> = emptyList(),
    val lastSummary: SessionSummaryRecord? = null,
    val sessionStartedEpochMs: Long = 0L,
    val experimentalRoiEnabled: Boolean = false,
    val measureVitalsDuringPoses: Boolean = false,
    val currentImprovementTip: String = "",
    val lastVoiceCommandBanner: String? = null,
    val lastCoachPrompt: String? = null,
    val breathingSyncAdvice: BreathingSyncAdvice? = null,
)

class YogaSessionViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val stateMachine = SessionStateMachine()
    private val cueSmoother = TemporalCueSmoother(requiredStableSamples = 3)

    val consent: StateFlow<ConsentState> = container.userProfileRepository.consent
        .stateIn(viewModelScope, SharingStarted.Eagerly, ConsentState())

    val profile: StateFlow<UserProfile> = container.userProfileRepository.profile
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserProfile())

    val sessions: StateFlow<List<SessionRecordEntity>> = container.sessionRepository.sessions
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val latestSession: StateFlow<SessionRecordEntity?> = container.sessionRepository.latestSession
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val cameraTelemetry: StateFlow<CameraTelemetry> = container.cameraPipeline.cameraTelemetry
    val poseFrame: StateFlow<PoseFrame?> = container.poseAnalyzer.latestPoseFrame
    val presageState: StateFlow<PresageStatusSnapshot> = container.vitalsProvider.state
    val voiceListeningState: StateFlow<VoiceListeningState> = container.voiceCommandController.state

    private val _uiState = MutableStateFlow(LiveSessionUiState())
    val uiState: StateFlow<LiveSessionUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var lastVoicePoseIndex: Int = -1
    private var lastFramingSpokenReady: Boolean? = null
    private var lastSpokenSyncKey: String? = null
    private var tipIndex: Int = 0
    private val collectedCues = LinkedHashSet<String>()

    init {
        viewModelScope.launch {
            consent.collect { state ->
                container.vitalsProvider.setTelemetryEnabled(state.presageTelemetryOptIn)
            }
        }
        viewModelScope.launch {
            profile.collect { user ->
                container.voiceCoach.setEnabled(user.voiceEnabled)
            }
        }
        viewModelScope.launch {
            container.voiceCommandController.commands.collect { command ->
                handleVoiceCommand(command)
            }
        }
        viewModelScope.launch {
            presageState.collect { snap ->
                val currentSession = stateMachine.snapshot
                val step = currentSession.currentStep
                if (step != null && (currentSession.state == SessionState.POSE_HOLD || currentSession.state == SessionState.TRANSITIONING)) {
                    val advice = BreathingPoseSyncPolicy.evaluate(step.pose, snap.breathingAverage)
                    _uiState.value = _uiState.value.copy(breathingSyncAdvice = advice)
                    if (advice.direction != BreathingPacingDirection.WAITING_FOR_BASELINE) {
                        val syncKey = "${step.pose.name}_${advice.direction.name}_${currentSession.currentPoseIndex}"
                        if (syncKey != lastSpokenSyncKey &&
                            speakCoach(advice.coachingCommand, VoicePriority.MEASUREMENT_NOTICE, "sync_$syncKey")
                        ) {
                            lastSpokenSyncKey = syncKey
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            poseFrame.collect { frame ->
                val currentSession = stateMachine.snapshot
                if (currentSession.state == SessionState.CAMERA_SETUP || currentSession.state == SessionState.READY) {
                    val framingMode = if (currentSession.plan.focusMode.requiresFullBodyFraming) {
                        FramingMode.FULL_BODY
                    } else {
                        FramingMode.SEATED_UPPER_BODY
                    }
                    val framing = FramingEvaluator.evaluate(frame, framingMode)
                    _uiState.value = _uiState.value.copy(framingCheck = framing)
                    if (lastFramingSpokenReady != framing.allRequiredVisible) {
                        lastFramingSpokenReady = framing.allRequiredVisible
                        val msg = if (framing.allRequiredVisible) {
                            "Framing looks great. Tap Continue when you are ready."
                        } else {
                            framing.statusMessage
                        }
                        speakCoach(msg, VoicePriority.FRAMING_GUIDANCE, "setup_${framing.allRequiredVisible}")
                    }
                } else if (currentSession.state == SessionState.POSE_HOLD) {
                    val pose = currentSession.currentStep?.pose ?: return@collect
                    val raw = container.poseRuleEngine.assess(pose, frame)
                    val smoothed = cueSmoother.update(raw)
                    if (smoothed.cueStatus == CueStatus.ADJUST_GENTLY) {
                        collectedCues.add("${pose.englishName}: ${smoothed.primaryCue}")
                    }
                    _uiState.value = _uiState.value.copy(
                        latestAssessment = smoothed,
                        notableCues = collectedCues.toList(),
                    )
                    maybeSpeakPoseFeedback(smoothed)
                }
            }
        }
    }

    fun saveConsent(newConsent: ConsentState) {
        viewModelScope.launch {
            container.userProfileRepository.updateConsent(newConsent)
        }
    }

    fun saveProfile(newProfile: UserProfile) {
        viewModelScope.launch {
            container.userProfileRepository.updateProfile(newProfile)
        }
    }

    fun toggleVoiceEnabled() {
        val current = profile.value
        saveProfile(current.copy(voiceEnabled = !current.voiceEnabled))
    }

    fun setVoiceCommandsEnabled(enabled: Boolean) {
        val current = profile.value
        saveProfile(current.copy(voiceCommandsEnabled = enabled))
        val inLiveSession = stateMachine.snapshot.state in setOf(
            SessionState.TRANSITIONING,
            SessionState.POSE_HOLD,
            SessionState.PAUSED,
        )
        if (inLiveSession) {
            container.voiceCommandController.setEnabled(enabled)
        } else if (!enabled) {
            container.voiceCommandController.setEnabled(false)
        }
    }

    fun testVoiceCoach() {
        val msg = "YoGlow voice coach is active. I will tell you each pose, posture adjustment, and breathing cue."
        container.voiceCoach.speakImmediateTest(msg)
        _uiState.value = _uiState.value.copy(lastCoachPrompt = msg)
    }

    private fun speakCoach(
        message: String,
        priority: VoicePriority,
        dedupeKey: String,
    ): Boolean {
        val spoken = container.voiceCoach.speak(message, priority, dedupeKey)
        if (spoken) {
            _uiState.value = _uiState.value.copy(lastCoachPrompt = message)
        }
        return spoken
    }

    fun requestNextCoachingTip(speakOut: Boolean = true) {
        val step = stateMachine.snapshot.currentStep ?: return
        val tips = step.pose.coachingTips
        if (tips.isEmpty()) return
        tipIndex = (tipIndex + 1) % tips.size
        val nextTip = tips[tipIndex]
        _uiState.value = _uiState.value.copy(currentImprovementTip = nextTip)
        if (speakOut) {
            container.voiceCoach.speak(
                "Tip: $nextTip",
                VoicePriority.POSE_CUE,
                dedupeKey = "manual_tip_${step.pose.name}_$tipIndex",
            )
        }
    }

    fun toggleExperimentalRoi(enabled: Boolean) {
        container.cameraPipeline.experimentalRoiMode = enabled
        _uiState.value = _uiState.value.copy(experimentalRoiEnabled = enabled)
    }

    fun prepareSessionFlow(
        hasCameraPermission: Boolean,
        focusMode: SessionFocusMode = SessionFocusMode.SEATED_BREATH_AND_STILLNESS,
    ) {
        val plan = YogaCatalog.buildSessionPlan(profile.value.preferredDurationMinutes, focusMode)
        val snap = stateMachine.dispatch(
            SessionEvent.StartFlow(
                hasConsent = consent.value.canStartCameraSession,
                hasCameraPermission = hasCameraPermission,
                plan = plan,
            ),
        )
        val framingMode = if (focusMode.requiresFullBodyFraming) {
            FramingMode.FULL_BODY
        } else {
            FramingMode.SEATED_UPPER_BODY
        }
        _uiState.value = _uiState.value.copy(
            session = snap,
            lastSummary = null,
            framingCheck = FramingEvaluator.evaluate(null, framingMode),
            measureVitalsDuringPoses = focusMode.defaultMeasureVitalsDuringPoses && consent.value.presageMeasurementConsent,
        )
    }

    fun switchLens() {
        val next = if (_uiState.value.selectedLens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
        _uiState.value = _uiState.value.copy(selectedLens = next)
    }

    fun setMeasureVitalsDuringPoses(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(measureVitalsDuringPoses = enabled)
    }

    fun startCameraPreviewOnly(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: CameraLens,
    ) {
        container.cameraPipeline.forwardFramesToPresage = false
        container.cameraPipeline.startCamera(lifecycleOwner, previewView, lens)
    }

    fun startSharedSessionPipeline(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
    ) {
        container.cameraPipeline.startCamera(lifecycleOwner, previewView, _uiState.value.selectedLens)
        if (profile.value.voiceCommandsEnabled) {
            container.voiceCommandController.setEnabled(true)
        }
        if (consent.value.presageMeasurementConsent &&
            presageState.value.credentialsConfigured &&
            _uiState.value.measureVitalsDuringPoses
        ) {
            viewModelScope.launch {
                val started = container.vitalsProvider.startCustomInputSession()
                container.cameraPipeline.forwardFramesToPresage = started
                if (!started) {
                    stateMachine.dispatch(
                        SessionEvent.PresageSdkFailed(
                            presageState.value.errorMessage ?: "Presage unavailable during session",
                        ),
                    )
                    syncSnapshot()
                }
            }
        } else {
            container.cameraPipeline.forwardFramesToPresage = false
        }
    }

    fun stopSharedPipeline() {
        container.cameraPipeline.forwardFramesToPresage = false
        container.cameraPipeline.stopCamera()
        container.voiceCommandController.stopListening()
        viewModelScope.launch {
            container.vitalsProvider.stop()
        }
    }

    fun startBriefing() {
        stateMachine.dispatch(SessionEvent.BeginBriefing)
        syncSnapshot()
    }

    fun startPractice() {
        collectedCues.clear()
        cueSmoother.reset()
        lastVoicePoseIndex = -1
        val snap = stateMachine.dispatch(SessionEvent.StartPractice)
        _uiState.value = _uiState.value.copy(
            session = snap,
            sessionStartedEpochMs = container.clock.epochMs(),
            notableCues = emptyList(),
        )
        runPoseLoop()
    }

    fun skipCurrentPose() {
        cueSmoother.reset()
        container.voiceCoach.setMeasurementSuppression(false)
        stateMachine.dispatch(SessionEvent.SkipCurrentPose)
        syncSnapshot()
        when (stateMachine.snapshot.state) {
            SessionState.RECOVERY -> stopPoseTimerOnly()
            SessionState.SUMMARY -> {
                stopPoseTimerOnly()
                finalizeAndPersistSummary()
                stopSharedPipeline()
            }
            SessionState.TRANSITIONING -> runPoseLoop()
            else -> Unit
        }
    }

    fun pauseSession() {
        stateMachine.dispatch(SessionEvent.Pause)
        container.voiceCoach.stopSpeaking()
        syncSnapshot()
    }

    fun resumeSession() {
        stateMachine.dispatch(SessionEvent.Resume)
        syncSnapshot()
        if (stateMachine.snapshot.state == SessionState.TRANSITIONING || stateMachine.snapshot.state == SessionState.POSE_HOLD) {
            runPoseLoop()
        }
    }

    fun stopSessionByUser(completeToSummary: Boolean = true) {
        stopPoseTimerOnly()
        container.voiceCoach.setMeasurementSuppression(false)
        container.voiceCoach.stopSpeaking()
        if (completeToSummary) {
            stateMachine.dispatch(SessionEvent.FinishRecovery)
            finalizeAndPersistSummary()
        } else {
            stateMachine.dispatch(SessionEvent.StopByUser)
        }
        stopSharedPipeline()
        syncSnapshot()
    }

    fun startDedicatedRecoveryMeasurement(previewView: PreviewView, useFrontCamera: Boolean) {
        if (!consent.value.presageMeasurementConsent) return
        container.cameraPipeline.forwardFramesToPresage = false
        container.cameraPipeline.stopCamera()

        // Suppress TTS during active breathing measurement window per spec Section 9.
        container.voiceCoach.speak(
            "Please stay still and avoid speaking while we measure.",
            VoicePriority.MEASUREMENT_NOTICE,
            dedupeKey = "recovery_start",
        )
        viewModelScope.launch {
            delay(2_200L)
            container.voiceCoach.setMeasurementSuppression(true)
            container.vitalsProvider.startDedicatedCameraSession(previewView, useFrontCamera)
        }
    }

    fun stopRecoveryMeasurement(finishToSummary: Boolean) {
        container.voiceCoach.setMeasurementSuppression(false)
        viewModelScope.launch {
            container.vitalsProvider.stop()
            if (finishToSummary) {
                stateMachine.dispatch(SessionEvent.FinishRecovery)
                finalizeAndPersistSummary()
                syncSnapshot()
            }
        }
    }

    fun finalizeAndPersistSummary() {
        val snap = stateMachine.snapshot
        val now = container.clock.epochMs()
        val start = _uiState.value.sessionStartedEpochMs.takeIf { it > 0L } ?: now
        val durationSec = ((now - start) / 1_000L).toInt().coerceAtLeast(1)

        val completedNames = snap.completedPoseIndices.sorted().mapNotNull { idx ->
            snap.plan.steps.getOrNull(idx)?.pose?.sanskritName
        }
        val skippedNames = snap.skippedPoseIndices.sorted().mapNotNull { idx ->
            snap.plan.steps.getOrNull(idx)?.pose?.sanskritName
        }

        val presage = presageState.value
        val validBreathing: VitalSample? = presage.lastValidBreathingHistory ?: presage.breathing.validSample
        val validPulse: VitalSample? = presage.lastValidPulseHistory ?: presage.pulse.validSample
        val unavailableReason = when {
            validBreathing != null -> null
            !consent.value.presageMeasurementConsent -> "Presage measurement consent not enabled"
            !presage.credentialsConfigured -> "Presage credentials not configured"
            presage.errorMessage != null -> presage.errorMessage
            presage.validationHint != null -> presage.validationHint
            else -> "No valid 30s still breathing window completed"
        }

        val summary = SessionSummaryRecord(
            startedAtEpochMs = start,
            endedAtEpochMs = now,
            durationSeconds = durationSec,
            completedPoses = completedNames,
            skippedPoses = skippedNames,
            notableCues = collectedCues.toList(),
            breathingSample = validBreathing,
            pulseSample = validPulse,
            vitalsUnavailableReason = unavailableReason,
        )
        _uiState.value = _uiState.value.copy(lastSummary = summary)

        viewModelScope.launch {
            container.sessionRepository.saveIfConsented(summary, consent.value.localHistoryConsent)
        }
    }

    fun onAppBackgrounded() {
        stopPoseTimerOnly()
        container.voiceCoach.setMeasurementSuppression(false)
        container.voiceCoach.stopSpeaking()
        container.voiceCommandController.setSuppressedForSilentBreathing(false)
        container.voiceCommandController.stopListening()
        container.cameraPipeline.forwardFramesToPresage = false
        container.cameraPipeline.stopCamera()
        viewModelScope.launch {
            container.vitalsProvider.stop()
        }
        stateMachine.dispatch(SessionEvent.AppBackgrounded)
        syncSnapshot()
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch { container.sessionRepository.deleteSession(id) }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            container.sessionRepository.deleteAllSessions()
            container.userProfileRepository.deleteAllUserPreferences()
        }
    }

    fun shareExportJson(context: Context) {
        viewModelScope.launch {
            val json = container.sessionRepository.exportLocalDataJson()
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, "Yoga Assistant Local Data Export")
                putExtra(Intent.EXTRA_TEXT, json)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Export Yoga Assistant Data"))
        }
    }

    private fun runPoseLoop() {
        stopPoseTimerOnly()
        timerJob = viewModelScope.launch {
            while (isActive) {
                val snap = stateMachine.snapshot
                when (snap.state) {
                    SessionState.TRANSITIONING -> {
                        container.voiceCoach.setMeasurementSuppression(false)
                        container.voiceCommandController.setSuppressedForSilentBreathing(false)
                        val step = snap.currentStep ?: break
                        tipIndex = 0
                        lastSpokenSyncKey = null
                        val syncAtEntry = BreathingPoseSyncPolicy.evaluate(step.pose, presageState.value.breathingAverage)
                        val firstTip = step.pose.coachingTips.firstOrNull().orEmpty()
                        _uiState.value = _uiState.value.copy(
                            currentImprovementTip = firstTip,
                            breathingSyncAdvice = syncAtEntry,
                        )
                        if (lastVoicePoseIndex != snap.currentPoseIndex) {
                            lastVoicePoseIndex = snap.currentPoseIndex
                            val syncSuffix = if (syncAtEntry.direction != BreathingPacingDirection.WAITING_FOR_BASELINE) {
                                " ${syncAtEntry.coachingCommand}"
                            } else {
                                ""
                            }
                            val cmd = "Next pose: ${step.pose.englishName}. ${step.pose.spokenStepCommand}$syncSuffix"
                            speakCoach(
                                cmd,
                                VoicePriority.POSE_TRANSITION,
                                dedupeKey = "transition_${step.pose.name}_${snap.currentPoseIndex}",
                            )
                        }
                        for (sec in 7 downTo 1) {
                            if (stateMachine.snapshot.state != SessionState.TRANSITIONING) return@launch
                            _uiState.value = _uiState.value.copy(transitionRemainingSec = sec)
                            delay(1_000L)
                        }
                        _uiState.value = _uiState.value.copy(transitionRemainingSec = 0)
                        stateMachine.dispatch(SessionEvent.TransitionComplete)
                        syncSnapshot()
                    }

                    SessionState.POSE_HOLD -> {
                        val wantsPresageHold = _uiState.value.measureVitalsDuringPoses && consent.value.presageMeasurementConsent
                        container.voiceCoach.setMeasurementSuppression(false)
                        container.voiceCommandController.setSuppressedForSilentBreathing(false)

                        val step = snap.currentStep ?: break
                        val startSec = _uiState.value.poseTimerRemainingSec.takeIf { it > 0 } ?: step.holdSeconds
                        var elapsedInHold = 0
                        var quietCaptureActive = false

                        for (sec in startSec downTo 1) {
                            if (stateMachine.snapshot.state != SessionState.POSE_HOLD) return@launch
                            _uiState.value = _uiState.value.copy(poseTimerRemainingSec = sec)

                            when {
                                elapsedInHold == 1 -> {
                                    speakCoach(
                                        step.pose.breathingCue,
                                        VoicePriority.POSE_CUE,
                                        dedupeKey = "breath_${step.pose.name}_${snap.currentPoseIndex}",
                                    )
                                }
                                wantsPresageHold && !quietCaptureActive && sec == 32 && elapsedInHold >= 8 -> {
                                    speakCoach(
                                        "Now hold completely still and quiet for 30 seconds while Presage measures your breathing and pulse.",
                                        VoicePriority.MEASUREMENT_NOTICE,
                                        dedupeKey = "quiet_start_${snap.currentPoseIndex}",
                                    )
                                    quietCaptureActive = true
                                }
                                wantsPresageHold && quietCaptureActive && sec == 29 -> {
                                    container.voiceCoach.setMeasurementSuppression(true)
                                    container.voiceCommandController.setSuppressedForSilentBreathing(true)
                                }
                                elapsedInHold > 2 && elapsedInHold % 8 == 0 -> {
                                    emitPeriodicCoachingTip(
                                        pose = step.pose,
                                        holdElapsedSec = elapsedInHold,
                                        remainingSec = sec,
                                        silentWindow = quietCaptureActive,
                                    )
                                }
                            }
                            delay(1_000L)
                            elapsedInHold++
                        }

                        _uiState.value = _uiState.value.copy(poseTimerRemainingSec = 0)
                        container.voiceCoach.setMeasurementSuppression(false)
                        container.voiceCommandController.setSuppressedForSilentBreathing(false)

                        if (wantsPresageHold) {
                            val synced = BreathingPoseSyncPolicy.evaluate(step.pose, presageState.value.breathingAverage)
                            _uiState.value = _uiState.value.copy(breathingSyncAdvice = synced)
                            val b = presageState.value.breathing
                            val p = presageState.value.pulse
                            if (synced.direction != BreathingPacingDirection.WAITING_FOR_BASELINE) {
                                speakCoach(
                                    synced.coachingCommand,
                                    VoicePriority.MEASUREMENT_NOTICE,
                                    dedupeKey = "measured_sync_${snap.currentPoseIndex}",
                                )
                            } else if (b.validity == VitalValidity.VALID && b.validSample != null) {
                                speakCoach(
                                    "Measured breathing ${b.validSample.value.toInt()} breaths per minute.",
                                    VoicePriority.MEASUREMENT_NOTICE,
                                    dedupeKey = "measured_b_${snap.currentPoseIndex}",
                                )
                            } else if (p.validity == VitalValidity.VALID && p.validSample != null) {
                                speakCoach(
                                    "Measured pulse ${p.validSample.value.toInt()} beats per minute.",
                                    VoicePriority.MEASUREMENT_NOTICE,
                                    dedupeKey = "measured_p_${snap.currentPoseIndex}",
                                )
                            }
                        }

                        cueSmoother.reset()
                        val after = stateMachine.dispatch(SessionEvent.PoseHoldComplete)
                        syncSnapshot()
                        if (after.state == SessionState.SUMMARY) {
                            speakCoach("Session complete. Well done.", VoicePriority.POSE_TRANSITION, "session_done")
                            finalizeAndPersistSummary()
                            stopSharedPipeline()
                            break
                        }
                        if (after.state != SessionState.TRANSITIONING) {
                            break
                        }
                    }

                    else -> break
                }
            }
        }
    }

    private fun maybeSpeakPoseFeedback(assessment: PoseAssessment) {
        val verbosity = profile.value.cueVerbosity
        when (assessment.cueStatus) {
            CueStatus.CANNOT_ASSESS -> {
                speakCoach(
                    assessment.primaryCue,
                    VoicePriority.FRAMING_GUIDANCE,
                    dedupeKey = "cannot_assess_${assessment.targetPose.name}",
                )
            }
            CueStatus.GOOD_VISIBILITY -> {
                if (verbosity != CueVerbosity.MINIMAL) {
                    speakCoach(
                        assessment.primaryCue,
                        VoicePriority.POSE_CUE,
                        dedupeKey = "good_${assessment.targetPose.name}",
                    )
                }
            }
            CueStatus.ADJUST_GENTLY -> {
                if (verbosity != CueVerbosity.MINIMAL) {
                    speakCoach(
                        assessment.primaryCue,
                        VoicePriority.POSE_CUE,
                        dedupeKey = "cue_${assessment.targetPose.name}_${assessment.primaryCue}",
                    )
                }
            }
        }
    }

    fun hasPhysicalConsiderations(): Boolean {
        val c = profile.value.considerations
        return c.isNotEmpty() && !(c.size == 1 && PhysicalConsideration.PREFER_NOT_TO_DISCLOSE in c)
    }

    private fun stopPoseTimerOnly() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun syncSnapshot() {
        _uiState.value = _uiState.value.copy(session = stateMachine.snapshot)
    }

    private fun emitPeriodicCoachingTip(
        pose: yoglow.yogaassistant.domain.yoga.YogaPose,
        holdElapsedSec: Int,
        remainingSec: Int,
        silentWindow: Boolean,
    ) {
        val tips = pose.coachingTips
        if (tips.isNotEmpty()) {
            tipIndex = (tipIndex + 1) % tips.size
            val tipText = tips[tipIndex]
            _uiState.value = _uiState.value.copy(currentImprovementTip = tipText)
            if (!silentWindow && profile.value.cueVerbosity != CueVerbosity.MINIMAL) {
                val liveAdjust = _uiState.value.latestAssessment
                    ?.takeIf { it.cueStatus == CueStatus.ADJUST_GENTLY }
                    ?.primaryCue
                val spoken = liveAdjust ?: if (remainingSec <= 12) {
                    "$remainingSec seconds left. ${pose.breathingCue}"
                } else {
                    tipText
                }
                speakCoach(
                    spoken,
                    VoicePriority.POSE_CUE,
                    dedupeKey = "periodic_${pose.name}_$holdElapsedSec",
                )
            }
        }
    }

    private fun handleVoiceCommand(command: VoiceCommand) {
        val activeState = stateMachine.snapshot.state
        if (activeState !in setOf(
                SessionState.TRANSITIONING,
                SessionState.POSE_HOLD,
                SessionState.PAUSED,
            )
        ) {
            return
        }
        val label = when (command) {
            VoiceCommand.Pause -> {
                pauseSession()
                container.voiceCoach.speak("Session paused.", VoicePriority.POSE_TRANSITION, "cmd_pause")
                "Voice: Paused"
            }
            VoiceCommand.Resume -> {
                resumeSession()
                container.voiceCoach.speak("Resuming practice.", VoicePriority.POSE_TRANSITION, "cmd_resume")
                "Voice: Resumed"
            }
            VoiceCommand.NextPose -> {
                container.voiceCoach.speak("Moving to next pose.", VoicePriority.POSE_TRANSITION, "cmd_next")
                skipCurrentPose()
                "Voice: Next Pose"
            }
            VoiceCommand.StopSession -> {
                stopSessionByUser(completeToSummary = true)
                "Voice: Stopping session"
            }
            VoiceCommand.MuteVoice -> {
                saveProfile(profile.value.copy(voiceEnabled = false))
                "Voice: Muted"
            }
            VoiceCommand.UnmuteVoice -> {
                saveProfile(profile.value.copy(voiceEnabled = true))
                container.voiceCoach.setEnabled(true)
                container.voiceCoach.speak("Voice guidance unmuted.", VoicePriority.POSE_TRANSITION, "cmd_unmute")
                "Voice: Unmuted"
            }
            VoiceCommand.GiveTip -> {
                val adjust = _uiState.value.latestAssessment?.takeIf { it.cueStatus == CueStatus.ADJUST_GENTLY }
                if (adjust != null) {
                    container.voiceCoach.speak(adjust.primaryCue, VoicePriority.POSE_CUE, "cmd_adjust")
                } else {
                    requestNextCoachingTip(speakOut = true)
                }
                "Voice: Shared tip"
            }
            VoiceCommand.ReadStatus -> {
                val b = presageState.value.breathing
                val p = presageState.value.pulse
                val statusMsg = when {
                    b.validity == VitalValidity.VALID && b.validSample != null ->
                        "Breathing rate is ${b.validSample.value.toInt()} breaths per minute."
                    p.validity == VitalValidity.VALID && p.validSample != null ->
                        "Pulse rate is ${p.validSample.value.toInt()} beats per minute. Breathing is ${b.statusReason}."
                    else ->
                        "Breathing measurement is ${b.statusReason}."
                }
                container.voiceCoach.speak(statusMsg, VoicePriority.MEASUREMENT_NOTICE, "cmd_status")
                "Voice: Status read"
            }
        }
        _uiState.value = _uiState.value.copy(lastVoiceCommandBanner = label)
    }

    override fun onCleared() {
        super.onCleared()
        stopPoseTimerOnly()
        container.cameraPipeline.release()
        container.voiceCommandController.shutdown()
        container.voiceCoach.shutdown()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return YogaSessionViewModel(container) as T
        }
    }
}
