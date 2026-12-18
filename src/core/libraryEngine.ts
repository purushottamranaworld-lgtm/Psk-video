import {formatTimecode} from './formatters';
import type {
  BookmarkItem,
  FolderSummary,
  LibraryBackupPayload,
  PlayerSettings,
  PlaylistItem,
  RepeatMode,
  SeriesCollection,
  SortDirection,
  StructuredPlaybackError,
  VideoFilter,
  VideoItem,
  VideoSortBy,
} from '../types/media';

export function fuzzyMatchesQuery(haystack: string, query: string): boolean {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  const target = haystack.toLowerCase();
  if (target.includes(q)) return true;
  // Subsequence typo tolerance for quick global search
  if (q.length < 3) return false;
  let qi = 0;
  for (let ti = 0; ti < target.length && qi < q.length; ti += 1) {
    if (target[ti] === q[qi]) qi += 1;
  }
  return qi === q.length;
}

export function filterAndSortVideos(
  videos: VideoItem[],
  options: {
    query?: string;
    filter?: VideoFilter;
    sortBy?: VideoSortBy;
    sortDirection?: SortDirection;
    excludedFolders?: string[];
    shortVideoMaxSeconds?: number;
    includePrivate?: boolean;
  },
): VideoItem[] {
  const q = (options.query ?? '').trim();
  const excluded = new Set(options.excludedFolders ?? []);
  const shortLimitMs = (options.shortVideoMaxSeconds ?? 60) * 1000;
  const dirFactor = options.sortDirection === 'asc' ? 1 : -1;

  const filtered = videos.filter((v) => {
    if (!options.includePrivate && v.isPrivate) return false;
    if (excluded.has(v.folderPath)) return false;

    if (q) {
      const hay = `${v.title} ${v.fileName} ${v.folderPath} ${v.videoCodec} ${v.audioCodec}`;
      if (!fuzzyMatchesQuery(hay, q)) return false;
    }

    switch (options.filter ?? 'all') {
      case 'unwatched':
        return v.positionMs === 0 && !v.isCompleted;
      case 'inProgress':
        return v.positionMs > 0 && !v.isCompleted;
      case 'favorites':
        return v.isFavorite;
      case 'shorts':
        return v.durationMs > 0 && v.durationMs <= shortLimitMs;
      case 'hdr':
        return v.isHdr;
      case 'all':
      default:
        return true;
    }
  });

  const sortBy = options.sortBy ?? 'dateAdded';
  return [...filtered].sort((a, b) => {
    let cmp = 0;
    switch (sortBy) {
      case 'title':
        // Natural ascending default for title unless explicitly reversed
        return (options.sortDirection === 'desc' ? -1 : 1) * a.title.localeCompare(b.title);
      case 'duration':
        cmp = a.durationMs - b.durationMs;
        break;
      case 'size':
        cmp = a.sizeBytes - b.sizeBytes;
        break;
      case 'lastPlayed':
        cmp = (a.lastPlayedAt ?? 0) - (b.lastPlayedAt ?? 0);
        break;
      case 'fps':
        cmp = a.fps - b.fps;
        break;
      case 'progress': {
        const pa = a.durationMs > 0 ? a.positionMs / a.durationMs : 0;
        const pb = b.durationMs > 0 ? b.positionMs / b.durationMs : 0;
        cmp = pa - pb;
        break;
      }
      case 'dateAdded':
      default:
        cmp = a.dateAdded - b.dateAdded;
        break;
    }
    return cmp * dirFactor;
  });
}

export function resolveNextQueueVideo(
  queue: VideoItem[],
  currentId: string,
  repeatMode: RepeatMode,
): VideoItem | null {
  if (queue.length === 0) return null;
  const idx = queue.findIndex((v) => v.id === currentId);
  if (idx === -1) return queue[0] ?? null;
  if (repeatMode === 'one') return queue[idx];
  if (repeatMode === 'shuffle') {
    if (queue.length === 1) return queue[0];
    const candidates = queue.filter((v) => v.id !== currentId);
    return candidates[Math.floor(Math.random() * candidates.length)] ?? queue[0];
  }
  if (idx + 1 < queue.length) return queue[idx + 1];
  if (repeatMode === 'all') return queue[0];
  return null;
}

