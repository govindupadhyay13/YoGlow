# Implementation backlog

## P0 — Instructor experience
- [x] Home primary action: “Start a guided practice”.
- [x] Clearly present Full-body yoga and Seated yoga & breathwork.
- [x] Explain framing requirements on each mode card.
- [x] Make live screen prioritise one actionable cue.
- [x] Distinguish Ready, Adjust, Hold and Cannot assess.
- [x] Keep pause, skip, stop and mute accessible.
- [x] Keep Presage unavailable state non-blocking for posture guidance.

## P0 — Trustworthy sensing UI
- [x] Distinguish collecting, valid, stale and unavailable.
- [x] Show age/timestamp for latest valid reading.
- [x] Never update numeric values without a new valid SDK emission.
- [x] Explain 30-second breathing and 12-second pulse windows.
- [x] Label breathing bands as app heuristics.
- [x] Verify telemetry defaults and consent copy in release build (`enableTelemetry = false` default).

## P1 — Setup and review
- [x] Add camera-guidance explainer and framing checklist.
- [x] Explain different camera distances.
- [x] Keep physical considerations optional; never imply medical clearance.
- [x] Keep consent separate and non-prechecked.
- [x] Summarise completed/skipped poses and duration.
- [x] Show only valid readings saved under local-history consent.

## P1 — Camera FPS stability & Submission quality
- [x] Lock CameraX `CONTROL_AE_TARGET_FPS_RANGE` via `Camera2Interop` (preferring `[30, 30]`), configure `ResolutionSelector(720x1280)` + `.setOutputImageRotationEnabled(true)`, and throttle MediaPipe bitmap extraction so Presage receives uninterrupted `>= 25 FPS` streams.
- [ ] Update screenshots after UI changes are merged.
- [ ] Record real-device demo with continuous Presage measurement segment.
- [x] Re-run JVM unit tests and build/install verification on final commit.
- [x] Verify clean-checkout build instructions.
- [x] Verify release credentials/signing requirements (`presage_services.xml` / OAuth).
- [x] Ensure README, article, video guide and app use identical claims.

## Definition of done
A first-time user can choose a mode, position the camera, understand a real posture cue, distinguish valid Presage data from unavailable data, finish/stop the session and understand the app's limitations. All submission claims match the tagged source commit.
