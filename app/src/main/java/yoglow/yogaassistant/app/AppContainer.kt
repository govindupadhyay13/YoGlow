package yoglow.yogaassistant.app

import android.app.Application
import yoglow.yogaassistant.core.camera.CameraXFramePipeline
import yoglow.yogaassistant.core.common.AppClock
import yoglow.yogaassistant.core.common.DefaultDispatcherProvider
import yoglow.yogaassistant.core.common.DispatcherProvider
import yoglow.yogaassistant.core.common.SystemAppClock
import yoglow.yogaassistant.data.local.UserPreferencesStore
import yoglow.yogaassistant.data.local.YogaDatabase
import yoglow.yogaassistant.data.repository.LocalSessionRepository
import yoglow.yogaassistant.data.repository.LocalUserProfileRepository
import yoglow.yogaassistant.data.repository.SessionRepository
import yoglow.yogaassistant.data.repository.UserProfileRepository
import yoglow.yogaassistant.domain.pose.PoseAnalyzer
import yoglow.yogaassistant.domain.pose.PoseRuleEngine
import yoglow.yogaassistant.integration.mediapipe.MediaPipePoseAnalyzer
import yoglow.yogaassistant.integration.presage.PresageVitalsProvider
import yoglow.yogaassistant.integration.presage.VitalsProvider
import yoglow.yogaassistant.integration.tts.AndroidTtsVoiceCoach
import yoglow.yogaassistant.integration.tts.VoiceCoach
import yoglow.yogaassistant.integration.voice.AndroidVoiceCommandRecognizer
import yoglow.yogaassistant.integration.voice.VoiceCommandController

class AppContainer(application: Application) {
    val clock: AppClock = SystemAppClock()
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider()

    private val preferencesStore = UserPreferencesStore(application)
    private val database = YogaDatabase.build(application)

    val userProfileRepository: UserProfileRepository = LocalUserProfileRepository(preferencesStore)
    val sessionRepository: SessionRepository = LocalSessionRepository(database.sessionDao(), userProfileRepository)

    val poseAnalyzer: PoseAnalyzer = MediaPipePoseAnalyzer(application)
    val vitalsProvider: VitalsProvider = PresageVitalsProvider(application, clock)
    val cameraPipeline = CameraXFramePipeline(application, poseAnalyzer, vitalsProvider)
    val voiceCoach: VoiceCoach = AndroidTtsVoiceCoach(application, clock)
    val voiceCommandController: VoiceCommandController = AndroidVoiceCommandRecognizer(application)
    val poseRuleEngine = PoseRuleEngine()
}

class YogaAssistantApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
