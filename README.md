<div align="center">
  <img src="docs/assets/yoglow-logo.png" alt="YoGlow Logo" width="112" />
  <h1>YoGlow</h1>
  <p><strong>Your personal yoga instructor, powered by your phone.</strong></p>
  <p>
    Built for the <a href="https://dev.to/challenges/presage-2026-12-09">Presage SmartSpectra SDK Challenge: Round Two</a>
    with <strong>Presage SmartSpectra (3.5.0)</strong>, <strong>MediaPipe Pose Landmarker (1.4.0)</strong>, <strong>CameraX</strong>, and <strong>Jetpack Compose</strong>
  </p>
</div>

---

**YoGlow** is a camera-guided yoga coaching experience that combines posture feedback, spoken guidance, and Presage SmartSpectra breathing insights to make guided yoga practice more accessible.

A video can demonstrate a pose. It cannot observe the person following it. YoGlow uses MediaPipe Pose Landmarker to evaluate visible body landmarks and provide pose-specific, deterministic corrections. With separate consent and suitable capture conditions, Presage SmartSpectra provides contactless breathing and pulse measurements. Valid breathing samples inform simple, pose-specific pacing cues.

> **Important implementation distinction:** Posture feedback uses deterministic 2D computer-vision geometry rules (`PoseRuleEngine`), not an LLM. There is no open-ended conversational AI coach in this build.

---

## The Guided Practice Loop

**Prepare → Observe → Coach → Sense → Adapt → Reflect**

Choose **Full-body yoga** or **Seated yoga & breathwork**. Follow on-screen camera-framing guidance, practise with spoken posture cues (`Ready`, `Adjust`, `Hold`, `Cannot assess`), and view Presage measurements (`Collecting`, `Valid`, `Stale`, `Unavailable`) only when they pass analysis-window (`30s` breathing, `12s` pulse), stability, and confidence checks. Finish with a local session review.

---

## Core Capabilities

- **Eleven supported practices across two intentional camera modes:**
  - **Seated yoga & breathwork (6 practices):** *Dhyana (Sukhasana)*, *Sama Vritti*, *Anulom Vilom*, *Kapalbhati*, *Bhramari*, and *Vajrasana* with face and upper chest framed closely while stationary.
  - **Full-body yoga (5 poses) + optional still recovery check:** *Tadasana*, *Vrikshasana*, *Virabhadrasana II*, *Bhujangasana*, and *Trikonasana* with full-body landmark checks.
- **MediaPipe Pose Landmarker (`1.4.0`):** Evaluates 33 landmarks on-device in `LIVE_STREAM` mode using aspect-ratio-corrected 2D geometry (`AngleMath`) and framing-aware suppression when body parts leave view.
- **Presage SmartSpectra (`3.5.0`):** Feeds uncropped `YUV_420_888` frames (`setOutputImageRotationEnabled(true)`, `720x1280` `ResolutionSelector`, Camera2 `CONTROL_AE_TARGET_FPS_RANGE` locked to `[30, 30]` where supported) via `SmartSpectraSdk.useCustomInput()`, plus a dedicated stationary recovery flow via `useCamera()`.
  - Enforces minimum `30s` breathing (`stable == true`, `confidence >= 45`) and `12s` pulse (`stable == true`, `confidence >= 40`) gates before showing `Valid`.
- **Rolling Breathing Average & App Heuristic Pacing (`BreathingAverageTracker`):**
  $$\bar{r} = \frac{\sum_i \text{confidence}_i \cdot r_i}{\sum_i \text{confidence}_i}, \qquad T_{\text{breath}} = \frac{60.0}{\bar{r}}\text{ s/breath}$$
  Valid breathing emissions are averaged over a rolling 30s window and compared against pose-specific app heuristic bands to cue *slow down gently*, *increase pace gently*, or *within pace band*.
