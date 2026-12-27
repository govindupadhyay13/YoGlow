package yoglow.yogaassistant.integration.presage

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import com.presagetech.smartspectra.CameraSelection
import com.presagetech.smartspectra.CustomInput
import com.presagetech.smartspectra.FrameSubmissionResult
import com.presagetech.smartspectra.FrameTransform
import com.presagetech.smartspectra.PixelFormat
import com.presagetech.smartspectra.ProcessingStatus
import com.presagetech.smartspectra.SmartSpectraConfig
import com.presagetech.smartspectra.SmartSpectraSdk
import com.presagetech.smartspectra.VideoFrame
import yoglow.yogaassistant.BuildConfig
import yoglow.yogaassistant.core.common.AppClock
import yoglow.yogaassistant.domain.vitals.BreathingAverageSnapshot
import yoglow.yogaassistant.domain.vitals.BreathingAverageTracker
import yoglow.yogaassistant.domain.vitals.MetricSource
import yoglow.yogaassistant.domain.vitals.ValidationHintDebouncer
import yoglow.yogaassistant.domain.vitals.VitalDisplayState
import yoglow.yogaassistant.domain.vitals.VitalMetric
import yoglow.yogaassistant.domain.vitals.VitalSample
import yoglow.yogaassistant.domain.vitals.VitalsPolicy
import yoglow.yogaassistant.domain.vitals.VitalsQualityConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.roundToInt

enum class PresageInputMode {
    CUSTOM_SHARED_CAMERA,
    DEDICATED_STILL_CAMERA,
}

data class PresageStatusSnapshot(
    val sdkVersion: String = "",
    val credentialsConfigured: Boolean = false,
    val processingState: String = "IDLE",
    val isCaptureActive: Boolean = false,
    val telemetryEnabled: Boolean = false,
    val validationCode: String? = null,
    val validationHint: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val breathing: VitalDisplayState = VitalsPolicy.evaluate(
        metric = VitalMetric.BREATHING_RATE,
        rawValue = null,
        rawConfidence = null,
        rawStable = null,
        capturedAtMonotonicUs = null,
        receivedAtEpochMs = null,
        validationCode = null,
        isCaptureActive = false,
        elapsedCaptureMs = 0L,
        nowEpochMs = 0L,
    ),
    val pulse: VitalDisplayState = VitalsPolicy.evaluate(
        metric = VitalMetric.PULSE_RATE,
        rawValue = null,
        rawConfidence = null,
        rawStable = null,
        capturedAtMonotonicUs = null,
        receivedAtEpochMs = null,
        validationCode = null,
        isCaptureActive = false,
        elapsedCaptureMs = 0L,
        nowEpochMs = 0L,
    ),
    val latestChestWaveform: List<Float> = emptyList(),
    val latestAbdomenWaveform: List<Float> = emptyList(),
    val breathingAverage: BreathingAverageSnapshot = BreathingAverageSnapshot(),
    val lastValidBreathingHistory: VitalSample? = null,
    val lastValidPulseHistory: VitalSample? = null,
    val frameRejectedCount: Long = 0L,
)

interface VitalsProvider {
    val state: StateFlow<PresageStatusSnapshot>
    fun setTelemetryEnabled(enabled: Boolean)
    suspend fun startCustomInputSession(): Boolean
    suspend fun startDedicatedCameraSession(
        previewView: PreviewView,
        useFrontCamera: Boolean,
    ): Boolean
    fun submitFullCameraFrame(imageProxy: ImageProxy): Boolean
    fun submitExperimentalRoiPackedRgba(
        rgbaDirectBuffer: ByteBuffer,
        width: Int,
        height: Int,
        timestampUs: Long,
    ): Boolean
    suspend fun stop()
    fun clearError()
}

/**
 * Sole production creator of [VitalSample] instances, backed exclusively by Presage SmartSpectra SDK.
 */
