import {
  formatSrtTimestamp,
  formatVttTimestamp,
  parseTimestampToMs,
  stripExtension,
} from './formatters';
import type {SubtitleCue, SubtitleStyle, SubtitleTrack} from '../types/media';

export function stripSubtitleMarkup(text: string): string {
  return text
    .replace(/\{\\[^}]*\}/g, '')
    .replace(/<[^>]+>/g, '')
    .replace(/\\N/g, '\n')
    .replace(/\\n/g, '\n')
    .trim();
}

export function parseSrtContent(raw: string): SubtitleCue[] {
  const normalized = raw.replace(/\r\n/g, '\n').replace(/\r/g, '\n').replace(/^\uFEFF/, '');
  const blocks = normalized.split(/\n{2,}/);
  const cues: SubtitleCue[] = [];

  for (const block of blocks) {
    const lines = block.split('\n').map((l) => l.trimEnd());
    const timingLineIdx = lines.findIndex((l) => l.includes('-->'));
    if (timingLineIdx === -1) continue;

    const timingParts = lines[timingLineIdx].split('-->');
    if (timingParts.length < 2) continue;

    const startMs = parseTimestampToMs(timingParts[0].trim());
    const endToken = timingParts[1].trim().split(/\s+/)[0] ?? '';
    const endMs = parseTimestampToMs(endToken);
    if (Number.isNaN(startMs) || Number.isNaN(endMs) || endMs <= startMs) continue;

    const text = stripSubtitleMarkup(lines.slice(timingLineIdx + 1).join('\n'));
    if (!text) continue;

    cues.push({
      id: `cue_${cues.length + 1}_${startMs}`,
      index: cues.length + 1,
      startMs,
      endMs,
      text,
    });
  }

  return normalizeCues(cues);
}

export function parseVttContent(raw: string): SubtitleCue[] {
  const cleaned = raw.replace(/^\uFEFF/, '').replace(/^WEBVTT[^\n]*\n+/i, '');
  return parseSrtContent(cleaned);
}

function parseAssTimeToMs(token: string): number {
  const parts = token.trim().split(':');
  if (parts.length !== 3) return Number.NaN;
  const h = Number(parts[0]);
  const m = Number(parts[1]);
  const secParts = parts[2].split('.');
  const s = Number(secParts[0]);
  const cs = Number((secParts[1] ?? '0').padEnd(2, '0').slice(0, 2));
  if ([h, m, s, cs].some(Number.isNaN)) return Number.NaN;
  return h * 3_600_000 + m * 60_000 + s * 1000 + cs * 10;
}

export function parseAssContent(raw: string): SubtitleCue[] {
  const normalized = raw.replace(/\r\n/g, '\n').replace(/\r/g, '\n');
  const cues: SubtitleCue[] = [];
  for (const line of normalized.split('\n')) {
    if (!line.startsWith('Dialogue:')) continue;
    const payload = line.slice('Dialogue:'.length).trim();
    const cols = payload.split(',');
    if (cols.length < 10) continue;
    const startMs = parseAssTimeToMs(cols[1]);
    const endMs = parseAssTimeToMs(cols[2]);
    if (Number.isNaN(startMs) || Number.isNaN(endMs) || endMs <= startMs) continue;
    const rawText = cols.slice(9).join(',');
    const text = stripSubtitleMarkup(rawText);
    if (!text) continue;
    cues.push({
      id: `ass_${cues.length + 1}_${startMs}`,
      index: cues.length + 1,
      startMs,
      endMs,
      text,
    });
  }
  return normalizeCues(cues);
}

function parseTtmlTimeToMs(token: string): number {
  const clean = token.trim();
  if (clean.endsWith('ms')) {
    const val = Number(clean.slice(0, -2));
    return Number.isNaN(val) ? Number.NaN : Math.round(val);
  }
  if (clean.endsWith('s')) {
    const val = Number(clean.slice(0, -1));
    return Number.isNaN(val) ? Number.NaN : Math.round(val * 1000);
  }
  return parseTimestampToMs(clean);
}

export function parseTtmlContent(raw: string): SubtitleCue[] {
  const matches = raw.match(/<(?:\w+:)?p\b[^>]*>[\s\S]*?<\/(?:\w+:)?p>/gi) ?? [];
  const cues: SubtitleCue[] = [];

  for (const block of matches) {
    const beginMatch = block.match(/\bbegin\s*=\s*["']([^"']+)["']/i);
    const endMatch = block.match(/\bend\s*=\s*["']([^"']+)["']/i);
    const durMatch = block.match(/\bdur\s*=\s*["']([^"']+)["']/i);
    if (!beginMatch) continue;

    const startMs = parseTtmlTimeToMs(beginMatch[1]);
    let endMs = endMatch ? parseTtmlTimeToMs(endMatch[1]) : Number.NaN;
    if (Number.isNaN(endMs) && durMatch && !Number.isNaN(startMs)) {
      const durMs = parseTtmlTimeToMs(durMatch[1]);
      if (!Number.isNaN(durMs)) endMs = startMs + durMs;
    }
    if (Number.isNaN(startMs) || Number.isNaN(endMs) || endMs <= startMs) continue;

    const inner = block
      .replace(/^<(?:\w+:)?p\b[^>]*>/i, '')
      .replace(/<\/(?:\w+:)?p>$/i, '')
      .replace(/<br\s*\/?>/gi, '\n');
    const text = stripSubtitleMarkup(inner);
    if (!text) continue;

    cues.push({
      id: `ttml_${cues.length + 1}_${startMs}`,
      index: cues.length + 1,
      startMs,
      endMs,
      text,
    });
  }

  return normalizeCues(cues);
}

