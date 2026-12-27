package yoglow.yogaassistant

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import yoglow.yogaassistant.app.theme.YogaAssistantTheme
import yoglow.yogaassistant.core.privacy.ConsentState
import yoglow.yogaassistant.core.privacy.UserProfile
import yoglow.yogaassistant.data.local.SessionRecordEntity
import yoglow.yogaassistant.feature.history.HistoryScreen
import yoglow.yogaassistant.feature.measurement.RecoveryMeasurementScreen
import yoglow.yogaassistant.feature.onboarding.ConsentScreen
import yoglow.yogaassistant.feature.onboarding.ProfileCurationScreen
import yoglow.yogaassistant.integration.presage.PresageStatusSnapshot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingAndSafetyUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun consentTogglesAreNotPrecheckedByDefault() {
        var saved: ConsentState? = null
        composeTestRule.setContent {
            YogaAssistantTheme {
                ConsentScreen(
                    initialConsent = ConsentState(),
                    onContinue = { saved = it },
                    onBack = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Continue without camera").assertIsDisplayed().performClick()
        assertTrue(saved != null && !saved!!.cameraProcessingConsent && !saved!!.presageTelemetryOptIn)
    }

    @Test
    fun profileSkipButtonWorksWithoutForcingMedicalDetails() {
        var skipped = false
        composeTestRule.setContent {
            YogaAssistantTheme {
                ProfileCurationScreen(
                    initialProfile = UserProfile(),
                    onSave = {},
                    onSkip = { skipped = true },
                )
            }
        }
        composeTestRule.onNodeWithText("Skip all").performClick()
        assertTrue(skipped)
    }

    @Test
    fun missingPresageCredentialsShowsHonestUnavailableNotice() {
        composeTestRule.setContent {
            YogaAssistantTheme {
                RecoveryMeasurementScreen(
                    presageState = PresageStatusSnapshot(credentialsConfigured = false),
                    presageConsentEnabled = true,
                    isPostSessionFlow = false,
                    onStartCapture = { _, _ -> },
                    onStopCapture = {},
                    onBack = {},
                )
            }
        }
        composeTestRule.onNodeWithText(
            "Breathing measurement unavailable on this build: Presage API key or OAuth config is missing. See README.md for setup.",
        ).assertIsDisplayed()
    }

    @Test
    fun historyDeleteAllTriggersConfirmationAndCallback() {
        var deletedAll = false
        val fakeRecord = SessionRecordEntity(
            id = 1L,
            startedAtEpochMs = 1_000L,
            endedAtEpochMs = 61_000L,
            durationSeconds = 60,
            completedPosesCsv = "Tadasana",
            skippedPosesCsv = "",
            notableCuesSummary = "",
            breathingRateValue = null,
            breathingConfidence = null,
            breathingTimestampEpochMs = null,
            pulseRateValue = null,
            pulseConfidence = null,
            pulseTimestampEpochMs = null,
            vitalsSource = "NONE",
            vitalsUnavailableReason = "Test",
        )
        composeTestRule.setContent {
            YogaAssistantTheme {
                HistoryScreen(
                    sessions = listOf(fakeRecord),
                    onDeleteSession = {},
                    onDeleteAll = { deletedAll = true },
                    onBack = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Clear all").performClick()
        composeTestRule.onNodeWithText("Delete all").performClick()
        assertTrue(deletedAll)
    }
}
