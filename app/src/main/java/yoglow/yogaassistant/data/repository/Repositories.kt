package yoglow.yogaassistant.data.repository

import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.data.local.SessionDao
import yoglow.yogaassistant.data.local.SessionRecordEntity
import yoglow.yogaassistant.data.local.UserPreferencesStore
import yoglow.yogaassistant.domain.vitals.MetricSource
import yoglow.yogaassistant.domain.vitals.VitalSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

data class SessionSummaryRecord(
    val id: Long = 0L,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val durationSeconds: Int,
    val completedPoses: List<String>,
    val skippedPoses: List<String>,
    val notableCues: List<String>,
    val breathingSample: VitalSample?,
    val pulseSample: VitalSample?,
    val vitalsUnavailableReason: String?,
)

interface SessionRepository {
    val sessions: Flow<List<SessionRecordEntity>>
    val latestSession: Flow<SessionRecordEntity?>
    suspend fun saveIfConsented(summary: SessionSummaryRecord, hasHistoryConsent: Boolean): Long?
    suspend fun deleteSession(id: Long)
    suspend fun deleteAllSessions()
    suspend fun exportLocalDataJson(): String
}

interface UserProfileRepository {
    val consent: Flow<ConsentState>
    val profile: Flow<UserProfile>
    suspend fun updateConsent(consent: ConsentState)
    suspend fun updateProfile(profile: UserProfile)
    suspend fun deleteAllUserPreferences()
}

class LocalUserProfileRepository(
    private val store: UserPreferencesStore,
) : UserProfileRepository {
    override val consent: Flow<ConsentState> = store.consentFlow
    override val profile: Flow<UserProfile> = store.profileFlow

    override suspend fun updateConsent(consent: ConsentState) = store.saveConsent(consent)
    override suspend fun updateProfile(profile: UserProfile) = store.saveProfile(profile)
    override suspend fun deleteAllUserPreferences() = store.clearAll()
}

class LocalSessionRepository(
    private val sessionDao: SessionDao,
    private val profileRepository: UserProfileRepository,
) : SessionRepository {

    override val sessions: Flow<List<SessionRecordEntity>> = sessionDao.observeAll()
    override val latestSession: Flow<SessionRecordEntity?> = sessionDao.observeLatest()

    override suspend fun saveIfConsented(
        summary: SessionSummaryRecord,
        hasHistoryConsent: Boolean,
    ): Long? {
        if (!hasHistoryConsent) return null
        val breathing = summary.breathingSample?.takeIf { it.source == MetricSource.PRESAGE }
        val pulse = summary.pulseSample?.takeIf { it.source == MetricSource.PRESAGE }
        val source = if (breathing != null || pulse != null) MetricSource.PRESAGE.name else "NONE"
        val entity = SessionRecordEntity(
            startedAtEpochMs = summary.startedAtEpochMs,
            endedAtEpochMs = summary.endedAtEpochMs,
            durationSeconds = summary.durationSeconds,
            completedPosesCsv = summary.completedPoses.joinToString("|"),
            skippedPosesCsv = summary.skippedPoses.joinToString("|"),
            notableCuesSummary = summary.notableCues.take(6).joinToString(" • "),
            breathingRateValue = breathing?.value,
            breathingConfidence = breathing?.confidence,
            breathingTimestampEpochMs = breathing?.receivedAtEpochMs,
            pulseRateValue = pulse?.value,
            pulseConfidence = pulse?.confidence,
            pulseTimestampEpochMs = pulse?.receivedAtEpochMs,
            vitalsSource = source,
            vitalsUnavailableReason = summary.vitalsUnavailableReason,
        )
        return sessionDao.insert(entity)
    }

    override suspend fun deleteSession(id: Long) = sessionDao.deleteById(id)

    override suspend fun deleteAllSessions() = sessionDao.deleteAll()

    override suspend fun exportLocalDataJson(): String {
        val profile = profileRepository.profile.first()
        val consent = profileRepository.consent.first()
        val allSessions = sessionDao.observeAll().first()

        val root = JSONObject()
        root.put("exportedAtEpochMs", System.currentTimeMillis())
        root.put(
            "consent",
            JSONObject().apply {
                put("cameraProcessing", consent.cameraProcessingConsent)
                put("presageMeasurement", consent.presageMeasurementConsent)
                put("localHistory", consent.localHistoryConsent)
                put("presageTelemetryOptIn", consent.presageTelemetryOptIn)
            },
        )
        root.put(
            "profile",
            JSONObject().apply {
                put("displayName", profile.displayName)
                put("experience", profile.experience.name)
                put("preferredDurationMinutes", profile.preferredDurationMinutes)
                put("goals", JSONArray(profile.goals.map { it.name }))
                put("considerations", JSONArray(profile.considerations.map { it.name }))
                put("cueVerbosity", profile.cueVerbosity.name)
                put("voiceEnabled", profile.voiceEnabled)
            },
        )
        root.put(
            "sessions",
            JSONArray(
                allSessions.map { s ->
                    JSONObject().apply {
                        put("id", s.id)
                        put("startedAtEpochMs", s.startedAtEpochMs)
                        put("endedAtEpochMs", s.endedAtEpochMs)
                        put("durationSeconds", s.durationSeconds)
                        put("completedPoses", s.completedPosesCsv.split("|").filter { it.isNotBlank() })
                        put("skippedPoses", s.skippedPosesCsv.split("|").filter { it.isNotBlank() })
                        put("vitalsSource", s.vitalsSource)
                        put("breathingRateValue", s.breathingRateValue)
                        put("breathingConfidence", s.breathingConfidence)
                        put("pulseRateValue", s.pulseRateValue)
                        put("pulseConfidence", s.pulseConfidence)
                        put("vitalsUnavailableReason", s.vitalsUnavailableReason)
                    }
                },
            ),
        )
        return root.toString(2)
    }
}
