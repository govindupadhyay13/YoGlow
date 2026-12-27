# Testing Strategy & Verification Status

## 1. Automated Tests

### JVM Unit Tests (`app/src/test/`)
```powershell
.\gradlew.bat testDebugUnitTest
```
Latest verified run (**34 / 34 passing**, 0 failures, 0 errors, 0 skipped):
- `AngleMathAndMapperTest` (4 tests): 2D dot-product angles, cosine clamping `[-1, 1]`, portrait aspect-ratio normalization (`1080x1920`), `CoordinateMapper` `FILL_CENTER` + mirroring.
- `PoseRuleEngineTest` (11 tests): All 5 standing/mat poses + 6 seated chest-visible poses, chest-occlusion adjustment cue, `SEATED_UPPER_BODY` framing check, low-visibility `CANNOT_ASSESS` suppression, `TemporalCueSmoother`.
- `SessionStateMachineTest` (4 tests): Standing 5-pose flow -> `RECOVERY` -> `SUMMARY`, Seated 6-pose flow -> `SUMMARY`, Presage failure non-blocking, `APP_BACKGROUND` stop/resume.
- `BreathingAverageTrackerTest` (4 tests): Confidence-weighted rolling average, $T = 60 / \bar{r}$ breath-cycle duration, 30s pruning, `SLOW_DOWN` / `INCREASE_PACE` / `ON_TARGET` sync across Meditation, Warrior II, and Kapalbhati.
- `VitalsPolicyTest` (5 tests): `30s` breathing and `12s` pulse window gates, `confidence == 0` -> `COLLECTING`, `stable == false` -> `UNAVAILABLE`, stopped capture -> `STALE`, valid `MetricSource.PRESAGE` emission.
- `NoMockVitalsInProductionTest` (2 tests): Ensures `MetricSource` allows only `PRESAGE` and scans `app/src/main/java/` for forbidden fake/mock/random vitals generators.
- `VoicePromptPolicyTest` (2 tests): Cooldowns, priority preemption, speech suppression during silent breathing capture (preserving `SAFETY_STOP`).
- `VoiceCommandParserTest` (2 tests): Deterministic parsing for hands-free voice commands and safe `null` fallback on unrecognized speech.

### Compose UI / Instrumented Tests (`app/src/androidTest/`)
```powershell
.\gradlew.bat connectedDebugAndroidTest
```
Latest verified run on **motorola edge 60 fusion - 17**: **4 / 4 passing** (`OnboardingAndSafetyUiTest`: non-prechecked consent defaults, onboarding skip, missing-credentials unavailable notice, history clear-all confirmation). Note: re-run `.\gradlew.bat installDebug` afterward since Gradle's `connectedDebugAndroidTest` uninstalls the target APK on teardown.

---

## 2. Physical-Device Acceptance Matrix (`motorola edge 60 fusion`)

| Scenario | Capture Details | Verification Target |
|---|---|---|
| **Baseline Seated Stillness** | Seated still, front-lit, phone on stand, face + chest visible | `ValidationStatus`, pulse (~12s) & breathing (~30s) windows, rolling average & cycle time |
| **Seated Breathwork Flow** | Meditation, Sama Vritti, Anulom Vilom, Kapalbhati, Bhramari, Vajrasana | `SEATED_UPPER_BODY` framing, spoken entry cues, quiet 30s capture window, pose-synced cues |
| **Standing Full-Body Flow** | Tadasana, Vrikshasana, Virabhadrasana II, Bhujangasana, Trikonasana | Full-body landmark overlay, 8s periodic spoken tips, honest Presage standby/unavailable state |
| **Low Light / Occlusion** | Dim room or covered face | Presage `TOO_DARK` / `NO_FACE_FOUND`, MediaPipe `CANNOT_ASSESS` suppression |
| **Lifecycle & Permissions** | Deny camera/mic, background app (`onStop`), rotate/lock | No crash, camera/Presage/TTS/SpeechRecognizer released cleanly |
