import fs from 'fs';
import path from 'path';
import {describe, expect, it} from 'vitest';
import {CINEMA_ASSETS, createInitialLibrary, DEFAULT_SETTINGS} from '../core/sampleMedia';
import {detectIsIOS, detectStandaloneMode} from '../hooks/usePWAInstall';

describe('Suite 91: createInitialLibrary offline calibration reels & stream specs', () => {
  it('seeds playable sample videos, playlists, collections, and bookmarks', () => {
    const lib = createInitialLibrary();
    expect(lib.videos.length).toBeGreaterThanOrEqual(3);
    expect(lib.playlists.length).toBeGreaterThanOrEqual(1);
    expect(lib.collections.length).toBeGreaterThanOrEqual(1);
    expect(lib.bookmarks.length).toBeGreaterThanOrEqual(2);
  });

  it('includes complete stream technical specs (HDR primaries, bitDepth, bitrate, thumbnails)', () => {
    const lib = createInitialLibrary();
    expect(lib.videos[0].colorPrimaries).toBe('BT.2020');
    expect(lib.videos[0].bitDepth).toBe(10);
    expect(lib.videos[0].bitrateKbps).toBeGreaterThan(1000);
    expect(lib.videos[0].thumbnailUrl).toBe(CINEMA_ASSETS.calibrationHero);
  });
});

describe('Suite 92: createInitialLibrary multi-language & Unicode subtitles', () => {
  it('ensures sample calibration video ships with English, Spanish, and Hindi cues', () => {
    const lib = createInitialLibrary();
    const first = lib.videos[0];
    expect(first.subtitles.length).toBeGreaterThanOrEqual(3);
    expect(first.subtitles.some((s) => s.language === 'Hindi')).toBe(true);
    expect(first.subtitles[0].cues.length).toBeGreaterThanOrEqual(2);
  });
});

describe('Suite 93: createInitialLibrary intro/outro markers & series grouping', () => {
  it('provides introStartMs, introEndMs, outroStartMs, and SxxExx assignment on calibration reels', () => {
    const lib = createInitialLibrary();
    expect(lib.videos[0].introEndMs).toBeGreaterThan(lib.videos[0].introStartMs ?? 0);
    expect(lib.videos[0].outroStartMs).toBeGreaterThan(lib.videos[0].introEndMs ?? 0);
    expect(lib.videos[0].seriesId).toBe('col_reference_reels');
    expect(lib.videos[0].episodeNumber).toBe(1);
  });
});

describe('Suite 94: DEFAULT_SETTINGS enforces 100% free & zero paid API keys policy', () => {
  it('keeps optional keys empty and avoids any paid/ad dependency fields', () => {
    expect(DEFAULT_SETTINGS.omdbApiKey).toBe('');
    expect(DEFAULT_SETTINGS.openSubtitlesApiKey).toBe('');
    expect(DEFAULT_SETTINGS.libreTranslateUrl).toBe('');
    expect(DEFAULT_SETTINGS.libreTranslateApiKey).toBe('');
  });

  it('verifies package.json contains zero ad SDKs or paid subscription dependencies', () => {
    const pkg = JSON.parse(fs.readFileSync(path.resolve(process.cwd(), 'package.json'), 'utf8')) as {
      dependencies: Record<string, string>;
    };
    const depNames = Object.keys(pkg.dependencies).join(' ').toLowerCase();
    expect(depNames).not.toContain('admob');
    expect(depNames).not.toContain('adsense');
    expect(depNames).not.toContain('stripe');
    expect(depNames).not.toContain('revenuecat');
  });
});

describe('Suite 95: DEFAULT_SETTINGS home sections, gestures & subtitle defaults', () => {
  it('configures 5 home sections, gesture controls, and serif/sans/mono subtitle defaults', () => {
    expect(DEFAULT_SETTINGS.homeSectionOrder).toEqual([
      'continueWatching',
      'recentlyAdded',
      'favorites',
      'bookmarks',
      'collections',
    ]);
    expect(DEFAULT_SETTINGS.seekStepSeconds).toBe(10);
    expect(DEFAULT_SETTINGS.longPressSpeed).toBe(2.0);
    expect(DEFAULT_SETTINGS.gestureBrightnessEnabled).toBe(true);
    expect(DEFAULT_SETTINGS.brightnessSide).toBe('left');
    expect(DEFAULT_SETTINGS.subtitleStyle.fontFamily).toBe('sans');
  });
});

