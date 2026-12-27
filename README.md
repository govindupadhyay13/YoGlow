<div align="center">
  <img src="docs/assets/yoglow-logo.png" alt="YoGlow Logo" width="112" />
  <h1>YoGlow</h1>
  <p><strong>Camera-guided yoga posture coaching and contactless breath-synced wellness feedback for Android</strong></p>
  <p>
    Built with <strong>Presage SmartSpectra SDK (3.5.0)</strong>, <strong>MediaPipe Pose Landmarker (1.4.0)</strong>, <strong>CameraX</strong>, and <strong>Jetpack Compose</strong>
  </p>
</div>

---

## Overview

**YoGlow** turns a smartphone on a stand into an interactive, privacy-first yoga and breathwork companion. It combines local 33-point body tracking (**MediaPipe Pose Landmarker**) with contactless physiological sensing (**Presage SmartSpectra**) so the app responds in real time to both your posture and your measured breathing rhythm.

Built for the **[Presage SmartSpectra SDK Challenge: Round Two](https://dev.to/challenges/presage-2026-12-09)** (*Best Accessibility or Wellbeing Use* and *Best Game or Interactive Experience*):

- **Signal-Responsive Breath Sync:** Rather than reacting to noisy second-by-second jitter, YoGlow maintains a 30-second confidence-weighted rolling average of verified Presage breathing samples and computes average breath-cycle duration ($T = 60 / \bar{r}$), issuing spoken and visual cues to **slow down**, **increase pace**, or **hold steady** to match the active pose.
- **Two Purpose-Built Practice Modes:**
  - **Seated Stillness & Breathwork (Chest Visible):** Six stationary, chest-and-face-framed practices (*Dhyana / Seated Meditation*, *Sama Vritti*, *Anulom Vilom*, *Kapalbhati*, *Bhramari*, and *Vajrasana*) designed around Presage's stationary framing requirements.
  - **Standing & Mat Flow + Still Recovery Check:** Five full-body poses (*Tadasana*, *Vrikshasana*, *Virabhadrasana II*, *Bhujangasana*, *Trikonasana*) paired with a dedicated **Still Recovery Breathing & Pulse Check** when full-body distance places the face too far for continuous capture.
- **Interactive Spoken Coaching & Hands-Free Control:** Android `TextToSpeech` gives step-by-step setup cues, live geometry corrections, and rotating alignment tips every 8–10 seconds, while automatically pausing speech during silent 30s Presage breathing windows. Optional offline-preferred `SpeechRecognizer` commands let you say *"Next"*, *"Pause"*, *"Resume"*, *"Tip"*, *"Status"*, *"Mute"*, or *"Stop"*.
- **Truth-First Design:** No fabricated vitals, no synthetic waveforms, and no pose-inferred heart or breathing rates. Every displayed physiological value traces directly to a `SmartSpectraSdk` emission that has passed its analysis window (`30s` breathing, `12s` pulse), `stable == true`, and confidence quality gates.

> **General Wellness Scope:** YoGlow is a general-wellness and exercise-guidance application. It is not a medical device, is not FDA-cleared, and does not diagnose, treat, or assess medical safety. See [SAFETY.md](SAFETY.md).

---

## Core Capabilities

### 1. Contactless Vitals & Breath-Cycle Sync (Presage SmartSpectra `3.5.0`)
- Single CameraX `ImageAnalysis` stream (`YUV_420_888`, `STRATEGY_KEEP_ONLY_LATEST`) fans unmodified full-frame `ImageProxy` objects on a dedicated serial executor to `SmartSpectraSdk.useCustomInput()` (strictly monotonic microsecond timestamps; `ImageProxy.close()` only after `sendFrame()` returns).
- Enforces documented SmartSpectra windows and model-card quality gates before marking readings `VALID`:
  - **Breathing rate (primary):** `30s` minimum window, `stable == true`, `confidence >= 45`
  - **Pulse rate (secondary):** `12s` minimum window, `stable == true`, `confidence >= 40`
- **Rolling Breathing Average & Pose Pacing (`BreathingAverageTracker`):**
  - Confidence-weighted mean over valid `MetricSource.PRESAGE` samples inside a 30s sliding window:
    $$\bar{r} = \frac{\sum_i \text{confidence}_i \cdot r_i}{\sum_i \text{confidence}_i}, \qquad T_{\text{breath}} = \frac{60.0}{\bar{r}}\text{ s/breath}$$
  - Compares $\bar{r}$ against each pose's heuristic pacing band (e.g., `6.0–11.0 br/min` for Seated Meditation, `6.5–9.5 br/min` for Sama Vritti, `18.0–32.0 br/min` for Kapalbhati) to drive synced `SLOW_DOWN`, `INCREASE_PACE`, or `ON_TARGET` coaching prompts.

### 2. Rule-Based Pose & Framing Engine (MediaPipe `1.4.0`)
- Uses `PoseLandmarker` in `LIVE_STREAM` mode (`numPoses = 1`, `pose_landmarker_lite.task`, segmentation masks disabled to preserve CPU/GPU headroom for 25–30 FPS capture).
- Aspect-ratio-corrected 2D joint-angle geometry (`AngleMath`) with configurable heuristic thresholds (`PoseGeometryConfig`) and temporal cue smoothing (`TemporalCueSmoother`).
- Automatically switches framing gates between `SEATED_UPPER_BODY` (head, shoulders, upper chest/torso, close framing) and `FULL_BODY` (head to ankles/feet).
- Suppresses posture corrections whenever required landmarks fall below visibility/presence thresholds (`"I can't assess this angle from the current camera view"`).

---

## Architecture

```mermaid
flowchart LR
    Cam["CameraX Single Stream<br/>Preview + YUV_420_888 ImageAnalysis"] --> Pipe["CameraXFramePipeline<br/>(Serial Executor + FPS Meter)"]
    Pipe -->|Throttled upright Bitmap| MP["MediaPipePoseAnalyzer<br/>(pose_landmarker_lite.task, LIVE_STREAM)"]
    Pipe -->|Full uncropped ImageProxy<br/>monotonic µs| PS["PresageVitalsProvider<br/>(SmartSpectraSdk 3.5.0 CustomInput)"]
    MP -->|33 PoseLandmarks| Pose["PoseRuleEngine & FramingEvaluator"]
    PS -->|metricsFlow, validationStatus, error| Vitals["VitalsPolicy & BreathingAverageTracker"]
    Pose --> SM["SessionStateMachine & YogaSessionViewModel"]
    Vitals --> SM
    SM -->|Transition, alignment & breath-sync cues| TTS["AndroidTtsVoiceCoach"]
    Mic["AndroidVoiceCommandRecognizer<br/>(Optional SpeechRecognizer)"] --> SM
    SM --> UI["Jetpack Compose Material 3 UI"]
    SM -->|Only with localHistoryConsent| DB["Room + DataStore<br/>(No raw video or frames)"]
```

### Session Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> CONSENT_REQUIRED
    CONSENT_REQUIRED --> CAMERA_PERMISSION_REQUIRED
    CAMERA_PERMISSION_REQUIRED --> CAMERA_SETUP
    CAMERA_SETUP --> READY
    READY --> SESSION_BRIEFING
    SESSION_BRIEFING --> TRANSITIONING
    TRANSITIONING --> POSE_HOLD
    POSE_HOLD --> TRANSITIONING: Next / Skip Pose
    POSE_HOLD --> RECOVERY: Standing Flow Complete
    POSE_HOLD --> SUMMARY: Seated Flow Complete
    RECOVERY --> SUMMARY
    SUMMARY --> IDLE
    POSE_HOLD --> PAUSED
    PAUSED --> POSE_HOLD
    POSE_HOLD --> APP_BACKGROUND: onStop()
    APP_BACKGROUND --> POSE_HOLD: Explicit Resume
```

---

## Supported Practices (11 Poses)

| Mode | Practice | Focus & Framing | Heuristic Breath Band |
|---|---|---|---|
| **Seated Stillness** | **Dhyana (Sukhasana)** — Seated Meditation | Upright spine, hands on knees, chest unobstructed | `6.0 – 11.0 br/min` |
| **Seated Stillness** | **Sama Vritti** — Equal Seated Breathing | Even 4-count inhale/exhale, open chest | `6.5 – 9.5 br/min` |
| **Seated Stillness** | **Anulom Vilom** — Alternate Nostril Breathing | Side-angled hand keeping face & chest clear | `6.0 – 10.0 br/min` |
| **Seated Stillness** | **Kapalbhati** — Rhythmic Abdominal Breath | Upright shoulders, mild rhythmic exhales | `18.0 – 32.0 br/min` |
| **Seated Stillness** | **Bhramari** — Humming Bee Breath | Slow soft-hum exhalation, calm shoulders | `5.5 – 9.0 br/min` |
| **Seated Stillness** | **Vajrasana** — Thunderbolt Seated Stillness | Palms on thighs, stationary upper chest | `7.0 – 11.5 br/min` |
| **Standing / Mat** | **Tadasana** — Mountain Pose | Full-body vertical alignment | `8.0 – 13.0 br/min` |
| **Standing / Mat** | **Vrikshasana** — Tree Pose | Standing leg alignment & hip levelness | `8.0 – 13.0 br/min` |
| **Standing / Mat** | **Virabhadrasana II** — Warrior II | Stance width, front-knee flexion, arm extension | `10.0 – 15.5 br/min` |
| **Standing / Mat** | **Bhujangasana** — Cobra Pose | Gentle chest lift (never prescribes depth) | `8.0 – 13.5 br/min` |
| **Standing / Mat** | **Trikonasana** — Triangle Pose | Wide stance, lateral hinge, arm alignment | `9.0 – 14.5 br/min` |

---

## Consent, Privacy & Data Handling

YoGlow is engineered with strict on-device data minimization and transparent user consent:

- **Explicit, Non-Prechecked Consent:** Camera processing, Presage SmartSpectra measurement, local session history, and optional Presage SDK telemetry each have separate toggles that all default to **OFF**.
- **No Raw Video Storage or Upload:** Camera frames are processed transiently in memory. YoGlow never records video, saves camera frames, uploads imagery, or logs frame buffers.
- **No Cloud Accounts or LLMs:** There is no backend server, Firebase Analytics, Crashlytics, or LLM API in the feedback loop.
- **Presage SmartSpectra Authentication & Telemetry:**
  - Physiological metrics are computed on-device; Presage contacts Presage servers over TLS strictly to validate your API key or OAuth app registration.
  - `SmartSpectraConfig.enableTelemetry` is explicitly set to **`false` by default** (overriding the SDK default of `true`). Only if a user explicitly opts in does Presage transmit aggregate session summaries and device-readiness diagnostic reports (which may include technical context/paths and account correlation; never raw frames or vitals).
- **Local Retention, Export & Deletion:** When *Local session history* is enabled, only session duration, pose names, brief cue notes, and valid Presage readings (`source=PRESAGE`, timestamp, confidence) are stored locally in Room (`YogaDatabase`). Users can export everything as JSON or delete individual/all local records from **History** or **Settings**.

Full disclosures: [PRIVACY.md](PRIVACY.md) • [SAFETY.md](SAFETY.md)

---

## Repository Layout

```text
app/src/
├── main/
│   ├── assets/pose_landmarker_lite.task        # SHA-256 verified MediaPipe model
│   └── java/yoglow/yogaassistant/
│       ├── app/            # MainActivity, YogaNavHost, AppContainer, Material 3 Theme
│       ├── core/           # CameraXFramePipeline, CoordinateMapper, permissions, privacy models
│       ├── domain/         # PoseRuleEngine, AngleMath, YogaPoseCatalog, VitalsPolicy,
│       │                   # BreathingAverageTracker, SessionStateMachine
│       ├── data/           # Room YogaDatabase, DataStore UserPreferencesStore, Repositories
│       ├── integration/    # MediaPipePoseAnalyzer, PresageVitalsProvider,
│       │                   # AndroidTtsVoiceCoach, AndroidVoiceCommandRecognizer
│       └── feature/        # Onboarding, Home & Library, Camera Setup, Live Session,
│                           # Still Recovery Measurement, History & Summary, Settings
├── debug/                  # Standalone Phase 1 PresageSpikeActivity (excluded from release)
├── test/                   # 34 JVM unit tests
└── androidTest/            # Compose UI instrumented tests
```

---

## Setup, Build & Run

### Prerequisites
- **Android Studio** (or JDK 17+ / JBR)
- **Android SDK Platform 37** (`android-37.0`) and **Build-Tools 36.1.0**, `minSdk = 28`
- **Physical Android phone (API 28+)** on a stable stand for live camera & Presage verification
- **Presage SmartSpectra credentials** from [physiology.presagetech.com](https://physiology.presagetech.com/auth/register)

### 1. Configure Credentials (Untracked)
For **local debug builds** (Option 1 — API Key):
```powershell
Copy-Item local.properties.example local.properties
# Edit local.properties and set:
# sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
# SMARTSPECTRA_API_KEY=your_presage_api_key
```
For **Play Store / release builds** (Option 2 — OAuth):
Register application ID `yoglow.yogaassistant` and your release signing SHA-256 in the Presage portal, then place the downloaded file at `app/src/main/res/xml/presage_services.xml` (gitignored; see [presage_services.xml.example](presage_services.xml.example)).

### 2. Verify Model & Run Tests
The Gradle `verifyModels` task verifies [pose_landmarker_lite.task](app/src/main/assets/pose_landmarker_lite.task) against SHA-256 `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a`.

```powershell
# Run all 34 JVM unit tests (0 Presage credits used)
.\gradlew.bat testDebugUnitTest

# Build and install debug APK onto connected Android phone
.\gradlew.bat installDebug

# Run Compose UI instrumented tests on connected phone (note: Gradle uninstalls the target app after test teardown)
.\gradlew.bat connectedDebugAndroidTest

# Build R8-minified release APK (no embedded API key, no debug spike)
.\gradlew.bat assembleRelease
```

---

## Testing & Verification Status

- **JVM Unit Tests (`.\gradlew.bat testDebugUnitTest`):** **34 / 34 passing** across 8 test suites (`AngleMathAndMapperTest`, `PoseRuleEngineTest`, `SessionStateMachineTest`, `BreathingAverageTrackerTest`, `VitalsPolicyTest`, `NoMockVitalsInProductionTest`, `VoicePromptPolicyTest`, `VoiceCommandParserTest`).
- **On-Device Compose UI Tests (`connectedDebugAndroidTest`):** Verified on `motorola edge 60 fusion` (`OnboardingAndSafetyUiTest`: non-prechecked consent defaults, onboarding skip, honest unavailable credentials UI, history deletion).
- **Physical Device Verification:** App build, CameraX/MediaPipe pose guidance, TTS coaching, and live Presage measurement verified on `motorola edge 60 fusion` (Android 17). See [TESTING.md](TESTING.md) for the full test matrix.

---

## Known Limitations

- **Full-body distance vs. Presage range:** Standing full-body framing (~2–3 m) can trigger Presage `FACE_TOO_FAR` or `CHEST_NOT_VISIBLE`. YoGlow handles this honestly by keeping pose coaching active and offering **Seated Stillness & Breathwork** or the separate **Still Recovery Breathing Check** at closer framing distance.
- **Hand occlusion in Pranayama:** During *Anulom Vilom* or *Bhramari*, placing a hand directly across the face can temporarily interrupt face tracking; on-screen tips guide keeping fingers light and angled from the side.
- **2D single-camera heuristics:** Joint-angle cues rely on 2D image-plane projection and are wellness heuristics rather than clinical biomechanics.

---

## License

Released under the [MIT License](LICENSE). Presage SmartSpectra SDK (`com.presagetech:smartspectra:3.5.0`) remains subject to Presage Technologies' SDK license terms.
