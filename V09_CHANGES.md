# v09 (2.7.2 / Android versionCode 66)
- Display selected source stream bitrate and sample rate in Spotify and M3 player styles and sample rate in Info. Apple Music and SoundCloud already have a quality label. This is source metadata, not the DAC/Bluetooth output rate.
- Restore standard Media3 forward buffer targets; startup/rebuffer thresholds remain zero as in v08.
- Desktop mpv: explicitly disable initial cache waiting for non-live media; retain cache and live-stream behavior.
- Limit optional TIDAL AutoMix metadata lookup to 750 ms; missing metadata may reduce AutoMix quality. URL resolution is still required before playback.
- No full-track download requirement was found in these playback paths. The URL range parameter alone is not a requirement to receive the whole response before playing.
- Static source inspection only; no Android SDK/Gradle build or Windows playback verification in this environment.