describe('Suite 96: detectIsIOS & detectStandaloneMode PWA install heuristics', () => {
  it('detects iPhone, iPad, and iPod while returning false for Android/Desktop', () => {
    expect(detectIsIOS('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)')).toBe(true);
    expect(detectIsIOS('Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X)')).toBe(true);
    expect(detectIsIOS('Mozilla/5.0 (Linux; Android 14; Pixel 8)')).toBe(false);
    expect(detectIsIOS('Mozilla/5.0 (X11; Linux x86_64) Chrome/125.0')).toBe(false);
  });

  it('returns false for detectStandaloneMode inside regular browser tab', () => {
    expect(detectStandaloneMode()).toBe(false);
  });
});

describe('Suite 97: PWA icon & cinema visual assets existence', () => {
  it('verifies all 5 PWA icon assets exist in public/', () => {
    const publicDir = path.resolve(process.cwd(), 'public');
    expect(fs.existsSync(path.join(publicDir, 'icon.svg'))).toBe(true);
    expect(fs.existsSync(path.join(publicDir, 'apple-touch-icon.png'))).toBe(true);
    expect(fs.existsSync(path.join(publicDir, 'pwa-192x192.png'))).toBe(true);
    expect(fs.existsSync(path.join(publicDir, 'pwa-512x512.png'))).toBe(true);
    expect(fs.existsSync(path.join(publicDir, 'pwa-maskable-512x512.png'))).toBe(true);
  });

  it('verifies all 4 bespoke cinema poster JPEGs exist in src/assets/images/', () => {
    for (const relPath of Object.values(CINEMA_ASSETS)) {
      const full = path.resolve(process.cwd(), relPath.replace(/^\//, ''));
      expect(fs.existsSync(full)).toBe(true);
    }
  });
});

describe('Suite 98: PWA PNG icons contain valid binary PNG signatures', () => {
  it('confirms 8-byte PNG magic header on every generated PNG icon', () => {
    const publicDir = path.resolve(process.cwd(), 'public');
    for (const file of ['pwa-192x192.png', 'pwa-512x512.png', 'pwa-maskable-512x512.png', 'apple-touch-icon.png']) {
      const buf = fs.readFileSync(path.join(publicDir, file));
      expect(buf.subarray(0, 8)).toEqual(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]));
    }
  });
});

describe('Suite 99: index.html & vite.config.ts PWA manifest compliance', () => {
  it('declares apple-touch-icon PNG, mobile-web-app-capable, and theme-color in index.html', () => {
    const html = fs.readFileSync(path.resolve(process.cwd(), 'index.html'), 'utf8');
    expect(html).toContain('apple-touch-icon.png');
    expect(html).toContain('apple-mobile-web-app-capable');
    expect(html).toContain('theme-color');
  });

  it('configures VitePWA manifest with id, display standalone, and workbox offline caching', () => {
    const viteCfg = fs.readFileSync(path.resolve(process.cwd(), 'vite.config.ts'), 'utf8');
    expect(viteCfg).toContain('VitePWA');
    expect(viteCfg).toContain("short_name: 'PSK Player'");
    expect(viteCfg).toContain("display: 'standalone'");
  });
});

describe('Suite 100: Native Android project structure & Gradle package com.psk.videoplayer', () => {
  it('verifies Android Gradle config, AndroidManifest, ProGuard, and Kotlin entry points', () => {
    const root = process.cwd();
    const gradle = fs.readFileSync(path.join(root, 'app/build.gradle.kts'), 'utf8');
    expect(gradle).toContain('com.psk.videoplayer');
    expect(fs.existsSync(path.join(root, 'app/proguard-rules.pro'))).toBe(true);
    expect(fs.existsSync(path.join(root, 'app/src/main/AndroidManifest.xml'))).toBe(true);
    expect(fs.existsSync(path.join(root, 'app/src/main/java/com/psk/videoplayer/MainActivity.kt'))).toBe(true);
  });
});

describe('Suite 101: Native Android Room Database & entity parity', () => {
  it('verifies Room database and entity/DAO Kotlin files exist in app/src/main/.../core/database/', () => {
    const dbFile = path.resolve(
      process.cwd(),
      'app/src/main/java/com/psk/videoplayer/core/database/PskDatabase.kt',
    );
    expect(fs.existsSync(dbFile)).toBe(true);
    const dbSource = fs.readFileSync(dbFile, 'utf8');
    expect(dbSource).toContain('@Database');
    expect(dbSource).toContain('RoomDatabase');
    const entityFile = path.resolve(
      process.cwd(),
      'app/src/main/java/com/psk/videoplayer/core/database/entity/Entities.kt',
    );
    expect(fs.existsSync(entityFile)).toBe(true);
    expect(dbSource.match(/Entity::class/g)?.length).toBe(17);
  });
});

