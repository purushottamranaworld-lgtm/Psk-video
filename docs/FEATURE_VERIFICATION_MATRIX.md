# PSK Video Player — Feature Verification Matrix

**Version:** `1.1.0` | **Package:** `com.psk.videoplayer` | **Updated:** 2026-12-18

## Verification Status Legend
- **NOT STARTED**: No implementation exists
- **IN PROGRESS**: Work is underway
- **IMPLEMENTED**: Source implementation exists in workspace (not yet compiled in CI for native Android)
- **CI VERIFIED**: Compiled, linted, tested, and packaged in GitHub Actions
- **DEVICE VERIFIED**: Verified on actual Android device/emulator
- **BLOCKED**: External dependency/secret/hardware required
- **NOT SUPPORTED**: Not supported by current pipeline or device hardware

> Note: Web PWA test results verify only the React/Vite PWA (`src/`). They are **never** counted as proof that native Android Kotlin/Media3 code compiles or works on a device.

---

| Area | Feature / Requirement | Android Status | Web PWA Status | Unit / Test Coverage | CI / Device Notes |
|---|---|---|---|---|---|
| Build & CI | SDK 37.1 (`platforms;android-37.1`, `release(37) { minorApiLevel = 1 }`), `targetSdk = 37`, `minSdk = 26`, AGP 9.5.3, Gradle 9.6.0, Kotlin 2.4.21, JDK 21, Build Tools 36.0.0, `:app:verifyPskCompileSdk`, `:app:checkDebugAarMetadata`, `lintVitalRelease` | IMPLEMENTED | N/A | `androidPreflight.test.ts`, `pwaAndSampleMedia.test.ts` | Pending GitHub Actions run for API 37.1 Compose 1.13.1 AAR metadata check |
| Release Signing | Keystore validation (`ValidateKey.java`), `apksigner`/`jarsigner`, provenance (`BUILD_COMMIT_SHA`, unique names), explicit unsigned naming | BLOCKED (secrets) | N/A | Static CI assertions | Requires repo signing secrets for signed release APK/AAB & GitHub Release publish |
| Private Vault Security | Salted PBKDF2-HMAC-SHA256 PIN (`310k` iter), legacy SHA-256 migration, temporary cooldown throttling, two-phase verified AES-256-GCM encrypt, user-confirmed delete, genuine decrypt-and-restore | IMPLEMENTED | IMPLEMENTED (demo/local) | `VaultSecurityAndPinTest` | Room `version = 2` (`MIGRATION_1_2`); physical Keystore test pending device |
| Backup & Credentials | Exclude `private_vault/`, `psk_network_shares.json`, `psk_preferences.preferences_pb`, `psk_video_player.db`; atomic writes; explicit decrypt errors | IMPLEMENTED | N/A | `CredentialVaultTest`, `pwaAndSampleMedia.test.ts` | Device-bound Keystore limitation documented |
| Video Clip Trimmer | Fast stream-copy trim aligned to preceding keyframe, preserves `MediaFlagConverter`, transactional MediaStore cleanup, bounded buffers, unique temp names, cancellation | IMPLEMENTED | N/A | `MediaFlagConverterTest`, `TrimmerAndScannerSafetyTest` | Frame-accurate arbitrary-timestamp re-encode trim: **NOT SUPPORTED** |
| Cancellation Safety | All 17 `catch (Throwable)` blocks removed; `CancellationException` cleaned up & rethrown | IMPLEMENTED | N/A | `TrimmerAndScannerSafetyTest` | Verified zero remaining `catch (.*Throwable)` via grep |
| Media Scanner | Single-flight `Mutex`, `NonCancellable` `CANCELLED`/`FAILED`/`COMPLETED` DB status, partial-permission reconciliation guard | IMPLEMENTED | N/A | `TrimmerAndScannerSafetyTest` | Physical MediaStore/SAF permission test pending device |
| HDR & Tone Mapping | `ToneMappingStatus` (`ACTIVE`, `REQUESTED_NOT_CONFIRMED`, `UNSUPPORTED`, `NOT_REQUIRED`, `UNKNOWN`); explicit HDR10+ detection; Dolby Vision path check | IMPLEMENTED | N/A | `BackupSerializationAndHdrTest` | Physical HDR panel verification pending device |
| Decoder Studio | Explicit `DecoderSelectionResult` reporting requested vs effective HW/SW mode and fallback reason | IMPLEMENTED | N/A | `DecoderThumbnailAndNetworkTest` | Physical `MediaCodec` behavior pending device |
| Thumbnail Engine | Byte-bounded `24 MiB` `LruCache` (`sizeOf` in KiB), pre-O-MR1 downscaling, in-flight scrubbing deduplication, Coil disk cache preserved | IMPLEMENTED | N/A | `DecoderThumbnailAndNetworkTest` | Memory profiling pending device |
| Network & Cleartext Policy | Strict scheme+host+port `OriginAuthMatcher`, per-hop redirect auth stripping, WebDAV redirect blocking, cleartext HTTP warning dialog, URL validation | IMPLEMENTED | IMPLEMENTED | `DecoderThumbnailAndNetworkTest`, `WebDavParserAndM3uTest` | `usesCleartextTraffic="true"` kept intentionally for user LAN/HTTP streams |
| Optional Subtitles & Metadata | Coroutine `Mutex` + `delay` rate limit (no `Thread.sleep`), bounded sizes, path-traversal sanitization, HTTPS download enforcement | IMPLEMENTED | IMPLEMENTED | `DecoderThumbnailAndNetworkTest`, `subtitles.test.ts` | User-triggered only; zero hardcoded keys |
| Dependency Hygiene | Removed unused `@google/genai`, `dotenv`, `express`, `@types/express`; updated `bun.lock` | N/A | CI VERIFIED (local Bun) | `bun install --frozen-lockfile` | 100% free, ad-free, offline-first |
| Playback Core & UI | Media3 `1.11.1`, Compose BOM `2026.12.00`, gestures, lock, speed, EQ, PiP, `MediaSessionService`, playlists, search, themes | IMPLEMENTED | IMPLEMENTED | 13 Android unit classes, 2 instrumentation classes, 9 web test files | Native Android compile/lint/APK/AAB pending GitHub Actions |

---

## Test Count Summary
- **Native Android Unit Tests (`app/src/test/`):** 13 classes (not executed locally — no JDK/Gradle/Android SDK in container).
- **Native Android Instrumentation Tests (`app/src/androidTest/`):** 2 classes (`AppContextTest`, `PskComposeSmokeTest`).
- **Web PWA Vitest Files (`src/__tests__/`):** 9 files (executed locally via Vitest).