export function aggregateFolders(videos: VideoItem[], excludedFolders: string[]): FolderSummary[] {
  const map = new Map<string, FolderSummary>();
  const excludedSet = new Set(excludedFolders);

  for (const v of videos) {
    if (v.isPrivate) continue;
    const path = v.folderPath || '/Local Library';
    const existing = map.get(path);
    if (existing) {
      existing.videoCount += 1;
      existing.totalSizeBytes += v.sizeBytes;
      existing.totalDurationMs += v.durationMs;
    } else {
      const name = path.split('/').filter(Boolean).pop() ?? 'Root';
      map.set(path, {
        path,
        name,
        videoCount: 1,
        totalSizeBytes: v.sizeBytes,
        totalDurationMs: v.durationMs,
        isExcluded: excludedSet.has(path),
      });
    }
  }

  return Array.from(map.values()).sort((a, b) => a.name.localeCompare(b.name));
}

export function groupSeriesEpisodes(
  videos: VideoItem[],
  seriesId: string,
): Record<number, VideoItem[]> {
  const grouped: Record<number, VideoItem[]> = {};
  for (const v of videos) {
    if (v.seriesId !== seriesId || v.isPrivate) continue;
    const season = v.seasonNumber ?? 1;
    if (!grouped[season]) grouped[season] = [];
    grouped[season].push(v);
  }
  for (const season of Object.keys(grouped)) {
    grouped[Number(season)].sort((a, b) => (a.episodeNumber ?? 0) - (b.episodeNumber ?? 0));
  }
  return grouped;
}

export function checkIntroOutroState(
  video: Pick<VideoItem, 'introStartMs' | 'introEndMs' | 'outroStartMs' | 'durationMs'>,
  positionMs: number,
): 'none' | 'inIntro' | 'inOutro' {
  const introStart = video.introStartMs ?? 0;
  const introEnd = video.introEndMs ?? 0;
  if (introEnd > introStart && positionMs >= introStart && positionMs < introEnd) {
    return 'inIntro';
  }
  const outroStart = video.outroStartMs ?? 0;
  if (outroStart > 0 && positionMs >= outroStart && positionMs < video.durationMs) {
    return 'inOutro';
  }
  return 'none';
}

export function computeCompletionReached(
  positionMs: number,
  durationMs: number,
  thresholdPercent: number,
): boolean {
  if (durationMs <= 0) return false;
  const ratio = (positionMs / durationMs) * 100;
  return ratio >= Math.min(100, Math.max(50, thresholdPercent));
}

export function exportPlaylistToM3u(playlist: PlaylistItem, videos: VideoItem[]): string {
  const videoById = new Map(videos.map((v) => [v.id, v]));
  const lines = ['#EXTM3U', `#PLAYLIST:${playlist.name}`];
  for (const id of playlist.videoIds) {
    const v = videoById.get(id);
    if (!v) continue;
    const secs = Math.max(0, Math.round(v.durationMs / 1000));
    lines.push(`#EXTINF:${secs},${v.title}`);
    lines.push(v.uri);
  }
  return lines.join('\n');
}

export interface ParsedM3uEntry {
  title: string;
  durationSec: number;
  uri: string;
}

export function parseM3uContent(raw: string): ParsedM3uEntry[] {
  const lines = raw
    .replace(/\r\n/g, '\n')
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean);

  const entries: ParsedM3uEntry[] = [];
  let pendingTitle = 'Stream Item';
  let pendingDuration = -1;

  for (const line of lines) {
    if (line.startsWith('#EXTINF:')) {
      const rest = line.slice('#EXTINF:'.length);
      const commaIdx = rest.indexOf(',');
      if (commaIdx !== -1) {
        pendingDuration = Number(rest.slice(0, commaIdx).trim()) || -1;
        pendingTitle = rest.slice(commaIdx + 1).trim() || 'Stream Item';
      }
    } else if (!line.startsWith('#')) {
      entries.push({
        title: pendingTitle,
        durationSec: pendingDuration,
        uri: line,
      });
      pendingTitle = 'Stream Item';
      pendingDuration = -1;
    }
  }
  return entries;
}