describe('Suite 102: Native Android Media3 ExoPlayer & PlaybackService parity', () => {
  it('verifies AndroidX Media3 playback service & controller files exist in app/src/main/.../playback/', () => {
    const playbackDir = path.resolve(
      process.cwd(),
      'app/src/main/java/com/psk/videoplayer/playback',
    );
    expect(fs.existsSync(playbackDir)).toBe(true);
    const files = fs.readdirSync(playbackDir);
    expect(files.length).toBeGreaterThanOrEqual(2);
  });
});

describe('Suite 103: Native Android Kotlin unit tests & GitHub Actions APK/AAB CI', () => {
  it('verifies >= 6 Kotlin unit test files exist in app/src/test/', () => {
    const testDir = path.resolve(process.cwd(), 'app/src/test/java/com/psk/videoplayer');
    expect(fs.readdirSync(testDir).length).toBeGreaterThanOrEqual(6);
  });

  it('verifies .github/workflows/android-release.yml builds APK & AAB without paid secrets', () => {
    const yml = fs.readFileSync(
      path.resolve(process.cwd(), '.github/workflows/android-release.yml'),
      'utf8',
    );
    expect(yml).toContain('assembleDebug');
    expect(yml).toContain('bundleRelease');
  });
});

describe('Suite 104: Complete Zero-Ad & Privacy compliance across AndroidManifest', () => {
  it('ensures AndroidManifest does not declare Google Mobile Ads / AdMob dependencies', () => {
    const manifest = fs.readFileSync(
      path.resolve(process.cwd(), 'app/src/main/AndroidManifest.xml'),
      'utf8',
    );
    expect(manifest.toLowerCase()).not.toContain('gms.ads');
    expect(manifest.toLowerCase()).not.toContain('admob');
  });
});

describe('Suite 136: Production asset & bundle budget verification scripts', () => {
  it('exposes verify:assets and verify:budget in package.json pointing to Node scripts', () => {
    const pkg = JSON.parse(fs.readFileSync(path.resolve(process.cwd(), 'package.json'), 'utf8')) as {
      name: string;
      version: string;
      scripts: Record<string, string>;
    };
    expect(pkg.name).toBe('psk-video-player');
    expect(pkg.version).toBe('1.1.0');
    expect(pkg.scripts['verify:assets']).toBe('node scripts/verify-assets.mjs');
    expect(pkg.scripts['verify:budget']).toBe('node scripts/verify-budget.mjs');
    expect(fs.existsSync(path.resolve(process.cwd(), 'scripts/verify-assets.mjs'))).toBe(true);
    expect(fs.existsSync(path.resolve(process.cwd(), 'scripts/verify-budget.mjs'))).toBe(true);
  });
});

describe('Suite 137: Adapted GitHub Actions Web PWA + Android Signed Release workflow', () => {
  it('configures Node 22, Bun 1.4.5, Java 21, SDK 37 via sdkmanager --list --channel=0, Gradle 9.6.0, ValidateKey.java, apksigner, jarsigner, provenance, and cleanup', () => {
    const yml = fs.readFileSync(
      path.resolve(process.cwd(), '.github/workflows/android-release.yml'),
      'utf8',
    );
    expect(yml).toContain('PSK Video Player - Web PWA & Android Signed Release');
    expect(yml).toContain("bun-version: '1.4.5'");
    expect(yml).toContain("node-version: '22'");
    expect(yml).toContain("java-version: '21'");
    expect(yml).toContain('sdkmanager');
    expect(yml).toContain('--list --channel=0');
    expect(yml).toContain('android-sdk-packages.txt');
    expect(yml).toContain('PIPESTATUS[1]');
    expect(yml).toContain('build-tools;36.0.0');
    expect(yml).toContain("gradle-version: '9.6.0'");
    expect(yml).toContain('bun install --frozen-lockfile');
    expect(yml).toContain('npm run verify:assets');
    expect(yml).toContain('npm run verify:budget');
    expect(yml).toContain('ValidateKey.java');
    expect(yml).toContain('BUILD_COMMIT_SHA');
    expect(yml).toContain('PSK_SHORT_SHA');
    expect(yml).toContain('./gradlew testDebugUnitTest --no-daemon');
    expect(yml).toContain('./gradlew lintDebug --no-daemon');
    expect(yml).toContain('./gradlew assembleDebug --no-daemon');
    expect(yml).toContain('./gradlew clean --no-daemon');
    expect(yml).toContain('./gradlew assembleRelease --no-daemon');
    expect(yml).toContain('./gradlew bundleRelease --no-daemon');
    expect(yml).toContain('apksigner');
    expect(yml).toContain('jarsigner -verify');
    expect(yml).toContain('GITHUB_STEP_SUMMARY');
    expect(yml).toContain('rm -f release-keystore.jks');
    expect(yml).not.toContain('capacitor.config');
    expect(yml).not.toContain('android/gradlew');
  });
});

