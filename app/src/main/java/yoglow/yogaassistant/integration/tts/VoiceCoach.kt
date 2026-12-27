package yoglow.yogaassistant.integration.tts

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.util.Log
import yoglow.yogaassistant.core.common.AppClock
import java.util.Locale

enum class VoicePriority(val level: Int) {
    POSE_CUE(1),
    FRAMING_GUIDANCE(2),
    POSE_TRANSITION(3),
    MEASUREMENT_NOTICE(4),
    SAFETY_STOP(5),
}

interface VoiceCoach {
    fun setEnabled(enabled: Boolean)
    fun setMeasurementSuppression(suppressSpeech: Boolean)
    fun speak(message: String, priority: VoicePriority, dedupeKey: String = message): Boolean
    fun speakImmediateTest(message: String): Boolean
    fun stopSpeaking()
    fun shutdown()
}

/**
 * Pure Kotlin cooldown/priority/suppression gate so voice rules can be JVM unit tested.
 */
class VoicePromptPolicy(
    private val defaultCooldownMs: Long = 3_500L,
) {
    var enabled: Boolean = true
    var suppressedForMeasurement: Boolean = false

    private var lastSpokenTimeMs: Long = Long.MIN_VALUE
    private var lastPriority: Int = 0
    private val lastByKeyMs = mutableMapOf<String, Long>()

    fun shouldSpeak(
        priority: VoicePriority,
        dedupeKey: String,
        nowMs: Long,
        bypassSuppression: Boolean = false,
    ): Boolean {
        if (!enabled) return false
        if (suppressedForMeasurement && !bypassSuppression) return false

        val lastKeyTime = lastByKeyMs[dedupeKey]
        if (lastKeyTime != null && (nowMs - lastKeyTime) < defaultCooldownMs * 2) {
            return false
        }

        val sinceLastAny = if (lastSpokenTimeMs == Long.MIN_VALUE) Long.MAX_VALUE else (nowMs - lastSpokenTimeMs)
        val allow = when {
            priority == VoicePriority.SAFETY_STOP -> true
            priority.level > lastPriority -> true
            sinceLastAny >= defaultCooldownMs -> true
            else -> false
        }

        if (allow) {
            lastSpokenTimeMs = nowMs
            lastPriority = priority.level
            lastByKeyMs[dedupeKey] = nowMs
        }
        return allow
    }

    fun reset() {
        lastSpokenTimeMs = Long.MIN_VALUE
        lastPriority = 0
        lastByKeyMs.clear()
    }
}

/**
 * Deterministic Android TextToSpeech coach.
 * Fixes Android 11+ initialization timing: configures language/audio attributes inside onInit(SUCCESS),
 * checks readiness before consuming cooldowns, and queues any initial prompt received during warmup.
 */
class AndroidTtsVoiceCoach(
    context: Context,
    private val clock: AppClock,
) : VoiceCoach {

    private companion object {
        const val TAG = "AndroidTtsVoiceCoach"
    }

    private val policy = VoicePromptPolicy(defaultCooldownMs = 3_500L)

    @Volatile
    private var ready = false

    @Volatile
    private var pendingMessage: Triple<String, VoicePriority, String>? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            configureAfterInit()
            ready = true
            val queued = pendingMessage
            pendingMessage = null
            if (queued != null) {
                speak(queued.first, queued.second, queued.third)
            }
        } else {
            Log.e(TAG, "TextToSpeech init failed with status=$status")
            ready = false
        }
    }

    private fun configureAfterInit() {
        runCatching {
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            val langResult = tts.setLanguage(Locale.US)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault())
            }
            tts.setSpeechRate(0.95f)
            tts.setPitch(1.0f)
        }.onFailure {
            Log.w(TAG, "TTS post-init configuration warning", it)
        }
    }

    override fun setEnabled(enabled: Boolean) {
        policy.enabled = enabled
        if (!enabled) {
            pendingMessage = null
            stopSpeaking()
        }
    }

    override fun setMeasurementSuppression(suppressSpeech: Boolean) {
        policy.suppressedForMeasurement = suppressSpeech
        if (suppressSpeech) {
            pendingMessage = null
            stopSpeaking()
        }
    }

    override fun speak(message: String, priority: VoicePriority, dedupeKey: String): Boolean {
        val bypass = priority == VoicePriority.SAFETY_STOP
        if (!ready) {
            if (policy.enabled && (!policy.suppressedForMeasurement || bypass)) {
                pendingMessage = Triple(message, priority, dedupeKey)
            }
            return false
        }
        if (!policy.shouldSpeak(priority, dedupeKey, clock.elapsedRealtimeMs(), bypassSuppression = bypass)) {
            return false
        }
        val queueMode = if (priority.level >= VoicePriority.POSE_TRANSITION.level) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        val result = tts.speak(message, queueMode, null, dedupeKey)
        if (result == TextToSpeech.ERROR) {
            Log.e(TAG, "tts.speak returned ERROR for: $dedupeKey")
            return false
        }
        return true
    }

    override fun speakImmediateTest(message: String): Boolean {
        if (!ready) {
            pendingMessage = Triple(message, VoicePriority.SAFETY_STOP, "test_${clock.elapsedRealtimeMs()}")
            return false
        }
        val result = tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "voice_test")
        return result == TextToSpeech.SUCCESS
    }

    override fun stopSpeaking() {
        runCatching { tts.stop() }
    }

    override fun shutdown() {
        pendingMessage = null
        stopSpeaking()
        policy.reset()
        runCatching { tts.shutdown() }
        ready = false
    }
}
