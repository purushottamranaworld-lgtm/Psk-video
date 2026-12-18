import {parseSubtitleFile} from './subtitles';
import type {SubtitleTrack} from '../types/media';

export interface OnlineSubtitleLanguageOption {
  code: string;
  label: string;
}

export const ONLINE_SUBTITLE_LANGUAGES: OnlineSubtitleLanguageOption[] = [
  {code: 'en', label: 'English'},
  {code: 'hi', label: 'Hindi'},
  {code: 'es', label: 'Spanish'},
  {code: 'fr', label: 'French'},
  {code: 'de', label: 'German'},
  {code: 'ja', label: 'Japanese'},
  {code: 'ko', label: 'Korean'},
  {code: 'zh-cn', label: 'Chinese'},
  {code: 'ar', label: 'Arabic'},
  {code: 'pt-pt', label: 'Portuguese'},
  {code: 'ru', label: 'Russian'},
  {code: 'bn', label: 'Bengali'},
  {code: 'ta', label: 'Tamil'},
  {code: 'te', label: 'Telugu'},
  {code: 'mr', label: 'Marathi'},
  {code: 'it', label: 'Italian'},
  {code: 'tr', label: 'Turkish'},
  {code: 'id', label: 'Indonesian'},
];

export interface OnlineSubtitleSearchItem {
  fileId: number;
  title: string;
  language: string;
  releaseName: string;
  format: string;
  downloadCount: number;
}

const DAILY_QUOTA_KEY = 'psk_os_daily_quota_v1';
const DEFAULT_DAILY_LIMIT = 5;

function todayStamp(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

export function getRemainingSubtitleDownloads(): number {
  if (typeof window === 'undefined') return DEFAULT_DAILY_LIMIT;
  try {
    const raw = window.localStorage.getItem(DAILY_QUOTA_KEY);
    if (!raw) return DEFAULT_DAILY_LIMIT;
    const parsed = JSON.parse(raw) as {date?: string; remaining?: number};
    if (parsed.date !== todayStamp()) return DEFAULT_DAILY_LIMIT;
    return Math.max(0, Math.min(20, Number(parsed.remaining ?? DEFAULT_DAILY_LIMIT)));
  } catch {
    return DEFAULT_DAILY_LIMIT;
  }
}

export function decrementSubtitleDownloads(): number {
  const next = Math.max(0, getRemainingSubtitleDownloads() - 1);
  if (typeof window !== 'undefined') {
    try {
      window.localStorage.setItem(DAILY_QUOTA_KEY, JSON.stringify({date: todayStamp(), remaining: next}));
    } catch {
      // Ignore storage quota exceptions
    }
  }
  return next;
}

export async function searchOpenSubtitles(
  query: string,
  languageCode: string,
  apiKey: string,
): Promise<{ok: true; results: OnlineSubtitleSearchItem[]} | {ok: false; reason: 'missing_key' | 'error'; message: string}> {
  const cleanKey = apiKey.trim();
  if (!cleanKey) {
    return {
      ok: false,
      reason: 'missing_key',
      message: 'Enter your free OpenSubtitles API key (from opensubtitles.com) below or in Settings to search subtitles.',
    };
  }
  const cleanQuery = query.trim();
  if (!cleanQuery) {
    return {ok: false, reason: 'error', message: 'Enter a movie, episode, or filename to search.'};
  }

  try {
    const url = `https://api.opensubtitles.com/api/v1/subtitles?query=${encodeURIComponent(cleanQuery)}&languages=${encodeURIComponent(languageCode || 'en')}`;
    const res = await fetch(url, {
      headers: {
        'Api-Key': cleanKey,
        'User-Agent': 'PSKVideoPlayer v1.0',
        Accept: 'application/json',
      },
    });
    if (!res.ok) {
      return {
        ok: false,
        reason: 'error',
        message: `OpenSubtitles returned HTTP ${res.status}. Verify your free API key or query.`,
      };
    }
    const json = (await res.json()) as {
      data?: Array<{
        attributes?: {
          language?: string;
          release?: string;
          download_count?: number;
          feature_details?: {title?: string};
          files?: Array<{file_id?: number; file_name?: string}>;
        };
      }>;
    };
    const results: OnlineSubtitleSearchItem[] = [];
    for (const entry of json.data ?? []) {
      const attrs = entry.attributes;
      const firstFile = attrs?.files?.[0];
      if (!attrs || !firstFile?.file_id) continue;
      const fileName = firstFile.file_name || 'subtitle.srt';
      const ext = fileName.split('.').pop()?.toUpperCase() || 'SRT';
      results.push({
        fileId: firstFile.file_id,
        title: attrs.feature_details?.title || cleanQuery,
        language: attrs.language || languageCode,
        releaseName: attrs.release || fileName,
        format: ext,
        downloadCount: attrs.download_count ?? 0,
      });
    }
    return {ok: true, results};
  } catch (err) {
    return {
      ok: false,
      reason: 'error',
      message: err instanceof Error ? err.message : 'Network error searching OpenSubtitles.',
    };
  }
}

export async function downloadOpenSubtitleTrack(
  item: OnlineSubtitleSearchItem,
  apiKey: string,
): Promise<SubtitleTrack> {
  const cleanKey = apiKey.trim();
  if (!cleanKey) {
    throw new Error('OpenSubtitles API key is required.');
  }
  const authRes = await fetch('https://api.opensubtitles.com/api/v1/download', {
    method: 'POST',
    headers: {
      'Api-Key': cleanKey,
      'User-Agent': 'PSKVideoPlayer v1.0',
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({file_id: item.fileId}),
  });
  if (!authRes.ok) {
    throw new Error(`OpenSubtitles download authorization HTTP ${authRes.status}`);
  }
  const authJson = (await authRes.json()) as {link?: string};
  if (!authJson.link) {
    throw new Error('No subtitle download URL returned.');
  }
  const fileRes = await fetch(authJson.link);
  if (!fileRes.ok) {
    throw new Error(`Subtitle file fetch HTTP ${fileRes.status}`);
  }
  const text = await fileRes.text();
  const ext = item.format.toLowerCase() || 'srt';
  const parsed = parseSubtitleFile(`${item.releaseName}.${ext}`, text);
  return {
    ...parsed,
    label: item.releaseName,
    language: item.language,
  };
}
