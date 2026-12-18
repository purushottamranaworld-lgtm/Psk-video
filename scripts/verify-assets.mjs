import fs from 'node:fs';
import path from 'node:path';

const rootDir = process.cwd();
const distDir = path.join(rootDir, 'dist');

const PNG_MAGIC = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
const failures = [];

function assert(condition, message) {
  if (!condition) {
    failures.push(message);
  }
}

function assertFileExists(relPath) {
  const fullPath = path.join(distDir, relPath.replace(/^\//, ''));
  if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
    failures.push(`Missing file in dist/: ${relPath}`);
    return null;
  }
  const size = fs.statSync(fullPath).size;
  if (size <= 0) {
    failures.push(`Empty file in dist/: ${relPath}`);
    return null;
  }
  return fullPath;
}

if (!fs.existsSync(distDir) || !fs.statSync(distDir).isDirectory()) {
  console.error('❌ dist/ directory not found. Run `bun run build` or `npm run build` first.');
  process.exit(1);
}

// 1. Verify dist/index.html and all local script/link asset references
const indexPath = assertFileExists('index.html');
if (indexPath) {
  const html = fs.readFileSync(indexPath, 'utf8');
  assert(html.includes('<title>PSK Video Player</title>'), 'dist/index.html missing expected <title>PSK Video Player</title>');

  const localRefs = new Set();
  for (const match of html.matchAll(/(?:src|href)=["'](\/[^"']+)["']/g)) {
    const ref = match[1].split('?')[0].split('#')[0];
    if (ref && ref !== '/') {
      localRefs.add(ref);
    }
  }

  assert(localRefs.size >= 3, `Expected >= 3 local asset references in dist/index.html, found ${localRefs.size}`);
  for (const ref of localRefs) {
    assertFileExists(ref);
  }
}

// 2. Verify PWA Web Manifest & declared icons
const manifestPath = assertFileExists('manifest.webmanifest');
if (manifestPath) {
  try {
    const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
    assert(manifest.name === 'PSK Video Player', `Unexpected manifest.name: ${manifest.name}`);
    assert(manifest.short_name === 'PSK Player', `Unexpected manifest.short_name: ${manifest.short_name}`);
    assert(manifest.display === 'standalone', `Unexpected manifest.display: ${manifest.display}`);
    assert(Array.isArray(manifest.icons) && manifest.icons.length >= 3, 'manifest.webmanifest must declare at least 3 icons');

    for (const icon of manifest.icons ?? []) {
      if (typeof icon?.src === 'string') {
        assertFileExists(icon.src);
      }
    }
  } catch (err) {
    failures.push(`Invalid JSON in dist/manifest.webmanifest: ${err instanceof Error ? err.message : String(err)}`);
  }
}

// 3. Verify Workbox Service Worker files
assertFileExists('sw.js');
const workboxFiles = fs.readdirSync(distDir).filter((name) => /^workbox-.*\.js$/.test(name));
assert(workboxFiles.length >= 1, 'Missing dist/workbox-*.js service worker runtime');

// 4. Verify SVG & PNG PWA icon binaries
const svgPath = assertFileExists('icon.svg');
if (svgPath) {
  const svgContent = fs.readFileSync(svgPath, 'utf8');
  assert(svgContent.includes('<svg'), 'dist/icon.svg does not contain <svg markup');
}

for (const pngRel of ['apple-touch-icon.png', 'pwa-192x192.png', 'pwa-512x512.png', 'pwa-maskable-512x512.png']) {
  const pngPath = assertFileExists(pngRel);
  if (pngPath) {
    const header = fs.readFileSync(pngPath).subarray(0, 8);
    assert(header.equals(PNG_MAGIC), `Invalid PNG signature in dist/${pngRel}`);
  }
}

// 5. Verify bespoke cinema poster JPEGs copied to dist/src/assets/images/
const requiredPosterJpgs = [
  'src/assets/images/cinema_calibration_hero_1797577344124.jpg',
  'src/assets/images/framestep_urban_reel_1797577345157.jpg',
  'src/assets/images/hdr_aurora_reel_1797577342658.jpg',
  'src/assets/images/psk_series_cover_1797577345683.jpg',
];

for (const jpgRel of requiredPosterJpgs) {
  const jpgPath = assertFileExists(jpgRel);
  if (jpgPath) {
    const header = fs.readFileSync(jpgPath).subarray(0, 3);
    assert(header[0] === 0xff && header[1] === 0xd8 && header[2] === 0xff, `Invalid JPEG header in dist/${jpgRel}`);
  }
}

// 6. Verify dist/assets contains compiled JS & CSS
const assetsDir = path.join(distDir, 'assets');
assert(fs.existsSync(assetsDir) && fs.statSync(assetsDir).isDirectory(), 'Missing dist/assets directory');
if (fs.existsSync(assetsDir)) {
  const assetEntries = fs.readdirSync(assetsDir);
  assert(assetEntries.some((f) => f.endsWith('.js')), 'No compiled .js bundles found in dist/assets');
  assert(assetEntries.some((f) => f.endsWith('.css')), 'No compiled .css bundle found in dist/assets');
}

if (failures.length > 0) {
  console.error('❌ PSK Video Player asset verification failed:');
  for (const item of failures) {
    console.error(`  - ${item}`);
  }
  process.exit(1);
}

console.log('✅ PSK Video Player asset verification passed: HTML, manifest, SW, 5 PWA icons, and 4 cinema posters verified.');
