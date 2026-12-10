# v12 — 2.7.5 / Android versionCode 70

- Add an Audio / MV segmented selector to Now Playing (Classic/Spotify and M3 header; Apple Music and SoundCloud main player). Japanese labels are 音楽 / MV.
- Resolve the current track's official video counterpart through the existing signed-in YouTube Music next endpoint. Match by exact video ID and require an explicit ATV/OMV pairing; no title-based search or guessed videos. Disable MV when no counterpart is returned for an audio item. Existing video items can switch to their audio stream even when no separate audio recording is returned.
- Replace only the active queue entry when switching to its counterpart, retaining the current playback position and play/pause intent and preserving shuffle indices. Queue artwork and metadata update to the selected rendition. The existing video preference is reused and therefore also affects subsequent video tracks.
- Display the existing inline video player in place of artwork/canvas; retain subtitles and fullscreen controls. Existing stream selection, app package and signing workflow are not modified.
- Cast playback does not support rendition replacement; the switch is disabled while casting. A server may omit counterpart information, particularly for signed-out sessions, and unavailable/restricted streams remain unavailable. MV and audio edits can have different timings, so the carried-over timestamp is not guaranteed to align exactly.

## Verification
- Parsed English and Japanese resource XML and checked versionCode / versionName.
- Attempted the Android Gradle build; Gradle distribution download failed with UnknownHostException for services.gradle.org. No successful Kotlin compilation, APK build, device test, or live MV lookup was performed in this environment.
- Suggested device checks: known ATV/OMV pair, no-MV track, paused/playing switch, queue next/previous and shuffle, video fullscreen, sign-in/out, rapid track changes, network failure, and v11 upgrade with the original signing key.