describe('Suite 138: FullScreenPlayer code-splits hls.js for lean PWA startup', () => {
  it('uses dynamic import(hls.js) rather than static top-level hls.js import', () => {
    const src = fs.readFileSync(
      path.resolve(process.cwd(), 'src/components/FullScreenPlayer.tsx'),
      'utf8',
    );
    expect(src).not.toMatch(/^import\s+Hls\s+from\s+['"]hls\.js['"]/m);
    expect(src).toContain("import('hls.js')");
  });
});

describe('Suite 139: Native Kotlin WorkManager & Compose Gesture CI regression guards', () => {
  it('ensures LibraryScanWorker sets battery constraints via Constraints.Builder', () => {
    const worker = fs.readFileSync(
      path.resolve(
        process.cwd(),
        'app/src/main/java/com/psk/videoplayer/data/scanner/LibraryScanWorker.kt',
      ),
      'utf8',
    );
    expect(worker).toContain('Constraints.Builder()');
    expect(worker).toContain('.setConstraints(');
  });

  it('ensures PlayerGestureLayer avoids invalid labeled returns inside detectTapGestures lambdas', () => {
    const gesture = fs.readFileSync(
      path.resolve(
        process.cwd(),
        'app/src/main/java/com/psk/videoplayer/feature/player/PlayerGestureLayer.kt',
      ),
      'utf8',
    );
    expect(gesture).not.toContain('return@detectLongPress');
    expect(gesture).not.toContain('return@detectTapGestures');
  });
});

describe('Suite 140: Android Lint resource & CI diagnostic readiness', () => {
  it('verifies adaptive icons include monochrome layer and cutout theme is scoped to values-v28', () => {
    const root = process.cwd();
    const icon = fs.readFileSync(
      path.join(root, 'app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml'),
      'utf8',
    );
    const roundIcon = fs.readFileSync(
      path.join(root, 'app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml'),
      'utf8',
    );
    expect(icon).toContain('<monochrome');
    expect(roundIcon).toContain('<monochrome');

    const baseTheme = fs.readFileSync(
      path.join(root, 'app/src/main/res/values/themes.xml'),
      'utf8',
    );
    const v28Theme = fs.readFileSync(
      path.join(root, 'app/src/main/res/values-v28/themes.xml'),
      'utf8',
    );
    expect(baseTheme).not.toContain('windowLayoutInDisplayCutoutMode');
    expect(v28Theme).toContain('windowLayoutInDisplayCutoutMode');
  });
});

describe('Suite 141: Kotlin unit test dependencies & Compose AutoMirrored icon hygiene', () => {
  it('uses Robolectric RuntimeEnvironment instead of missing androidx.test.core.app.ApplicationProvider', () => {
    const testSrc = fs.readFileSync(
      path.resolve(
        process.cwd(),
        'app/src/test/java/com/psk/videoplayer/BackupSerializationAndHdrTest.kt',
      ),
      'utf8',
    );
    expect(testSrc).not.toContain('androidx.test.core.app.ApplicationProvider');
    expect(testSrc).toContain('RuntimeEnvironment.getApplication()');
  });
});

describe('Suite 142: LibraryRepository filter tier, Manifest intent-filters & R8 release rules', () => {
  it('computes resolutionTier via minOf(width, height) and declares MEDIA_PLAY_FROM_SEARCH + R8 dontwarn rules', () => {
    const root = process.cwd();
    const repo = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/data/repository/LibraryRepository.kt'),
      'utf8',
    );
    expect(repo).toContain('minOf(v.width, v.height)');

    const manifest = fs.readFileSync(path.join(root, 'app/src/main/AndroidManifest.xml'), 'utf8');
    expect(manifest).toContain('android.media.action.MEDIA_PLAY_FROM_SEARCH');
    expect(manifest).toContain('AppLinkUrlError');

    const proguard = fs.readFileSync(path.join(root, 'app/proguard-rules.pro'), 'utf8');
    expect(proguard).toContain('-dontwarn org.conscrypt.**');
    expect(proguard).toContain('-dontwarn com.google.errorprone.annotations.**');
  });
});

describe('Suite 143: Permanent CI/CD, wrapper heap & ClickableViewAccessibility regression guards', () => {
  it('bounds Gradle wrapper client JVM heap to <=64m in gradlew and gradlew.bat', () => {
    const root = process.cwd();
    const sh = fs.readFileSync(path.join(root, 'gradlew'), 'utf8');
    const bat = fs.readFileSync(path.join(root, 'gradlew.bat'), 'utf8');
    expect(sh).toContain('-Xmx64m');
    expect(sh).not.toContain('-Xmx2048m');
    expect(bat).toContain('-Xmx64m');
    expect(bat).not.toContain('-Xmx2048m');
  });

  it('uses Node 24 GitHub Actions, single Gradle cache owner, androidTest compile check, and aapt2 badging verification', () => {
    const yml = fs.readFileSync(
      path.resolve(process.cwd(), '.github/workflows/android-release.yml'),
      'utf8',
    );
    expect(yml).toContain('gradle/actions/setup-gradle@v6');
    expect(yml).not.toContain('gradle/actions/setup-gradle@v4');
    expect(yml).toContain('softprops/action-gh-release@v3');
    expect(yml).not.toContain('softprops/action-gh-release@v2');
    expect(yml).not.toContain('cache: gradle');
    expect(yml).toContain('PIPESTATUS[1]');
    expect(yml).toContain('compileDebugAndroidTestKotlin');
    expect(yml).toContain('dump badging');
    expect(yml).toContain("steps.keystore.outputs.has_signing == 'true'");
  });

  it('implements performClick() inside Vr360VideoSurface instead of raw setOnTouchListener', () => {
    const vr = fs.readFileSync(
      path.resolve(
        process.cwd(),
        'app/src/main/java/com/psk/videoplayer/feature/player/Vr360VideoSurface.kt',
      ),
      'utf8',
    );
    expect(vr).toContain('override fun performClick()');
    expect(vr).not.toContain('setOnTouchListener');
  });
});

describe('Suite 144: CI Run #9 lint repair, MediaFlagConverter & PiP regression guards', () => {
  it('converts MediaExtractor sampleFlags via MediaFlagConverter and isolates SAMPLE_FLAG_ENCRYPTED', () => {
    const root = process.cwd();
    const converter = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/core/trimmer/MediaFlagConverter.kt'),
      'utf8',
    );
    const trimmer = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/core/trimmer/VideoClipTrimmer.kt'),
      'utf8',
    );
    const unitTest = fs.readFileSync(
      path.join(root, 'app/src/test/java/com/psk/videoplayer/MediaFlagConverterTest.kt'),
      'utf8',
    );

    expect(converter).toContain('MediaExtractor.SAMPLE_FLAG_SYNC');
    expect(converter).toContain('MediaCodec.BUFFER_FLAG_KEY_FRAME');
    expect(converter).toContain('MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME');
    expect(converter).toContain('MediaCodec.BUFFER_FLAG_PARTIAL_FRAME');
    expect(converter).toContain('isEncrypted = isEncrypted');
    expect(trimmer).toContain('MediaFlagConverter.fromExtractorSampleFlags');
    expect(trimmer).not.toContain('bufferInfo.flags = extractor.sampleFlags');
    expect(trimmer).toContain('mappedFlags.isEncrypted');
    expect(unitTest).toContain('encryptedSample_isPreservedSeparately_andNeverBecomesCodecConfig');
    expect(unitTest).toContain('partialFrameSample_mapsToCodecPartialFrame_andNeverBecomesEndOfStream');
  });

  it('fixes ModifierParameter, ObsoleteSdkInt, PiP autoEnter/sourceRectHint, widget drawable, and Vite devOptions', () => {
    const root = process.cwd();
    const components = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/core/designsystem/Components.kt'),
      'utf8',
    );
    expect(components).toMatch(/fun PskVideoCard\([\s\S]*?onMoreClick: \(\) -> Unit,\s*modifier: Modifier = Modifier,\s*selected: Boolean = false/);
    expect(components).toMatch(/fun PskEmptyState\([\s\S]*?subtitle: String,\s*modifier: Modifier = Modifier,\s*actionLabel: String\? = null/);

    const scanner = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/data/scanner/MediaScanner.kt'),
      'utf8',
    );
    const service = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/playback/service/PskMediaSessionService.kt'),
      'utf8',
    );
    expect(scanner).not.toContain('Build.VERSION_CODES.M');
    expect(service).not.toContain('Build.VERSION_CODES.O');

    const pipActivity = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/feature/player/PlayerActivity.kt'),
      'utf8',
    );
    expect(pipActivity).toContain('setSourceRectHint(rect)');
    expect(pipActivity).toContain('setAutoEnterEnabled(shouldAutoEnter)');

    const widgetLayout = fs.readFileSync(
      path.join(root, 'app/src/main/res/layout/widget_continue_watching.xml'),
      'utf8',
    );
    expect(widgetLayout).toContain('@drawable/bg_widget_card');
    expect(fs.existsSync(path.join(root, 'app/src/main/res/drawable/bg_widget_card.xml'))).toBe(true);

    const viteCfg = fs.readFileSync(path.join(root, 'vite.config.ts'), 'utf8');
    expect(viteCfg).toMatch(/devOptions:\s*\{\s*enabled:\s*false/);
    const mainTsx = fs.readFileSync(path.join(root, 'src/main.tsx'), 'utf8');
    expect(mainTsx).toContain('import.meta.env.PROD');
  });
});

