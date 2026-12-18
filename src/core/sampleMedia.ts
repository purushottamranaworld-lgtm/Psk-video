import {parseSrtContent} from './subtitles';
import type {
  BookmarkItem,
  PlayerSettings,
  PlaylistItem,
  SeriesCollection,
  VideoItem,
} from '../types/media';

export const CINEMA_ASSETS = {
  calibrationHero: '/src/assets/images/cinema_calibration_hero_1797577344124.jpg',
  hdrAurora: '/src/assets/images/hdr_aurora_reel_1797577342658.jpg',
  framestepUrban: '/src/assets/images/framestep_urban_reel_1797577345157.jpg',
  seriesCover: '/src/assets/images/psk_series_cover_1797577345683.jpg',
} as const;

export const DEFAULT_SETTINGS: PlayerSettings = {
  theme: 'dark',
  onboardingCompleted: false,
  seekStepSeconds: 10,
  longPressSpeed: 2.0,
  completionThresholdPercent: 90,
  autoNextCountdownSeconds: 5,
  autoHideControlsSeconds: 4,
  shortVideoMaxSeconds: 60,
  aspectMode: 'fit',
  hdrMode: 'auto',
  decoderPreference: 'auto',
  repeatMode: 'off',
  ambientGlowEnabled: true,
  keepScreenAwake: true,
  gestureBrightnessEnabled: true,
  gestureVolumeEnabled: true,
  gestureSeekEnabled: true,
  gestureDoubleTapEnabled: true,
  gestureLongPressEnabled: true,
  brightnessSide: 'left',
  gestureSensitivity: 1.0,
  eqPreset: 'flat',
  eqBands: [0, 0, 0, 0, 0],
  channelBalance: 0,
  audioDelayMs: 0,
  volumeBoostPercent: 100,
  subtitleStyle: {
    fontSizePx: 20,
    textColor: '#FFFFFF',
    bgOpacity: 0.72,
    edgeStyle: 'dropShadow',
    verticalOffsetPx: 28,
    fontFamily: 'sans',
    isBold: false,
  },
  homeSectionOrder: ['continueWatching', 'recentlyAdded', 'favorites', 'bookmarks', 'collections'],
  hiddenHomeSections: [],
  showFrameStepButton: true,
  showLockButton: true,
  showSpeedButton: true,
  showPipButton: true,
  omdbApiKey: '',
  openSubtitlesApiKey: '',
  libreTranslateUrl: '',
  libreTranslateApiKey: '',
};

const SAMPLE_SRT_1 = `1
00:00:00,400 --> 00:00:03,800
PSK Video Player — Hardware & Software Adaptive Pipeline

2
00:00:04,000 --> 00:00:08,200
Swipe left for Brightness · Swipe right for Volume Boost · Hold for 2.0x

3
00:00:08,500 --> 00:00:13,500
Open Subtitle Studio to shift sync, customize style, or export SRT / VTT
`;

const SAMPLE_SRT_ES = `1
00:00:00,400 --> 00:00:03,800
PSK Video Player — Reproducción Adaptativa sin Anuncios

2
00:00:04,000 --> 00:00:08,200
Desliza izquierda para Brillo · Derecha para Volumen · Mantén para 2.0x
`;

const SAMPLE_SRT_HI = `1
00:00:00,400 --> 00:00:04,500
PSK वीडियो प्लेयर — बिना विज्ञापन, 100% मुफ्त और ऑफलाइन-प्रथम

2
00:00:04,800 --> 00:00:10,000
चमक और आवाज़ के लिए स्वाइप करें या सबटाइटल स्टूडियो खोलें
`;

const SAMPLE_SRT_2 = `1
00:00:00,500 --> 00:00:04,500
HDR10+ Tone-Mapping & Stereo Channel Balance Calibration

2
00:00:05,000 --> 00:00:09,500
Try A-B Loop, Frame Step, and 5-Band Audio Equalizer inside the player
`;

