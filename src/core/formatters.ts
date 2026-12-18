export function formatTimecode(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return '00:00';
  const totalSeconds = Math.floor(ms / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const mm = String(minutes).padStart(2, '0');
  const ss = String(seconds).padStart(2, '0');
  if (hours > 0) {
    return `${String(hours).padStart(2, '0')}:${mm}:${ss}`;
  }
  return `${mm}:${ss}`;
}

export function formatSrtTimestamp(ms: number): string {
  const safeMs = Math.max(0, Math.round(ms));
  const hours = Math.floor(safeMs / 3_600_000);
  const minutes = Math.floor((safeMs % 3_600_000) / 60_000);
  const seconds = Math.floor((safeMs % 60_000) / 1000);
  const millis = safeMs % 1000;
  return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')},${String(millis).padStart(3, '0')}`;
}

export function formatVttTimestamp(ms: number): string {
  return formatSrtTimestamp(ms).replace(',', '.');
}

export function parseTimestampToMs(raw: string): number {
  const cleaned = raw.trim().replace(',', '.');
  const parts = cleaned.split(':');
  if (parts.length < 2 || parts.length > 3) return Number.NaN;
  const secParts = parts[parts.length - 1].split('.');
  const secs = Number(secParts[0]);
  const millisRaw = secParts[1] ?? '0';
  const millis = Number(millisRaw.padEnd(3, '0').slice(0, 3));
  if (Number.isNaN(secs) || Number.isNaN(millis)) return Number.NaN;

  if (parts.length === 2) {
    const mins = Number(parts[0]);
    if (Number.isNaN(mins)) return Number.NaN;
    return mins * 60_000 + secs * 1000 + millis;
  }

  const hours = Number(parts[0]);
  const mins = Number(parts[1]);
  if (Number.isNaN(hours) || Number.isNaN(mins)) return Number.NaN;
  return hours * 3_600_000 + mins * 60_000 + secs * 1000 + millis;
}

export function formatFileSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let idx = 0;
  let value = bytes;
  while (value >= 1024 && idx < units.length - 1) {
    value /= 1024;
    idx += 1;
  }
  return idx === 0 ? `${Math.round(value)} B` : `${value.toFixed(1)} ${units[idx]}`;
}

export function formatResolutionLabel(width: number, height: number): string {
  if (width <= 0 || height <= 0) return 'Unknown';
  if (height >= 2160 || width >= 3840) return '4K UHD';
  if (height >= 1440 || width >= 2560) return '1440p QHD';
  if (height >= 1080 || width >= 1920) return '1080p FHD';
  if (height >= 720 || width >= 1280) return '720p HD';
  if (height >= 480) return '480p SD';
  return `${height}p`;
}

export function formatFpsLabel(fps: number): string {
  if (!Number.isFinite(fps) || fps <= 0) return 'Auto FPS';
  return Number.isInteger(fps) ? `${fps} fps` : `${fps.toFixed(2)} fps`;
}

export function formatSeasonEpisode(season?: number, episode?: number): string | null {
  if (season == null && episode == null) return null;
  const s = season != null ? `S${String(Math.max(1, season)).padStart(2, '0')}` : '';
  const e = episode != null ? `E${String(Math.max(1, episode)).padStart(2, '0')}` : '';
  return `${s}${e}` || null;
}

export function formatDurationCompact(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return '0m';
  const totalMins = Math.floor(ms / 60_000);
  const hours = Math.floor(totalMins / 60);
  const mins = totalMins % 60;
  if (hours > 0) return `${hours}h ${mins}m`;
  if (totalMins > 0) return `${totalMins}m`;
  return `${Math.max(1, Math.floor(ms / 1000))}s`;
}

export function clampNumber(value: number, min: number, max: number): number {
  if (!Number.isFinite(value)) return min;
  return Math.min(max, Math.max(min, value));
}

export function sanitizeFileName(name: string): string {
  return name.replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_').trim() || 'untitled';
}

export function stripExtension(fileName: string): string {
  const idx = fileName.lastIndexOf('.');
  return idx > 0 ? fileName.slice(0, idx) : fileName;
}

export function formatSeekDelta(deltaMs: number): string {
  const sign = deltaMs >= 0 ? '+' : '-';
  return `${sign}${formatTimecode(Math.abs(deltaMs))}`;
}