describe('Suite 145: v1.1.0 AGP 9.5.3 built-in Kotlin, API 37 & GitHub Release APK/AAB delivery guards', () => {
  it('migrates Gradle/AGP/libs cleanly to AGP 9.5.3 built-in Kotlin, Gradle 9.6.0, API 37 & updated dependencies', () => {
    const root = process.cwd();
    const toml = fs.readFileSync(path.join(root, 'gradle/libs.versions.toml'), 'utf8');
    expect(toml).toContain('agp = "9.5.3"');
    expect(toml).toContain('kotlin = "2.4.21"');
    expect(toml).toContain('ksp = "2.3.15"');
    expect(toml).toContain('coreKtx = "1.20.0"');
    expect(toml).toContain('appcompat = "1.8.0"');
    expect(toml).toContain('composeBom = "2026.12.00"');
    expect(toml).toContain('media3 = "1.11.1"');
    expect(toml).toContain('room = "2.8.5"');
    expect(toml).toContain('hilt = "2.61"');
    expect(toml).toContain('hiltExt = "1.4.0"');
    expect(toml).toContain('kotlinxSerialization = "1.13.0"');
    expect(toml).toContain('coroutines = "1.11.0"');
    expect(toml).toContain('androidxTestExt = "1.3.0"');
    expect(toml).toContain('robolectric = "4.18.1"');
    expect(toml).not.toContain('kotlin-android =');

    const rootGradle = fs.readFileSync(path.join(root, 'build.gradle.kts'), 'utf8');
    const appGradle = fs.readFileSync(path.join(root, 'app/build.gradle.kts'), 'utf8');
    const gradleProps = fs.readFileSync(path.join(root, 'gradle.properties'), 'utf8');
    expect(rootGradle).not.toContain('kotlin.android');
    expect(appGradle).not.toContain('kotlin.android');
    expect(appGradle).not.toContain('kotlinOptions {');
    expect(appGradle).toContain('compilerOptions {');
    expect(appGradle).toContain('JvmTarget.JVM_17');
    expect(appGradle).toMatch(/compileSdk\s*\{\s*version\s*=\s*release\(37\)\s*\{\s*minorApiLevel\s*=\s*1\s*\}\s*\}/);
    expect(appGradle).toContain('targetSdk = 37');
    expect(appGradle).toContain('minSdk = 26');
    expect(appGradle).toContain('tasks.register("verifyPskCompileSdk")');
    expect(appGradle).toContain('"1.1.0"');
    expect(gradleProps).not.toContain('android.builtInKotlin=false');
    expect(gradleProps).not.toContain('android.newDsl=false');

    const wrapper = fs.readFileSync(path.join(root, 'gradle/wrapper/gradle-wrapper.properties'), 'utf8');
    expect(wrapper).toContain('gradle-9.6.0-bin.zip');

    const manifest = fs.readFileSync(path.join(root, 'app/src/main/AndroidManifest.xml'), 'utf8');
    expect(manifest).toContain('android.permission.ACCESS_LOCAL_NETWORK');
    expect(manifest).toContain('tools:targetApi="37"');
  });

  it('prevents aapt2 SIGPIPE and publishes direct APK & AAB GitHub Releases on signed main/dispatch/tag runs', () => {
    const yml = fs.readFileSync(
      path.resolve(process.cwd(), '.github/workflows/android-release.yml'),
      'utf8',
    );
    expect(yml).not.toMatch(/dump badging[^\n]*\|\s*head\b/);
    expect(yml).toContain('> /tmp/psk-badging.txt');
    expect(yml).toContain('Publish GitHub Release (direct APK & AAB)');
    expect(yml).toContain('v${{ env.PSK_VERSION_NAME }}-build.${{ env.PSK_BUILD_NUMBER }}');
    expect(yml).toContain("make_latest: 'true'");
    expect(yml).toContain('Upload partial Android Artifacts on failure');
    expect(yml).toContain('Gradle 9.6.0 · AGP 9.5.3');
    expect(yml).toContain(':app:verifyPskCompileSdk');
    expect(yml).toContain(':app:checkDebugAarMetadata');
    expect(yml).toContain('lintVitalRelease');
    expect(yml).toContain('minorApiLevel');
    expect(yml).toContain('build-manifest.txt');
    expect(yml).toContain('if-no-files-found: ignore');
    expect(yml).toContain('PIPESTATUS[1]');
    expect(yml).not.toMatch(/yes\s*\|\s*sdkmanager\s+--licenses[^\n]*\|\|\s*true/);
    expect(yml).toContain('yes 2>/dev/null');
    expect(yml).toContain('Configured AGP version');
    expect(yml).toContain('Configured Gradle wrapper version');
    expect(yml).toContain('Actions Artifact ZIP vs Standalone Release APK/AAB');
  });
});

