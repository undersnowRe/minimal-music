# v13 — 2.7.6 / Android versionCode 71

Base: the actual v12 GitHub main source (e95f6a532c840cdea76fd32dabc4176638fa1176).
Compared with SimpMusic dev d71f3064cc155087a3b85235c8a180525195ffb3 and its core submodule 2cf99ecc23090f232dc80366fe1349b154dd501d.

- If the initial playback extraction fails or no ranked audio candidate passes the bounded probe, try the alternate on-device extractor once. Invalidate the stale local player table before preferring BravePipe; fall back to local PipePipe if BravePipe yields nothing. Existing authorization and non-Google extractor request restrictions are unchanged; the remote PipePipe decoding tier and extractor cookie forwarding are not restored.
- Prefer the requested audio itag, its high-quality twin, then descending bitrate; only use actual HTTPS audio renditions in the authorized player response. Deduplicate by URL, not itag. Probe up to three candidates per extraction (two seconds each); do not re-probe definitely rejected URLs during the same resolution. If the bounded probes are exhausted, an untested authorized rendition may still be selected.
- Use a one-byte range GET rather than HEAD, preserving the existing treatment of inconclusive network errors and cancellation.
- A real playback source failure invalidates the format and marks its next playback resolution to prefer the alternate extractor. The one-shot recovery set is mutex-protected and bounded.
- Restore upstream Media3 forward buffer targets (4x standard), retaining the zero startup/rebuffer thresholds.
- Preserve the v12 MV/audio UI and switching code, package identity, signing checks, Gradle cache configuration and source-controlled version scheme.
- No claim of entitlement changes or guaranteed 256 kbps. No device playback verification performed; test the previously failing tracks and collect error codes if they still fail.
