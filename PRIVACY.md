# Privacy & Data Handling

## 1. Data Collected & Purpose
- **Camera frames:** Processed transiently in memory on your device for MediaPipe Pose Landmarker (33 body landmarks) and, when consented, Presage SmartSpectra breathing/pulse analysis.
- **No raw video storage or upload:** This app does **not** record video, write camera frames to disk, upload frames to any server, or include frame data in logs or crash reports.
- **Optional wellness profile (DataStore):** Nickname (optional), yoga experience, preferred duration, practice goals, optional physical considerations, and cue/voice preferences — stored locally on-device only. No medical diagnosis lists, medications, or medical records are collected.
- **Optional session history (Room):** Stored locally **only** if you toggle on **Local session history**. Records duration, completed/skipped pose names, brief posture note text, and valid Presage readings (`value`, `confidence`, `timestamp`, `source=PRESAGE`). Landmark sequences and raw waveforms are not persisted.

## 2. Consent Controls
All consent toggles start **off** by default (no prechecked consent):
1. On-device camera & pose processing
2. Presage SmartSpectra measurement
3. Local session history
4. Optional Presage SDK telemetry (defaults to `false`)

## 3. Presage SmartSpectra Authentication & Telemetry Disclosure
- **On-device metric computation, network gating:** Presage computes physiological metrics locally on your phone, but contacts Presage servers over TLS to authenticate your API key / OAuth app registration and validate subscription entitlements.
- **SDK Telemetry (`enableTelemetry = false` by default):**
  - While SmartSpectra's SDK default is `true`, Yoga Assistant explicitly sets `sdk.config.enableTelemetry = false` unless you opt in.
  - If you opt in, Presage's SDK sends aggregate session summaries (SDK build, device model/OS/architecture, source kind, frame throughput, validation state counts, coarse error code) and device-readiness diagnostic reports (verdict, thresholds, and free-text diagnostic/error strings that may include platform context or file paths) over Presage's authenticated channel. Because requests are authenticated, Presage states telemetry should not be described as anonymous or unlinked to an account.

## 4. Retention, Export & Deletion
- Local preferences and Room records remain only on your device until you delete them.
- **Export:** Settings → *Export Local Data (JSON)* lets you inspect or share your local profile, consent choices, and saved session records.
- **Deletion:** Delete individual sessions in History, or wipe all profile data, consent state, and saved sessions via Settings → *Delete All Local Data*.

## 5. Third-Party Processors
- **Presage Technologies (`com.presagetech:smartspectra:3.5.0`)** — Privacy Policy: <https://api.physiology.presagetech.com/privacypolicy>
- **Google MediaPipe (`com.google.mediapipe:tasks-vision:1.4.0`)** — runs locally on-device using bundled `pose_landmarker_lite.task`.
- No Firebase Analytics, Crashlytics, advertising SDKs, or LLM APIs are included.