export function createInitialLibrary(): {
  videos: VideoItem[];
  playlists: PlaylistItem[];
  collections: SeriesCollection[];
  bookmarks: BookmarkItem[];
} {
  const now = Date.now();
  const collections: SeriesCollection[] = [
    {
      id: 'col_reference_reels',
      title: 'PSK Calibration & Cinema Reels',
      description: 'Offline reference reels for testing HDR tone-mapping, subtitles, and 5-band DSP audio.',
      coverUrl: CINEMA_ASSETS.seriesCover,
      createdAt: now - 86_400_000 * 3,
    },
  ];

  const videos: VideoItem[] = [
    {
      id: 'sample_cinema_reel',
      title: 'Alpine Twilight — Cinema & Gesture Reel',
      fileName: 'psk_cinema_calibration_1080p.webm',
      folderPath: '/Samples/Calibration',
      sourceType: 'sample',
      uri: 'psk-sample://cinema-calibration',
      mimeType: 'video/webm',
      container: 'WebM (Matroska)',
      durationMs: 14_000,
      positionMs: 4_200,
      sizeBytes: 18_420_000,
      width: 1920,
      height: 1080,
      fps: 30,
      bitrateKbps: 10_520,
      videoCodec: 'VP9 Profile 2',
      audioCodec: 'Opus Stereo 48kHz',
      isHdr: true,
      hdrFormat: 'HDR10 Tone-Map',
      colorPrimaries: 'BT.2020',
      transferCharacteristics: 'PQ (SMPTE ST 2084)',
      bitDepth: 10,
      dateAdded: now - 3600_000 * 6,
      lastPlayedAt: now - 1800_000,
      playCount: 2,
      isCompleted: false,
      isFavorite: true,
      isPrivate: false,
      seriesId: 'col_reference_reels',
      seasonNumber: 1,
      episodeNumber: 1,
      introStartMs: 1_000,
      introEndMs: 4_000,
      outroStartMs: 11_000,
      thumbnailUrl: CINEMA_ASSETS.calibrationHero,
      subtitles: [
        {
          id: 'sub_en_1',
          label: 'English (Calibration)',
          language: 'English',
          format: 'srt',
          cues: parseSrtContent(SAMPLE_SRT_1),
        },
        {
          id: 'sub_es_1',
          label: 'Spanish (Subtitles)',
          language: 'Spanish',
          format: 'srt',
          cues: parseSrtContent(SAMPLE_SRT_ES),
        },
        {
          id: 'sub_hi_1',
          label: 'Hindi (हिन्दी)',
          language: 'Hindi',
          format: 'srt',
          cues: parseSrtContent(SAMPLE_SRT_HI),
        },
      ],
      audioTracks: [
        {id: 'aud_1', label: 'Original Master (Stereo)', language: 'en', codec: 'Opus', channels: '2.0', sampleRateHz: 48000, isDefault: true},
        {id: 'aud_2', label: 'Director Commentary', language: 'en', codec: 'AAC', channels: '2.0', sampleRateHz: 48000},
      ],
    },
    {
      id: 'sample_hdr_aurora',
      title: 'Arctic Aurora — 4K HDR Spectrum & DSP',
      fileName: 'psk_hdr_spectrum_4k.webm',
      folderPath: '/Samples/HDR',
      sourceType: 'sample',
      uri: 'psk-sample://hdr-spectrum',
      mimeType: 'video/webm',
      container: 'WebM / MKV',
      durationMs: 12_000,
      positionMs: 0,
      sizeBytes: 42_900_000,
      width: 3840,
      height: 2160,
      fps: 60,
      bitrateKbps: 28_600,
      videoCodec: 'HEVC / AV1 Profile',
      audioCodec: 'AAC 5.1 Downmix',
      isHdr: true,
      hdrFormat: 'HDR10+',
      colorPrimaries: 'BT.2020',
      transferCharacteristics: 'HLG / PQ',
      bitDepth: 10,
      dateAdded: now - 3600_000 * 3,
      lastPlayedAt: null,
      playCount: 0,
      isCompleted: false,
      isFavorite: false,
      isPrivate: false,
      seriesId: 'col_reference_reels',
      seasonNumber: 1,
      episodeNumber: 2,
      introStartMs: 500,
      introEndMs: 3_000,
      outroStartMs: 9_500,
      thumbnailUrl: CINEMA_ASSETS.hdrAurora,
      subtitles: [
        {
          id: 'sub_en_2',
          label: 'English (HDR Notes)',
          language: 'English',
          format: 'srt',
          cues: parseSrtContent(SAMPLE_SRT_2),
        },
      ],
      audioTracks: [
        {id: 'aud_hdr_1', label: 'Cinema 5.1 Mix', language: 'en', codec: 'AAC', channels: '5.1', sampleRateHz: 48000, isDefault: true},
      ],
    },
    {
      id: 'sample_short_clip',
      title: 'Rain Pavilion — Frame-Step & A-B Loop',
      fileName: 'psk_framestep_short_720p.webm',
      folderPath: '/Samples/Shorts',
      sourceType: 'sample',
      uri: 'psk-sample://framestep-short',
      mimeType: 'video/webm',
      container: 'MP4 (ISO BMFF)',
      durationMs: 10_000,
      positionMs: 0,
      sizeBytes: 6_150_000,
      width: 1280,
      height: 720,
      fps: 24,
      bitrateKbps: 4_920,
      videoCodec: 'H.264 High@L4.1',
      audioCodec: 'AAC Stereo',
      isHdr: false,
      colorPrimaries: 'BT.709',
      transferCharacteristics: 'SDR (BT.709)',
      bitDepth: 8,
      dateAdded: now - 3600_000,
      lastPlayedAt: null,
      playCount: 0,
      isCompleted: false,
      isFavorite: false,
      isPrivate: false,
      thumbnailUrl: CINEMA_ASSETS.framestepUrban,
      subtitles: [
        {
          id: 'sub_en_3',
          label: 'English',
          language: 'English',
          format: 'srt',
          cues: parseSrtContent(SAMPLE_SRT_1),
        },
      ],
      audioTracks: [
        {id: 'aud_short_1', label: 'Stereo Default', language: 'en', codec: 'AAC', channels: '2.0', sampleRateHz: 44100, isDefault: true},
      ],
    },
  ];

  const playlists: PlaylistItem[] = [
    {
      id: 'pl_calibration',
      name: 'Calibration Queue',
      videoIds: ['sample_cinema_reel', 'sample_hdr_aurora', 'sample_short_clip'],
      createdAt: now - 86_400_000,
      updatedAt: now - 3600_000,
    },
  ];

  const bookmarks: BookmarkItem[] = [
    {
      id: 'bm_1',
      videoId: 'sample_cinema_reel',
      positionMs: 4_500,
      label: 'Gesture & Subtitle Check',
      description: 'Verify Unicode Hindi & English cues + swipe brightness',
      createdAt: now - 1800_000,
    },
    {
      id: 'bm_2',
      videoId: 'sample_hdr_aurora',
      positionMs: 6_000,
      label: 'HDR Tone Curve Midpoint',
      description: 'Evaluate vividCinema vs sdrToneMap highlight contrast',
      createdAt: now - 1200_000,
    },
  ];

  return {videos, playlists, collections, bookmarks};
}

