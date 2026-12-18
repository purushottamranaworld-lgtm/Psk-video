# PSK Video Player

**Every frame. Every moment. Your control.**

PSK Video Player is a 100% free, ad-free, offline-first native Android video player and local media library built with **Kotlin**, **Jetpack Compose (Material 3)**, **AndroidX Media3 / ExoPlayer**, **MediaSessionService**, **Room**, **DataStore**, and **Hilt**.

## Key Capabilities
- **Playback Engine (`Media3PlaybackEngine`)**: Local files (`MediaStore` + SAF) and compatible network streams (HTTP, HTTPS, HLS, DASH, RTSP) with `PskMediaSessionService` background audio and Picture-in-Picture (`PlayerActivity`).
- **Advanced Gestures & Screen Lock**: Window brightness swipe, `AudioManager` volume swipe, horizontal seek, double-tap seek, long-press speed boost, pinch-to-zoom/pan, two-finger lock, and Button/Swipe/Long-Press unlock.
- **Subtitle Studio**: Embedded tracks, strict local sidecar auto-matching (`.srt`, `.ass`, `.ssa`, `.vtt`, `.ttml`), SAF import, millisecond delay sync, full font/color/opacity/margin styling, and optional user-key OpenSubtitles REST API integration.
- **Audio Track Studio**: Multi-audio track switching, track disable, real-time PCM `AudioDelayProcessor` synchronization, and track gain.
- **HDR & Video Quality Studio**: Genuine `Display.HdrCapabilities` & `Format.colorInfo` inspection (HDR10, HDR10+, HLG, Dolby Vision), tone-mapping mode selection, stream variant switching, and real MediaCodec telemetry.
- **Decoder Studio**: Auto / Hardware / Software `MediaCodecList` selection with guarded single-fallback error recovery.
- **Private Vault**: Optional PIN-protected folder using AES-256-GCM authenticated encryption backed by Android Keystore.
- **Adaptive Phone & Tablet UI**: Light, Dark, AMOLED, Dynamic Color, and custom accent themes with `NavigationBar` on phones and `NavigationRail` on tablets.

## Automated CI/CD (GitHub Actions)
The workflow at `.github/workflows/android-release.yml` validates project structure and Bun frozen lockfile (`1.4.5` on Node 22), executes TypeScript lint, Vitest suites, Web PWA build with `npm run verify:assets` & `npm run verify:budget`, validates Android release keystores via `ValidateKey.java` (JDK 21), runs Kotlin unit tests and Android Lint (SDK 37 / AGP 9.5.3 / Gradle 9.6.0), builds `PSK-Video-Player-debug.apk`, `PSK-Video-Player-release.apk`, and `PSK-Video-Player-release.aab`, verifies `apksigner` and `jarsigner` signatures, generates SHA-256 checksums + step summary, and publishes direct downloadable APK/AAB GitHub Releases on signed `main`, `master`, `workflow_dispatch`, and `v*` tag builds.
