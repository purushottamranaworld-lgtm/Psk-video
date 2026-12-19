import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL} from 'node:url';

function walkFiles(dir, predicate) {
  if (!fs.existsSync(dir)) return [];
  const results = [];
  for (const entry of fs.readdirSync(dir, {withFileTypes: true})) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFiles(full, predicate));
    } else if (entry.isFile() && (!predicate || predicate(full))) {
      results.push(full);
    }
  }
  return results;
}

/**
 * Strips Kotlin comments and string literals (regular + raw triple-quoted)
 * while preserving newlines so syntax structural checks have zero string/comment false positives.
 */
function stripKotlinLiteralsAndComments(src) {
  let out = '';
  let i = 0;
  let lineComment = false;
  let blockDepth = 0;
  let inRawString = false;
  let inString = false;
  let inChar = false;

  while (i < src.length) {
    const ch = src[i];
    const next = src[i + 1] ?? '';
    const next3 = src.slice(i, i + 3);

    if (lineComment) {
      if (ch === '\n') {
        lineComment = false;
        out += '\n';
      }
      i++;
      continue;
    }

    if (blockDepth > 0) {
      if (ch === '/' && next === '*') {
        blockDepth++;
        i += 2;
      } else if (ch === '*' && next === '/') {
        blockDepth--;
        i += 2;
      } else {
        if (ch === '\n') out += '\n';
        i++;
      }
      continue;
    }

    if (inRawString) {
      if (next3 === '"""') {
        inRawString = false;
        i += 3;
      } else {
        if (ch === '\n') out += '\n';
        i++;
      }
      continue;
    }

    if (inString) {
      if (ch === '\\') {
        i += 2;
        continue;
      }
      if (ch === '"') {
        inString = false;
      } else if (ch === '\n') {
        out += '\n';
      }
      i++;
      continue;
    }

    if (inChar) {
      if (ch === '\\') {
        i += 2;
        continue;
      }
      if (ch === '\'') {
        inChar = false;
      }
      i++;
      continue;
    }

    if (ch === '/' && next === '/') {
      lineComment = true;
      i += 2;
      continue;
    }
    if (ch === '/' && next === '*') {
      blockDepth = 1;
      i += 2;
      continue;
    }
    if (next3 === '"""') {
      inRawString = true;
      i += 3;
      continue;
    }
    if (ch === '"') {
      inString = true;
      i++;
      continue;
    }
    if (ch === '\'') {
      inChar = true;
      i++;
      continue;
    }

    out += ch;
    i++;
  }
  return out;
}

function checkBalancedDelimiters(stripped) {
  const stack = [];
  const pairs = {'{': '}', '(': ')', '[': ']'};
  const closing = {'}': '{', ')': '(', ']': '['};
  let line = 1;

  for (let i = 0; i < stripped.length; i++) {
    const ch = stripped[i];
    if (ch === '\n') {
      line++;
    } else if (pairs[ch]) {
      stack.push({ch, line});
    } else if (closing[ch]) {
      const top = stack.pop();
      if (!top || top.ch !== closing[ch]) {
        return `Unmatched '${ch}' around line ${line}`;
      }
    }
  }
  if (stack.length > 0) {
    const last = stack[stack.length - 1];
    return `Unclosed '${last.ch}' opened at line ${last.line}`;
  }
  return null;
}