export async function extractVideoThumbnail(
  videoUri: string,
): Promise<{thumbnailUrl?: string; durationMs?: number; width?: number; height?: number}> {
  if (typeof document === 'undefined') return {};
  return new Promise((resolve) => {
    const video = document.createElement('video');
    video.preload = 'metadata';
    video.muted = true;
    video.playsInline = true;
    video.src = videoUri;

    const cleanup = () => {
      video.removeAttribute('src');
      video.load();
    };

    const timeout = window.setTimeout(() => {
      cleanup();
      resolve({});
    }, 3500);

    video.onloadeddata = () => {
      const targetSec = Number.isFinite(video.duration) && video.duration > 2 ? 1.5 : 0.2;
      video.currentTime = targetSec;
    };

    video.onseeked = () => {
      window.clearTimeout(timeout);
      try {
        const canvas = document.createElement('canvas');
        canvas.width = 480;
        canvas.height = 270;
        const ctx = canvas.getContext('2d');
        if (ctx && video.videoWidth > 0) {
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
          const dataUrl = canvas.toDataURL('image/jpeg', 0.8);
          const result = {
            thumbnailUrl: dataUrl,
            durationMs: Number.isFinite(video.duration) ? Math.round(video.duration * 1000) : undefined,
            width: video.videoWidth,
            height: video.videoHeight,
          };
          cleanup();
          resolve(result);
          return;
        }
      } catch {
        // Fallback silently if codec frame extraction is unavailable
      }
      cleanup();
      resolve({
        durationMs: Number.isFinite(video.duration) ? Math.round(video.duration * 1000) : undefined,
        width: video.videoWidth || undefined,
        height: video.videoHeight || undefined,
      });
    };

    video.onerror = () => {
      window.clearTimeout(timeout);
      cleanup();
      resolve({});
    };
  });
}