- **Spoken Coaching & Optional Hands-Free Controls:** Android `TextToSpeech` delivers posture corrections, tips, and pacing prompts while muting during silent breathing capture windows. Optional `SpeechRecognizer` commands (*"Next"*, *"Pause"*, *"Resume"*, *"Tip"*, *"Status"*, *"Mute"*, *"Stop"*) support hands-free flow.

---

## Why Two Camera Modes?

Full-body framing supports MediaPipe posture observation (~2–3 m back). Presage works best with closer, stationary face and upper-chest framing under even front light at `>= 25 FPS`. These requirements can conflict, so YoGlow separates **Full-body yoga**, **Seated yoga & breathwork**, and **Still Breathing Check** instead of claiming continuous reliable sensing at every distance.

---

## Responsible Use & Privacy

YoGlow is a general-wellness and exercise-guidance app, not a medical device or a replacement for a qualified yoga instructor. It cannot guarantee that a pose is safe, diagnose a condition, or assess injury. Breathing bands are app heuristics, not clinical targets. When a reading is unreliable, YoGlow shows `Collecting`, `Stale`, or `Unavailable` rather than guessing.

Camera frames are processed transiently on-device and are never recorded or uploaded by YoGlow. Presage authentication/entitlement checks contact Presage servers over TLS. Optional SDK telemetry (`SmartSpectraConfig.enableTelemetry`) defaults to **`false`**. All consent toggles start **OFF**. Full details: [PRIVACY.md](PRIVACY.md) • [SAFETY.md](SAFETY.md).

---

## Repository Structure

```text
app/src/
├── main/
│   ├── assets/pose_landmarker_lite.task        # SHA-256 verified MediaPipe model
│   └── java/yoglow/yogaassistant/
│       ├── app/            # MainActivity, YogaNavHost, AppContainer, Warm Orange/Cream Theme
│       ├── core/           # CameraXFramePipeline (30 FPS AE lock), CoordinateMapper, privacy models
│       ├── domain/         # PoseRuleEngine, AngleMath, YogaPoseCatalog, VitalsPolicy,
│       │                   # BreathingAverageTracker, SessionStateMachine
│       ├── data/           # Room YogaDatabase, DataStore UserPreferencesStore, Repositories
│       ├── integration/    # MediaPipePoseAnalyzer, PresageVitalsProvider, TTS & SpeechRecognizer
│       └── feature/        # Onboarding, Home & Library, Camera Setup, Live Instructor,
│                           # Still Recovery Check, History & Summary, Settings
├── debug/                  # Phase 1 spike activity (excluded from release builds)
├── test/                   # JVM unit tests
└── androidTest/            # Compose UI instrumented tests
```

### Submission & Product Documentation
- [Product Blueprint](docs/PRODUCT_RESTRUCTURE.md)
- [Submission Kit](docs/SUBMISSION_KIT.md)
- [Demo Storyboard](docs/DEMO_STORYBOARD.md)
- [Judge FAQ & Claim Boundaries](docs/JUDGE_FAQ.md)
- [Implementation Backlog](docs/IMPLEMENTATION_BACKLOG.md)
- [Testing Matrix](TESTING.md) • [Privacy Policy](PRIVACY.md) • [Safety Scope](SAFETY.md)

---

## Build & Verify

Use Android Studio / JDK 17+, Android SDK Platform 37 (`compileSdk = 37`, `minSdk = 28`), a physical Android device (`>= 25 FPS` front camera in even light), and Presage SmartSpectra credentials. Configure secrets in untracked local configuration (`local.properties` or `app/src/main/res/xml/presage_services.xml`); never commit keys or OAuth files.

```powershell
Copy-Item local.properties.example local.properties
.\gradlew.bat testDebugUnitTest
.\gradlew.bat installDebug
.\gradlew.bat connectedDebugAndroidTest
.\gradlew.bat assembleRelease
```

---

## License

Released under the [MIT License](LICENSE). Presage SmartSpectra SDK (`com.presagetech:smartspectra:3.5.0`) remains subject to Presage Technologies' SDK license terms.
