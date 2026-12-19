# PSK Video Player — Project Audit

**Package:** `com.psk.videoplayer`  
**Version:** `1.1.0`  
**Audit Date:** 2026-12-18  
**Environment:** Google AI Studio Workspace (`/app/applet`)

---

## 1. Repository & Toolchain Baseline

The repository contains two distinct applications sharing one workspace:
- **Native Android App (`app/`):** Kotlin `2.4.21`, Jetpack Compose (BOM `2026.12.00`, Material 3), AndroidX Media3 `1.11.1`, Room `2.8.5` (DB version `2`, 17 entities, 3 DAOs), DataStore Preferences, Hilt `2.61` (`androidx.hilt 1.4.0`), WorkManager, KSP `2.3.15`.
- **Separate Web PWA (`src/`):** React `19.0.1`, Vite `8.3.0`, Tailwind CSS `4.3.3`, `hls.js 1.7.5`, TypeScript `7.0.2`, Vitest `5.1.2`. (Web test results do **not** verify native Android Media3 playback.)

### Authoritative Build Configuration
- **AGP:** `9.5.3` (built-in Kotlin, no legacy `kotlin-android` plugin or opt-outs)
- **Gradle Wrapper / CI:** `9.6.0`
- **JDK (CI):** Temurin `21`
- **Android SDK:** `compileSdk = 37.1` (`release(37) { minorApiLevel = 1 }` for Compose `1.13.1`), `targetSdk = 37`, `minSdk = 26`
- **Build Tools (CI):** `36.0.0` (AGP 9.5.x default; installed explicitly if exposed in `sdkmanager --list --channel=0`)
- **Local Container Limitation:** `java`, `gradle`, Android SDK, and physical devices are **not installed** in this container (`linux x86_64`, Node `22`, Bun `1.4.5`). Native Gradle builds, Android Lint, signing, and binary verification remain pending GitHub Actions (`.github/workflows/android-release.yml`).

---

## 2. Completed P0/P1 Audit Repairs

| Area | Files Modified | Defect Remediated |
|---|---|---|
| CI SDK 37 & Provenance | `.github/workflows/android-release.yml`, `app/build.gradle.kts`, `scripts/verify-android.mjs` | Replaced unverified/deprecated SDK step with `sdkmanager --list --channel=0`, explicit `PIPESTATUS[1]` license check, optional `cmdline-tools;latest` refresh, strict fail if API 37 absent (no silent downgrade), unique per-build artifact names, `BUILD_COMMIT_SHA`/`BUILD_RUN_NUMBER` in `BuildConfig`, and explicit Actions ZIP vs Release APK/AAB summary. |
| Private Vault Security | `PrivateVaultManager.kt`, `PskPreferences.kt`, `PrivateFolderScreen.kt`, `MainViewModel.kt`, `Entities.kt`, `PskDatabase.kt` | Replaced unsalted SHA-256 PIN verifier with salted PBKDF2-HMAC-SHA256 (`310,000` iterations, `clearPassword()`, constant-time compare), legacy SHA-256 verification + migration only on valid PIN, persisted temporary cooldown throttling, two-phase verified encryption (`ENCRYPTING` -> `VERIFYING` -> `AWAITING_SOURCE_DELETE` -> `COMPLETED`), user-confirmed source deletion, and genuine decrypt-and-restore (never deletes encrypted file until destination write succeeds). Room bumped to `version = 2` with additive `MIGRATION_1_2`. |
| Backup & Credential Vault | `backup_rules.xml`, `data_extraction_rules.xml`, `CredentialVault.kt` | Excluded `private_vault/`, `psk_network_shares.json`, `datastore/psk_preferences.preferences_pb`, and `psk_video_player.db` from legacy, cloud-backup, and device-transfer rules. Added atomic temp-file writes and explicit JSON/IV/key/GCM error reporting in `CredentialVault`. |
| Video Clip Trimmer | `VideoClipTrimmer.kt`, `PlayerViewModel.kt` | Preserved `MediaFlagConverter`. Fixed stream-copy fast trim to start on preceding video sync sample (keyframe), shift timestamps relative to actual decode start, disclose actual alignment shift, bound buffer allocations, generate unique temp names, enforce transactional MediaStore publication cleanup, and propagate coroutine cancellation. |
| Cancellation & Exception Safety | 10 Kotlin files | Eliminated all 17 `catch (t: Throwable)` / `catch (_: Throwable)` blocks across `app/src/main/java`; `CancellationException` is cleaned up and rethrown while ordinary failures catch `Exception`. |
| Media Scanner Concurrency | `MediaScanner.kt` | Added single-flight `Mutex`, `NonCancellable` status persistence (`CANCELLED`/`FAILED`/`COMPLETED`), `CancellationException` rethrow, and `ScanReconciler` guard preventing deletion on partial permissions, cancellation, or errors. |
| HDR & Decoder Honesty | `HdrCapabilityInspector.kt`, `DecoderManager.kt`, `Media3PlaybackEngine.kt`, `PskPlaybackController.kt`, `PlayerStudios.kt` | Added `ToneMappingStatus` (`ACTIVE`, `REQUESTED_NOT_CONFIRMED`, `UNSUPPORTED`, `NOT_REQUIRED`, `UNKNOWN`) — never claims tone mapping active without decoder confirmation. Distinguished HDR10+ only from explicit metadata/codec tokens. Replaced silent `.ifEmpty` decoder fallback with explicit `DecoderSelectionResult` and UI disclosure. |
| Thumbnail Memory Bounds | `ThumbnailEngine.kt` | Replaced entry-count `LruCache(24)` with `24 MiB` byte-bounded `LruCache` measuring `allocationByteCount / 1024`, added pre-O-MR1 downscaling, and added in-flight request deduplication for rapid scrubbing. |
| Network & Subtitle Security | `OriginAuthMatcher.kt`, `Media3PlaybackEngine.kt`, `WebDavClient.kt`, `OpenSubtitlesClient.kt`, `SubtitleExporterAndTranslator.kt`, `OnlineMetadataClient.kt`, `OnlineScreen.kt`, `AndroidManifest.xml` | Replaced naive URL prefix auth check with strict scheme+host+port origin matching inside OkHttp network interceptor; blocked cross-origin credential redirects on WebDAV; replaced `Thread.sleep` with coroutine `Mutex` + `delay`; bounded response sizes; sanitized subtitle filenames; enforced HTTPS download links; added cleartext HTTP warning dialog. |
| Dependency Audit | `package.json`, `bun.lock` | Confirmed unused via repository-wide search and removed `@google/genai`, `dotenv`, `express`, and `@types/express`; regenerated frozen `bun.lock` with Bun `1.4.5`. |

