# v11 (2.7.4 / Android versionCode 69)
- Preserve HTTPS URLs and itags offered by the authorized OK player response; no extra premium-only formats are synthesized.
- Remove random URL rejection and allow partial audio format lists. PipePipe falls back to BravePipe when no usable audio is returned.
- Probe up to three ranked audio candidates with a two-second per-candidate timeout. Treat inconclusive HEAD results as inconclusive, not definitive rejection. Actual GET and player retries remain authoritative.
- Retry Android network connection failures and timeouts, invalidate stale formats, and avoid re-probing every playback chunk. Tracking refresh no longer extends stale media URL lifetimes.
- Log requested and candidate itags and bitrates without printing selected media URLs at these resolution points.
- Keep the existing signing and compatibility checks. CI uses source-controlled versionCode to determine release number, independent of release publication permissions.
- No changes to subscription entitlements or credential handling. Exact failure of the reported Yorushika track and availability of 256 kbps remain unverified without device playback diagnostics. Build and device testing pending.