export function parseSubtitleFile(fileName: string, content: string): SubtitleTrack {
  const ext = fileName.split('.').pop()?.toLowerCase();
  const format: SubtitleTrack['format'] =
    ext === 'vtt'
      ? 'vtt'
      : ext === 'ass'
        ? 'ass'
        : ext === 'ssa'
          ? 'ssa'
          : ext === 'ttml' || ext === 'xml'
            ? 'ttml'
            : 'srt';

  const cues =
    format === 'vtt'
      ? parseVttContent(content)
      : format === 'ass' || format === 'ssa'
        ? parseAssContent(content)
        : format === 'ttml'
          ? parseTtmlContent(content)
          : parseSrtContent(content);

  return {
    id: `sub_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    label: stripExtension(fileName),
    language: inferSubtitleLanguage(fileName),
    format,
    cues,
    isExternal: true,
  };
}

export function normalizeCues(cues: SubtitleCue[]): SubtitleCue[] {
  return [...cues]
    .sort((a, b) => a.startMs - b.startMs || a.endMs - b.endMs)
    .map((cue, idx) => ({
      ...cue,
      index: idx + 1,
    }));
}

export function shiftSubtitleCues(cues: SubtitleCue[], offsetMs: number): SubtitleCue[] {
  return cues.map((cue) => ({
    ...cue,
    startMs: Math.max(0, cue.startMs + offsetMs),
    endMs: Math.max(100, cue.endMs + offsetMs),
  }));
}

export function findActiveCues(
  cues: SubtitleCue[],
  positionMs: number,
  syncOffsetMs = 0,
): SubtitleCue[] {
  const effectiveMs = positionMs - syncOffsetMs;
  return cues.filter((cue) => effectiveMs >= cue.startMs && effectiveMs <= cue.endMs);
}

export function exportCuesToSrt(cues: SubtitleCue[], syncOffsetMs = 0): string {
  return cues
    .map((cue, idx) => {
      const start = formatSrtTimestamp(Math.max(0, cue.startMs + syncOffsetMs));
      const end = formatSrtTimestamp(Math.max(100, cue.endMs + syncOffsetMs));
      return `${idx + 1}\n${start} --> ${end}\n${cue.text}`;
    })
    .join('\n\n');
}

export function exportCuesToVtt(cues: SubtitleCue[], syncOffsetMs = 0): string {
  const body = cues
    .map((cue) => {
      const start = formatVttTimestamp(Math.max(0, cue.startMs + syncOffsetMs));
      const end = formatVttTimestamp(Math.max(100, cue.endMs + syncOffsetMs));
      return `${start} --> ${end}\n${cue.text}`;
    })
    .join('\n\n');
  return `WEBVTT\n\n${body}`;
}

export function inferSubtitleLanguage(fileName: string): string {
  const parts = stripExtension(fileName).toLowerCase().split(/[._-]/);
  const last = parts[parts.length - 1] ?? '';
  const map: Record<string, string> = {
    en: 'English',
    eng: 'English',
    es: 'Spanish',
    spa: 'Spanish',
    fr: 'French',
    fre: 'French',
    de: 'German',
    ger: 'German',
    hi: 'Hindi',
    hin: 'Hindi',
    ja: 'Japanese',
    jpn: 'Japanese',
    ko: 'Korean',
    kor: 'Korean',
    ar: 'Arabic',
    zh: 'Chinese',
    pt: 'Portuguese',
    ru: 'Russian',
    bn: 'Bengali',
    ta: 'Tamil',
    te: 'Telugu',
    mr: 'Marathi',
  };
  return map[last] ?? 'Custom';
}

export function matchSidecarSubtitles(videoFileName: string, candidateFiles: string[]): string[] {
  const base = stripExtension(videoFileName).toLowerCase();
  const validExt = new Set(['srt', 'vtt', 'ass', 'ssa', 'ttml']);
  return candidateFiles.filter((file) => {
    const ext = file.split('.').pop()?.toLowerCase() ?? '';
    if (!validExt.has(ext)) return false;
    const candidateBase = stripExtension(file).toLowerCase();
    return (
      candidateBase === base ||
      candidateBase.startsWith(`${base}.`) ||
      candidateBase.startsWith(`${base}_`)
    );
  });
}

export function buildSubtitleOverlayCss(style: SubtitleStyle): Record<string, string | number> {
  const shadow =
    style.edgeStyle === 'dropShadow'
      ? '0 2px 6px rgba(0,0,0,0.95)'
      : style.edgeStyle === 'outline'
        ? '-1px -1px 0 #000, 1px -1px 0 #000, -1px 1px 0 #000, 1px 1px 0 #000'
        : 'none';

  const fontFamily =
    style.fontFamily === 'serif'
      ? 'Georgia, Cambria, serif'
      : style.fontFamily === 'mono'
        ? 'var(--font-mono), monospace'
        : 'var(--font-sans), sans-serif';

  return {
    fontSize: `${Math.min(42, Math.max(12, style.fontSizePx))}px`,
    fontFamily,
    fontWeight: style.isBold ? 700 : 500,
    color: style.textColor,
    backgroundColor: `rgba(8, 11, 18, ${Math.min(1, Math.max(0, style.bgOpacity)).toFixed(2)})`,
    textShadow: shadow,
    marginBottom: `${Math.min(160, Math.max(0, style.verticalOffsetPx))}px`,
  };
}

export function buildLibreTranslatePayload(
  cues: SubtitleCue[],
  sourceLang: string,
  targetLang: string,
  apiKey?: string,
) {
  return {
    q: cues.map((c) => c.text),
    source: sourceLang || 'auto',
    target: targetLang,
    format: 'text',
    ...(apiKey ? {api_key: apiKey} : {}),
  };
}