---

## 3. Dependency & License Summary

All remaining runtime dependencies are free, open-source, ad-free, and telemetry-free:
- **AndroidX Media3 (`1.11.1`)** — Apache-2.0
- **Jetpack Compose BOM (`2026.12.00`) & Material 3** — Apache-2.0
- **Room (`2.8.5`), DataStore (`1.1.1`), WorkManager (`2.10.0`)** — Apache-2.0
- **Hilt (`2.61`) / AndroidX Hilt (`1.4.0`)** — Apache-2.0
- **OkHttp (`4.12.0`), Kotlinx Serialization (`1.13.0`), Coroutines (`1.11.0`), Coil (`2.7.0`)** — Apache-2.0 / MIT
- **Optional Online Services:** OpenSubtitles REST API, OMDb API, and LibreTranslate require user-provided keys/URLs in Settings; zero hardcoded keys, zero background calls without user intent.

---

## 4. Test Inventory

- **Android Unit Tests (`app/src/test/java/com/psk/videoplayer/`):** **13 classes** (`BackupSerializationAndHdrTest`, `ChannelBalanceProcessorTest`, `CredentialVaultTest`, `DecoderThumbnailAndNetworkTest`, `FormattersAndSubtitlesTest`, `LibrarySortingAndFilterTest`, `LongPressSpeedGestureTest`, `MediaFlagConverterTest`, `OrientationControllerTest`, `PlayerPlayitFeaturesTest`, `TrimmerAndScannerSafetyTest`, `VaultSecurityAndPinTest`, `WebDavParserAndM3uTest`).
- **Android Instrumentation Tests (`app/src/androidTest/java/com/psk/videoplayer/`):** **2 classes** (`AppContextTest`, `PskComposeSmokeTest`).
- **Web PWA Tests (`src/__tests__/`):** **9 test files** (`androidPreflight.test.ts`, `components.test.tsx`, `formatters.test.ts`, `libraryAndPlaylists.test.ts`, `networkBackupAndVault.test.ts`, `playerDsp.test.ts`, `playerPlayitReplica.test.tsx`, `pwaAndSampleMedia.test.ts`, `subtitles.test.ts`).

---

## 5. Known Limitations

1. **Fast Trim vs Frame-Accurate Trim:** Fast trim uses stream copy without re-encoding, so cut starts snap to the preceding video keyframe; actual start time is reported honestly. Frame-accurate cuts at arbitrary non-keyframe timestamps require a future transcode pipeline (`NOT SUPPORTED`).
2. **HDR / Tone Mapping:** Display capability queries confirm what the panel advertises, not internal OEM decoder tone-mapping behavior. Tone mapping is reported as `REQUESTED_NOT_CONFIRMED` unless explicitly confirmed.
3. **Hardware Decoders:** Forced HW/SW selection depends on device `MediaCodecList` entries; fallbacks are disclosed honestly when a category is empty.
4. **Android Keystore Secrets:** Private Vault and saved network share keys are device-bound and excluded from backups/transfers. Re-entering shares is required after factory reset or moving to a new device.
5. **Cleartext HTTP:** `android:usesCleartextTraffic="true"` remains enabled so user-entered LAN/WebDAV/HTTP/RTSP streams work; HTTPS is preferred and users receive a warning dialog before opening cleartext links.
6. **CI & Device Verification Pending:** Native Gradle compilation, Android Lint, signed release verification, and physical-device testing require GitHub Actions runners (with signing secrets) and Android hardware.
