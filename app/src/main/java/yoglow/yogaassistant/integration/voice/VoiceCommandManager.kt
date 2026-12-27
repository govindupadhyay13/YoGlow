package yoglow.yogaassistant.integration.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface VoiceCommand {
    data object Pause : VoiceCommand
    data object Resume : VoiceCommand
    data object NextPose : VoiceCommand
    data object StopSession : VoiceCommand
    data object MuteVoice : VoiceCommand
    data object UnmuteVoice : VoiceCommand
    data object GiveTip : VoiceCommand
    data object ReadStatus : VoiceCommand
}

data class VoiceListeningState(
    val available: Boolean = true,
    val enabled: Boolean = false,
    val isListening: Boolean = false,
    val suppressedForSilentBreathing: Boolean = false,
    val lastHeardText: String? = null,
    val lastMatchedCommand: String? = null,
    val statusNote: String = "Voice commands off",
)

/**
 * Pure Kotlin deterministic parser for hands-free yoga session voice commands.
 */
object VoiceCommandParser {

    fun parse(candidates: List<String>): VoiceCommand? {
        for (raw in candidates) {
            val normalized = raw.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (normalized.isEmpty()) continue

            val cmd = parseSingle(normalized)
            if (cmd != null) return cmd
        }
        return null
    }

    private fun parseSingle(text: String): VoiceCommand? {
        val tokens = text.split(' ').toSet()
        return when {
            "unmute" in tokens || "speak" in text || "voice on" in text -> VoiceCommand.UnmuteVoice
            "mute" in tokens || "quiet" in tokens || "silence" in tokens || "voice off" in text -> VoiceCommand.MuteVoice
            "pause" in tokens || "hold on" in text || "wait" in tokens -> VoiceCommand.Pause
            "resume" in tokens || "continue" in tokens || "carry on" in text -> VoiceCommand.Resume
            "next" in tokens || "skip" in tokens -> VoiceCommand.NextPose
            "stop" in tokens || "end session" in text || "finish" in tokens || "quit" in tokens || "exit" in tokens -> VoiceCommand.StopSession
            "tip" in tokens || "tips" in tokens || "help" in tokens || "improve" in tokens || "advice" in tokens -> VoiceCommand.GiveTip
            "status" in tokens || "vitals" in tokens || "breathing" in tokens || "pulse" in tokens || "heart rate" in text -> VoiceCommand.ReadStatus
            else -> null
        }
    }

    fun labelFor(command: VoiceCommand): String = when (command) {
        VoiceCommand.Pause -> "Pause"
        VoiceCommand.Resume -> "Resume"
        VoiceCommand.NextPose -> "Next Pose"
        VoiceCommand.StopSession -> "Stop Session"
        VoiceCommand.MuteVoice -> "Mute Voice"
        VoiceCommand.UnmuteVoice -> "Unmute Voice"
        VoiceCommand.GiveTip -> "Give Tip"
        VoiceCommand.ReadStatus -> "Read Status"
    }
}

interface VoiceCommandController {
    val state: StateFlow<VoiceListeningState>
    val commands: SharedFlow<VoiceCommand>
    fun setEnabled(enabled: Boolean)
    fun setSuppressedForSilentBreathing(suppressed: Boolean)
    fun stopListening()
    fun shutdown()
}

/**
 * Android SpeechRecognizer wrapper operating on the main looper with offline preference
 * and automatic pause during silent Presage breathing measurement windows.
 */
class AndroidVoiceCommandRecognizer(
    private val context: Context,
) : VoiceCommandController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)

    private var recognizer: SpeechRecognizer? = null
    private var desiredEnabled = false
    private var suppressed = false
    private var activeListening = false

    private val _state = MutableStateFlow(
        VoiceListeningState(
            available = isAvailable,
            statusNote = if (isAvailable) "Voice commands off" else "Speech recognition unavailable on this device",
        ),
    )
    override val state: StateFlow<VoiceListeningState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<VoiceCommand>(extraBufferCapacity = 8)
    override val commands: SharedFlow<VoiceCommand> = _commands.asSharedFlow()

    private val restartRunnable = Runnable { startListeningInternal() }

    override fun setEnabled(enabled: Boolean) {
        mainHandler.post {
            desiredEnabled = enabled
            updateState()
            if (enabled && !suppressed) {
                startListeningInternal()
            } else {
                stopListeningInternal()
            }
        }
    }

    override fun setSuppressedForSilentBreathing(suppressed: Boolean) {
        mainHandler.post {
            this.suppressed = suppressed
            updateState()
            if (suppressed) {
                stopListeningInternal()
            } else if (desiredEnabled) {
                startListeningInternal()
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            desiredEnabled = false
            stopListeningInternal()
            updateState()
        }
    }

    override fun shutdown() {
        mainHandler.post {
            desiredEnabled = false
            mainHandler.removeCallbacks(restartRunnable)
            activeListening = false
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            updateState()
        }
    }

    private fun startListeningInternal() {
        if (!isAvailable || !desiredEnabled || suppressed) return
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            _state.value = _state.value.copy(
                enabled = false,
                isListening = false,
                statusNote = "Microphone permission needed for voice commands",
            )
            return
        }

        mainHandler.removeCallbacks(restartRunnable)
        val rec = ensureRecognizer() ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        runCatching {
            rec.startListening(intent)
            activeListening = true
            updateState()
        }.onFailure {
            activeListening = false
            _state.value = _state.value.copy(
                isListening = false,
                statusNote = "Unable to start voice recognition",
            )
        }
    }

    private fun stopListeningInternal() {
        mainHandler.removeCallbacks(restartRunnable)
        activeListening = false
        runCatching { recognizer?.cancel() }
        updateState()
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (recognizer != null) return recognizer
        if (!isAvailable) return null
        val created = SpeechRecognizer.createSpeechRecognizer(appContext)
        created.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    activeListening = true
                    updateState()
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    activeListening = false
                }

                override fun onError(error: Int) {
                    activeListening = false
                    val retryable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    updateState(
                        customNote = if (!retryable && error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            "Microphone permission needed"
                        } else null,
                    )
                    if (desiredEnabled && !suppressed && retryable) {
                        val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 350L
                        mainHandler.postDelayed(restartRunnable, delayMs)
                    }
                }

                override fun onResults(results: Bundle?) {
                    activeListening = false
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.toList()
                        .orEmpty()
                    val matched = VoiceCommandParser.parse(matches)
                    if (matched != null) {
                        _commands.tryEmit(matched)
                    }
                    _state.value = _state.value.copy(
                        isListening = false,
                        lastHeardText = matches.firstOrNull(),
                        lastMatchedCommand = matched?.let(VoiceCommandParser::labelFor),
                    )
                    if (desiredEnabled && !suppressed) {
                        mainHandler.postDelayed(restartRunnable, 400L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )
        recognizer = created
        return created
    }

    private fun updateState(customNote: String? = null) {
        val note = customNote ?: when {
            !isAvailable -> "Speech recognition unavailable on this device"
            suppressed -> "Voice commands paused during silent breathing check"
            !desiredEnabled -> "Voice commands off"
            activeListening -> "Listening: say \"Next\", \"Pause\", \"Tip\", \"Mute\", or \"Stop\""
            else -> "Ready for voice commands"
        }
        _state.value = _state.value.copy(
            available = isAvailable,
            enabled = desiredEnabled,
            isListening = activeListening && !suppressed,
            suppressedForSilentBreathing = suppressed,
            statusNote = note,
        )
    }
}
