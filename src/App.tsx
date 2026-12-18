/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, {useEffect, useMemo, useRef, useState} from 'react';
import {
  Bookmark,
  Film,
  Folder,
  Globe,
  Home,
  ListVideo,
  Plus,
  Search,
  Settings,
  Tv,
  X,
} from 'lucide-react';
import {FloatingPlayerWindow} from './components/FloatingPlayerWindow';
import {FullScreenPlayer} from './components/FullScreenPlayer';
import {
  FoldersView,
  HomeView,
  OnlineView,
  SettingsView,
  VideosView,
} from './components/LibraryViews';
import {MiniPlayerBar} from './components/MiniPlayerBar';
import {OnboardingModal} from './components/OnboardingModal';
import {OfflineIndicator} from './components/PWABanners';
import {VideoDetailsModal} from './components/VideoDetailsModal';
import {formatTimecode, stripExtension} from './core/formatters';
import {
  aggregateFolders,
  computeCompletionReached,
  duplicatePlaylistRecord,
  fuzzyMatchesQuery,
  parseLibraryBackup,
  parseM3uContent,
  reorderPlaylistTrack,
  resolveNextQueueVideo,
  serializeLibraryBackup,
} from './core/libraryEngine';
import {
  createInitialLibrary,
  DEFAULT_SETTINGS,
  extractVideoThumbnail,
} from './core/sampleMedia';
import {matchSidecarSubtitles, parseSubtitleFile} from './core/subtitles';
import type {
  BookmarkItem,
  NetworkShareConfig,
  PlayerSettings,
  PlaylistItem,
  PrimaryTab,
  SeriesCollection,
  StreamHistoryItem,
  SubtitleTrack,
  VideoItem,
} from './types/media';

const STORAGE_KEY = 'psk_video_player_state_v2';

interface PersistedState {
  settings: PlayerSettings;
  videos: VideoItem[];
  playlists: PlaylistItem[];
  collections: SeriesCollection[];
  bookmarks: BookmarkItem[];
  excludedFolders: string[];
  shares: NetworkShareConfig[];
  streamHistory: StreamHistoryItem[];
  recentSearches: string[];
  vaultPinHash: string | null;
}

function loadInitialState(): PersistedState {
  const seed = createInitialLibrary();
  const fallback: PersistedState = {
    settings: DEFAULT_SETTINGS,
    videos: seed.videos,
    playlists: seed.playlists,
    collections: seed.collections,
    bookmarks: seed.bookmarks,
    excludedFolders: [],
    shares: [],
    streamHistory: [],
    recentSearches: [],
    vaultPinHash: null,
  };

  if (typeof window === 'undefined' || !window.localStorage) return fallback;

  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return fallback;
    const parsed = JSON.parse(raw) as Partial<PersistedState>;
    const persistedVideos = Array.isArray(parsed.videos)
      ? parsed.videos
          .filter((v) => !v.uri.startsWith('blob:'))
          .map((v) => ({...v, isFavorite: Boolean(v.isFavorite)}))
      : [];
    return {
      settings: {...DEFAULT_SETTINGS, ...(parsed.settings ?? {})},
      videos: persistedVideos.length > 0 ? persistedVideos : fallback.videos,
      playlists: Array.isArray(parsed.playlists) ? parsed.playlists : fallback.playlists,
      collections: Array.isArray(parsed.collections) ? parsed.collections : fallback.collections,
      bookmarks: Array.isArray(parsed.bookmarks) ? parsed.bookmarks : fallback.bookmarks,
      excludedFolders: Array.isArray(parsed.excludedFolders) ? parsed.excludedFolders : [],
      shares: Array.isArray(parsed.shares) ? parsed.shares : [],
      streamHistory: Array.isArray(parsed.streamHistory) ? parsed.streamHistory : [],
      recentSearches: Array.isArray(parsed.recentSearches) ? parsed.recentSearches : [],
      vaultPinHash: typeof parsed.vaultPinHash === 'string' ? parsed.vaultPinHash : null,
    };
  } catch {
    return fallback;
  }
}

