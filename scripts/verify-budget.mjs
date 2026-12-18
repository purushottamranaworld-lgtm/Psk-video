import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const rootDir = process.cwd();
const distDir = path.join(rootDir, 'dist');

if (!fs.existsSync(distDir) || !fs.statSync(distDir).isDirectory()) {
  console.error('❌ dist/ directory not found. Run `bun run build` or `npm run build` first.');
  process.exit(1);
}

const BUDGETS = {
  maxEntryJsRawBytes: 900 * 1024, // 900 KiB
  maxEntryJsGzipBytes: 280 * 1024, // 280 KiB
  maxTotalJsGzipBytes: 550 * 1024, // 550 KiB
  maxTotalCssGzipBytes: 50 * 1024, // 50 KiB
  maxTotalDistBytes: 8.5 * 1024 * 1024, // 8.5 MiB
  minJsChunks: 2, // Ensure code-splitting (main + lazy hls.js / workbox)
};

function walkFiles(dir) {
  const results = [];
  for (const entry of fs.readdirSync(dir, {withFileTypes: true})) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFiles(full));
    } else if (entry.isFile()) {
      results.push(full);
    }
  }
  return results;
}

function formatKiB(bytes) {
  return `${(bytes / 1024).toFixed(2)} KiB`;
}

const allFiles = walkFiles(distDir);
let totalDistBytes = 0;
let totalJsRawBytes = 0;
let totalJsGzipBytes = 0;
let totalCssRawBytes = 0;
let totalCssGzipBytes = 0;

const jsAssets = [];
const cssAssets = [];

for (const filePath of allFiles) {
  const rel = path.relative(distDir, filePath).replaceAll('\\', '/');
  const buf = fs.readFileSync(filePath);
  const raw = buf.length;
  totalDistBytes += raw;

  if (rel.startsWith('assets/') && rel.endsWith('.js')) {
    const gzip = zlib.gzipSync(buf, {level: 9}).length;
    totalJsRawBytes += raw;
    totalJsGzipBytes += gzip;
    jsAssets.push({rel, raw, gzip});
  } else if (rel.startsWith('assets/') && rel.endsWith('.css')) {
    const gzip = zlib.gzipSync(buf, {level: 9}).length;
    totalCssRawBytes += raw;
    totalCssGzipBytes += gzip;
    cssAssets.push({rel, raw, gzip});
  }
}

const entryChunk =
  jsAssets.find((item) => /^assets\/index-.*\.js$/.test(item.rel)) ??
  [...jsAssets].sort((a, b) => b.raw - a.raw)[0];

const violations = [];

if (!entryChunk) {
  violations.push('No entry JS chunk found in dist/assets/*.js');
} else {
  if (entryChunk.raw > BUDGETS.maxEntryJsRawBytes) {
    violations.push(
      `Entry JS ${entryChunk.rel} raw size ${formatKiB(entryChunk.raw)} exceeds ${formatKiB(BUDGETS.maxEntryJsRawBytes)}`,
    );
  }
  if (entryChunk.gzip > BUDGETS.maxEntryJsGzipBytes) {
    violations.push(
      `Entry JS ${entryChunk.rel} gzip size ${formatKiB(entryChunk.gzip)} exceeds ${formatKiB(BUDGETS.maxEntryJsGzipBytes)}`,
    );
  }
}

if (jsAssets.length < BUDGETS.minJsChunks) {
  violations.push(`Expected at least ${BUDGETS.minJsChunks} JS chunks (code-splitting), got ${jsAssets.length}`);
}

if (totalJsGzipBytes > BUDGETS.maxTotalJsGzipBytes) {
  violations.push(
    `Total JS gzip size ${formatKiB(totalJsGzipBytes)} exceeds ${formatKiB(BUDGETS.maxTotalJsGzipBytes)}`,
  );
}

if (totalCssGzipBytes > BUDGETS.maxTotalCssGzipBytes) {
  violations.push(
    `Total CSS gzip size ${formatKiB(totalCssGzipBytes)} exceeds ${formatKiB(BUDGETS.maxTotalCssGzipBytes)}`,
  );
}

if (totalDistBytes > BUDGETS.maxTotalDistBytes) {
  violations.push(
    `Total dist/ size ${formatKiB(totalDistBytes)} exceeds ${formatKiB(BUDGETS.maxTotalDistBytes)}`,
  );
}

console.log('📊 PSK Video Player Bundle Budget Report:');
for (const js of jsAssets) {
  console.log(`  JS  ${js.rel}: raw=${formatKiB(js.raw)} | gzip=${formatKiB(js.gzip)}`);
}
for (const css of cssAssets) {
  console.log(`  CSS ${css.rel}: raw=${formatKiB(css.raw)} | gzip=${formatKiB(css.gzip)}`);
}
console.log(
  `  TOTAL JS: raw=${formatKiB(totalJsRawBytes)} | gzip=${formatKiB(totalJsGzipBytes)} (limit ${formatKiB(BUDGETS.maxTotalJsGzipBytes)})`,
);
console.log(
  `  TOTAL CSS: raw=${formatKiB(totalCssRawBytes)} | gzip=${formatKiB(totalCssGzipBytes)} (limit ${formatKiB(BUDGETS.maxTotalCssGzipBytes)})`,
);
console.log(
  `  TOTAL DIST: raw=${(totalDistBytes / (1024 * 1024)).toFixed(2)} MiB (${allFiles.length} files, limit ${(BUDGETS.maxTotalDistBytes / (1024 * 1024)).toFixed(2)} MiB)`,
);

if (violations.length > 0) {
  console.error('❌ Bundle budget check failed:');
  for (const v of violations) {
    console.error(`  - ${v}`);
  }
  process.exit(1);
}

console.log('✅ PSK Video Player bundle budget verification passed.');
