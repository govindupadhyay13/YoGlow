# Judge FAQ and claim boundaries

**Is this really an AI instructor?** It is an AI-enabled camera-guided coaching experience. The current build uses MediaPipe landmarks and deterministic pose-specific geometry rules, Presage sensing and Android speech services. It does not currently use an LLM or open-ended conversational agent.

**Does it replace a human instructor?** No. It supports a limited set of practices and cannot physically assess a user, understand every mobility limitation or guarantee a pose is safe.

**What does Presage contribute?** Contactless breathing and pulse measurements under suitable capture conditions. The app applies analysis-window, stability and confidence gates. Valid breathing samples feed a confidence-weighted rolling average used for simple pacing cues.

**Why two camera modes?** Full-body framing supports posture observation; closer stationary face/chest framing is better suited to Presage. These requirements can conflict.

**What if Presage cannot get a reading?** The app reports collecting, stale or unavailable status. It does not invent a value, and posture coaching can continue where appropriate.

**Are breathing bands medically validated?** No. They are app heuristics, not clinical reference ranges or medical targets.

**Does the app diagnose posture or injury?** No. It evaluates visible 2D landmarks for supported poses and suppresses feedback when landmarks are insufficient.

**What data leaves the phone?** YoGlow does not record or upload camera frames. Presage authentication/entitlement checks contact Presage servers. Optional SDK telemetry is off by default; optional local history stays on-device. See PRIVACY.md.

**What is proposed versus implemented?** README lists current capabilities. New UI flows and strings in the product blueprint are proposals until implemented and tested. Never present a design proposal as shipped functionality.
