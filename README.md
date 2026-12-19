# PSK Video Player

**Every frame. Every moment. Your control.**

PSK Video Player (`com.psk.videoplayer`, **v1.1.0**) is a 100% free, ad-free, offline-first native Android video player and local media library built with **Kotlin 2.4.21**, **Jetpack Compose (BOM 2026.12.00, Material 3)**, **AndroidX Media3 1.11.1 / ExoPlayer**, **MediaSessionService**, **Room 2.8.5** (DB v2), **DataStore**, and **Hilt 2.61**. The repository also includes a separate **React 19 / Vite 8** Web PWA (`src/`).

## Key Capabilities
- **Playback Engine (`Media3PlaybackEngine`)**: Local files (`MediaStore` + SAF) and compatible network streams (HTTP, HTTPS, HLS, DASH, RTSP) with `PskMediaSessionService` background audio and Picture-in-Picture (`PlayerActivity`).
- **Advanced Gestures & Screen Lock**: Window brightness swipe, `AudioManager` volume swipe, horizontal seek, double-tap seek, long-press speed boost, pinch-to-zoom/pan, two-finger lock, and Button/Swipe/Long-Press unlock.
- **Subtitle Studio**: Embedded tracks, strict local sidecar auto-matching (`.srt`, `.ass`, `.ssa`, `.vtt`, `.ttml`), SAF import, millisecond delay sync, styling, and optional user-key OpenSubtitles / LibreTranslate integration (coroutine rate-limited, bounded responses, sanitized filenames).
- **Audio Track Studio**: Multi-audio switching, PCM `AudioDelayProcessor` sync, stereo L/R balance, and track gain.
- **HDR & Video Quality Studio**: Genuine `Display.HdrCapabilities` & `Format.colorInfo` inspection with honest `ToneMappingStatus` (`ACTIVE`, `REQUESTED_NOT_CONFIRMED`, `UNSUPPORTED`, `NOT_REQUIRED`, `UNKNOWN`) and explicit HDR10+ detection only when dynamic metadata/codec signals exist.
- **Decoder Studio**: Auto / Hardware / Software `MediaCodecList` selection with explicit `DecoderSelectionResult` fallback reporting (never mislabels SW as HW or vice versa).
- **Private Vault**: Salted PBKDF2-HMAC-SHA256 PIN (`310,000` iterations, legacy SHA-256 auto-migration on valid unlock, temporary cooldown throttling), two-phase verified AES-256-GCM encryption via device-bound Android Keystore, user-confirmed source deletion, and genuine decrypt-and-restore.
- **Network Security**: HTTPS preferred; user-visible warning before opening cleartext HTTP/RTSP links; strict scheme+host+port origin matching (`OriginAuthMatcher`) prevents `Authorization` leaks across prefix collisions or cross-origin redirects.
- **Video Clip Trimmer**: Fast stream-copy trim (`MediaFlagConverter` preserved) aligned to the preceding video keyframe with transactional MediaStore cleanup and honest start-shift reporting.

## Known Limitations
- **Fast Trim vs Frame-Accurate Trim**: Stream-copy fast trim snaps start points to the nearest preceding keyframe; frame-accurate cuts at arbitrary timestamps require a transcode pipeline not yet included.
- **Device-Bound Keystore**: Private Vault and saved network share keys are excluded from cloud backup and device transfer; credentials must be re-entered after moving to a new device or wiping app data.
- **HDR / Decoder Hardware Behavior**: Actual tone mapping and hardware codec availability depend on OEM `MediaCodec` implementations and require physical device testing to verify.
- **Optional Online Services**: OpenSubtitles, OMDb, and LibreTranslate are optional and require user-provided free keys/endpoints; local playback remains fully offline.
- **Cleartext HTTP**: `android:usesCleartextTraffic="true"` stays enabled to allow user-configured LAN/WebDAV/HTTP/RTSP streams; HTTPS is preferred and warnings are shown before cleartext playback.

## Toolchain & Automated CI/CD (GitHub Actions)
- **Android Toolchain**: AGP `9.5.3` (built-in Kotlin), Gradle `9.6.0`, JDK `21`, `compileSdk = 37.1` (`release(37) { minorApiLevel = 1 }`), `targetSdk = 37`, `minSdk = 26`, Build Tools `36.0.0` (AGP default).
- **Web PWA Toolchain**: Node `22`, Bun `1.4.5` (frozen lockfile), Vite `8.3.0`, Vitest `5.1.2`.
- **Workflow (`.github/workflows/android-release.yml`)**: Checks exact stable platform availability (`platforms;android-37.1`) via `sdkmanager --list --channel=0` with strict `PIPESTATUS[1]` license validation (refusing to fall back to `android-37.0`), runs `:app:verifyPskCompileSdk`, `:app:checkDebugAarMetadata`, `bun run lint`, `bun run test`, `bun run verify:android`, builds Web PWA with asset & budget checks, validates the release keystore (`ValidateKey.java`), runs Kotlin unit tests (`testDebugUnitTest`), compiles `androidTest`, runs `lintDebug` and `lintVitalRelease`, packages Debug/Release APK & AAB with `BUILD_COMMIT_SHA`/`BUILD_RUN_NUMBER` provenance and `build-manifest.txt`, verifies signatures (`apksigner` / `jarsigner`) and SHA-256 checksums, names unsigned outputs explicitly, uploads unique per-build Actions artifacts, and publishes direct standalone Release APK/AAB assets on signed `main`, `master`, `workflow_dispatch`, and `v*` tag builds.

See `docs/PROJECT_AUDIT.md` and `docs/FEATURE_VERIFICATION_MATRIX.md` for honest implementation vs. CI/device verification status.
