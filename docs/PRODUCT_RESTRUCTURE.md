# Product blueprint — YoGlow as a personal yoga instructor

## Product thesis
YoGlow is a camera-guided personal yoga instructor that observes a practice, gives understandable corrections and uses valid contactless breathing measurements to make guidance more responsive. It is an assistant, not a replacement for a qualified instructor or clinical supervision.

## Core loop
**Prepare → Observe → Coach → Sense → Adapt → Reflect.**

The product should coach the practitioner, not merely display content. It should explain cues plainly, correct only what the camera can observe, never fabricate vitals, keep posture guidance useful when Presage is unavailable, and let users pause, skip, stop or mute.

## Information architecture
**Home:** One primary action, “Start a guided practice”, followed by two clear choices: “Full-body yoga” and “Seated yoga & breathwork”. Do not make a vitals dashboard the home-screen hero.

**Practice selection:** Each card explains purpose, approximate duration, required framing and whether Presage measurement is expected. Avoid medical benefit claims.

**Setup:** Explain camera placement, show a framing guide, check visibility, explain measurement windows, and request permissions/consent contextually.

**Live instructor:** Prioritise the camera preview, pose name, one actionable cue and simple controls. Use four understandable states: Ready, Adjust, Hold and Cannot assess. “Hold” means only that alignment is within the app's heuristic range; it is not proof of safety.

**Breathing panel:** Distinguish Collecting, Valid, Stale and Unavailable. Show a numeric value only when it comes from a valid SDK emission. Explain that breathing requires a 30-second minimum window and pulse a 12-second minimum window. Never refresh a number without a new valid emission.

**Session review:** Summarise completed/skipped practices, duration and optional notes. Show only valid readings saved under local-history consent. Do not create health scores or medical interpretations.

## Two camera workflows are intentional
Full-body distance supports MediaPipe posture feedback; Presage may be unavailable at that distance. Seated close-range face/chest framing supports stationary Presage capture. A separate recovery check can follow a standing flow. Do not claim simultaneous reliable sensing at every distance.

## What personalisation currently means
The current build provides pose-specific 2D geometry cues, framing-aware suppression, a confidence-weighted rolling average of valid Presage breathing samples, heuristic pose-specific pacing bands, and local user preferences. It is not an LLM coach, clinical biomechanics assessment or validated breathing prescription.

## Suggested interface language
- Setup: “Place your phone on a stable surface.”
- Full-body: “Step back until your full body is visible.”
- Seated: “Move closer so your face and upper chest are in view.”
- Cannot assess: “I can't assess this angle yet. Adjust your position so your body is visible.”
- Correction: “Gently level your shoulders. Keep the movement comfortable.”
- Valid measurement: “Breathing measurement available.”
- Collecting: “Measuring your breathing. Stay still and breathe naturally.”
- Unavailable: “A reliable breathing reading isn't available right now. You can continue your practice.”

These are proposed strings until implemented in the Android UI.

## Visual direction
Retain the warm orange/cream identity. Keep the live instructor screen calm, legible at a distance and low-clutter. Use neutral surfaces for measurement states and restrained status colours. Avoid a clinical dashboard aesthetic.
