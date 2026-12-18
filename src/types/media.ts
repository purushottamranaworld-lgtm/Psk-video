export type PrimaryTab = 'home' | 'videos' | 'folders' | 'online' | 'settings';

export type HomeSectionId =
  | 'continueWatching'
  | 'recentlyAdded'
  | 'favorites'
  | 'bookmarks'
  | 'collections';

export type VideoSortBy =
  | 'dateAdded'
  | 'title'
  | 'duration'
  | 'size'
  | 'lastPlayed'
  | 'fps'
  | 'progress';

export type SortDirection = 'asc' | 'desc';

export type VideoFilter =
  | 'all'
  | 'unwatched'
  | 'inProgress'
  | 'favorites'
  | 'shorts'
  | 'hdr';

export type VideoLayoutMode = 'grid' | 'list' | 'compact';

export type AspectMode = 'fit' | 'fill' | '16:9' | '4:3' | '21:9' | 'stretch' | 'original';

export type HdrMode = 'auto' | 'sdrToneMap' | 'vividCinema' | 'filmmaker';

export type EqPreset = 'flat' | 'cinema' | 'bassBoost' | 'vocal' | 'night' | 'custom';

export type RepeatMode = 'off' | 'one' | 'all' | 'shuffle';

export type ThemeMode = 'amoled' | 'dark' | 'light';

export type DecoderPreference = 'auto' | 'hardware' | 'software';

export interface SubtitleCue {
  id: string;
  index: number;
  startMs: number;
  endMs: number;
  text: string;
}

export interface SubtitleTrack {
  id: string;
  label: string;
  language: string;
  format: 'srt' | 'vtt' | 'ass' | 'ssa' | 'ttml';
  cues: SubtitleCue[];
  isExternal?: boolean;
}

export interface SubtitleStyle {
  fontSizePx: number;
  textColor: string;
  bgOpacity: number;
  edgeStyle: 'none' | 'dropShadow' | 'outline';
  verticalOffsetPx: number;
  fontFamily: 'sans' | 'serif' | 'mono';
  isBold: boolean;
}

export interface AudioTrackInfo {
  id: string;
  label: string;
  language: string;
  codec: string;
  channels: string;
  sampleRateHz?: number;
  isDefault?: boolean;
}

export interface BookmarkItem {
  id: string;
  videoId: string;
  positionMs: number;
  label: string;
  description?: string;
  createdAt: number;
}

export interface VideoItem {
  id: string;
  title: string;
  fileName: string;
  folderPath: string;
  sourceType: 'local' | 'stream' | 'sample' | 'webdav';
  uri: string;
  mimeType: string;
  container?: string;
  durationMs: number;
  positionMs: number;
  sizeBytes: number;
  width: number;
  height: number;
  fps: number;
  bitrateKbps?: number;
  videoCodec: string;
  audioCodec: string;
  isHdr: boolean;
  hdrFormat?: string;
  colorPrimaries?: string;
  transferCharacteristics?: string;
  bitDepth?: number;
  dateAdded: number;
  lastPlayedAt: number | null;
  playCount: number;
  isCompleted: boolean;
  isFavorite: boolean;
  isPrivate: boolean;
  seriesId?: string;
  seasonNumber?: number;
  episodeNumber?: number;
  introStartMs?: number;
  introEndMs?: number;
  outroStartMs?: number;
  subtitles: SubtitleTrack[];
  audioTracks: AudioTrackInfo[];
  omdbPosterUrl?: string;
  omdbPlot?: string;
  omdbYear?: string;
  thumbnailUrl?: string;
}

export interface PlaylistItem {
  id: string;
  name: string;
  videoIds: string[];
  createdAt: number;
  updatedAt: number;
}

export interface SeriesCollection {
  id: string;
  title: string;
  description: string;
  coverUrl?: string;
  createdAt: number;
}

export interface FolderSummary {
  path: string;
  name: string;
  videoCount: number;
  totalSizeBytes: number;
  totalDurationMs: number;
  isExcluded: boolean;
}

export interface NetworkShareConfig {
  id: string;
  name: string;
  protocol: 'webdav' | 'http' | 'hls' | 'dash';
  url: string;
  username?: string;
  encryptedSecret?: string;
  createdAt: number;
}

export interface StreamHistoryItem {
  id: string;
  url: string;
  title: string;
  authHeader?: string;
  lastOpenedAt: number;
}

export interface PlayerSettings {
  theme: ThemeMode;
  onboardingCompleted: boolean;
  seekStepSeconds: number;
  longPressSpeed: number;
  completionThresholdPercent: number;
  autoNextCountdownSeconds: number;
  autoHideControlsSeconds: number;
  shortVideoMaxSeconds: number;
  aspectMode: AspectMode;
  hdrMode: HdrMode;
  decoderPreference: DecoderPreference;
  repeatMode: RepeatMode;
  ambientGlowEnabled: boolean;
  keepScreenAwake: boolean;
  gestureBrightnessEnabled: boolean;
  gestureVolumeEnabled: boolean;
  gestureSeekEnabled: boolean;
  gestureDoubleTapEnabled: boolean;
  gestureLongPressEnabled: boolean;
  brightnessSide: 'left' | 'right';
  gestureSensitivity: number;
  eqPreset: EqPreset;
  eqBands: [number, number, number, number, number];
  channelBalance: number;
  audioDelayMs: number;
  volumeBoostPercent: number;
  subtitleStyle: SubtitleStyle;
  homeSectionOrder: HomeSectionId[];
  hiddenHomeSections: HomeSectionId[];
  showFrameStepButton: boolean;
  showLockButton: boolean;
  showSpeedButton: boolean;
  showPipButton: boolean;
  omdbApiKey: string;
  openSubtitlesApiKey: string;
  libreTranslateUrl: string;
  libreTranslateApiKey: string;
}

export interface LibraryBackupPayload {
  schemaVersion: number;
  exportedAt: string;
  app: 'PSK Video Player';
  settings: PlayerSettings;
  playlists: PlaylistItem[];
  collections: SeriesCollection[];
  bookmarks: BookmarkItem[];
  excludedFolders: string[];
  streamHistory: StreamHistoryItem[];
}

export type PlaybackErrorCategory =
  | 'UNSUPPORTED_CODEC'
  | 'CORRUPT_FILE'
  | 'NETWORK_INTERRUPTED'
  | 'PERMISSION_DENIED'
  | 'SUBTITLE_PARSE_ERROR'
  | 'UNKNOWN';

export interface StructuredPlaybackError {
  category: PlaybackErrorCategory;
  title: string;
  message: string;
  recoverableAction: string;
}