export default function App() {
  const initial = loadInitialState();

  const [activeTab, setActiveTab] = useState<PrimaryTab>('home');
  const [settings, setSettings] = useState<PlayerSettings>(initial.settings);
  const [videos, setVideos] = useState<VideoItem[]>(initial.videos);
  const [playlists, setPlaylists] = useState<PlaylistItem[]>(initial.playlists);
  const [collections, setCollections] = useState<SeriesCollection[]>(initial.collections);
  const [bookmarks, setBookmarks] = useState<BookmarkItem[]>(initial.bookmarks);
  const [excludedFolders, setExcludedFolders] = useState<string[]>(initial.excludedFolders);
  const [shares, setShares] = useState<NetworkShareConfig[]>(initial.shares);
  const [streamHistory, setStreamHistory] = useState<StreamHistoryItem[]>(initial.streamHistory);
  const [recentSearches, setRecentSearches] = useState<string[]>(initial.recentSearches);
  const [vaultPinHash, setVaultPinHash] = useState<string | null>(initial.vaultPinHash);

  // Navigation deep-links (from Global Search -> Folder / Playlist / Series)
  const [requestedVideosSubTab, setRequestedVideosSubTab] = useState<
    'all' | 'favorites' | 'playlists' | 'series' | 'history' | null
  >(null);
  const [requestedPlaylistId, setRequestedPlaylistId] = useState<string | null>(null);
  const [requestedFolderPath, setRequestedFolderPath] = useState<string | null>(null);

  // Active playback state
  const [playingVideoId, setPlayingVideoId] = useState<string | null>(null);
  const [playQueueIds, setPlayQueueIds] = useState<string[]>([]);
  const [playerSurfaceMode, setPlayerSurfaceMode] = useState<'full' | 'mini' | 'floating'>('full');
  const [miniIsPlaying, setMiniIsPlaying] = useState(true);

  // Modals & Command Palette (stored by ID so derived state is never stale)
  const [searchOpen, setSearchOpen] = useState(false);
  const [globalQuery, setGlobalQuery] = useState('');
  const [detailsModalVideoId, setDetailsModalVideoId] = useState<string | null>(null);
  const [playlistModalVideoId, setPlaylistModalVideoId] = useState<string | null>(null);
  const [quickPlaylistName, setQuickPlaylistName] = useState('');
  const [seriesModalVideoId, setSeriesModalVideoId] = useState<string | null>(null);
  const [seriesTargetId, setSeriesTargetId] = useState<string>('');
  const [seasonInput, setSeasonInput] = useState<number>(1);
  const [episodeInput, setEpisodeInput] = useState<number>(1);
  const [renameModalVideoId, setRenameModalVideoId] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const [appNotice, setAppNotice] = useState<string | null>(null);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const folderInputRef = useRef<HTMLInputElement | null>(null);

  const detailsModalVideo = videos.find((v) => v.id === detailsModalVideoId) ?? null;
  const playlistModalVideo = videos.find((v) => v.id === playlistModalVideoId) ?? null;
  const seriesModalVideo = videos.find((v) => v.id === seriesModalVideoId) ?? null;
  const renameModalVideo = videos.find((v) => v.id === renameModalVideoId) ?? null;

  function showNotice(msg: string) {
    setAppNotice(msg);
    window.setTimeout(() => {
      setAppNotice((curr) => (curr === msg ? null : curr));
    }, 3000);
  }

  // Sync AMOLED / Dark / Light class on <html>
  useEffect(() => {
    if (typeof document === 'undefined') return;
    const root = document.documentElement;
    root.classList.remove('dark', 'amoled');
    if (settings.theme === 'amoled') {
      root.classList.add('dark', 'amoled');
    } else if (settings.theme === 'dark') {
      root.classList.add('dark');
    }
  }, [settings.theme]);

  // Global Cmd+K / Ctrl+K shortcut for Global Search
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setSearchOpen((open) => !open);
      } else if (e.key === 'Escape' && searchOpen) {
        setSearchOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [searchOpen]);

  // Persist library state
  useEffect(() => {
    if (typeof window === 'undefined' || !window.localStorage) return;
    const payload: PersistedState = {
      settings,
      videos,
      playlists,
      collections,
      bookmarks,
      excludedFolders,
      shares,
      streamHistory,
      recentSearches,
      vaultPinHash,
    };
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Ignore storage quota errors
    }
  }, [
    settings,
    videos,
    playlists,
    collections,
    bookmarks,
    excludedFolders,
    shares,
    streamHistory,
    recentSearches,
    vaultPinHash,
  ]);

  const activeVideo = videos.find((v) => v.id === playingVideoId) ?? null;
  const activeQueue = playQueueIds
    .map((id) => videos.find((v) => v.id === id))
    .filter((v): v is VideoItem => Boolean(v));

  // Keep sample reel playback alive when minimized to MiniPlayerBar or FloatingPlayerWindow
  useEffect(() => {
    if (
      !activeVideo ||
      !miniIsPlaying ||
      (playerSurfaceMode !== 'mini' && playerSurfaceMode !== 'floating')
    ) {
      return;
    }
    const isSample = activeVideo.sourceType === 'sample' || activeVideo.uri.startsWith('psk-sample://');
    if (!isSample) return;

    const timer = window.setInterval(() => {
      setVideos((prev) => {
        const current = prev.find((v) => v.id === activeVideo.id);
        if (!current) return prev;
        const dur = current.durationMs || 14_000;
        const nextPos = current.positionMs + 250;
        if (nextPos >= dur) {
          if (settings.repeatMode === 'one') {
            return prev.map((v) => (v.id === current.id ? {...v, positionMs: 0} : v));
          }
          setMiniIsPlaying(false);
          return prev.map((v) =>
            v.id === current.id ? {...v, positionMs: dur, isCompleted: true} : v,
          );
        }
        return prev.map((v) => (v.id === current.id ? {...v, positionMs: nextPos} : v));
      });
    }, 250);

    return () => window.clearInterval(timer);
  }, [activeVideo, miniIsPlaying, playerSurfaceMode, settings.repeatMode]);

  const folderSummaries = useMemo(
    () => aggregateFolders(videos, excludedFolders),
    [videos, excludedFolders],
  );

  // Global search results across videos, folders, playlists, series, bookmarks
  const searchResults = useMemo(() => {
    const q = globalQuery.trim();
    if (!q) {
      return {
        videos: [] as VideoItem[],
        folders: [] as typeof folderSummaries,
        playlists: [] as PlaylistItem[],
        collections: [] as SeriesCollection[],
        bookmarks: [] as BookmarkItem[],
      };
    }
    return {
      videos: videos
        .filter((v) => !v.isPrivate && fuzzyMatchesQuery(`${v.title} ${v.fileName} ${v.videoCodec}`, q))
        .slice(0, 6),
      folders: folderSummaries
        .filter((f) => !f.isExcluded && fuzzyMatchesQuery(`${f.name} ${f.path}`, q))
        .slice(0, 4),
      playlists: playlists.filter((p) => fuzzyMatchesQuery(p.name, q)).slice(0, 4),
      collections: collections.filter((c) => fuzzyMatchesQuery(c.title, q)).slice(0, 4),
      bookmarks: bookmarks.filter((b) => fuzzyMatchesQuery(b.label, q)).slice(0, 4),
    };
  }, [globalQuery, videos, folderSummaries, playlists, collections, bookmarks]);

  function updateSettings(patch: Partial<PlayerSettings>) {
    setSettings((prev) => ({...prev, ...patch}));
  }

  function recordSearchTerm(term: string) {
    const clean = term.trim();
    if (!clean) return;
    setRecentSearches((prev) => [clean, ...prev.filter((x) => x !== clean)].slice(0, 6));
  }

  async function ingestLocalFiles(fileList: FileList | File[]) {
    const files = Array.from(fileList);
    if (files.length === 0) return;

    const videoExts = new Set(['mp4', 'mkv', 'webm', 'mov', 'avi', 'm4v', 'flv', '3gp', 'ts', 'ogv']);
    const subFiles = files.filter((f) => /\.(srt|vtt|ass|ssa|ttml|xml)$/i.test(f.name));
    const subNameList = subFiles.map((f) => f.name);

    const newVideos: VideoItem[] = [];
    for (const file of files) {
      const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
      if (!file.type.startsWith('video/') && !videoExts.has(ext)) continue;

      const relPath = (file as File & {webkitRelativePath?: string}).webkitRelativePath || '';
      const folderParts = relPath.split('/').filter(Boolean);
      const folderPath =
        folderParts.length > 1 ? `/${folderParts.slice(0, -1).join('/')}` : '/Local Device';

      const matchedNames = matchSidecarSubtitles(file.name, subNameList);
      const matchedTracks: SubtitleTrack[] = [];
      for (const mName of matchedNames) {
        const subFile = subFiles.find((s) => s.name === mName);
        if (subFile) {
          const text = await subFile.text();
          matchedTracks.push(parseSubtitleFile(subFile.name, text));
        }
      }

      const objectUrl = URL.createObjectURL(file);
      const vidId = `local_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
      newVideos.push({
        id: vidId,
        title: stripExtension(file.name),
        fileName: file.name,
        folderPath,
        sourceType: 'local',
        uri: objectUrl,
        mimeType: file.type || 'video/mp4',
        container: ext.toUpperCase() || 'Video Container',
        durationMs: 0,
        positionMs: 0,
        sizeBytes: file.size,
        width: 1920,
        height: 1080,
        fps: 30,
        videoCodec: ext.toUpperCase() || 'VIDEO',
        audioCodec: 'Stereo',
        isHdr: false,
        dateAdded: Date.now(),
        lastPlayedAt: null,
        playCount: 0,
        isCompleted: false,
        isFavorite: false,
        isPrivate: false,
        subtitles: matchedTracks,
        audioTracks: [{id: 'aud_default', label: 'Default Audio', language: 'und', codec: 'Auto', channels: '2.0'}],
      });

      // Extract real thumbnail & intrinsic dimensions asynchronously
      void extractVideoThumbnail(objectUrl).then((meta) => {
        if (!meta.thumbnailUrl && !meta.durationMs && !meta.width) return;
        setVideos((prev) =>
          prev.map((item) =>
            item.id === vidId
              ? {
                  ...item,
                  thumbnailUrl: meta.thumbnailUrl ?? item.thumbnailUrl,
                  durationMs: meta.durationMs ?? item.durationMs,
                  width: meta.width ?? item.width,
                  height: meta.height ?? item.height,
                }
              : item,
          ),
        );
      });
    }

    if (newVideos.length > 0) {
      setVideos((prev) => [...newVideos, ...prev]);
      if (!settings.onboardingCompleted) {
        updateSettings({onboardingCompleted: true});
      }
      showNotice(`Added ${newVideos.length} video(s) to library`);
      handlePlayVideo(newVideos[0], newVideos);
    } else {
      showNotice('No supported video files found in selection');
    }
  }

  function handlePickFolder() {
    // Inside iframes (like preview panes), showDirectoryPicker throws SecurityError after await,
    // which breaks synchronous user activation for input.click(). Invoke webkitdirectory synchronously!
    const inIframe = typeof window !== 'undefined' && window.self !== window.top;
    const win = window as unknown as {
      showDirectoryPicker?: () => Promise<{
        name: string;
        values: () => AsyncIterable<{kind: string; getFile?: () => Promise<File>}>;
      }>;
    };

    if (!inIframe && typeof win.showDirectoryPicker === 'function') {
      void (async () => {
        try {
          const dirHandle = await win.showDirectoryPicker!();
          const collected: File[] = [];
          for await (const entry of dirHandle.values()) {
            if (entry.kind === 'file' && entry.getFile) {
              collected.push(await entry.getFile());
            }
          }
          if (collected.length > 0) {
            await ingestLocalFiles(collected);
          } else {
            showNotice('Selected folder contained no video files');
          }
        } catch {
          showNotice('Folder picker cancelled — use Open Video to select files');
        }
      })();
      return;
    }

    const testInput = document.createElement('input');
    if (!('webkitdirectory' in testInput)) {
      showNotice('Folder scanning unsupported in this browser — select video files directly');
      fileInputRef.current?.click();
      return;
    }

    folderInputRef.current?.click();
  }

  function navigateToTab(tab: PrimaryTab) {
    setRequestedVideosSubTab(null);
    setRequestedPlaylistId(null);
    setRequestedFolderPath(null);
    setActiveTab(tab);
  }

  function handlePlayVideo(video: VideoItem, queue?: VideoItem[], startPosMs?: number) {
    setVideos((prev) =>
      prev.map((v) =>
        v.id === video.id
          ? {
              ...v,
              positionMs: startPosMs ?? v.positionMs,
              lastPlayedAt: Date.now(),
              playCount: v.playCount + 1,
            }
          : v,
      ),
    );
    setPlayingVideoId(video.id);
    setPlayQueueIds((queue && queue.length > 0 ? queue : [video]).map((q) => q.id));
    setPlayerSurfaceMode('full');
    setMiniIsPlaying(true);
  }

  function handleUpdateProgress(videoId: string, positionMs: number, durationMs?: number) {
    setVideos((prev) =>
      prev.map((v) => {
        if (v.id !== videoId) return v;
        const d = durationMs && durationMs > 0 ? durationMs : v.durationMs;
        const completed = computeCompletionReached(
          positionMs,
          d,
          settings.completionThresholdPercent,
        );
        return {
          ...v,
          positionMs,
          durationMs: d,
          isCompleted: completed,
          lastPlayedAt: Date.now(),
        };
      }),
    );
  }

  function handleToggleFavorite(video: VideoItem) {
    setVideos((prev) =>
      prev.map((v) => (v.id === video.id ? {...v, isFavorite: !v.isFavorite} : v)),
    );
  }

  function handleBatchAction(
    ids: string[],
    action: 'favorite' | 'markWatched' | 'markUnwatched' | 'remove',
  ) {
    const idSet = new Set(ids);
    if (action === 'remove') {
      setVideos((prev) => prev.filter((v) => !idSet.has(v.id)));
      if (playingVideoId && idSet.has(playingVideoId)) setPlayingVideoId(null);
      showNotice(`Removed ${ids.length} video(s) from library`);
      return;
    }
    setVideos((prev) =>
      prev.map((v) => {
        if (!idSet.has(v.id)) return v;
        if (action === 'favorite') return {...v, isFavorite: !v.isFavorite};
        if (action === 'markWatched') return {...v, isCompleted: true, positionMs: v.durationMs};
        return {...v, isCompleted: false, positionMs: 0};
      }),
    );
  }

  function handlePlayStream(url: string, title: string, authHeader?: string) {
    const streamVideo: VideoItem = {
      id: `stream_${Date.now()}`,
      title,
      fileName: `${title}.stream`,
      folderPath: '/Network Streams',
      sourceType: 'stream',
      uri: url,
      mimeType: url.includes('.m3u8') ? 'application/x-mpegURL' : 'video/mp4',
      container: url.includes('.m3u8') ? 'HLS Manifest' : 'HTTP Stream',
      durationMs: 0,
      positionMs: 0,
      sizeBytes: 0,
      width: 1920,
      height: 1080,
      fps: 30,
      videoCodec: url.includes('.m3u8') ? 'HLS Stream' : 'Network Stream',
      audioCodec: 'AAC',
      isHdr: false,
      dateAdded: Date.now(),
      lastPlayedAt: Date.now(),
      playCount: 1,
      isCompleted: false,
      isFavorite: false,
      isPrivate: false,
      subtitles: [],
      audioTracks: [{id: 'aud_stream', label: 'Stream Audio', language: 'und', codec: 'AAC', channels: '2.0'}],
    };
    setVideos((prev) => [streamVideo, ...prev]);
    setStreamHistory((prev) => [
      {id: `sh_${Date.now()}`, url, title, authHeader, lastOpenedAt: Date.now()},
      ...prev.filter((item) => item.url !== url).slice(0, 14),
    ]);
    handlePlayVideo(streamVideo, [streamVideo]);
  }

  const navItems: {id: PrimaryTab; label: string; icon: React.ComponentType<{className?: string}>}[] = [
    {id: 'home', label: 'Home', icon: Home},
    {id: 'videos', label: 'Videos', icon: Film},
    {id: 'folders', label: 'Folders', icon: Folder},
    {id: 'online', label: 'Online', icon: Globe},
    {id: 'settings', label: 'Settings', icon: Settings},
  ];

  return (
    <div className="psk-app-shell min-h-screen bg-slate-50 text-slate-900 dark:bg-[#090D16] dark:text-slate-100">
      {/* Accessible hidden native inputs for local video & folder picking */}
      <input
        ref={fileInputRef}
        type="file"
        multiple
        accept="video/*,.mkv,.webm,.mp4,.mov,.avi,.flv,.m4v,.srt,.vtt,.ass,.ssa,.ttml,.xml"
        aria-label="Open local video files"
        className="sr-only"
        onChange={(e) => {
          if (e.target.files) void ingestLocalFiles(e.target.files);
          e.target.value = '';
        }}
      />
      <input
        ref={folderInputRef}
        type="file"
        multiple
        webkitdirectory=""
        aria-label="Scan local video folder"
        className="sr-only"
        onChange={(e) => {
          if (e.target.files) void ingestLocalFiles(e.target.files);
          e.target.value = '';
        }}
      />

      {/* Strict 3-Zone Top Bar Contract */}
      <header className="sticky top-0 z-30 border-b border-slate-200 dark:border-white/[0.08] bg-white/90 dark:bg-[#090D16]/90 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-8 px-4 sm:px-6">
          <button
            type="button"
            onClick={() => navigateToTab('home')}
            className="text-lg font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0"
          >
            PSK Video Player
          </button>

          <nav aria-label="Primary navigation" className="hidden lg:flex items-center gap-6 text-sm font-medium">
            {navItems.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => navigateToTab(item.id)}
                className={`py-1 transition-colors whitespace-nowrap shrink-0 ${
                  activeTab === item.id
                    ? 'text-cyan-600 dark:text-cyan-400 underline underline-offset-8 decoration-2'
                    : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950 hover:bg-cyan-400 transition whitespace-nowrap shrink-0"
            >
              <Plus className="h-4 w-4" /> Open Video
            </button>
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="mx-auto max-w-7xl px-4 pt-6 pb-24 sm:px-6 lg:pb-12 space-y-6">
        {/* Clean Contextual Search Trigger Row */}
        <div className="flex items-center justify-between gap-4">
          <button
            type="button"
            onClick={() => setSearchOpen(true)}
            aria-label="Global search library"
            className="flex w-full max-w-sm min-h-[40px] items-center justify-between rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3.5 text-xs text-slate-500 dark:text-slate-400 hover:border-cyan-500/40 transition"
          >
            <span className="inline-flex items-center gap-2 truncate">
              <Search className="h-3.5 w-3.5 text-cyan-500 shrink-0" />
              <span className="truncate">Search videos, folders, playlists...</span>
            </span>
            <kbd className="hidden sm:inline rounded bg-slate-100 dark:bg-white/10 px-1.5 py-0.5 font-mono text-[10px] shrink-0">
              ⌘K
            </kbd>
          </button>

          {appNotice && (
            <div
              role="status"
              className="rounded-xl border border-cyan-500/30 bg-cyan-500/10 px-3.5 py-2 text-xs font-medium text-cyan-600 dark:text-cyan-300"
            >
              {appNotice}
            </div>
          )}
        </div>

        {activeTab === 'home' && (
          <HomeView
            videos={videos}
            playlists={playlists}
            collections={collections}
            bookmarks={bookmarks}
            settings={settings}
            onPlayVideo={handlePlayVideo}
            onOpenFiles={() => fileInputRef.current?.click()}
            onOpenFolder={handlePickFolder}
            onUpdateSettings={updateSettings}
            onShowDetails={(v) => setDetailsModalVideoId(v.id)}
            onToggleFavorite={handleToggleFavorite}
            onAddToPlaylist={(v) => setPlaylistModalVideoId(v.id)}
            onAssignSeries={(v) => {
              setSeriesModalVideoId(v.id);
              setSeriesTargetId(v.seriesId ?? collections[0]?.id ?? '');
              setSeasonInput(v.seasonNumber ?? 1);
              setEpisodeInput(v.episodeNumber ?? 1);
            }}
            onTogglePrivate={(v) => {
              setVideos((prev) =>
                prev.map((item) => (item.id === v.id ? {...item, isPrivate: !item.isPrivate} : item)),
              );
              showNotice(v.isPrivate ? 'Removed from Private Vault' : 'Moved to Private Vault');
            }}
            onRenameVideo={(v) => {
              setRenameModalVideoId(v.id);
              setRenameDraft(v.title);
            }}
            onDeleteVideo={(v) => {
              setVideos((prev) => prev.filter((item) => item.id !== v.id));
              if (playingVideoId === v.id) setPlayingVideoId(null);
              showNotice(`Removed "${v.title}" from library`);
            }}
            onDeleteBookmark={(bmId) => {
              setBookmarks((prev) => prev.filter((b) => b.id !== bmId));
              showNotice('Bookmark deleted');
            }}
          />
        )}

        {activeTab === 'videos' && (
          <VideosView
            videos={videos}
            playlists={playlists}
            collections={collections}
            excludedFolders={excludedFolders}
            settings={settings}
            requestedSubTab={requestedVideosSubTab}
            requestedPlaylistId={requestedPlaylistId}
            onPlayVideo={handlePlayVideo}
            onShowDetails={(v) => setDetailsModalVideoId(v.id)}
            onToggleFavorite={handleToggleFavorite}
            onBatchAction={handleBatchAction}
            onCreatePlaylist={(name) => {
              const newId = `pl_${Date.now()}`;
              setPlaylists((prev) => [
                {
                  id: newId,
                  name,
                  videoIds: [],
                  createdAt: Date.now(),
                  updatedAt: Date.now(),
                },
                ...prev,
              ]);
              setRequestedPlaylistId(newId);
            }}
            onRenamePlaylist={(id, name) =>
              setPlaylists((prev) =>
                prev.map((p) => (p.id === id ? {...p, name, updatedAt: Date.now()} : p)),
              )
            }
            onDuplicatePlaylist={(id) =>
              setPlaylists((prev) => {
                const src = prev.find((p) => p.id === id);
                if (!src) return prev;
                return [duplicatePlaylistRecord(src, prev.map((p) => p.name)), ...prev];
              })
            }
            onDeletePlaylist={(id) => setPlaylists((prev) => prev.filter((p) => p.id !== id))}
            onReorderPlaylist={(id, fromIdx, dir) =>
              setPlaylists((prev) =>
                prev.map((p) =>
                  p.id === id
                    ? {...p, videoIds: reorderPlaylistTrack(p.videoIds, fromIdx, dir)}
                    : p,
                ),
              )
            }
            onRemoveFromPlaylist={(plId, vidId) =>
              setPlaylists((prev) =>
                prev.map((p) =>
                  p.id === plId ? {...p, videoIds: p.videoIds.filter((id) => id !== vidId)} : p,
                ),
              )
            }
            onImportM3u={(name, rawM3u) => {
              const entries = parseM3uContent(rawM3u);
              const importedVideos: VideoItem[] = entries.map((e, i) => ({
                id: `m3u_${Date.now()}_${i}`,
                title: e.title,
                fileName: `${e.title}.stream`,
                folderPath: '/Imported M3U',
                sourceType: 'stream',
                uri: e.uri,
                mimeType: 'video/mp4',
                durationMs: e.durationSec > 0 ? e.durationSec * 1000 : 0,
                positionMs: 0,
                sizeBytes: 0,
                width: 1920,
                height: 1080,
                fps: 30,
                videoCodec: 'M3U Stream',
                audioCodec: 'AAC',
                isHdr: false,
                dateAdded: Date.now(),
                lastPlayedAt: null,
                playCount: 0,
                isCompleted: false,
                isFavorite: false,
                isPrivate: false,
                subtitles: [],
                audioTracks: [],
              }));
              const newPlId = `pl_m3u_${Date.now()}`;
              setVideos((prev) => [...importedVideos, ...prev]);
              setPlaylists((prev) => [
                {
                  id: newPlId,
                  name,
                  videoIds: importedVideos.map((v) => v.id),
                  createdAt: Date.now(),
                  updatedAt: Date.now(),
                },
                ...prev,
              ]);
              setRequestedPlaylistId(newPlId);
            }}
            onCreateCollection={(title, description) =>
              setCollections((prev) => [
                ...prev,
                {id: `col_${Date.now()}`, title, description, createdAt: Date.now()},
              ])
            }
            onDeleteCollection={(id) => {
              setCollections((prev) => prev.filter((c) => c.id !== id));
              setVideos((prev) =>
                prev.map((v) =>
                  v.seriesId === id
                    ? {...v, seriesId: undefined, seasonNumber: undefined, episodeNumber: undefined}
                    : v,
                ),
              );
              showNotice('Series collection deleted');
            }}
            onClearHistory={() => {
              setVideos((prev) => prev.map((v) => ({...v, lastPlayedAt: null})));
              showNotice('Playback history cleared');
            }}
            onAddToPlaylist={(v) => setPlaylistModalVideoId(v.id)}
            onAssignSeries={(v) => {
              setSeriesModalVideoId(v.id);
              setSeriesTargetId(v.seriesId ?? collections[0]?.id ?? '');
              setSeasonInput(v.seasonNumber ?? 1);
              setEpisodeInput(v.episodeNumber ?? 1);
            }}
            onTogglePrivate={(v) => {
              setVideos((prev) =>
                prev.map((item) => (item.id === v.id ? {...item, isPrivate: !item.isPrivate} : item)),
              );
              showNotice(v.isPrivate ? 'Removed from Private Vault' : 'Moved to Private Vault');
            }}
            onRenameVideo={(v) => {
              setRenameModalVideoId(v.id);
              setRenameDraft(v.title);
            }}
            onDeleteVideo={(v) => {
              setVideos((prev) => prev.filter((item) => item.id !== v.id));
              if (playingVideoId === v.id) setPlayingVideoId(null);
              showNotice(`Removed "${v.title}" from library`);
            }}
          />
        )}

        {activeTab === 'folders' && (
          <FoldersView
            videos={videos}
            excludedFolders={excludedFolders}
            vaultPinHash={vaultPinHash}
            requestedFolderPath={requestedFolderPath}
            onPlayVideo={handlePlayVideo}
            onShowDetails={(v) => setDetailsModalVideoId(v.id)}
            onToggleExcludeFolder={(path) =>
              setExcludedFolders((prev) =>
                prev.includes(path) ? prev.filter((p) => p !== path) : [...prev, path],
              )
            }
            onSetVaultPinHash={(hash) => setVaultPinHash(hash)}
            onTogglePrivate={(v) => {
              setVideos((prev) =>
                prev.map((item) => (item.id === v.id ? {...item, isPrivate: !item.isPrivate} : item)),
              );
              showNotice(v.isPrivate ? 'Removed from Private Vault' : 'Moved to Private Vault');
            }}
            onOpenFolder={handlePickFolder}
          />
        )}

        {activeTab === 'online' && (
          <OnlineView
            settings={settings}
            shares={shares}
            streamHistory={streamHistory}
            onPlayStream={handlePlayStream}
            onClearStreamHistory={() => {
              setStreamHistory([]);
              showNotice('Recent stream URLs cleared');
            }}
            onAddShare={(share) => setShares((prev) => [share, ...prev])}
            onDeleteShare={(id) => setShares((prev) => prev.filter((s) => s.id !== id))}
          />
        )}

        {activeTab === 'settings' && (
          <SettingsView
            settings={settings}
            onUpdateSettings={updateSettings}
            onReplayOnboarding={() => updateSettings({onboardingCompleted: false})}
            onExportBackup={() => {
              const json = serializeLibraryBackup({
                settings,
                playlists,
                collections,
                bookmarks,
                excludedFolders,
                streamHistory,
              });
              const blob = new Blob([json], {type: 'application/json'});
              const url = URL.createObjectURL(blob);
              const a = document.createElement('a');
              a.href = url;
              a.download = `psk-video-player-backup-${new Date().toISOString().slice(0, 10)}.json`;
              document.body.appendChild(a);
              a.click();
              a.remove();
              URL.revokeObjectURL(url);
            }}
            onImportBackup={(jsonText) => {
              const payload = parseLibraryBackup(jsonText);
              setSettings({...DEFAULT_SETTINGS, ...payload.settings});
              setPlaylists(payload.playlists);
              setCollections(payload.collections);
              setBookmarks(payload.bookmarks ?? []);
              setExcludedFolders(payload.excludedFolders ?? []);
              setStreamHistory(payload.streamHistory ?? []);
            }}
            onClearAllData={() => {
              const fresh = createInitialLibrary();
              setSettings({...DEFAULT_SETTINGS, onboardingCompleted: true});
              setVideos(fresh.videos);
              setPlaylists(fresh.playlists);
              setCollections(fresh.collections);
              setBookmarks(fresh.bookmarks);
              setExcludedFolders([]);
              setShares([]);
              setStreamHistory([]);
              setRecentSearches([]);
              setVaultPinHash(null);
              if (typeof window !== 'undefined' && window.localStorage) {
                window.localStorage.removeItem(STORAGE_KEY);
              }
            }}
          />
        )}
      </main>

      {/* Mobile Fixed Bottom Navigation (<= 15% mobile height budget) */}
      <nav
        aria-label="Mobile navigation"
        className="fixed bottom-0 left-0 right-0 z-20 grid h-16 grid-cols-5 border-t border-slate-200 dark:border-slate-800 bg-white/95 dark:bg-[#090D16]/95 backdrop-blur-md lg:hidden"
      >
        {navItems.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => navigateToTab(item.id)}
              className={`flex min-h-[44px] flex-col items-center justify-center gap-0.5 text-[11px] font-medium ${
                active ? 'text-cyan-600 dark:text-cyan-400' : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Global Search Command Palette Modal */}
      {searchOpen && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Global search palette"
          className="fixed inset-0 z-50 flex items-start justify-center bg-black/75 p-4 pt-16 backdrop-blur-md"
        >
          <div className="w-full max-w-2xl overflow-hidden rounded-3xl border border-slate-200 dark:border-white/10 bg-white dark:bg-[#0E1420] shadow-2xl">
            <div className="flex items-center gap-3 border-b border-slate-200 dark:border-white/10 px-4 py-3">
              <Search className="h-4 w-4 text-cyan-500 shrink-0" />
              <input
                type="search"
                autoFocus
                value={globalQuery}
                onChange={(e) => setGlobalQuery(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && globalQuery.trim()) {
                    recordSearchTerm(globalQuery);
                  }
                }}
                placeholder="Search across all videos, folders, playlists, series & bookmarks..."
                className="flex-1 bg-transparent text-sm text-slate-900 dark:text-white focus:outline-none"
              />
              <button
                type="button"
                aria-label="Close global search"
                onClick={() => setSearchOpen(false)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 dark:hover:bg-white/10"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="max-h-[65vh] overflow-y-auto p-4 space-y-4 text-xs">
              {!globalQuery.trim() ? (
                <div className="space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-slate-500">Recent Searches</span>
                    {recentSearches.length > 0 && (
                      <button
                        type="button"
                        onClick={() => setRecentSearches([])}
                        className="text-rose-500 hover:underline"
                      >
                        Clear Recent
                      </button>
                    )}
                  </div>
                  {recentSearches.length === 0 ? (
                    <p className="text-slate-500">
                      Type a video title, codec (e.g. HEVC, VP9), folder name, or bookmark label.
                    </p>
                  ) : (
                    <div className="flex flex-wrap gap-2">
                      {recentSearches.map((term) => (
                        <button
                          key={term}
                          type="button"
                          onClick={() => setGlobalQuery(term)}
                          className="rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-white/10"
                        >
                          {term}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              ) : (
                <>
                  {searchResults.videos.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="font-semibold text-slate-500 uppercase tracking-wider">Videos</div>
                      {searchResults.videos.map((v) => (
                        <button
                          key={v.id}
                          type="button"
                          onClick={() => {
                            recordSearchTerm(globalQuery);
                            setSearchOpen(false);
                            handlePlayVideo(v);
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-left hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                        >
                          <span className="inline-flex items-center gap-2 font-medium text-slate-900 dark:text-white truncate">
                            <Film className="h-4 w-4 text-cyan-400 shrink-0" /> {v.title}
                          </span>
                          <span className="font-mono text-slate-500 tabular-nums">
                            {formatTimecode(v.durationMs)}
                          </span>
                        </button>
                      ))}
                    </div>
                  )}

                  {searchResults.folders.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="font-semibold text-slate-500 uppercase tracking-wider">Folders</div>
                      {searchResults.folders.map((f) => (
                        <button
                          key={f.path}
                          type="button"
                          onClick={() => {
                            recordSearchTerm(globalQuery);
                            setSearchOpen(false);
                            setRequestedFolderPath(f.path);
                            setActiveTab('folders');
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-left hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                        >
                          <span className="inline-flex items-center gap-2 font-medium">
                            <Folder className="h-4 w-4 text-cyan-400" /> {f.name}
                          </span>
                          <span className="text-slate-500">{f.videoCount} videos</span>
                        </button>
                      ))}
                    </div>
                  )}

                  {searchResults.playlists.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="font-semibold text-slate-500 uppercase tracking-wider">Playlists</div>
                      {searchResults.playlists.map((p) => (
                        <button
                          key={p.id}
                          type="button"
                          onClick={() => {
                            recordSearchTerm(globalQuery);
                            setSearchOpen(false);
                            setRequestedVideosSubTab('playlists');
                            setRequestedPlaylistId(p.id);
                            setActiveTab('videos');
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-left hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                        >
                          <span className="inline-flex items-center gap-2 font-medium">
                            <ListVideo className="h-4 w-4 text-cyan-400" /> {p.name}
                          </span>
                          <span className="text-slate-500">{p.videoIds.length} tracks</span>
                        </button>
                      ))}
                    </div>
                  )}

                  {searchResults.collections.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="font-semibold text-slate-500 uppercase tracking-wider">Series</div>
                      {searchResults.collections.map((c) => (
                        <button
                          key={c.id}
                          type="button"
                          onClick={() => {
                            recordSearchTerm(globalQuery);
                            setSearchOpen(false);
                            setRequestedVideosSubTab('series');
                            setActiveTab('videos');
                          }}
                          className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-left hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                        >
                          <Tv className="h-4 w-4 text-cyan-400" /> {c.title}
                        </button>
                      ))}
                    </div>
                  )}

                  {searchResults.bookmarks.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="font-semibold text-slate-500 uppercase tracking-wider">Bookmarks</div>
                      {searchResults.bookmarks.map((bm) => {
                        const target = videos.find((v) => v.id === bm.videoId);
                        if (!target) return null;
                        return (
                          <button
                            key={bm.id}
                            type="button"
                            onClick={() => {
                              recordSearchTerm(globalQuery);
                              setSearchOpen(false);
                              handlePlayVideo(target, [target], bm.positionMs);
                            }}
                            className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-left hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                          >
                            <span className="inline-flex items-center gap-2 font-medium">
                              <Bookmark className="h-4 w-4 text-amber-400" /> {bm.label}
                            </span>
                            <span className="font-mono text-cyan-400">
                              {formatTimecode(bm.positionMs)}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                  {searchResults.videos.length === 0 &&
                    searchResults.folders.length === 0 &&
                    searchResults.playlists.length === 0 &&
                    searchResults.collections.length === 0 &&
                    searchResults.bookmarks.length === 0 && (
                      <p className="py-6 text-center text-slate-500">
                        No matching videos, folders, playlists, series, or bookmarks.
                      </p>
                    )}
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {/* First-Launch 5-Screen Onboarding Wizard */}
      <OnboardingModal
        open={!settings.onboardingCompleted}
        videoCount={videos.filter((v) => !v.isPrivate).length}
        folderCount={folderSummaries.filter((f) => !f.isExcluded).length}
        onComplete={() => updateSettings({onboardingCompleted: true})}
        onPickFiles={() => fileInputRef.current?.click()}
        onPickFolder={handlePickFolder}
      />

      {/* Video Details & Technical Specs Sheet */}
      <VideoDetailsModal
        video={detailsModalVideo}
        onClose={() => setDetailsModalVideoId(null)}
        onPlay={(v, pos) => handlePlayVideo(v, [v], pos)}
        onToggleFavorite={handleToggleFavorite}
        onAddToPlaylist={(v) => setPlaylistModalVideoId(v.id)}
        onAssignSeries={(v) => {
          setSeriesModalVideoId(v.id);
          setSeriesTargetId(v.seriesId ?? collections[0]?.id ?? '');
          setSeasonInput(v.seasonNumber ?? 1);
          setEpisodeInput(v.episodeNumber ?? 1);
        }}
        onRename={(v) => {
          setRenameModalVideoId(v.id);
          setRenameDraft(v.title);
        }}
        onTogglePrivate={(v) => {
          setVideos((prev) =>
            prev.map((item) => (item.id === v.id ? {...item, isPrivate: !item.isPrivate} : item)),
          );
          showNotice(v.isPrivate ? 'Removed from Private Vault' : 'Moved to Private Vault');
        }}
        onDelete={(v) => {
          setVideos((prev) => prev.filter((item) => item.id !== v.id));
          if (playingVideoId === v.id) setPlayingVideoId(null);
          showNotice(`Removed "${v.title}" from library`);
        }}
      />

      {/* Add to Playlist Modal (includes inline quick playlist creation) */}
      {playlistModalVideo && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-sm rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#101622] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold">Add to Playlist</h3>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setPlaylistModalVideoId(null)}
                className="rounded-lg p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="text-xs text-slate-500 truncate">{playlistModalVideo.title}</p>
            <div className="space-y-2 max-h-56 overflow-y-auto">
              {playlists.map((pl) => (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    setPlaylists((prev) =>
                      prev.map((p) =>
                        p.id === pl.id && !p.videoIds.includes(playlistModalVideo.id)
                          ? {...p, videoIds: [...p.videoIds, playlistModalVideo.id], updatedAt: Date.now()}
                          : p,
                      ),
                    );
                    showNotice(`Added to "${pl.name}"`);
                    setPlaylistModalVideoId(null);
                  }}
                  className="flex w-full items-center justify-between rounded-xl border border-slate-200 dark:border-slate-800 px-3.5 py-2.5 text-sm hover:border-cyan-500/40"
                >
                  <span>{pl.name}</span>
                  <span className="text-xs text-slate-500 tabular-nums">{pl.videoIds.length}</span>
                </button>
              ))}
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const name = quickPlaylistName.trim();
                if (!name) return;
                setPlaylists((prev) => [
                  {
                    id: `pl_${Date.now()}`,
                    name,
                    videoIds: [playlistModalVideo.id],
                    createdAt: Date.now(),
                    updatedAt: Date.now(),
                  },
                  ...prev,
                ]);
                setQuickPlaylistName('');
                showNotice(`Created "${name}" and added video`);
                setPlaylistModalVideoId(null);
              }}
              className="flex gap-2 border-t border-slate-200 dark:border-slate-800 pt-3"
            >
              <input
                type="text"
                value={quickPlaylistName}
                onChange={(e) => setQuickPlaylistName(e.target.value)}
                placeholder="Or create new playlist..."
                className="flex-1 min-h-[38px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-3 text-xs"
              />
              <button
                type="submit"
                className="min-h-[38px] rounded-xl bg-cyan-500 px-3 text-xs font-semibold text-slate-950"
              >
                Create &amp; Add
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Assign Series / Season / Episode Modal */}
      {seriesModalVideo && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-sm rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#101622] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold">Assign Series &amp; Episode</h3>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setSeriesModalVideoId(null)}
                className="rounded-lg p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="space-y-3 text-xs">
              <select
                value={seriesTargetId}
                onChange={(e) => setSeriesTargetId(e.target.value)}
                className="w-full min-h-[40px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-3"
              >
                <option value="">None</option>
                {collections.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.title}
                  </option>
                ))}
              </select>
              <div className="grid grid-cols-2 gap-3">
                <label className="space-y-1">
                  <span>Season</span>
                  <input
                    type="number"
                    min={1}
                    value={seasonInput}
                    onChange={(e) => setSeasonInput(Number(e.target.value))}
                    className="w-full min-h-[40px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-3"
                  />
                </label>
                <label className="space-y-1">
                  <span>Episode</span>
                  <input
                    type="number"
                    min={1}
                    value={episodeInput}
                    onChange={(e) => setEpisodeInput(Number(e.target.value))}
                    className="w-full min-h-[40px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-3"
                  />
                </label>
              </div>
              <button
                type="button"
                onClick={() => {
                  setVideos((prev) =>
                    prev.map((v) =>
                      v.id === seriesModalVideo.id
                        ? {
                            ...v,
                            seriesId: seriesTargetId || undefined,
                            seasonNumber: seriesTargetId ? seasonInput : undefined,
                            episodeNumber: seriesTargetId ? episodeInput : undefined,
                          }
                        : v,
                    ),
                  );
                  setSeriesModalVideoId(null);
                  showNotice('Series assignment saved');
                }}
                className="w-full min-h-[42px] rounded-xl bg-cyan-500 font-semibold text-slate-950"
              >
                Save Assignment
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Rename Video Modal */}
      {renameModalVideo && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-sm rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#101622] p-5 space-y-4">
            <h3 className="text-base font-semibold">Rename Video Title</h3>
            <input
              type="text"
              value={renameDraft}
              onChange={(e) => setRenameDraft(e.target.value)}
              className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-3.5 text-sm"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setRenameModalVideoId(null)}
                className="rounded-xl border border-slate-200 dark:border-slate-700 px-4 py-2 text-xs font-medium"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  if (renameDraft.trim()) {
                    setVideos((prev) =>
                      prev.map((v) =>
                        v.id === renameModalVideo.id ? {...v, title: renameDraft.trim()} : v,
                      ),
                    );
                  }
                  setRenameModalVideoId(null);
                }}
                className="rounded-xl bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950"
              >
                Save
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Full-Screen Interactive Video Player */}
      {activeVideo && playerSurfaceMode === 'full' && (
        <FullScreenPlayer
          video={activeVideo}
          queue={activeQueue}
          settings={settings}
          bookmarks={bookmarks}
          onClose={() => setPlayingVideoId(null)}
          onMinimize={(pos, playing) => {
            handleUpdateProgress(activeVideo.id, pos);
            setMiniIsPlaying(playing);
            setPlayerSurfaceMode('mini');
          }}
          onLaunchFloating={(pos, playing) => {
            handleUpdateProgress(activeVideo.id, pos);
            setMiniIsPlaying(playing);
            setPlayerSurfaceMode('floating');
          }}
          onUpdateProgress={handleUpdateProgress}
          onSelectVideo={(next) => handlePlayVideo(next, activeQueue)}
          onUpdateSettings={updateSettings}
          onToggleFavorite={handleToggleFavorite}
          onAddSubtitleTrack={(videoId, track) =>
            setVideos((prev) =>
              prev.map((v) =>
                v.id === videoId ? {...v, subtitles: [...v.subtitles, track]} : v,
              ),
            )
          }
          onAddBookmark={(videoId, positionMs, label) =>
            setBookmarks((prev) => [
              {id: `bm_${Date.now()}`, videoId, positionMs, label, createdAt: Date.now()},
              ...prev,
            ])
          }
          onDeleteBookmark={(bmId) =>
            setBookmarks((prev) => prev.filter((b) => b.id !== bmId))
          }
          onUpdateMarkers={(videoId, introEndMs, outroStartMs) =>
            setVideos((prev) =>
              prev.map((v) => (v.id === videoId ? {...v, introEndMs, outroStartMs} : v)),
            )
          }
        />
      )}

      {/* Draggable Floating Video Window */}
      {activeVideo && playerSurfaceMode === 'floating' && (
        <FloatingPlayerWindow
          video={activeVideo}
          isPlaying={miniIsPlaying}
          positionMs={activeVideo.positionMs}
          onTogglePlay={() => setMiniIsPlaying((p) => !p)}
          onSeek={(pos) => handleUpdateProgress(activeVideo.id, pos)}
          onUpdateProgress={handleUpdateProgress}
          onNext={
            activeQueue.length > 1
              ? () => {
                  const next = resolveNextQueueVideo(activeQueue, activeVideo.id, settings.repeatMode);
                  if (next) handlePlayVideo(next, activeQueue);
                }
              : undefined
          }
          onExpand={() => setPlayerSurfaceMode('full')}
          onClose={() => setPlayingVideoId(null)}
        />
      )}

      {/* Minimized Mini Player Bar */}
      {activeVideo && playerSurfaceMode === 'mini' && (
        <MiniPlayerBar
          video={activeVideo}
          isPlaying={miniIsPlaying}
          positionMs={activeVideo.positionMs}
          onTogglePlay={() => setMiniIsPlaying((p) => !p)}
          onSeek={(pos) => handleUpdateProgress(activeVideo.id, pos)}
          onUpdateProgress={handleUpdateProgress}
          onNext={
            activeQueue.length > 1
              ? () => {
                  const next = resolveNextQueueVideo(activeQueue, activeVideo.id, settings.repeatMode);
                  if (next) handlePlayVideo(next, activeQueue);
                }
              : undefined
          }
          onExpand={() => setPlayerSurfaceMode('full')}
          onClose={() => setPlayingVideoId(null)}
        />
      )}

      <OfflineIndicator />
    </div>
  );
}
