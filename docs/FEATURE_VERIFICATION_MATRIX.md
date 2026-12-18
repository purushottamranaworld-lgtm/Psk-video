# PSK Video Player — Feature Verification Matrix

## Verification Status Legend
- **NOT STARTED**: No implementation exists
- **IN PROGRESS**: Work is underway
- **IMPLEMENTED**: Native Kotlin/Compose/Android source implementation exists in workspace (not yet compiled in CI)
- **CI VERIFIED**: Compiled, linted, unit-tested, and packaged in GitHub Actions
- **DEVICE VERIFIED**: Verified on actual Android device/emulator
- **BLOCKED**: External dependency/configuration prevents completion
- **NOT SUPPORTED**: Hardware/OS cannot support the feature

---

| Section | Feature / Requirement | Target Source Module(s) / Files | Status | Notes |
|---|---|---|---|---|
| 0–4 | Native Kotlin + Compose + Media3 + Hilt + Room Architecture | `build.gradle.kts`, `app/build.gradle.kts`, `PskApplication.kt` | IMPLEMENTED | Single `:app` Gradle module with clean layered packages (`core/`, `data/`, `playback/`, `feature/`) |
| 6 | 5-Tab Adaptive Navigation + Tablet Rail + Mini-Player | `core/navigation/PskAppShell.kt`, `feature/player/MiniPlayerBar.kt` | IMPLEMENTED | Home, Videos, Folders, Online & Network, Settings |
| 7 | 5-Screen First-Launch Onboarding + SAF + Partial Access | `feature/onboarding/OnboardingScreen.kt`, `core/permissions/PermissionManager.kt` | IMPLEMENTED | Persists completion in DataStore; handles Android 14+ partial media access |
| 8 | Home Dashboard (Customizable Ordered Sections, Quick Actions, Resume) | `feature/home/HomeScreen.kt` | IMPLEMENTED | Reorderable sections persisted in DataStore + video quick-action modal sheet |
| 9 | Video Library (All, Collections, Series Seasons/Episodes, Shorts, Multi-select) | `feature/videos/VideosScreen.kt` | IMPLEMENTED | Distinguishes library removal from file deletion; manual Movie/Series Season-Episode organization |
| 10 | Folder Browser (Internal, SAF Selected, Search, Sort, Excluded Manager) | `feature/folders/FoldersScreen.kt`, `core/storage/SafStorageManager.kt` | IMPLEMENTED | Persists SAF tree URI permissions + excluded folder restore dialog |
| 11 | Full-Screen Landscape-First Player + Auto-Hide Overlay | `feature/player/PlayerScreen.kt`, `PlayerActivity.kt` | IMPLEMENTED | Customizable toolbar buttons, buffering HUD, seek preview thumbnail |
| 12 | Advanced Gesture Engine (Brightness, Volume, Seek, Double-Tap, Long-Press 2x, 2-Finger Lock) | `feature/player/PlayerGestureLayer.kt` | IMPLEMENTED | Window brightness vs AudioManager volume; configurable sensitivity/intervals |
| 13 | Playback Speed Studio (0.25x–4.0x, Custom, Long-Press Boost, Pitch, Per-Video) | `feature/player/PlayerStudios.kt`, `Media3PlaybackEngine.kt` | IMPLEMENTED | Applies `PlaybackParameters` to ExoPlayer |
| 14 | PSK Screen Lock (Button, Swipe/Long-Press Unlock, Child Lock, Keep Awake) | `feature/player/PlayerLockOverlay.kt` | IMPLEMENTED | Does not block system nav/emergency controls |
| 15 | Rotation & Orientation Engine (9 Modes, Auto-Landscape, Rotate L/R, Lock) | `core/common/OrientationController.kt` | IMPLEMENTED | Uses `Activity.requestedOrientation` safely |
| 16 | Aspect Ratio, Zoom & Display Modes (11 Modes, Pinch/Pan/Double-Tap Zoom) | `feature/player/PlayerStudios.kt`, `PlayerVideoSurface.kt` | IMPLEMENTED | Maps to Media3 `AspectRatioFrameLayout` + Compose `graphicsLayer` transform |
| 17 | HDR, Frame Rate & Video Quality Studio | `core/hdr/HdrCapabilityInspector.kt`, `FrameRateController.kt`, `PlayerStudios.kt` | IMPLEMENTED | Inspects `Display.HdrCapabilities`, applies API 30+ `Surface.setFrameRate`, honest tone-map note |
| 18 | Subtitle Studio (SRT/ASS/SSA/VTT/TTML, Auto-Match, SAF Import, OpenSubtitles, LibreTranslate, Sync, Style) | `core/subtitles/`, `feature/player/PlayerStudios.kt` | IMPLEMENTED | Optional OpenSubtitles & LibreTranslate using user-configured free endpoints/keys |
| 19 | Audio Track Studio (Multi-Audio, Delay, Stereo L/R Balance, Channel Info, Gain) | `feature/player/PlayerStudios.kt`, `AudioDelayProcessor.kt`, `ChannelBalanceAudioProcessor.kt` | IMPLEMENTED | Real `DefaultTrackSelector` + PCM `AudioProcessor` delay & stereo balance |
| 20 | Decoder Studio (Auto, Hardware, Software, Info, Error Recovery) | `core/decoder/DecoderManager.kt`, `feature/player/PlayerStudios.kt` | IMPLEMENTED | Inspects `MediaCodecList`; guarded single-fallback recovery |
| 21 | Advanced Timeline (Elapsed/Remaining, Bookmark & Intro/Outro Markers, Seek Preview, Frame Step) | `feature/player/PlayerScreen.kt`, `core/artwork/ThumbnailEngine.kt` | IMPLEMENTED | Visual timeline markers, Skip Intro / Next Video overlays, async frame preview |
| 22 | Bookmarks & Playback History (CRUD, Edit, Intro/Outro Markers, Copy Export) | `feature/player/PlayerStudios.kt`, `data/repository/LibraryRepository.kt` | IMPLEMENTED | Local Room persistence + clipboard/JSON export |
| 23 | Playlists & Collections (CRUD, Reorder, Duplicate, Shuffle, M3U Export/Import) | `feature/playlists/PlaylistDetailScreen.kt`, `data/backup/LibraryBackupManager.kt` | IMPLEMENTED | SAF M3U export/import + JSON full backup/restore |
| 24–25 | PiP, In-App Floating Player, Background Audio (`MediaSessionService`) | `playback/service/PskMediaSessionService.kt`, `feature/floating_player/InAppFloatingPlayer.kt` | IMPLEMENTED | Real `MediaSessionService`, Android PiP API, draggable in-app window |
| 26 | Casting & External Display (`MediaRouter`, Capability Check) | `feature/casting/CastManager.kt`, `feature/player/PlayerStudios.kt` | IMPLEMENTED | Uses Android `MediaRouter` + external display awareness |
| 27–28 | Online & Network (HTTP/HLS/DASH/RTSP + Basic Auth, WebDAV Browser, Encrypted Shares, Optional OMDb) | `feature/online/OnlineScreen.kt`, `data/network/WebDavClient.kt`, `OnlineMetadataClient.kt`, `CredentialVault.kt` | IMPLEMENTED | Keystore AES-256-GCM credentials + OkHttp WebDAV PROPFIND + Media3 auth header injection |
| 29 | Private Folder (AES-256-GCM + Android Keystore + BiometricPrompt/PIN) | `core/security/PrivateVaultManager.kt`, `feature/private_folder/PrivateFolderScreen.kt` | IMPLEMENTED | `AppCompatActivity` + `BiometricPrompt` + AES-256-GCM encryption |
| 30 | Video Details & File Operations (Info, Rename, Share, Delete, Organize, Metadata) | `feature/video_details/VideoDetailsScreen.kt` | IMPLEMENTED | `MediaStore.createDeleteRequest`, `DocumentFile`, `FileProvider`, manual metadata & Series editor |
| 31 | Global Search (Debounced Room Indexed Query, History) | `feature/search/SearchScreen.kt` | IMPLEMENTED | No storage rescan on keystroke |
| 32 | Incremental Video Scanner (MediaStore + SAF + WorkManager) | `data/scanner/MediaScanner.kt`, `LibraryScanWorker.kt` | IMPLEMENTED | Incremental delta updates; cancellable; error tracking |
| 35 | Thumbnails & Poster Engine (Async, LRU Cache, Embedded Art, Custom Poster) | `core/artwork/ThumbnailEngine.kt` | IMPLEMENTED | Coil `ImageLoader` + bounded disk/memory cache |
| 36 | Auto-Next & End-of-Video Behaviour (7 Modes + Countdown Overlay) | `feature/player/PlayerViewModel.kt`, `PlayerScreen.kt` | IMPLEMENTED | Configurable delay, cancel, play now |
| 37 | Complete Settings System (Backup/Restore, Clear Data, Licenses, Privacy, All Controls) | `feature/settings/SettingsScreen.kt`, `core/datastore/PskPreferences.kt` | IMPLEMENTED | Every toggle/slider persists to DataStore; JSON backup/restore via SAF |
| 38–39 | PSK Design System & Tablet Adaptive Layout | `core/designsystem/Theme.kt`, `WindowSizeClass` | IMPLEMENTED | AMOLED, Dark, Light, System, Dynamic Color, Custom Accent |
| 42–43 | Accessibility, i18n Strings, Room Database (17 Entities, Migration) | `res/values/strings.xml`, `core/database/PskDatabase.kt` | IMPLEMENTED | TalkBack `contentDescription` on all controls; schema export enabled |
| 45 | Unit & Instrumentation Tests | `app/src/test/`, `app/src/androidTest/` | IMPLEMENTED | 6 unit test suites + 2 instrumentation test classes |
| 46 | GitHub Actions CI/CD (APK, Signed Release APK, Signed AAB, Verification) | `.github/workflows/android-release.yml` | IMPLEMENTED | Runs unit tests, Lint, Debug/Release APK, Release AAB, checksums & signing verify |