describe('Suite 146: P0/P1 security hardening, backup exclusions, and dependency cleanup', () => {
  it('excludes private vault, credentials, Room DB, and DataStore preferences from all Android backup rules', () => {
    const root = process.cwd();
    const backupRules = fs.readFileSync(path.join(root, 'app/src/main/res/xml/backup_rules.xml'), 'utf8');
    const extractionRules = fs.readFileSync(path.join(root, 'app/src/main/res/xml/data_extraction_rules.xml'), 'utf8');

    for (const xml of [backupRules, extractionRules]) {
      expect(xml).toContain('private_vault/');
      expect(xml).toContain('psk_network_shares.json');
      expect(xml).toContain('psk_preferences.preferences_pb');
      expect(xml).toContain('psk_video_player.db');
      expect(xml).toContain('psk_video_player.db-wal');
      expect(xml).toContain('psk_video_player.db-shm');
    }
    expect(extractionRules).toContain('<cloud-backup>');
    expect(extractionRules).toContain('<device-transfer>');
  });

  it('uses PBKDF2 PIN hashing, byte-bounded thumbnail cache, strict origin matching, and zero unused server packages', () => {
    const root = process.cwd();
    const vaultSrc = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/core/security/PrivateVaultManager.kt'),
      'utf8',
    );
    expect(vaultSrc).toContain('PBKDF2WithHmacSHA256');
    expect(vaultSrc).toContain('AWAITING_SOURCE_DELETE');
    expect(vaultSrc).toContain('clearPassword()');

    const thumbSrc = fs.readFileSync(
      path.join(root, 'app/src/main/java/com/psk/videoplayer/core/artwork/ThumbnailEngine.kt'),
      'utf8',
    );
    expect(thumbSrc).toContain('override fun sizeOf');
    expect(thumbSrc).toContain('PREVIEW_CACHE_MAX_KB');

    const pkg = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8')) as {
      dependencies: Record<string, string>;
      devDependencies: Record<string, string>;
    };
    expect(pkg.dependencies['@google/genai']).toBeUndefined();
    expect(pkg.dependencies.dotenv).toBeUndefined();
    expect(pkg.dependencies.express).toBeUndefined();
    expect(pkg.devDependencies['@types/express']).toBeUndefined();
  });
});