export function verifyAndroidProject(rootDir = process.cwd()) {
  const failures = [];
  const rel = (p) => path.relative(rootDir, p).replaceAll('\\', '/');

  // 1. Required Android build and config files
  const requiredFiles = [
    'gradlew',
    'settings.gradle.kts',
    'build.gradle.kts',
    'gradle.properties',
    'gradle/libs.versions.toml',
    'app/build.gradle.kts',
    'app/proguard-rules.pro',
    'app/src/main/AndroidManifest.xml',
  ];
  for (const rf of requiredFiles) {
    const full = path.join(rootDir, rf);
    if (!fs.existsSync(full) || fs.statSync(full).size === 0) {
      failures.push(`Missing or empty required Android file: ${rf}`);
    }
  }

  // 2. Gradle & CI memory safety checks
  const appGradlePath = path.join(rootDir, 'app/build.gradle.kts');
  if (fs.existsSync(appGradlePath)) {
    const appGradle = fs.readFileSync(appGradlePath, 'utf8');
    if (appGradle.includes('-opt-in=androidx.media3.common.util.UnstableApi')) {
      failures.push(
        'app/build.gradle.kts must not pass -opt-in=androidx.media3.common.util.UnstableApi (use @androidx.annotation.OptIn(UnstableApi::class) instead)',
      );
    }
    if (!appGradle.includes('abortOnError = true')) {
      failures.push('app/build.gradle.kts must enable lint { abortOnError = true }');
    }
    if (appGradle.includes('libs.plugins.kotlin.android') || appGradle.includes('org.jetbrains.kotlin.android')) {
      failures.push('app/build.gradle.kts must not apply kotlin-android plugin with AGP 9 built-in Kotlin');
    }
    if (!/compileSdk\s*\{\s*version\s*=\s*release\(\s*37\s*\)\s*\{\s*minorApiLevel\s*=\s*1\s*\}\s*\}/.test(appGradle)) {
      failures.push('app/build.gradle.kts must configure compileSdk API 37.1 using release(37) { minorApiLevel = 1 }');
    }
    if (!/targetSdk\s*=\s*37\b/.test(appGradle)) {
      failures.push('app/build.gradle.kts must preserve targetSdk = 37');
    }
    if (!appGradle.includes('tasks.register("verifyPskCompileSdk")')) {
      failures.push('app/build.gradle.kts must register verifyPskCompileSdk to confirm effective android-37.1 resolution');
    }
  }

  const gradlePropsPath = path.join(rootDir, 'gradle.properties');
  if (fs.existsSync(gradlePropsPath)) {
    const gradleProps = fs.readFileSync(gradlePropsPath, 'utf8');
    const xmxMatch = gradleProps.match(/org\.gradle\.jvmargs=.*?-Xmx(\d+)([mMgG])/);
    if (xmxMatch) {
      const val = Number(xmxMatch[1]);
      const mb = xmxMatch[2].toLowerCase() === 'g' ? val * 1024 : val;
      if (mb > 3072) {
        failures.push(`gradle.properties Gradle -Xmx${xmxMatch[1]}${xmxMatch[2]} exceeds safe CI runner bound (<=3072m)`);
      }
    }
    if (!gradleProps.includes('kotlin.daemon.jvmargs=')) {
      failures.push('gradle.properties must bound kotlin.daemon.jvmargs to prevent KSP/Kotlin daemon OOM on CI runners');
    }
    if (gradleProps.includes('android.builtInKotlin=false') || gradleProps.includes('android.newDsl=false')) {
      failures.push('gradle.properties must not use legacy AGP opt-outs (android.builtInKotlin=false / android.newDsl=false)');
    }
  }

  // 2b. Gradle wrapper client JVM heap guard (prevents wasting 2 GB RAM alongside Gradle/Kotlin daemons)
  for (const wrapperRel of ['gradlew', 'gradlew.bat']) {
    const wrapperPath = path.join(rootDir, wrapperRel);
    if (fs.existsSync(wrapperPath)) {
      const wrapperSrc = fs.readFileSync(wrapperPath, 'utf8');
      const wrapXmx = wrapperSrc.match(/-Xmx(\d+)([mMgG])/);
      if (wrapXmx) {
        const val = Number(wrapXmx[1]);
        const mb = wrapXmx[2].toLowerCase() === 'g' ? val * 1024 : val;
        if (mb > 256) {
          failures.push(
            `${wrapperRel}: wrapper client JVM heap -Xmx${wrapXmx[1]}${wrapXmx[2]} exceeds safe bound (<=256m)`,
          );
        }
      }
    }
  }

  // 2c. GitHub Actions CI/CD workflow reliability guards
  const workflowPath = path.join(rootDir, '.github/workflows/android-release.yml');
  if (fs.existsSync(workflowPath)) {
    const yml = fs.readFileSync(workflowPath, 'utf8');
    if (yml.includes('gradle/actions/setup-gradle@v4')) {
      failures.push('.github/workflows/android-release.yml uses outdated setup-gradle@v4 (Node 20 deprecation; use @v6)');
    }
    if (yml.includes('softprops/action-gh-release@v2')) {
      failures.push('.github/workflows/android-release.yml uses deprecated action-gh-release@v2 (use @v3 for Node 24)');
    }
    if (yml.includes('cache: gradle') && yml.includes('gradle/actions/setup-gradle')) {
      failures.push('.github/workflows/android-release.yml duplicates cache: gradle in setup-java alongside setup-gradle');
    }
    if (/sdkmanager[\s\S]{0,160}["']tools["']/.test(yml)) {
      failures.push('.github/workflows/android-release.yml references obsolete Android SDK package "tools"');
    }
    if (!yml.includes('compileDebugAndroidTestKotlin')) {
      failures.push('.github/workflows/android-release.yml must compile androidTest sources via compileDebugAndroidTestKotlin');
    }
    if (!yml.includes(':app:verifyPskCompileSdk')) {
      failures.push('.github/workflows/android-release.yml must run :app:verifyPskCompileSdk before builds');
    }
    if (!yml.includes(':app:checkDebugAarMetadata')) {
      failures.push('.github/workflows/android-release.yml must run :app:checkDebugAarMetadata explicitly');
    }
    if (!yml.includes('lintVitalRelease')) {
      failures.push('.github/workflows/android-release.yml must run lintVitalRelease for release builds');
    }
    if (!yml.includes('aapt2') || !yml.includes('dump badging')) {
      failures.push('.github/workflows/android-release.yml must verify package ID and version via aapt2 dump badging');
    }
    if (/yes\s*\|\s*sdkmanager\s+--licenses[^\n]*\|\|\s*true/.test(yml)) {
      failures.push('.github/workflows/android-release.yml must not swallow sdkmanager --licenses exit codes with || true (use yes 2>/dev/null | "$SDKMANAGER" --licenses + PIPESTATUS[1])');
    }
    if (!yml.includes('PIPESTATUS[1]')) {
      failures.push('.github/workflows/android-release.yml must check license command exit status explicitly via PIPESTATUS[1]');
    }
    if (!yml.includes('--list --channel=0')) {
      failures.push('.github/workflows/android-release.yml must enumerate stable Android SDK packages via sdkmanager --list --channel=0');
    }
    if (!yml.includes('minorApiLevel')) {
      failures.push('.github/workflows/android-release.yml must parse minorApiLevel from app/build.gradle.kts');
    }
    if (!yml.includes('BUILD_COMMIT_SHA')) {
      failures.push('.github/workflows/android-release.yml must export BUILD_COMMIT_SHA for artifact provenance');
    }
    if (!yml.includes('PSK_SHORT_SHA')) {
      failures.push('.github/workflows/android-release.yml must include commit short SHA in uploaded artifact names for freshness');
    }
    if (/dump badging[^\n]*\|\s*head\b/.test(yml)) {
      failures.push('.github/workflows/android-release.yml must redirect aapt2 dump badging to a file instead of piping to head (prevents SIGPIPE)');
    }
  }

  // 3. ProGuard / R8 keep rules for release APK/AAB
  const proguardPath = path.join(rootDir, 'app/proguard-rules.pro');
  if (fs.existsSync(proguardPath)) {
    const proguard = fs.readFileSync(proguardPath, 'utf8');
    const requiredRules = [
      {token: '-keepclassmembers enum *', desc: 'enum values()/valueOf keep rule'},
      {token: 'ContinueWatchingWidgetProvider', desc: 'AppWidgetProvider keep rule'},
      {token: 'androidx.media3.**', desc: 'Media3 keep rule'},
      {token: 'RoomDatabase', desc: 'RoomDatabase keep rule'},
      {token: 'HiltViewModel', desc: 'HiltViewModel keep rule'},
      {token: 'HiltWorker', desc: 'HiltWorker keep rule'},
      {token: 'kotlinx.serialization', desc: 'Kotlinx Serialization keep rule'},
    ];
    for (const rule of requiredRules) {
      if (!proguard.includes(rule.token)) {
        failures.push(`app/proguard-rules.pro is missing required rule (${rule.desc}: ${rule.token})`);
      }
    }
  }

  // 4. Adaptive icon monochrome check & values/themes.xml API level check
  for (const iconName of ['ic_launcher.xml', 'ic_launcher_round.xml']) {
    const iconPath = path.join(rootDir, 'app/src/main/res/mipmap-anydpi-v26', iconName);
    if (fs.existsSync(iconPath)) {
      const content = fs.readFileSync(iconPath, 'utf8');
      if (!content.includes('<monochrome')) {
        failures.push(`${rel(iconPath)} is missing <monochrome> adaptive icon tag`);
      }
    }
  }

  const baseThemesPath = path.join(rootDir, 'app/src/main/res/values/themes.xml');
  if (fs.existsSync(baseThemesPath)) {
    const baseThemes = fs.readFileSync(baseThemesPath, 'utf8');
    if (baseThemes.includes('windowLayoutInDisplayCutoutMode')) {
      failures.push('res/values/themes.xml must not contain API 28 windowLayoutInDisplayCutoutMode (keep in values-v28/themes.xml)');
    }
  }

  // 4b. Android strings.xml StringFormatInvalid & XML escaping preflight check
  const resValuesDirs = fs.existsSync(path.join(rootDir, 'app/src/main/res'))
    ? walkFiles(path.join(rootDir, 'app/src/main/res'), (f) => path.basename(f) === 'strings.xml')
    : [];
  const validFormatSpec = /^%(%|n|([0-9]+\$)?[-#+ 0,(]*([0-9]+)?(\.[0-9]+)?[bBhHsScCdoxXeEfgGaAtT])/;
  const definedStrings = new Set();
  for (const strFile of resValuesDirs) {
    const xml = fs.readFileSync(strFile, 'utf8');
    for (const match of xml.matchAll(/<string\b([^>]*)>([\s\S]*?)<\/string>/g)) {
      const attrs = match[1];
      const text = match[2];
      const nameMatch = attrs.match(/name\s*=\s*["']([^"']+)["']/);
      const strName = nameMatch ? nameMatch[1] : 'unknown';
      if (nameMatch) definedStrings.add(strName);

      if (/(?<!\\)'/.test(text) && !text.startsWith('"')) {
        failures.push(`${rel(strFile)}: string '${strName}' contains unescaped apostrophe (')`);
      }
      if (/&(?!amp;|lt;|gt;|quot;|apos;|#\d+;)/.test(text)) {
        failures.push(`${rel(strFile)}: string '${strName}' contains unescaped ampersand (&)`);
      }

      if (/formatted\s*=\s*["']false["']/.test(attrs)) continue;
      let idx = 0;
      while (idx < text.length) {
        const pctIdx = text.indexOf('%', idx);
        if (pctIdx === -1) break;
        const slice = text.slice(pctIdx);
        const specMatch = slice.match(validFormatSpec);
        if (!specMatch) {
          failures.push(
            `${rel(strFile)}: string '${strName}' contains unescaped '%' without formatted="false" (triggers Android Lint StringFormatInvalid)`,
          );
          break;
        }
        idx = pctIdx + specMatch[0].length;
      }
    }
  }

  // 5. AndroidManifest.xml & R.* resource reference verification
  const manifestPath = path.join(rootDir, 'app/src/main/AndroidManifest.xml');
  const resDir = path.join(rootDir, 'app/src/main/res');
  const resourceNamesByFolder = new Map();
  for (const folder of ['drawable', 'layout', 'xml']) {
    const folderPath = path.join(resDir, folder);
    const names = new Set();
    if (fs.existsSync(folderPath)) {
      for (const f of fs.readdirSync(folderPath)) {
        names.add(f.replace(/\.(xml|png|webp|jpg)$/, ''));
      }
    }
    resourceNamesByFolder.set(folder, names);
  }

  if (fs.existsSync(manifestPath)) {
    const manifest = fs.readFileSync(manifestPath, 'utf8');
    for (const match of manifest.matchAll(/@(xml|layout|drawable|mipmap)\/([a-zA-Z0-9_]+)/g)) {
      const [, folder, name] = match;
      const candidates =
        folder === 'mipmap'
          ? [path.join(resDir, 'mipmap-anydpi-v26', `${name}.xml`)]
          : [path.join(resDir, folder, `${name}.xml`), path.join(resDir, folder, `${name}.png`)];
      if (!candidates.some((c) => fs.existsSync(c))) {
        failures.push(`AndroidManifest.xml references missing resource @${folder}/${name}`);
      }
    }
  }

  // 6. Kotlin source static safety checks across main, test, and androidTest
  const ktRoots = [
    {dir: path.join(rootDir, 'app/src/main/java'), sourceSet: 'main'},
    {dir: path.join(rootDir, 'app/src/test/java'), sourceSet: 'test'},
    {dir: path.join(rootDir, 'app/src/androidTest/java'), sourceSet: 'androidTest'},
  ];

  const deprecatedAutoMirroredIconNames = new Set([
    'ArrowBack',
    'ArrowForward',
    'PlaylistAdd',
    'PlaylistPlay',
    'QueueMusic',
    'VolumeUp',
    'VolumeDown',
    'VolumeOff',
    'Sort',
    'ViewList',
    'List',
    'Help',
    'KeyboardArrowLeft',
    'KeyboardArrowRight',
    'Send',
    'ExitToApp',
    'OpenInNew',
    'NavigateBefore',
    'NavigateNext',
    'Redo',
    'Undo',
    'Reply',
    'ReplyAll',
    'Forward',
    'Backspace',
    'NoteAdd',
    'LibraryBooks',
    'Subject',
    'Toc',
    'WrapText',
  ]);

  let kotlinFileCount = 0;

  for (const {dir, sourceSet} of ktRoots) {
    const ktFiles = walkFiles(dir, (f) => f.endsWith('.kt'));
    for (const ktFile of ktFiles) {
      kotlinFileCount++;
      const src = fs.readFileSync(ktFile, 'utf8');
      const stripped = stripKotlinLiteralsAndComments(src);
      const fileRel = rel(ktFile);

      // 6a. Package path consistency
      const pkgMatch = src.match(/^package\s+([a-zA-Z0-9_.]+)/m);
      if (!pkgMatch) {
        failures.push(`${fileRel}: missing package declaration`);
      } else {
        const expectedDir = path.join(dir, ...pkgMatch[1].split('.'));
        if (path.dirname(ktFile) !== expectedDir) {
          failures.push(`${fileRel}: package '${pkgMatch[1]}' does not match directory path`);
        }
      }

      // 6b. Balanced delimiters
      const balanceErr = checkBalancedDelimiters(stripped);
      if (balanceErr) {
        failures.push(`${fileRel}: ${balanceErr}`);
      }

      // 6c. Media3 @UnstableApi opt-in enforcement (Android Lint UnsafeOptInUsageError prevention)
      if (/import\s+androidx\.media3\./.test(src) && !src.includes('@androidx.annotation.OptIn(UnstableApi::class)')) {
        failures.push(
          `${fileRel}: imports androidx.media3.* without @androidx.annotation.OptIn(UnstableApi::class)`,
        );
      }

      // 6d. Locale safety (Android Lint DefaultLocale prevention)
      for (const fmtMatch of src.matchAll(/String\.format\(\s*([^,)]+)/g)) {
        const firstArg = fmtMatch[1].trim();
        if (!firstArg.startsWith('Locale.')) {
          failures.push(`${fileRel}: unqualified String.format(...) without Locale (found arg '${firstArg}')`);
        }
      }
      if (/\.(?:lowercase|uppercase)\(\)/.test(src)) {
        failures.push(`${fileRel}: locale-sensitive parameterless .lowercase()/.uppercase() without Locale`);
      }

      // 6e. Deprecated Compose AutoMirrored icons check
      for (const iconMatch of stripped.matchAll(/Icons\.(?:Rounded|Filled|Outlined|TwoTone|Sharp)\.([A-Za-z0-9_]+)/g)) {
        if (deprecatedAutoMirroredIconNames.has(iconMatch[1])) {
          failures.push(`${fileRel}: uses deprecated '${iconMatch[0]}' instead of Icons.AutoMirrored equivalent`);
        }
      }

      // 6f. Forbidden Robolectric / Compose test imports
      if (sourceSet === 'test' && src.includes('ApplicationProvider')) {
        failures.push(`${fileRel}: uses ApplicationProvider without test-core dep (use RuntimeEnvironment.getApplication())`);
      }

      // 6g. Non-local labeled returns inside Compose gesture handlers
      for (const fnMatch of src.matchAll(/detect(?:Tap|Drag|HorizontalDrag|Transform)Gestures\s*\(/g)) {
        const snippet = src.slice(fnMatch.index, fnMatch.index + 800);
        if (/return@detect(?:Tap|Drag|HorizontalDrag|Transform)Gestures/.test(snippet)) {
          failures.push(`${fileRel}: contains prohibited labeled return inside ${fnMatch[0]} handler`);
        }
      }

      // 6h. Verify R.string / R.drawable / R.layout / R.xml existence (excluding android.R.*)
      for (const rMatch of stripped.matchAll(/(?<![a-zA-Z0-9_.])R\.(string|drawable|layout|xml)\.([a-zA-Z0-9_]+)/g)) {
        const [, kind, name] = rMatch;
        const exists =
          kind === 'string'
            ? definedStrings.has(name)
            : resourceNamesByFolder.get(kind)?.has(name) ?? false;
        if (!exists) {
          failures.push(`${fileRel}: references missing R.${kind}.${name}`);
        }
      }

      // 6i. Android Lint NewApi, PendingIntent, Receiver, and Compose State safety checks
      if (sourceSet === 'main') {
        if (/\b(?:IS_PENDING|RELATIVE_PATH|VOLUME_EXTERNAL_PRIMARY)\b/.test(stripped) && !stripped.includes('Build.VERSION_CODES.Q')) {
          failures.push(`${fileRel}: uses API 29 MediaStore constants without Build.VERSION_CODES.Q guard`);
        }
        if (/\bsetFrameRate\s*\(/.test(stripped) && !stripped.includes('Build.VERSION_CODES.R')) {
          failures.push(`${fileRel}: calls Surface.setFrameRate without Build.VERSION_CODES.R guard`);
        }
        if (/\bsetAutoEnterEnabled\s*\(/.test(stripped) && !stripped.includes('Build.VERSION_CODES.S')) {
          failures.push(`${fileRel}: calls setAutoEnterEnabled without Build.VERSION_CODES.S guard`);
        }
        if (/\bregisterReceiver\s*\(/.test(stripped) && !/(?:ContextCompat\.registerReceiver|RECEIVER_NOT_EXPORTED|RECEIVER_EXPORTED)/.test(stripped)) {
          failures.push(`${fileRel}: calls registerReceiver without RECEIVER_NOT_EXPORTED / ContextCompat.registerReceiver`);
        }
        const srcLines = stripped.split('\n');
        srcLines.forEach((line, idx) => {
          if (/PendingIntent\.get(?:Activity|Broadcast|Service|ForegroundService)\b/.test(line)) {
            const windowSlice = srcLines.slice(idx, Math.min(srcLines.length, idx + 8)).join(' ');
            if (!/FLAG_IMMUTABLE|FLAG_MUTABLE/.test(windowSlice)) {
              failures.push(`${fileRel}:${idx + 1}: PendingIntent without FLAG_IMMUTABLE or FLAG_MUTABLE`);
            }
          }
          if (/mutableStateOf\(\s*\d+(?:\.\d+)?[fL]?\s*\)/.test(line)) {
            failures.push(`${fileRel}:${idx + 1}: uses mutableStateOf on primitive literal (use mutableIntStateOf/mutableFloatStateOf/mutableLongStateOf)`);
          }
        });
        if (stripped.includes('setOnTouchListener') && !stripped.includes('performClick')) {
          failures.push(`${fileRel}: calls setOnTouchListener without performClick() (triggers Android Lint ClickableViewAccessibility)`);
        }
        if (/bufferInfo\.flags\s*=\s*extractor\.sampleFlags/.test(stripped) || /bufferInfo\.flags\s*=\s*[^;\n]*SAMPLE_FLAG_/.test(stripped)) {
          failures.push(`${fileRel}: assigns MediaExtractor sample flags directly to MediaCodec.BufferInfo.flags (use MediaFlagConverter)`);
        }
        if (/Build\.VERSION\.SDK_INT\s*>=\s*Build\.VERSION_CODES\.(?:M|N|N_MR1|O)\b/.test(stripped)) {
          failures.push(`${fileRel}: contains obsolete Build.VERSION_CODES <= O guard (minSdk is 26)`);
        }
        const usesMedia3CodecInfo =
          stripped.includes('androidx.media3.exoplayer.mediacodec.MediaCodecInfo') ||
          stripped.includes('MediaCodecUtil.getDecoderInfos');
        if (usesMedia3CodecInfo && /\bselectDecoderInfosForMime\s*\(/.test(stripped)) {
          failures.push(`${fileRel}: passes Media3 MediaCodecInfo to android.media.MediaCodecInfo helper selectDecoderInfosForMime() (use DecoderSelector.select)`);
        }
      }
    }
  }

  if (kotlinFileCount === 0) {
    failures.push('No Kotlin source files found under app/src/');
  }

  return {ok: failures.length === 0, failures, kotlinFileCount};
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  const result = verifyAndroidProject(process.cwd());
  if (!result.ok) {
    console.error('❌ PSK Video Player Android static preflight verification failed:');
    for (const item of result.failures) {
      console.error(`  - ${item}`);
    }
    process.exit(1);
  }
  console.log(
    `✅ PSK Video Player Android static preflight passed: ${result.kotlinFileCount} Kotlin files, manifest, resources, Opt-Ins, Locale rules, and ProGuard rules verified.`,
  );
}
