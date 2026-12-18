# PSK Video Player — Project Audit

**Package:** `com.psk.videoplayer`  
**Audit Date:** 2026-12-17  
**Environment:** Google AI Studio Workspace (`/app/applet`)

---

## 1. Workspace Inspection Findings

The workspace root (`/`) initially contained only the AI Studio Vite/React template and the prompt specification text. All native Android Gradle, Kotlin, Jetpack Compose, Media3, Room, Hilt, resource, test, and GitHub Actions workflow files have been created inside `/app/applet`.

### Toolchain & Repository Observations
- **Local Android Toolchain:** `java`, `javac`, `gradle`, `kotlinc`, Android SDK, `adb`, and Android emulators are **not installed** in this container (`linux x86_64`, Node `v22.24.0`).
- **Authoritative Build Environment:** Native Android compilation, unit tests, Android Lint, APK/AAB packaging, and release signing are defined in `.github/workflows/android-release.yml` running on GitHub Actions (`ubuntu-latest` with JDK 17 + Android SDK API 35).

---

## 2. Implemented Architecture Overview

| Layer | Key Files Created | Status |
|---|---|---|
| Gradle & CI/CD | `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `gradlew`, `gradlew.bat`, `.github/workflows/android-release.yml` | IMPLEMENTED |
| Manifest & Resources | `app/src/main/AndroidManifest.xml`, `res/values/strings.xml`, `themes.xml`, adaptive icons, `file_paths.xml`, `widget_continue_watching.xml` | IMPLEMENTED |
| Database & Preferences | `core/database/PskDatabase.kt` (17 entities, 3 DAOs), `core/datastore/PskPreferences.kt` | IMPLEMENTED |
| Security & Storage | `core/security/PrivateVaultManager.kt`, `CredentialVault.kt`, `core/storage/SafStorageManager.kt`, `core/permissions/PermissionManager.kt` | IMPLEMENTED |
| Media3 Playback Engine | `playback/engine/Media3PlaybackEngine.kt`, `AudioDelayProcessor.kt`, `ChannelBalanceAudioProcessor.kt`, `playback/service/PskMediaSessionService.kt` | IMPLEMENTED |
| HDR, Frame Rate & Decoders | `core/hdr/HdrCapabilityInspector.kt`, `FrameRateController.kt`, `core/decoder/DecoderManager.kt` | IMPLEMENTED |
| Subtitles & Network | `core/subtitles/SubtitleMatcher.kt`, `OpenSubtitlesClient.kt`, `SubtitleExporterAndTranslator.kt`, `data/network/WebDavClient.kt`, `OnlineMetadataClient.kt`, `data/backup/LibraryBackupManager.kt` | IMPLEMENTED |
| Compose UI & Player | `OnboardingScreen`, `HomeScreen`, `VideosScreen`, `PlaylistDetailScreen`, `FoldersScreen`, `OnlineScreen`, `SettingsScreen`, `SearchScreen`, `VideoDetailsScreen`, `PrivateFolderScreen`, `PlayerActivity`, `PlayerScreen`, `PlayerStudios`, `PlayerGestureLayer`, `PlayerLockOverlay`, `InAppFloatingPlayer`, `ContinueWatchingWidgetProvider` | IMPLEMENTED |
| Unit & UI Tests | `FormattersAndSubtitlesTest`, `LibrarySortingAndFilterTest`, `OrientationControllerTest`, `WebDavParserAndM3uTest`, `BackupSerializationAndHdrTest`, `ChannelBalanceProcessorTest`, `AppContextTest`, `PskComposeSmokeTest` | IMPLEMENTED |

---

## 3. Dependency & License Review

All selected dependencies are open-source and free of paid APIs, ad SDKs, or telemetry:

- **AndroidX Media3 (`1.5.1`)** — Apache-2.0 (`exoplayer`, `hls`, `dash`, `rtsp`, `ui`, `session`, `datasource-okhttp`)
- **Jetpack Compose BOM (`2024.12.01`) & Material 3** — Apache-2.0
- **Room (`2.6.1`) & DataStore (`1.1.1`)** — Apache-2.0
- **Hilt (`2.52`) & WorkManager (`2.10.0`)** — Apache-2.0
- **Coil (`2.7.0`)** — Apache-2.0
- **OkHttp (`4.12.0`) & Kotlinx Serialization (`1.7.3`)** — Apache-2.0
- **AndroidX MediaRouter (`1.7.0`) & Biometric (`1.1.0`)** — Apache-2.0
- **Optional Online Providers:** OpenSubtitles REST API, OMDb API, and LibreTranslate integrations are strictly optional and user-triggered (require user-configured free API keys/URLs in Settings; zero hardcoded keys; offline-first).

---

## 4. Verification Boundaries

1. Because JDK/Gradle/Android SDK are absent in the AI Studio workspace, Kotlin compilation, Android Lint, unit test execution, and APK/AAB generation carry status `IMPLEMENTED` until `.github/workflows/android-release.yml` runs on GitHub Actions (`CI VERIFIED`) and on physical Android hardware (`DEVICE VERIFIED`).
2. Hardware-dependent features (HDR10/HDR10+/HLG/Dolby Vision output, API 30+ `Surface.setFrameRate`, hardware vs. software `MediaCodec` fallback, Picture-in-Picture, Cast devices, Biometrics, USB OTG) inspect real Android APIs at runtime and report actual device capabilities honestly.