class PresageVitalsProvider(
    private val context: Context,
    private val clock: AppClock,
    private val qualityConfig: VitalsQualityConfig = VitalsQualityConfig(),
) : VitalsProvider {

    private companion object {
        const val TAG = "PresageVitalsProvider"
        const val MAX_WAVEFORM_POINTS = 180
        const val MAX_TIMESTAMP_GAP_US = 2_000_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lifecycleMutex = Mutex()
    private val sdk: SmartSpectraSdk by lazy { SmartSpectraSdk.shared }
    private val debouncer = ValidationHintDebouncer()
    private val breathingAverageTracker = BreathingAverageTracker(rollingWindowMs = 30_000L)

    private var customInputHandle: CustomInput? = null
    private var observersBound = false
    private var tickerJob: Job? = null
    private var metricsCollectorJob: Job? = null

    @Volatile
    private var captureStartedRealtimeMs: Long = 0L

    @Volatile
    private var lastSubmittedTimestampUs: Long = -1L

    @Volatile
    private var telemetryOptIn: Boolean = false

    private var rawBreathingValue: Double? = null
    private var rawBreathingConf: Int? = null
    private var rawBreathingStable: Boolean? = null
    private var rawBreathingTsUs: Long? = null
    private var rawBreathingReceivedMs: Long? = null

    private var rawPulseValue: Double? = null
    private var rawPulseConf: Int? = null
    private var rawPulseStable: Boolean? = null
    private var rawPulseTsUs: Long? = null
    private var rawPulseReceivedMs: Long? = null

    private val chestBuffer = ArrayDeque<Float>()
    private val abdomenBuffer = ArrayDeque<Float>()

    private val _state = MutableStateFlow(
        PresageStatusSnapshot(
            sdkVersion = runCatching { sdk.version }.getOrDefault("3.5.0"),
            credentialsConfigured = hasCredentialsConfigured(),
            telemetryEnabled = false,
        ),
    )
    override val state: StateFlow<PresageStatusSnapshot> = _state.asStateFlow()

    private fun hasCredentialsConfigured(): Boolean {
        val apiKeyPresent = BuildConfig.SMARTSPECTRA_API_KEY.isNotBlank()
        val oauthPresent = context.resources.getIdentifier("oauth_enabled", "string", context.packageName) != 0
        return apiKeyPresent || oauthPresent
    }

    override fun setTelemetryEnabled(enabled: Boolean) {
        telemetryOptIn = enabled
        runCatching { sdk.config.enableTelemetry = enabled }
        _state.value = _state.value.copy(telemetryEnabled = enabled)
    }

    override suspend fun startCustomInputSession(): Boolean {
        return startInternal(
            mode = PresageInputMode.CUSTOM_SHARED_CAMERA,
            previewView = null,
            useFrontCamera = true,
        )
    }

    override suspend fun startDedicatedCameraSession(
        previewView: PreviewView,
        useFrontCamera: Boolean,
    ): Boolean {
        return startInternal(
            mode = PresageInputMode.DEDICATED_STILL_CAMERA,
            previewView = previewView,
            useFrontCamera = useFrontCamera,
        )
    }

    private suspend fun startInternal(
        mode: PresageInputMode,
        previewView: PreviewView?,
        useFrontCamera: Boolean,
    ): Boolean = lifecycleMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            val configured = hasCredentialsConfigured()
            if (!configured) {
                _state.value = _state.value.copy(
                    credentialsConfigured = false,
                    isCaptureActive = false,
                    errorCode = "CREDENTIALS_MISSING",
                    errorMessage = "Presage API key or OAuth config not set. Pose guidance remains available.",
                )
                return@withContext false
            }

            ensureObserversBound()
            stopInternal()

            resetLiveReadings()
            if (BuildConfig.SMARTSPECTRA_API_KEY.isNotBlank()) {
                sdk.config.apiKey = BuildConfig.SMARTSPECTRA_API_KEY
            }
            sdk.config.enableTelemetry = telemetryOptIn
            sdk.config.imageOutputEnabled = false
            sdk.config.requestedMetrics =
                SmartSpectraConfig.breathingMetrics + SmartSpectraConfig.cardioMetrics

            when (mode) {
                PresageInputMode.CUSTOM_SHARED_CAMERA -> {
                    sdk.config.previewSurfaceProvider = null
                }
                PresageInputMode.DEDICATED_STILL_CAMERA -> {
                    customInputHandle = null
                    sdk.config.previewSurfaceProvider = previewView?.surfaceProvider
                }
            }

            lastSubmittedTimestampUs = -1L
            captureStartedRealtimeMs = 0L

            return@withContext try {
                selectAndStartInputLocked(mode, useFrontCamera)
            } catch (t: Throwable) {
                Log.w(TAG, "Initial SmartSpectra start failed (${t.message}); resetting SDK and retrying once")
                runCatching { sdk.reset() }
                awaitIdleStatus()
                try {
                    selectAndStartInputLocked(mode, useFrontCamera)
                } catch (retryError: Throwable) {
                    Log.e(TAG, "SmartSpectra start() failed after reset", retryError)
                    customInputHandle = null
                    _state.value = _state.value.copy(
                        isCaptureActive = false,
                        errorCode = "START_FAILED",
                        errorMessage = retryError.message ?: "Unable to start Presage SmartSpectra",
                    )
                    false
                }
            }
        }
    }

    private suspend fun selectAndStartInputLocked(
        mode: PresageInputMode,
        useFrontCamera: Boolean,
    ): Boolean {
        when (mode) {
            PresageInputMode.CUSTOM_SHARED_CAMERA -> {
                customInputHandle = sdk.useCustomInput(FrameTransform.NONE)
            }
            PresageInputMode.DEDICATED_STILL_CAMERA -> {
                sdk.useCamera(if (useFrontCamera) CameraSelection.Front else CameraSelection.Back)
            }
        }
        sdk.start()
        startTicker()
        return true
    }

    /**
     * Must be called from a dedicated serial worker thread, AFTER start() completes.
     * Does NOT close [imageProxy]; caller closes it strictly after this returns.
     */
    override fun submitFullCameraFrame(imageProxy: ImageProxy): Boolean {
        val handle = customInputHandle ?: return false
        if (_state.value.processingState != ProcessingStatus.RUNNING.name) return false

        val tsUs = (imageProxy.imageInfo.timestamp / 1_000L)
        if (tsUs <= 0L || tsUs <= lastSubmittedTimestampUs) {
            return false
        }
        if (lastSubmittedTimestampUs > 0L && (tsUs - lastSubmittedTimestampUs) > MAX_TIMESTAMP_GAP_US) {
            _state.value = _state.value.copy(
                errorCode = "TIMESTAMP_GAP",
                errorMessage = "Camera frame gap exceeded 2 seconds; restart measurement to resume.",
            )
            return false
        }

        return when (val result = handle.sendFrame(imageProxy)) {
            FrameSubmissionResult.Accepted -> {
                lastSubmittedTimestampUs = tsUs
                true
            }
            is FrameSubmissionResult.Rejected -> {
                _state.value = _state.value.copy(
                    frameRejectedCount = _state.value.frameRejectedCount + 1L,
                    errorCode = result.error.code.name,
                    errorMessage = result.error.message,
                )
                false
            }
        }
    }

    override fun submitExperimentalRoiPackedRgba(
        rgbaDirectBuffer: ByteBuffer,
        width: Int,
        height: Int,
        timestampUs: Long,
    ): Boolean {
        val handle = customInputHandle ?: return false
        if (_state.value.processingState != ProcessingStatus.RUNNING.name) return false
        if (timestampUs <= lastSubmittedTimestampUs) return false
        val frame = VideoFrame.Packed(
            buffer = rgbaDirectBuffer,
            width = width,
            height = height,
            rowStride = width * 4,
            pixelFormat = PixelFormat.RGBA,
        )
        return when (val result = handle.sendFrame(frame, timestampUs)) {
            FrameSubmissionResult.Accepted -> {
                lastSubmittedTimestampUs = timestampUs
                true
            }
            is FrameSubmissionResult.Rejected -> {
                _state.value = _state.value.copy(
                    frameRejectedCount = _state.value.frameRejectedCount + 1L,
                )
                false
            }
        }
    }

    override suspend fun stop() = lifecycleMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            stopInternal()
        }
    }

    override fun clearError() {
        _state.value = _state.value.copy(errorCode = null, errorMessage = null)
    }

    private suspend fun stopInternal() {
        tickerJob?.cancel()
        tickerJob = null
        customInputHandle = null
        captureStartedRealtimeMs = 0L
        lastSubmittedTimestampUs = -1L
        debouncer.reset()
        when (sdk.processingStatus.value) {
            ProcessingStatus.RUNNING,
            ProcessingStatus.STARTING,
            ProcessingStatus.STOPPING,
            -> {
                runCatching { sdk.stop() }
                awaitIdleStatus()
                if (sdk.processingStatus.value != ProcessingStatus.IDLE) {
                    runCatching { sdk.reset() }
                    awaitIdleStatus()
                }
            }
            ProcessingStatus.ERROR -> {
                // ERROR stays non-IDLE until reset(), which otherwise throws INVALID_STATE on next useCustomInput/useCamera.
                runCatching { sdk.reset() }
                awaitIdleStatus()
            }
            else -> Unit
        }
        recomputeDisplayStates(isCaptureActive = false)
    }

    private suspend fun awaitIdleStatus(timeoutMs: Long = 2_500L) {
        var waitedMs = 0L
        while (waitedMs < timeoutMs &&
            sdk.processingStatus.value in setOf(
                ProcessingStatus.RUNNING,
                ProcessingStatus.STARTING,
                ProcessingStatus.STOPPING,
                ProcessingStatus.ERROR,
            )
        ) {
            if (sdk.processingStatus.value == ProcessingStatus.ERROR) {
                runCatching { sdk.reset() }
            }
            delay(25L)
            waitedMs += 25L
        }
    }

    private fun ensureObserversBound() {
        if (observersBound) return
        observersBound = true

        sdk.processingStatus.observeForever { status ->
            val current = status ?: ProcessingStatus.IDLE
            Log.i(TAG, "Presage processingStatus -> $current")
            val isRunning = current == ProcessingStatus.RUNNING
            if (isRunning && captureStartedRealtimeMs == 0L) {
                captureStartedRealtimeMs = clock.elapsedRealtimeMs()
            } else if (!isRunning) {
                captureStartedRealtimeMs = 0L
            }
            _state.value = _state.value.copy(
                processingState = current.name,
                isCaptureActive = isRunning,
            )
            recomputeDisplayStates(isCaptureActive = isRunning)
        }

        sdk.validationStatus.observeForever { status ->
            val now = clock.elapsedRealtimeMs()
            val emitted = debouncer.accept(status?.code?.name, status?.hint, now)
            if (emitted != null) {
                Log.d(TAG, "Presage validation -> ${emitted.first}: ${emitted.second}")
                _state.value = _state.value.copy(
                    validationCode = emitted.first,
                    validationHint = emitted.second,
                )
            }
        }

        sdk.error.observeForever { err ->
            if (err != null) {
                Log.w(TAG, "Presage error -> ${err.code.name}: ${err.message}")
                _state.value = _state.value.copy(
                    isCaptureActive = false,
                    errorCode = err.code.name,
                    errorMessage = err.message,
                )
                recomputeDisplayStates(isCaptureActive = false)
            }
        }

        metricsCollectorJob = scope.launch {
            sdk.metricsFlow.collect { metrics ->
                val nowEpoch = clock.epochMs()
                if (metrics.hasBreathing()) {
                    metrics.breathing.rateList.lastOrNull()?.let { sample ->
                        Log.d(TAG, "Presage breathing emission: val=${sample.value} conf=${sample.confidence} stable=${sample.stable}")
                        rawBreathingValue = sample.value.toDouble()
                        rawBreathingConf = sample.confidence.roundToInt()
                        rawBreathingStable = sample.stable
                        rawBreathingTsUs = sample.timestamp
                        rawBreathingReceivedMs = nowEpoch
                    }
                    metrics.breathing.upperTraceList.forEach { pt ->
                        if (chestBuffer.size >= MAX_WAVEFORM_POINTS) chestBuffer.removeFirst()
                        chestBuffer.addLast(pt.value)
                    }
                    metrics.breathing.lowerTraceList.forEach { pt ->
                        if (abdomenBuffer.size >= MAX_WAVEFORM_POINTS) abdomenBuffer.removeFirst()
                        abdomenBuffer.addLast(pt.value)
                    }
                }
                if (metrics.hasCardio()) {
                    metrics.cardio.pulseRateList.lastOrNull()?.let { sample ->
                        rawPulseValue = sample.value.toDouble()
                        rawPulseConf = sample.confidence.roundToInt()
                        rawPulseStable = sample.stable
                        rawPulseTsUs = sample.timestamp
                        rawPulseReceivedMs = nowEpoch
                    }
                }
                recomputeDisplayStates(isCaptureActive = _state.value.isCaptureActive)
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                recomputeDisplayStates(isCaptureActive = _state.value.isCaptureActive)
                delay(1_000L)
            }
        }
    }

    private fun resetLiveReadings() {
        rawBreathingValue = null
        rawBreathingConf = null
        rawBreathingStable = null
        rawBreathingTsUs = null
        rawBreathingReceivedMs = null
        rawPulseValue = null
        rawPulseConf = null
        rawPulseStable = null
        rawPulseTsUs = null
        rawPulseReceivedMs = null
        chestBuffer.clear()
        abdomenBuffer.clear()
        breathingAverageTracker.reset()
        _state.value = _state.value.copy(
            validationCode = null,
            validationHint = null,
            errorCode = null,
            errorMessage = null,
            latestChestWaveform = emptyList(),
            latestAbdomenWaveform = emptyList(),
            breathingAverage = BreathingAverageSnapshot(),
        )
    }

    private fun recomputeDisplayStates(isCaptureActive: Boolean) {
        val nowEpoch = clock.epochMs()
        val elapsedCaptureMs = if (isCaptureActive && captureStartedRealtimeMs > 0L) {
            (clock.elapsedRealtimeMs() - captureStartedRealtimeMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val current = _state.value
        val breathingEval = VitalsPolicy.evaluate(
            metric = VitalMetric.BREATHING_RATE,
            rawValue = rawBreathingValue,
            rawConfidence = rawBreathingConf,
            rawStable = rawBreathingStable,
            capturedAtMonotonicUs = rawBreathingTsUs,
            receivedAtEpochMs = rawBreathingReceivedMs,
            validationCode = current.validationCode,
            isCaptureActive = isCaptureActive,
            elapsedCaptureMs = elapsedCaptureMs,
            nowEpochMs = nowEpoch,
            config = qualityConfig,
        )
        val pulseEval = VitalsPolicy.evaluate(
            metric = VitalMetric.PULSE_RATE,
            rawValue = rawPulseValue,
            rawConfidence = rawPulseConf,
            rawStable = rawPulseStable,
            capturedAtMonotonicUs = rawPulseTsUs,
            receivedAtEpochMs = rawPulseReceivedMs,
            validationCode = current.validationCode,
            isCaptureActive = isCaptureActive,
            elapsedCaptureMs = elapsedCaptureMs,
            nowEpochMs = nowEpoch,
            config = qualityConfig,
        )

        if (isCaptureActive &&
            breathingEval.validity == yoglow.yogaassistant.domain.vitals.VitalValidity.VALID &&
            breathingEval.validSample != null
        ) {
            breathingAverageTracker.recordValidSample(breathingEval.validSample)
        } else if (!isCaptureActive) {
            breathingAverageTracker.reset()
        }

        val averageSnapshot = if (isCaptureActive) {
            breathingAverageTracker.snapshot(nowEpoch)
        } else {
            BreathingAverageSnapshot()
        }

        val retainedBreathing = breathingEval.validSample?.takeIf {
            it.source == MetricSource.PRESAGE && breathingEval.validity == yoglow.yogaassistant.domain.vitals.VitalValidity.VALID
        } ?: current.lastValidBreathingHistory
        val retainedPulse = pulseEval.validSample?.takeIf {
            it.source == MetricSource.PRESAGE && pulseEval.validity == yoglow.yogaassistant.domain.vitals.VitalValidity.VALID
        } ?: current.lastValidPulseHistory

        _state.value = current.copy(
            breathing = breathingEval,
            pulse = pulseEval,
            latestChestWaveform = chestBuffer.toList(),
            latestAbdomenWaveform = abdomenBuffer.toList(),
            breathingAverage = averageSnapshot,
            lastValidBreathingHistory = retainedBreathing,
            lastValidPulseHistory = retainedPulse,
        )
    }
}
