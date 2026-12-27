package yoglow.yogaassistant.integration.tts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePromptPolicyTest {

    @Test
    fun `speech is suppressed during breathing measurement except safety stop`() {
        val policy = VoicePromptPolicy(defaultCooldownMs = 5_000L)
        policy.suppressedForMeasurement = true

        assertFalse(policy.shouldSpeak(VoicePriority.POSE_CUE, "cue1", nowMs = 1_000L))
        assertFalse(policy.shouldSpeak(VoicePriority.MEASUREMENT_NOTICE, "hint", nowMs = 10_000L))
        assertTrue(policy.shouldSpeak(VoicePriority.SAFETY_STOP, "stop", nowMs = 11_000L, bypassSuppression = true))
    }

    @Test
    fun `cooldown blocks duplicate rapid cues while higher priority preempts`() {
        val policy = VoicePromptPolicy(defaultCooldownMs = 5_000L)

        assertTrue(policy.shouldSpeak(VoicePriority.POSE_CUE, "cue_a", nowMs = 1_000L))
        assertFalse(policy.shouldSpeak(VoicePriority.POSE_CUE, "cue_a", nowMs = 3_000L))
        assertTrue(policy.shouldSpeak(VoicePriority.POSE_TRANSITION, "next_pose", nowMs = 3_500L))
    }
}
