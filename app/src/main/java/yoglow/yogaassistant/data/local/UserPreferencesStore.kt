package yoglow.yogaassistant.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.CueVerbosity
import yoglow.yogaassistant.core.privacy.PhysicalConsideration
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.core.privacy.YogaExperience
import yoglow.yogaassistant.core.privacy.YogaGoal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yogaDataStore: DataStore<Preferences> by preferencesDataStore(name = "yoga_user_prefs")

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val CAMERA_CONSENT = booleanPreferencesKey("consent_camera")
        val PRESAGE_CONSENT = booleanPreferencesKey("consent_presage")
        val HISTORY_CONSENT = booleanPreferencesKey("consent_history")
        val TELEMETRY_OPT_IN = booleanPreferencesKey("consent_presage_telemetry")

        val DISPLAY_NAME = stringPreferencesKey("profile_name")
        val EXPERIENCE = stringPreferencesKey("profile_experience")
        val PREFERRED_DURATION = intPreferencesKey("profile_duration_min")
        val GOALS = stringSetPreferencesKey("profile_goals")
        val CONSIDERATIONS = stringSetPreferencesKey("profile_considerations")
        val CUE_VERBOSITY = stringPreferencesKey("profile_cue_verbosity")
        val VOICE_ENABLED = booleanPreferencesKey("profile_voice_enabled")
        val VOICE_COMMANDS_ENABLED = booleanPreferencesKey("profile_voice_commands_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("profile_onboarding_done")
    }

    val consentFlow: Flow<ConsentState> = context.yogaDataStore.data.map { prefs ->
        ConsentState(
            cameraProcessingConsent = prefs[Keys.CAMERA_CONSENT] ?: false,
            presageMeasurementConsent = prefs[Keys.PRESAGE_CONSENT] ?: false,
            localHistoryConsent = prefs[Keys.HISTORY_CONSENT] ?: false,
            presageTelemetryOptIn = prefs[Keys.TELEMETRY_OPT_IN] ?: false,
        )
    }

    val profileFlow: Flow<UserProfile> = context.yogaDataStore.data.map { prefs ->
        val experience = prefs[Keys.EXPERIENCE]?.let { raw ->
            runCatching { YogaExperience.valueOf(raw) }.getOrNull()
        } ?: YogaExperience.NEW

        val goals = prefs[Keys.GOALS]?.mapNotNull { raw ->
            runCatching { YogaGoal.valueOf(raw) }.getOrNull()
        }?.toSet() ?: setOf(YogaGoal.LEARN_BASIC_POSES)

        val considerations = prefs[Keys.CONSIDERATIONS]?.mapNotNull { raw ->
            runCatching { PhysicalConsideration.valueOf(raw) }.getOrNull()
        }?.toSet() ?: emptySet()

        val verbosity = prefs[Keys.CUE_VERBOSITY]?.let { raw ->
            runCatching { CueVerbosity.valueOf(raw) }.getOrNull()
        } ?: CueVerbosity.GENTLE

        UserProfile(
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            experience = experience,
            preferredDurationMinutes = prefs[Keys.PREFERRED_DURATION] ?: 10,
            goals = goals,
            considerations = considerations,
            cueVerbosity = verbosity,
            voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            voiceCommandsEnabled = prefs[Keys.VOICE_COMMANDS_ENABLED] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun saveConsent(consent: ConsentState) {
        context.yogaDataStore.edit { prefs ->
            prefs[Keys.CAMERA_CONSENT] = consent.cameraProcessingConsent
            prefs[Keys.PRESAGE_CONSENT] = consent.presageMeasurementConsent
            prefs[Keys.HISTORY_CONSENT] = consent.localHistoryConsent
            prefs[Keys.TELEMETRY_OPT_IN] = consent.presageTelemetryOptIn
        }
    }

    suspend fun saveProfile(profile: UserProfile) {
        context.yogaDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = profile.displayName
            prefs[Keys.EXPERIENCE] = profile.experience.name
            prefs[Keys.PREFERRED_DURATION] = profile.preferredDurationMinutes
            prefs[Keys.GOALS] = profile.goals.map { it.name }.toSet()
            prefs[Keys.CONSIDERATIONS] = profile.considerations.map { it.name }.toSet()
            prefs[Keys.CUE_VERBOSITY] = profile.cueVerbosity.name
            prefs[Keys.VOICE_ENABLED] = profile.voiceEnabled
            prefs[Keys.VOICE_COMMANDS_ENABLED] = profile.voiceCommandsEnabled
            prefs[Keys.ONBOARDING_COMPLETED] = profile.onboardingCompleted
        }
    }

    suspend fun clearAll() {
        context.yogaDataStore.edit { it.clear() }
    }
}
