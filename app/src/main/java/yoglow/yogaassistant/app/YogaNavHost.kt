package yoglow.yogaassistant.app

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import yoglow.yogaassistant.core.permissions.CameraPermissionHelper
import yoglow.yogaassistant.domain.pose.FramingMode
import yoglow.yogaassistant.feature.camera_setup.CameraSetupScreen
import yoglow.yogaassistant.feature.history.HistoryScreen
import yoglow.yogaassistant.feature.history.SessionSummaryScreen
import yoglow.yogaassistant.feature.home.HomeScreen
import yoglow.yogaassistant.feature.home.PoseLibraryScreen
import yoglow.yogaassistant.feature.measurement.RecoveryMeasurementScreen
import yoglow.yogaassistant.feature.onboarding.ConsentScreen
import yoglow.yogaassistant.feature.onboarding.ProfileCurationScreen
import yoglow.yogaassistant.feature.onboarding.WelcomeScreen
import yoglow.yogaassistant.feature.session.LiveSessionScreen
import yoglow.yogaassistant.feature.session.SessionBriefingScreen
import yoglow.yogaassistant.feature.session.YogaSessionViewModel
import yoglow.yogaassistant.feature.settings.SettingsScreen

object Routes {
    const val WELCOME = "welcome"
    const val CONSENT = "consent"
    const val PROFILE = "profile"
    const val HOME = "home"
    const val POSE_LIBRARY = "pose_library"
    const val CAMERA_SETUP = "camera_setup"
    const val SESSION_BRIEFING = "session_briefing"
    const val LIVE_SESSION = "live_session"
    const val RECOVERY_SESSION = "recovery_session"
    const val RECOVERY_STANDALONE = "recovery_standalone"
    const val SESSION_SUMMARY = "session_summary"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

@Composable
fun YogaNavHost(
    viewModel: YogaSessionViewModel,
    navController: NavHostController = rememberNavController(),
) {
    val context = LocalContext.current
    val consent by viewModel.consent.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val latestSession by viewModel.latestSession.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val poseFrame by viewModel.poseFrame.collectAsStateWithLifecycle()
    val cameraTelemetry by viewModel.cameraTelemetry.collectAsStateWithLifecycle()
    val presageState by viewModel.presageState.collectAsStateWithLifecycle()
    val voiceListeningState by viewModel.voiceListeningState.collectAsStateWithLifecycle()

    val startDestination = if (profile.onboardingCompleted) Routes.HOME else Routes.WELCOME

    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onStart = { navController.navigate(Routes.CONSENT) },
                onContinueAsGuest = {
                    viewModel.saveProfile(profile.copy(onboardingCompleted = true))
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.CONSENT) {
            ConsentScreen(
                initialConsent = consent,
                onContinue = { updated ->
                    viewModel.saveConsent(updated)
                    navController.navigate(Routes.PROFILE)
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.PROFILE) {
            ProfileCurationScreen(
                initialProfile = profile,
                onSave = { updated ->
                    viewModel.saveProfile(updated)
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
                onSkip = {
                    viewModel.saveProfile(profile.copy(onboardingCompleted = true))
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                profile = profile,
                consent = consent,
                latestSession = latestSession,
                onStartSession = { mode ->
                    viewModel.prepareSessionFlow(
                        hasCameraPermission = CameraPermissionHelper.hasCameraPermission(context),
                        focusMode = mode,
                    )
                    if (consent.canStartCameraSession) {
                        navController.navigate(Routes.CAMERA_SETUP)
                    } else {
                        navController.navigate(Routes.CONSENT)
                    }
                },
                onOpenRecoveryCheck = { navController.navigate(Routes.RECOVERY_STANDALONE) },
                onOpenPoseLibrary = { navController.navigate(Routes.POSE_LIBRARY) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenDebugSpike = {
                    runCatching {
                        val spikeClass = Class.forName("yoglow.yogaassistant.debug.PresageSpikeActivity")
                        context.startActivity(Intent(context, spikeClass))
                    }
                },
            )
        }

        composable(Routes.POSE_LIBRARY) {
            PoseLibraryScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.CAMERA_SETUP) {
            val framingMode = if (uiState.session.plan.focusMode.requiresFullBodyFraming) {
                FramingMode.FULL_BODY
            } else {
                FramingMode.SEATED_UPPER_BODY
            }
            CameraSetupScreen(
                framingMode = framingMode,
                poseFrame = poseFrame,
                framingCheck = uiState.framingCheck,
                cameraTelemetry = cameraTelemetry,
                presageSnapshot = presageState,
                selectedLens = uiState.selectedLens,
                onSwitchLens = { viewModel.switchLens() },
                onStartCameraPreview = { owner, pv, lens ->
                    viewModel.startCameraPreviewOnly(owner, pv, lens)
                },
                onStopCameraPreview = { viewModel.stopSharedPipeline() },
                onContinueToBriefing = {
                    viewModel.startBriefing()
                    navController.navigate(Routes.SESSION_BRIEFING)
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SESSION_BRIEFING) {
            SessionBriefingScreen(
                plan = uiState.session.plan,
                hasPhysicalConsiderations = viewModel.hasPhysicalConsiderations(),
                presageConsentEnabled = consent.presageMeasurementConsent,
                measureDuringPoses = uiState.measureVitalsDuringPoses,
                onToggleMeasureDuringPoses = { viewModel.setMeasureVitalsDuringPoses(it) },
                onTestVoiceCoach = { viewModel.testVoiceCoach() },
                onBeginPractice = {
                    viewModel.startPractice()
                    navController.navigate(Routes.LIVE_SESSION)
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.LIVE_SESSION) {
            LiveSessionScreen(
                uiState = uiState,
                poseFrame = poseFrame,
                cameraTelemetry = cameraTelemetry,
                presageState = presageState,
                voiceListeningState = voiceListeningState,
                voiceEnabled = profile.voiceEnabled,
                voiceCommandsEnabled = profile.voiceCommandsEnabled,
                hasPhysicalConsiderations = viewModel.hasPhysicalConsiderations(),
                onStartSharedPipeline = { owner, pv ->
                    viewModel.startSharedSessionPipeline(owner, pv)
                },
                onStopPipeline = { viewModel.stopSharedPipeline() },
                onToggleVoice = { viewModel.toggleVoiceEnabled() },
                onToggleVoiceCommands = { viewModel.setVoiceCommandsEnabled(it) },
                onRequestNextTip = { viewModel.requestNextCoachingTip(speakOut = true) },
                onSkipPose = { viewModel.skipCurrentPose() },
                onPause = { viewModel.pauseSession() },
                onResume = { viewModel.resumeSession() },
                onEndSession = {
                    viewModel.stopSessionByUser(completeToSummary = true)
                    navController.navigate(Routes.SESSION_SUMMARY) {
                        popUpTo(Routes.HOME)
                    }
                },
                onGoToRecovery = {
                    navController.navigate(Routes.RECOVERY_SESSION) {
                        popUpTo(Routes.LIVE_SESSION) { inclusive = true }
                    }
                },
                onGoToSummary = {
                    navController.navigate(Routes.SESSION_SUMMARY) {
                        popUpTo(Routes.HOME)
                    }
                },
            )
        }

        composable(Routes.RECOVERY_SESSION) {
            RecoveryMeasurementScreen(
                presageState = presageState,
                presageConsentEnabled = consent.presageMeasurementConsent,
                isPostSessionFlow = true,
                onStartCapture = { pv, front -> viewModel.startDedicatedRecoveryMeasurement(pv, front) },
                onStopCapture = { finish ->
                    viewModel.stopRecoveryMeasurement(finish)
                    if (finish) {
                        navController.navigate(Routes.SESSION_SUMMARY) {
                            popUpTo(Routes.HOME)
                        }
                    }
                },
                onBack = {
                    viewModel.stopRecoveryMeasurement(finishToSummary = true)
                    navController.navigate(Routes.SESSION_SUMMARY) {
                        popUpTo(Routes.HOME)
                    }
                },
            )
        }

        composable(Routes.RECOVERY_STANDALONE) {
            RecoveryMeasurementScreen(
                presageState = presageState,
                presageConsentEnabled = consent.presageMeasurementConsent,
                isPostSessionFlow = false,
                onStartCapture = { pv, front -> viewModel.startDedicatedRecoveryMeasurement(pv, front) },
                onStopCapture = { viewModel.stopRecoveryMeasurement(false) },
                onBack = {
                    viewModel.stopRecoveryMeasurement(false)
                    navController.popBackStack()
                },
            )
        }

        composable(Routes.SESSION_SUMMARY) {
            SessionSummaryScreen(
                summary = uiState.lastSummary,
                localHistorySaved = consent.localHistoryConsent,
                onDoneHome = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.HISTORY) {
            HistoryScreen(
                sessions = sessions,
                onDeleteSession = { viewModel.deleteSession(it) },
                onDeleteAll = { viewModel.deleteAllData() },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                consent = consent,
                profile = profile,
                presageState = presageState,
                experimentalRoiEnabled = uiState.experimentalRoiEnabled,
                onUpdateConsent = { viewModel.saveConsent(it) },
                onToggleVoice = { viewModel.toggleVoiceEnabled() },
                onToggleVoiceCommands = { viewModel.setVoiceCommandsEnabled(it) },
                onEditProfile = { navController.navigate(Routes.PROFILE) },
                onToggleExperimentalRoi = { viewModel.toggleExperimentalRoi(it) },
                onExportData = { viewModel.shareExportJson(context) },
                onDeleteAllData = { viewModel.deleteAllData() },
                onBack = { navController.popBackStack() },
            )
        }
    }
}