export function reorderPlaylistTrack(videoIds: string[], fromIndex: number, direction: -1 | 1): string[] {
  const targetIndex = fromIndex + direction;
  if (fromIndex < 0 || fromIndex >= videoIds.length || targetIndex < 0 || targetIndex >= videoIds.length) {
    return videoIds;
  }
  const copy = [...videoIds];
  const [item] = copy.splice(fromIndex, 1);
  copy.splice(targetIndex, 0, item);
  return copy;
}

export function duplicatePlaylistRecord(
  source: PlaylistItem,
  existingNames: string[],
): PlaylistItem {
  const taken = new Set(existingNames);
  let candidate = `${source.name} (Copy)`;
  let counter = 2;
  while (taken.has(candidate)) {
    candidate = `${source.name} (Copy ${counter})`;
    counter += 1;
  }
  const now = Date.now();
  return {
    id: `pl_${now}_${Math.random().toString(36).slice(2, 6)}`,
    name: candidate,
    videoIds: [...source.videoIds],
    createdAt: now,
    updatedAt: now,
  };
}

export function shuffleVideoIds(ids: string[]): string[] {
  const arr = [...ids];
  for (let i = arr.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

export function formatBookmarksAsText(videoTitle: string, bookmarks: BookmarkItem[]): string {
  const sorted = [...bookmarks].sort((a, b) => a.positionMs - b.positionMs);
  const header = `PSK Video Player Bookmarks — ${videoTitle}`;
  if (sorted.length === 0) return `${header}\n(No bookmarks saved)`;
  return [
    header,
    ...sorted.map((b, idx) => `${idx + 1}. [${formatTimecode(b.positionMs)}] ${b.label}`),
  ].join('\n');
}

export function buildBasicAuthHeader(username: string, password: string): string {
  const raw = `${username}:${password}`;
  const encoded =
    typeof btoa === 'function'
      ? btoa(unescape(encodeURIComponent(raw)))
      : Buffer.from(raw, 'utf8').toString('base64');
  return `Basic ${encoded}`;
}

export function validateStreamUrl(rawUrl: string): {valid: boolean; protocol: string; error?: string} {
  const trimmed = rawUrl.trim();
  if (!trimmed) return {valid: false, protocol: '', error: 'URL cannot be empty'};
  try {
    const parsed = new URL(trimmed);
    const proto = parsed.protocol.replace(':', '').toLowerCase();
    if (!['http', 'https', 'rtsp', 'blob'].includes(proto)) {
      return {valid: false, protocol: proto, error: `Unsupported protocol: ${proto}`};
    }
    return {valid: true, protocol: proto};
  } catch {
    return {valid: false, protocol: '', error: 'Enter a valid http://, https://, or rtsp:// URL'};
  }
}

export interface WebDavEntry {
  href: string;
  displayName: string;
  isCollection: boolean;
  contentLength: number;
  contentType: string;
}

export function parseWebDavPropfindXml(xmlText: string): WebDavEntry[] {
  const responses = xmlText.match(/<(?:\w+:)?response[\s\S]*?<\/(?:\w+:)?response>/gi) ?? [];
  const entries: WebDavEntry[] = [];

  for (const resp of responses) {
    const hrefMatch = resp.match(/<(?:\w+:)?href>([\s\S]*?)<\/(?:\w+:)?href>/i);
    const href = hrefMatch?.[1]?.trim() ?? '';
    if (!href) continue;

    const nameMatch = resp.match(/<(?:\w+:)?displayname>([\s\S]*?)<\/(?:\w+:)?displayname>/i);
    const lenMatch = resp.match(/<(?:\w+:)?getcontentlength>(\d+)<\/(?:\w+:)?getcontentlength>/i);
    const typeMatch = resp.match(/<(?:\w+:)?getcontenttype>([\s\S]*?)<\/(?:\w+:)?getcontenttype>/i);
    const isCollection = /<(?:\w+:)?collection\b/i.test(resp);

    const decodedHref = decodeURIComponent(href.replace(/\/$/, ''));
    const fallbackName = decodedHref.split('/').pop() || '/';

    entries.push({
      href,
      displayName: nameMatch?.[1]?.trim() || fallbackName,
      isCollection,
      contentLength: Number(lenMatch?.[1] ?? 0),
      contentType: typeMatch?.[1]?.trim() ?? (isCollection ? 'inode/directory' : 'video/mp4'),
    });
  }

  return entries;
}

export function serializeLibraryBackup(payload: Omit<LibraryBackupPayload, 'schemaVersion' | 'exportedAt' | 'app'>): string {
  const full: LibraryBackupPayload = {
    schemaVersion: 1,
    exportedAt: new Date().toISOString(),
    app: 'PSK Video Player',
    ...payload,
  };
  return JSON.stringify(full, null, 2);
}

export function parseLibraryBackup(jsonText: string): LibraryBackupPayload {
  const parsed = JSON.parse(jsonText) as Partial<LibraryBackupPayload>;
  if (parsed.app !== 'PSK Video Player' || typeof parsed.schemaVersion !== 'number') {
    throw new Error('Invalid PSK Video Player backup file.');
  }
  if (!parsed.settings || !Array.isArray(parsed.playlists) || !Array.isArray(parsed.collections)) {
    throw new Error('Backup file is missing required library sections.');
  }
  return parsed as LibraryBackupPayload;
}

export interface OmdbSummary {
  title: string;
  year: string;
  plot: string;
  posterUrl?: string;
}

export function mapOmdbResponse(data: Record<string, unknown>): OmdbSummary | null {
  if (data.Response !== 'True') return null;
  const poster = typeof data.Poster === 'string' && data.Poster !== 'N/A' ? data.Poster : undefined;
  return {
    title: String(data.Title ?? ''),
    year: String(data.Year ?? ''),
    plot: String(data.Plot ?? ''),
    posterUrl: poster,
  };
}

export function moveHomeSectionOrder(
  order: PlayerSettings['homeSectionOrder'],
  section: PlayerSettings['homeSectionOrder'][number],
  direction: -1 | 1,
): PlayerSettings['homeSectionOrder'] {
  const idx = order.indexOf(section);
  const target = idx + direction;
  if (idx === -1 || target < 0 || target >= order.length) return order;
  const next = [...order];
  [next[idx], next[target]] = [next[target], next[idx]];
  return next;
}

export function buildSeriesMap(collections: SeriesCollection[]): Map<string, SeriesCollection> {
  return new Map(collections.map((c) => [c.id, c]));
}

export function classifyPlaybackError(codeOrMessage: string): StructuredPlaybackError {
  const lower = codeOrMessage.toLowerCase();
  if (lower.includes('src_not_supported') || lower.includes('codec') || lower.includes('format')) {
    return {
      category: 'UNSUPPORTED_CODEC',
      title: 'Codec or Container Not Supported by Browser',
      message: 'This video stream uses a profile not natively decoded by this browser. Try Software Decoder mode or open in Native Android PSK Video Player (Media3).',
      recoverableAction: 'Switch Decoder / Open in Android',
    };
  }
  if (lower.includes('network') || lower.includes('fetch') || lower.includes('cors') || lower.includes('timeout')) {
    return {
      category: 'NETWORK_INTERRUPTED',
      title: 'Network Stream Interrupted',
      message: 'Connection dropped or CORS blocked direct stream access. Playback position has been preserved.',
      recoverableAction: 'Retry Stream',
    };
  }
  if (lower.includes('decode') || lower.includes('corrupt')) {
    return {
      category: 'CORRUPT_FILE',
      title: 'Corrupt or Incomplete Media Stream',
      message: 'The media container reported a frame decode failure without crashing the player.',
      recoverableAction: 'Try Fallback / Skip',
    };
  }
  if (lower.includes('permission') || lower.includes('denied')) {
    return {
      category: 'PERMISSION_DENIED',
      title: 'Storage Access Required',
      message: 'Re-select the file or folder to restore access permissions.',
      recoverableAction: 'Re-select File',
    };
  }
  return {
    category: 'UNKNOWN',
    title: 'Playback Error',
    message: codeOrMessage || 'An unexpected playback error occurred.',
    recoverableAction: 'Retry',
  };
}
