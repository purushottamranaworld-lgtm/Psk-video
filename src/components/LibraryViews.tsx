import React, {useEffect, useMemo, useState} from 'react';
import {
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
  Bookmark,
  CheckCircle2,
  CheckSquare,
  Copy,
  Download,
  Edit3,
  Eye,
  EyeOff,
  FileUp,
  Folder,
  FolderOpen,
  Globe,
  HardDrive,
  History,
  Info,
  KeyRound,
  Link2,
  ListVideo,
  Lock,
  Play,
  Plus,
  Search,
  Server,
  Settings2,
  Shuffle,
  Sliders,
  Smartphone,
  Sparkles,
  Subtitles,
  Trash2,
  Unlock,
  Upload,
  X,
} from 'lucide-react';
import {
  formatDurationCompact,
  formatFileSize,
  formatSeasonEpisode,
  formatTimecode,
} from '../core/formatters';
import {
  aggregateFolders,
  buildBasicAuthHeader,
  exportPlaylistToM3u,
  filterAndSortVideos,
  groupSeriesEpisodes,
  mapOmdbResponse,
  moveHomeSectionOrder,
  parseM3uContent,
  parseWebDavPropfindXml,
  validateStreamUrl,
} from '../core/libraryEngine';
import {EQ_PRESET_BANDS} from '../core/playerDsp';
import {CINEMA_ASSETS} from '../core/sampleMedia';
import {
  decryptVaultSecret,
  encryptVaultSecret,
  hashPin,
  isValidPinFormat,
  verifyPin,
} from '../core/securityVault';
import {parseSubtitleFile} from '../core/subtitles';
import type {
  BookmarkItem,
  DecoderPreference,
  EqPreset,
  HomeSectionId,
  NetworkShareConfig,
  PlayerSettings,
  PlaylistItem,
  SeriesCollection,
  SortDirection,
  StreamHistoryItem,
  SubtitleTrack,
  ThemeMode,
  VideoFilter,
  VideoItem,
  VideoLayoutMode,
  VideoSortBy,
} from '../types/media';
import {PWAInstallButton} from './PWABanners';
import {VideoCard} from './VideoCard';

interface HomeViewProps {
  videos: VideoItem[];
  playlists: PlaylistItem[];
  collections: SeriesCollection[];
  bookmarks: BookmarkItem[];
  settings: PlayerSettings;
  onPlayVideo: (video: VideoItem, queue?: VideoItem[], startPosMs?: number) => void;
  onOpenFiles: () => void;
  onOpenFolder: () => void;
  onUpdateSettings: (patch: Partial<PlayerSettings>) => void;
  onShowDetails: (video: VideoItem) => void;
  onToggleFavorite: (video: VideoItem) => void;
  onAddToPlaylist: (video: VideoItem) => void;
  onAssignSeries: (video: VideoItem) => void;
  onTogglePrivate: (video: VideoItem) => void;
  onRenameVideo: (video: VideoItem) => void;
  onDeleteVideo: (video: VideoItem) => void;
  onDeleteBookmark?: (bookmarkId: string) => void;
}

const SECTION_LABELS: Record<HomeSectionId, string> = {
  continueWatching: 'Continue Watching',
  recentlyAdded: 'Recently Added',
  favorites: 'Favourites',
  bookmarks: 'Saved Bookmarks',
  collections: 'Series & Collections',
};

export const HomeView: React.FC<HomeViewProps> = ({
  videos,
  collections,
  bookmarks,
  settings,
  onPlayVideo,
  onOpenFiles,
  onOpenFolder,
  onUpdateSettings,
  onShowDetails,
  onToggleFavorite,
  onAddToPlaylist,
  onAssignSeries,
  onTogglePrivate,
  onRenameVideo,
  onDeleteVideo,
  onDeleteBookmark,
}) => {
  const [customizeOpen, setCustomizeOpen] = useState(false);

  const visibleVideos = useMemo(() => videos.filter((v) => !v.isPrivate), [videos]);
  const continueWatching = useMemo(
    () =>
      visibleVideos
        .filter((v) => v.positionMs > 0 && !v.isCompleted)
        .sort((a, b) => (b.lastPlayedAt ?? 0) - (a.lastPlayedAt ?? 0)),
    [visibleVideos],
  );
  const recentlyAdded = useMemo(
    () => [...visibleVideos].sort((a, b) => b.dateAdded - a.dateAdded),
    [visibleVideos],
  );
  const favoriteVideos = useMemo(
    () => visibleVideos.filter((v) => v.isFavorite),
    [visibleVideos],
  );

  const resumeHero = continueWatching[0] ?? recentlyAdded[0] ?? null;
  const heroArt = resumeHero?.thumbnailUrl || CINEMA_ASSETS.calibrationHero;
  const hiddenSet = new Set(settings.hiddenHomeSections);

  return (
    <div className="space-y-10">
      {/* Calm Full-Bleed Cinema Hero Showcase (Zero stacked stat cards inside hero) */}
      <section className="relative overflow-hidden rounded-3xl border border-slate-200/80 dark:border-white/[0.08] bg-slate-950 text-white shadow-xl">
        <img
          src={heroArt}
          alt={resumeHero?.title || 'PSK Video Player Cinema Backdrop'}
          referrerPolicy="no-referrer"
          className="absolute inset-0 h-full w-full object-cover opacity-50"
        />
        <div className="absolute inset-0 bg-gradient-to-r from-[#070B12] via-[#070B12]/85 to-[#070B12]/25" />

        <div className="relative z-10 max-w-2xl space-y-5 p-7 sm:p-11">
          <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-xs font-medium text-slate-300 tabular-nums">
            <span>{visibleVideos.length} Videos Ready</span>
            <span aria-hidden="true">·</span>
            <span>{bookmarks.length} Bookmarks</span>
            <span aria-hidden="true">·</span>
            <span>{collections.length} Collections</span>
            <span aria-hidden="true">·</span>
            <span className="text-cyan-300">Free &amp; Offline</span>
          </div>

          <h1 className="text-2xl sm:text-4xl font-bold tracking-tight text-white text-balance">
            {resumeHero ? resumeHero.title : 'PSK Video Player — Cinema Without Limits'}
          </h1>

          <p className="text-sm sm:text-base leading-relaxed text-slate-300">
            Local folders, HLS &amp; WebDAV streams, pro SRT/VTT/ASS/TTML subtitles, and 5-band audio DSP.
          </p>

          <div className="flex flex-wrap items-center gap-3 pt-1">
            {resumeHero && (
              <button
                type="button"
                onClick={() => onPlayVideo(resumeHero, recentlyAdded)}
                className="inline-flex min-h-[44px] items-center gap-2 rounded-xl bg-cyan-400 px-5 py-2.5 text-sm font-semibold text-slate-950 hover:bg-cyan-300 transition whitespace-nowrap"
              >
                <Play className="h-4 w-4 fill-current" />
                {resumeHero.positionMs > 0 ? 'Resume Playback' : 'Play Reference Reel'}
              </button>
            )}
            <button
              type="button"
              onClick={onOpenFiles}
              className="inline-flex min-h-[44px] items-center gap-2 rounded-xl border border-white/20 bg-white/10 px-4 py-2.5 text-sm font-medium text-white backdrop-blur-md hover:bg-white/20 transition whitespace-nowrap"
            >
              <FileUp className="h-4 w-4 text-cyan-300" />
              Open Local Videos
            </button>
            <button
              type="button"
              onClick={onOpenFolder}
              className="inline-flex min-h-[44px] items-center gap-2 rounded-xl border border-white/20 bg-white/10 px-4 py-2.5 text-sm font-medium text-white backdrop-blur-md hover:bg-white/20 transition whitespace-nowrap"
            >
              <FolderOpen className="h-4 w-4 text-cyan-300" />
              Pick Folder
            </button>
            <PWAInstallButton />
          </div>
        </div>
      </section>

      <div className="flex items-center justify-between border-b border-slate-200/80 dark:border-white/[0.06] pb-3">
        <h2 className="text-lg font-semibold tracking-tight text-slate-900 dark:text-white">
          Your Library
        </h2>
        <button
          type="button"
          onClick={() => setCustomizeOpen((prev) => !prev)}
          className="inline-flex min-h-[40px] items-center gap-2 rounded-xl px-3 py-2 text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-white/[0.06] transition"
        >
          <Sliders className="h-3.5 w-3.5" />
          Customize Home Sections
        </button>
      </div>

      {customizeOpen && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
              Reorder &amp; Toggle Home Sections
            </h3>
            <button
              type="button"
              onClick={() =>
                onUpdateSettings({
                  homeSectionOrder: [
                    'continueWatching',
                    'recentlyAdded',
                    'favorites',
                    'bookmarks',
                    'collections',
                  ],
                  hiddenHomeSections: [],
                })
              }
              className="text-xs font-medium text-cyan-600 dark:text-cyan-400 hover:underline"
            >
              Reset Default Order
            </button>
          </div>
          <div className="divide-y divide-slate-200/80 dark:divide-white/[0.06]">
            {settings.homeSectionOrder.map((sec, idx) => {
              const isHidden = hiddenSet.has(sec);
              return (
                <div
                  key={sec}
                  className="flex items-center justify-between py-2.5 text-sm"
                >
                  <span className={isHidden ? 'text-slate-400 line-through' : 'text-slate-800 dark:text-slate-100'}>
                    {SECTION_LABELS[sec]}
                  </span>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      aria-label={`Move ${SECTION_LABELS[sec]} up`}
                      disabled={idx === 0}
                      onClick={() =>
                        onUpdateSettings({
                          homeSectionOrder: moveHomeSectionOrder(settings.homeSectionOrder, sec, -1),
                        })
                      }
                      className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-30"
                    >
                      <ArrowUp className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      aria-label={`Move ${SECTION_LABELS[sec]} down`}
                      disabled={idx === settings.homeSectionOrder.length - 1}
                      onClick={() =>
                        onUpdateSettings({
                          homeSectionOrder: moveHomeSectionOrder(settings.homeSectionOrder, sec, 1),
                        })
                      }
                      className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-30"
                    >
                      <ArrowDown className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      aria-label={`Toggle visibility for ${SECTION_LABELS[sec]}`}
                      onClick={() => {
                        const next = isHidden
                          ? settings.hiddenHomeSections.filter((s) => s !== sec)
                          : [...settings.hiddenHomeSections, sec];
                        onUpdateSettings({hiddenHomeSections: next});
                      }}
                      className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                    >
                      {isHidden ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </section>
      )}

      {settings.homeSectionOrder
        .filter((s) => !hiddenSet.has(s))
        .map((sectionId) => {
          if (sectionId === 'continueWatching') {
            return (
              <section key={sectionId} className="space-y-4">
                <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                  Continue Watching
                </h3>
                {continueWatching.length === 0 ? (
                  <p className="text-sm text-slate-500 dark:text-slate-400">
                    Start playing any video and your exact resume point will appear here.
                  </p>
                ) : (
                  <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                    {continueWatching.map((v) => (
                      <VideoCard
                        key={v.id}
                        video={v}
                        onPlay={(item) => onPlayVideo(item, continueWatching)}
                        onShowDetails={onShowDetails}
                        onToggleFavorite={onToggleFavorite}
                        onAddToPlaylist={onAddToPlaylist}
                        onAssignSeries={onAssignSeries}
                        onTogglePrivate={onTogglePrivate}
                        onRename={onRenameVideo}
                        onDelete={onDeleteVideo}
                      />
                    ))}
                  </div>
                )}
              </section>
            );
          }

          if (sectionId === 'recentlyAdded') {
            return (
              <section key={sectionId} className="space-y-4">
                <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                  Recently Added
                </h3>
                <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                  {recentlyAdded.map((v) => (
                    <VideoCard
                      key={v.id}
                      video={v}
                      onPlay={(item) => onPlayVideo(item, recentlyAdded)}
                      onShowDetails={onShowDetails}
                      onToggleFavorite={onToggleFavorite}
                      onAddToPlaylist={onAddToPlaylist}
                      onAssignSeries={onAssignSeries}
                      onTogglePrivate={onTogglePrivate}
                      onRename={onRenameVideo}
                      onDelete={onDeleteVideo}
                    />
                  ))}
                </div>
              </section>
            );
          }

          if (sectionId === 'favorites') {
            return (
              <section key={sectionId} className="space-y-4">
                <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                  Favourites
                </h3>
                {favoriteVideos.length === 0 ? (
                  <p className="text-sm text-slate-500 dark:text-slate-400">
                    Tap the heart icon on any video card or inside the player to pin favourites here.
                  </p>
                ) : (
                  <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                    {favoriteVideos.map((v) => (
                      <VideoCard
                        key={v.id}
                        video={v}
                        onPlay={(item) => onPlayVideo(item, favoriteVideos)}
                        onShowDetails={onShowDetails}
                        onToggleFavorite={onToggleFavorite}
                        onAddToPlaylist={onAddToPlaylist}
                        onAssignSeries={onAssignSeries}
                        onTogglePrivate={onTogglePrivate}
                        onRename={onRenameVideo}
                        onDelete={onDeleteVideo}
                      />
                    ))}
                  </div>
                )}
              </section>
            );
          }

          if (sectionId === 'bookmarks') {
            return (
              <section key={sectionId} className="space-y-4">
                <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                  Saved Bookmarks
                </h3>
                {bookmarks.length === 0 ? (
                  <p className="text-sm text-slate-500 dark:text-slate-400">
                    No bookmarks yet. Add timestamp bookmarks inside the Player Tools drawer.
                  </p>
                ) : (
                  <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                    {bookmarks.map((bm) => {
                      const target = videos.find((v) => v.id === bm.videoId);
                      if (!target) return null;
                      return (
                        <div
                          key={bm.id}
                          className="flex items-center justify-between rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-4 py-3.5 hover:border-cyan-500/40 transition"
                        >
                          <button
                            type="button"
                            onClick={() => onPlayVideo(target, [target], bm.positionMs)}
                            className="min-w-0 flex-1 text-left"
                          >
                            <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-white truncate">
                              <Bookmark className="h-4 w-4 text-amber-400 shrink-0" />
                              <span className="truncate">{bm.label}</span>
                            </div>
                            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 truncate">
                              {target.title}
                            </p>
                          </button>
                          <div className="ml-3 flex items-center gap-2 shrink-0">
                            <span className="font-mono text-xs font-semibold text-cyan-600 dark:text-cyan-400 tabular-nums">
                              {formatTimecode(bm.positionMs)}
                            </span>
                            {onDeleteBookmark && (
                              <button
                                type="button"
                                aria-label={`Remove bookmark ${bm.label}`}
                                onClick={() => onDeleteBookmark(bm.id)}
                                className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/10 hover:text-rose-500"
                              >
                                <X className="h-3.5 w-3.5" />
                              </button>
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </section>
            );
          }

          return (
            <section key={sectionId} className="space-y-4">
              <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                Series &amp; Collections
              </h3>
              <div className="grid gap-5 sm:grid-cols-2">
                {collections.map((col) => {
                  const eps = visibleVideos.filter((v) => v.seriesId === col.id);
                  return (
                    <div
                      key={col.id}
                      className="overflow-hidden rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622]"
                    >
                      <div className="flex flex-col sm:flex-row">
                        {col.coverUrl && (
                          <img
                            src={col.coverUrl}
                            alt={col.title}
                            referrerPolicy="no-referrer"
                            className="h-36 w-full sm:h-auto sm:w-44 object-cover shrink-0"
                          />
                        )}
                        <div className="flex-1 p-5 flex flex-col justify-between gap-4">
                          <div>
                            <div className="flex items-center justify-between gap-2">
                              <h4 className="text-base font-semibold text-slate-900 dark:text-white">
                                {col.title}
                              </h4>
                              <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                                {eps.length} ep
                              </span>
                            </div>
                            <p className="mt-1.5 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                              {col.description}
                            </p>
                          </div>
                          {eps.length > 0 && (
                            <button
                              type="button"
                              onClick={() => onPlayVideo(eps[0], eps)}
                              className="self-start inline-flex min-h-[38px] items-center gap-1.5 rounded-xl bg-cyan-500/15 px-4 py-2 text-xs font-semibold text-cyan-700 dark:text-cyan-300 hover:bg-cyan-500/25 transition"
                            >
                              <Play className="h-3.5 w-3.5 fill-current" /> Play Collection
                            </button>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          );
        })}
    </div>
  );
};

interface VideosViewProps {
  videos: VideoItem[];
  playlists: PlaylistItem[];
  collections: SeriesCollection[];
  excludedFolders: string[];
  settings: PlayerSettings;
  requestedSubTab?: 'all' | 'favorites' | 'playlists' | 'series' | 'history' | null;
  requestedPlaylistId?: string | null;
  onPlayVideo: (video: VideoItem, queue?: VideoItem[]) => void;
  onShowDetails: (video: VideoItem) => void;
  onToggleFavorite: (video: VideoItem) => void;
  onBatchAction: (ids: string[], action: 'favorite' | 'markWatched' | 'markUnwatched' | 'remove') => void;
  onCreatePlaylist: (name: string) => void;
  onRenamePlaylist: (id: string, name: string) => void;
  onDuplicatePlaylist: (id: string) => void;
  onDeletePlaylist: (id: string) => void;
  onReorderPlaylist: (id: string, fromIdx: number, dir: -1 | 1) => void;
  onRemoveFromPlaylist: (playlistId: string, videoId: string) => void;
  onImportM3u: (name: string, rawM3u: string) => void;
  onCreateCollection: (title: string, description: string) => void;
  onDeleteCollection?: (id: string) => void;
  onClearHistory?: () => void;
  onAddToPlaylist: (video: VideoItem) => void;
  onAssignSeries: (video: VideoItem) => void;
  onTogglePrivate: (video: VideoItem) => void;
  onRenameVideo: (video: VideoItem) => void;
  onDeleteVideo: (video: VideoItem) => void;
}

export const VideosView: React.FC<VideosViewProps> = ({
  videos,
  playlists,
  collections,
  excludedFolders,
  settings,
  requestedSubTab,
  requestedPlaylistId,
  onPlayVideo,
  onShowDetails,
  onToggleFavorite,
  onBatchAction,
  onCreatePlaylist,
  onRenamePlaylist,
  onDuplicatePlaylist,
  onDeletePlaylist,
  onReorderPlaylist,
  onRemoveFromPlaylist,
  onImportM3u,
  onCreateCollection,
  onDeleteCollection,
  onClearHistory,
  onAddToPlaylist,
  onAssignSeries,
  onTogglePrivate,
  onRenameVideo,
  onDeleteVideo,
}) => {
  const [subTab, setSubTab] = useState<'all' | 'favorites' | 'playlists' | 'series' | 'history'>(
    requestedSubTab ?? 'all',
  );
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<VideoFilter>('all');
  const [sortBy, setSortBy] = useState<VideoSortBy>('dateAdded');
  const [sortDirection, setSortDirection] = useState<SortDirection>('desc');
  const [layout, setLayout] = useState<VideoLayoutMode>('grid');
  const [selectionMode, setSelectionMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);

  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(
    requestedPlaylistId ?? playlists[0]?.id ?? null,
  );
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [playlistFeedback, setPlaylistFeedback] = useState<string | null>(null);
  const [editingPlaylistId, setEditingPlaylistId] = useState<string | null>(null);
  const [renamePlaylistDraft, setRenamePlaylistDraft] = useState('');

  const [newSeriesTitle, setNewSeriesTitle] = useState('');
  const [seriesFeedback, setSeriesFeedback] = useState<string | null>(null);
  const [m3uImportText, setM3uImportText] = useState('');
  const [m3uStatus, setM3uStatus] = useState<string | null>(null);

  useEffect(() => {
    if (requestedSubTab) setSubTab(requestedSubTab);
  }, [requestedSubTab]);

  useEffect(() => {
    if (requestedPlaylistId) setSelectedPlaylistId(requestedPlaylistId);
  }, [requestedPlaylistId]);

  const filteredVideos = useMemo(
    () =>
      filterAndSortVideos(videos, {
        query,
        filter: subTab === 'favorites' ? 'favorites' : filter,
        sortBy,
        sortDirection,
        excludedFolders,
        shortVideoMaxSeconds: settings.shortVideoMaxSeconds,
      }),
    [videos, query, filter, subTab, sortBy, sortDirection, excludedFolders, settings.shortVideoMaxSeconds],
  );

  const historyVideos = useMemo(
    () =>
      videos
        .filter((v) => !v.isPrivate && v.lastPlayedAt != null)
        .sort((a, b) => (b.lastPlayedAt ?? 0) - (a.lastPlayedAt ?? 0)),
    [videos],
  );

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlaylistId) ?? playlists[0] ?? null;

  function toggleSelect(id: string) {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  }

  return (
    <div className="space-y-6">
      {/* Unified Top Tab Strip */}
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 dark:border-white/[0.08] pb-3">
        <div className="flex flex-wrap items-center gap-1 rounded-xl bg-slate-200/75 dark:bg-slate-900 p-1">
          {(
            [
              ['all', 'All Videos'],
              ['favorites', 'Favourites'],
              ['playlists', 'Playlists'],
              ['series', 'Series & Collections'],
              ['history', 'Playback History'],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              onClick={() => setSubTab(id)}
              className={`min-h-[38px] rounded-lg px-4 py-1.5 text-xs font-semibold transition whitespace-nowrap shrink-0 ${
                subTab === id
                  ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {(subTab === 'all' || subTab === 'favorites') && (
          <button
            type="button"
            onClick={() => {
              setSelectionMode((s) => !s);
              setSelectedIds([]);
            }}
            className={`inline-flex min-h-[40px] items-center gap-1.5 rounded-xl px-4 text-xs font-semibold transition whitespace-nowrap shrink-0 ${
              selectionMode
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-200 dark:border-white/10 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-white/[0.06]'
            }`}
          >
            <CheckSquare className="h-3.5 w-3.5" />
            {selectionMode ? `Selected (${selectedIds.length})` : 'Multi-Select'}
          </button>
        )}

        {subTab === 'history' && historyVideos.length > 0 && onClearHistory && (
          <button
            type="button"
            onClick={onClearHistory}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-rose-500/30 px-4 text-xs font-medium text-rose-500 hover:bg-rose-500/10 transition"
          >
            <Trash2 className="h-3.5 w-3.5" /> Clear History
          </button>
        )}
      </div>

      {/* Multi-Select Batch Action Bar */}
      {selectionMode && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-cyan-500/30 bg-cyan-500/[0.07] px-5 py-3 text-xs">
          <div className="flex items-center gap-3">
            <span className="font-semibold text-cyan-600 dark:text-cyan-300 tabular-nums">
              {selectedIds.length} selected
            </span>
            <button
              type="button"
              onClick={() =>
                setSelectedIds(
                  selectedIds.length === filteredVideos.length ? [] : filteredVideos.map((v) => v.id),
                )
              }
              className="font-medium text-slate-700 dark:text-slate-200 hover:underline"
            >
              {selectedIds.length === filteredVideos.length ? 'Deselect All' : 'Select All'}
            </button>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => {
                const queue = videos.filter((v) => selectedIds.includes(v.id));
                if (queue[0]) onPlayVideo(queue[0], queue);
              }}
              className="rounded-lg bg-cyan-500 px-3.5 py-1.5 font-semibold text-slate-950 disabled:opacity-40"
            >
              Play Queue
            </button>
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => onBatchAction(selectedIds, 'favorite')}
              className="rounded-lg border border-slate-300 dark:border-white/15 px-3 py-1.5 font-medium disabled:opacity-40"
            >
              Toggle Favourite
            </button>
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => onBatchAction(selectedIds, 'markWatched')}
              className="rounded-lg border border-slate-300 dark:border-white/15 px-3 py-1.5 font-medium disabled:opacity-40"
            >
              Mark Watched
            </button>
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => onBatchAction(selectedIds, 'markUnwatched')}
              className="rounded-lg border border-slate-300 dark:border-white/15 px-3 py-1.5 font-medium disabled:opacity-40"
            >
              Mark Unwatched
            </button>
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => {
                onBatchAction(selectedIds, 'remove');
                setSelectedIds([]);
                setSelectionMode(false);
              }}
              className="rounded-lg border border-rose-500/40 px-3 py-1.5 font-medium text-rose-500 disabled:opacity-40"
            >
              Remove
            </button>
          </div>
        </div>
      )}

      {(subTab === 'all' || subTab === 'favorites') && (
        <div className="space-y-5">
          {/* Clean Single-Row Filter & Sort Toolbar */}
          <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
            <div className="relative flex-1 max-w-md">
              <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Filter library by title, codec, or folder..."
                className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] pl-10 pr-4 text-sm text-slate-900 dark:text-white focus:border-cyan-400 focus:outline-none"
              />
            </div>

            <div className="flex flex-wrap items-center gap-2">
              {subTab === 'all' && (
                <select
                  aria-label="Filter videos"
                  value={filter}
                  onChange={(e) => setFilter(e.target.value as VideoFilter)}
                  className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3 text-xs font-medium text-slate-700 dark:text-slate-200"
                >
                  <option value="all">Filter: All Videos</option>
                  <option value="inProgress">Filter: In Progress</option>
                  <option value="unwatched">Filter: Unwatched</option>
                  <option value="favorites">Filter: Favourites</option>
                  <option value="shorts">Filter: Shorts (≤{settings.shortVideoMaxSeconds}s)</option>
                  <option value="hdr">Filter: HDR Only</option>
                </select>
              )}

              <select
                aria-label="Sort videos"
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as VideoSortBy)}
                className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3 text-xs font-medium text-slate-700 dark:text-slate-200"
              >
                <option value="dateAdded">Sort: Date Added</option>
                <option value="title">Sort: Title</option>
                <option value="duration">Sort: Duration</option>
                <option value="size">Sort: File Size</option>
                <option value="lastPlayed">Sort: Last Played</option>
                <option value="fps">Sort: Frame Rate (FPS)</option>
                <option value="progress">Sort: Watch Progress</option>
              </select>

              <button
                type="button"
                aria-label="Toggle sort direction"
                onClick={() => setSortDirection((d) => (d === 'desc' ? 'asc' : 'desc'))}
                className="inline-flex min-h-[40px] items-center gap-1 rounded-xl border border-slate-200 dark:border-white/[0.08] px-3 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap"
              >
                <ArrowUpDown className="h-3.5 w-3.5" /> {sortDirection.toUpperCase()}
              </button>

              <button
                type="button"
                onClick={() =>
                  setLayout((l) => (l === 'grid' ? 'list' : l === 'list' ? 'compact' : 'grid'))
                }
                className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] px-3 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap"
              >
                {layout === 'grid' ? 'List View' : layout === 'list' ? 'Compact View' : 'Grid View'}
              </button>
            </div>
          </div>

          {filteredVideos.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 dark:border-slate-800 p-12 text-center text-sm text-slate-500">
              {subTab === 'favorites'
                ? 'No favourite videos yet. Tap the heart icon on any video to save it here.'
                : 'No videos match your active search or filter.'}
            </div>
          ) : (
            <div
              className={
                layout === 'grid'
                  ? 'grid gap-5 sm:grid-cols-2 lg:grid-cols-3'
                  : 'space-y-3'
              }
            >
              {filteredVideos.map((v) => (
                <VideoCard
                  key={v.id}
                  video={v}
                  layout={layout}
                  selectionMode={selectionMode}
                  isSelected={selectedIds.includes(v.id)}
                  onToggleSelect={toggleSelect}
                  onPlay={(item) => onPlayVideo(item, filteredVideos)}
                  onShowDetails={onShowDetails}
                  onToggleFavorite={onToggleFavorite}
                  onAddToPlaylist={onAddToPlaylist}
                  onAssignSeries={onAssignSeries}
                  onTogglePrivate={onTogglePrivate}
                  onRename={onRenameVideo}
                  onDelete={onDeleteVideo}
                />
              ))}
            </div>
          )}
        </div>
      )}

      {subTab === 'playlists' && (
        <div className="grid gap-6 lg:grid-cols-12">
          <div className="lg:col-span-4 space-y-5">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!newPlaylistName.trim()) {
                  setPlaylistFeedback('Enter a playlist name first.');
                  return;
                }
                onCreatePlaylist(newPlaylistName.trim());
                setPlaylistFeedback(`Created playlist "${newPlaylistName.trim()}".`);
                setNewPlaylistName('');
              }}
              className="flex gap-2"
            >
              <input
                type="text"
                value={newPlaylistName}
                onChange={(e) => {
                  setNewPlaylistName(e.target.value);
                  setPlaylistFeedback(null);
                }}
                placeholder="New playlist name..."
                className="flex-1 min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3.5 text-sm"
              />
              <button
                type="submit"
                className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-cyan-500 px-4 text-xs font-semibold text-slate-950 whitespace-nowrap"
              >
                <Plus className="h-4 w-4" /> Create
              </button>
            </form>
            {playlistFeedback && <p className="text-xs text-cyan-500">{playlistFeedback}</p>}

            <div className="space-y-2">
              {playlists.map((pl) => (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    setSelectedPlaylistId(pl.id);
                    setEditingPlaylistId(null);
                  }}
                  className={`flex w-full items-center justify-between rounded-xl border p-3.5 text-left transition ${
                    selectedPlaylist?.id === pl.id
                      ? 'border-cyan-500 bg-cyan-500/10'
                      : 'border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622]'
                  }`}
                >
                  <div className="min-w-0">
                    <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                      {pl.name}
                    </div>
                    <div className="text-xs text-slate-500 tabular-nums">
                      {pl.videoIds.length} tracks
                    </div>
                  </div>
                  <ListVideo className="h-4 w-4 text-cyan-500 shrink-0" />
                </button>
              ))}
            </div>

            <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-4 space-y-3">
              <div className="text-xs font-semibold text-slate-900 dark:text-white">Import .M3U Playlist</div>
              <textarea
                rows={3}
                value={m3uImportText}
                onChange={(e) => {
                  setM3uImportText(e.target.value);
                  setM3uStatus(null);
                }}
                placeholder={'#EXTM3U\n#EXTINF:120,Stream Title\nhttps://example.com/video.mp4'}
                className="w-full rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] p-2.5 font-mono text-xs"
              />
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const parsed = parseM3uContent(m3uImportText);
                    if (parsed.length === 0) {
                      setM3uStatus('Paste valid #EXTM3U lines or stream URLs first.');
                      return;
                    }
                    onImportM3u(`Imported M3U (${parsed.length})`, m3uImportText);
                    setM3uStatus(`Imported ${parsed.length} playlist tracks.`);
                    setM3uImportText('');
                  }}
                  className="rounded-xl bg-slate-900 dark:bg-slate-800 px-3.5 py-2 text-xs font-medium text-white hover:bg-slate-700"
                >
                  Import M3U Entries
                </button>
                <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/10 px-3 py-2 text-xs font-medium hover:bg-slate-100 dark:hover:bg-white/[0.06]">
                  <Upload className="h-3.5 w-3.5" /> Load .m3u File
                  <input
                    type="file"
                    accept=".m3u,.m3u8"
                    className="sr-only"
                    onChange={(e) => {
                      const file = e.target.files?.[0];
                      e.target.value = '';
                      if (!file) return;
                      void file.text().then((raw) => {
                        const parsed = parseM3uContent(raw);
                        if (parsed.length === 0) {
                          setM3uStatus('No playable entries found in .m3u file.');
                          return;
                        }
                        onImportM3u(file.name.replace(/\.(m3u8?)$/i, ''), raw);
                        setM3uStatus(`Imported ${parsed.length} tracks from ${file.name}.`);
                      });
                    }}
                  />
                </label>
              </div>
              {m3uStatus && <p className="text-xs text-cyan-500">{m3uStatus}</p>}
            </div>
          </div>

          <div className="lg:col-span-8">
            {selectedPlaylist ? (
              <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-5">
                <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-200 dark:border-white/[0.08] pb-4">
                  {editingPlaylistId === selectedPlaylist.id ? (
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        if (renamePlaylistDraft.trim()) {
                          onRenamePlaylist(selectedPlaylist.id, renamePlaylistDraft.trim());
                        }
                        setEditingPlaylistId(null);
                      }}
                      className="flex items-center gap-2"
                    >
                      <input
                        type="text"
                        autoFocus
                        value={renamePlaylistDraft}
                        onChange={(e) => setRenamePlaylistDraft(e.target.value)}
                        aria-label="Edit playlist name"
                        className="min-h-[38px] rounded-xl border border-cyan-500/50 bg-slate-50 dark:bg-[#0B101A] px-3 text-sm"
                      />
                      <button
                        type="submit"
                        className="min-h-[38px] rounded-xl bg-cyan-500 px-3.5 text-xs font-semibold text-slate-950"
                      >
                        Save
                      </button>
                      <button
                        type="button"
                        onClick={() => setEditingPlaylistId(null)}
                        className="min-h-[38px] rounded-xl border border-slate-200 dark:border-slate-700 px-3 text-xs"
                      >
                        Cancel
                      </button>
                    </form>
                  ) : (
                    <div>
                      <h3 className="text-lg font-semibold text-slate-900 dark:text-white">
                        {selectedPlaylist.name}
                      </h3>
                      <p className="text-xs text-slate-500 tabular-nums">
                        {selectedPlaylist.videoIds.length} queued items
                      </p>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        const queue = selectedPlaylist.videoIds
                          .map((id) => videos.find((v) => v.id === id))
                          .filter((v): v is VideoItem => Boolean(v));
                        if (!queue[0]) {
                          setPlaylistFeedback('Add videos to this playlist before playing.');
                          return;
                        }
                        onPlayVideo(queue[0], queue);
                      }}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl bg-cyan-500 px-4 text-xs font-semibold text-slate-950"
                    >
                      <Play className="h-3.5 w-3.5 fill-current" /> Play All
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        const queue = selectedPlaylist.videoIds
                          .map((id) => videos.find((v) => v.id === id))
                          .filter((v): v is VideoItem => Boolean(v));
                        if (!queue[0]) {
                          setPlaylistFeedback('Add videos to this playlist before shuffling.');
                          return;
                        }
                        const shuffled = [...queue].sort(() => Math.random() - 0.5);
                        onPlayVideo(shuffled[0], shuffled);
                      }}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 text-xs font-medium"
                    >
                      <Shuffle className="h-3.5 w-3.5" /> Shuffle
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onDuplicatePlaylist(selectedPlaylist.id);
                        setPlaylistFeedback(`Duplicated "${selectedPlaylist.name}".`);
                      }}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 text-xs font-medium"
                    >
                      <Copy className="h-3.5 w-3.5" /> Duplicate
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        if (selectedPlaylist.videoIds.length === 0) {
                          setPlaylistFeedback('Playlist is empty — add tracks before exporting.');
                          return;
                        }
                        const m3u = exportPlaylistToM3u(selectedPlaylist, videos);
                        const blob = new Blob([m3u], {type: 'audio/x-mpegurl'});
                        const url = URL.createObjectURL(blob);
                        const a = document.createElement('a');
                        a.href = url;
                        a.download = `${selectedPlaylist.name}.m3u`;
                        document.body.appendChild(a);
                        a.click();
                        a.remove();
                        URL.revokeObjectURL(url);
                        setPlaylistFeedback(`Exported "${selectedPlaylist.name}.m3u".`);
                      }}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 text-xs font-medium"
                    >
                      <Download className="h-3.5 w-3.5" /> Export M3U
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setEditingPlaylistId(selectedPlaylist.id);
                        setRenamePlaylistDraft(selectedPlaylist.name);
                      }}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 text-xs font-medium"
                    >
                      <Edit3 className="h-3.5 w-3.5" /> Rename
                    </button>
                    <button
                      type="button"
                      onClick={() => onDeletePlaylist(selectedPlaylist.id)}
                      className="min-h-[38px] rounded-xl border border-rose-500/30 px-3 text-xs font-medium text-rose-500"
                    >
                      Delete
                    </button>
                  </div>
                </div>

                {selectedPlaylist.videoIds.length === 0 ? (
                  <p className="text-sm text-slate-500 py-4">
                    This playlist is empty. Add videos via any card&apos;s &ldquo;Add to Playlist&rdquo; menu.
                  </p>
                ) : (
                  <div className="divide-y divide-slate-200 dark:divide-white/[0.06]">
                    {selectedPlaylist.videoIds.map((vidId, idx) => {
                      const item = videos.find((v) => v.id === vidId);
                      if (!item) return null;
                      return (
                        <div key={`${vidId}_${idx}`} className="flex items-center justify-between gap-3 py-3">
                          <button
                            type="button"
                            onClick={() => {
                              const queue = selectedPlaylist.videoIds
                                .map((id) => videos.find((v) => v.id === id))
                                .filter((v): v is VideoItem => Boolean(v));
                              onPlayVideo(item, queue);
                            }}
                            className="min-w-0 flex-1 text-left text-sm font-medium text-slate-900 dark:text-slate-100 hover:text-cyan-400 truncate"
                          >
                            {idx + 1}. {item.title}
                          </button>
                          <div className="flex items-center gap-1 shrink-0">
                            <button
                              type="button"
                              aria-label="Move track up"
                              disabled={idx === 0}
                              onClick={() => onReorderPlaylist(selectedPlaylist.id, idx, -1)}
                              className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-30"
                            >
                              <ArrowUp className="h-4 w-4" />
                            </button>
                            <button
                              type="button"
                              aria-label="Move track down"
                              disabled={idx === selectedPlaylist.videoIds.length - 1}
                              onClick={() => onReorderPlaylist(selectedPlaylist.id, idx, 1)}
                              className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-30"
                            >
                              <ArrowDown className="h-4 w-4" />
                            </button>
                            <button
                              type="button"
                              aria-label="Remove track from playlist"
                              onClick={() => onRemoveFromPlaylist(selectedPlaylist.id, vidId)}
                              className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-500/10"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            ) : (
              <p className="text-sm text-slate-500">Create or select a playlist.</p>
            )}
          </div>
        </div>
      )}

      {subTab === 'series' && (
        <div className="space-y-6">
          <div className="space-y-2">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!newSeriesTitle.trim()) {
                  setSeriesFeedback('Enter a series or collection title first.');
                  return;
                }
                const title = newSeriesTitle.trim();
                onCreateCollection(title, 'Custom series collection');
                setSeriesFeedback(`Created series "${title}".`);
                setNewSeriesTitle('');
              }}
              className="flex max-w-md gap-2"
            >
              <input
                type="text"
                value={newSeriesTitle}
                onChange={(e) => {
                  setNewSeriesTitle(e.target.value);
                  setSeriesFeedback(null);
                }}
                placeholder="New Series / Collection title..."
                className="flex-1 min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3.5 text-sm"
              />
              <button
                type="submit"
                className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-cyan-500 px-4 text-xs font-semibold text-slate-950 whitespace-nowrap"
              >
                <Plus className="h-4 w-4" /> Add Series
              </button>
            </form>
            {seriesFeedback && <p className="text-xs text-cyan-500">{seriesFeedback}</p>}
          </div>

          <div className="space-y-5">
            {collections.map((col) => {
              const seasons = groupSeriesEpisodes(videos, col.id);
              const seasonNumbers = Object.keys(seasons).map(Number).sort((a, b) => a - b);
              const allEps = seasonNumbers.flatMap((n) => seasons[n]);
              return (
                <div
                  key={col.id}
                  className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-5"
                >
                  <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 dark:border-white/[0.08] pb-4">
                    <div>
                      <h3 className="text-base font-semibold text-slate-900 dark:text-white">{col.title}</h3>
                      <p className="text-xs text-slate-500">{col.description}</p>
                    </div>
                    <div className="flex items-center gap-2">
                      {allEps.length > 0 && (
                        <button
                          type="button"
                          onClick={() => onPlayVideo(allEps[0], allEps)}
                          className="inline-flex min-h-[36px] items-center gap-1.5 rounded-xl bg-cyan-500 px-3.5 text-xs font-semibold text-slate-950"
                        >
                          <Play className="h-3.5 w-3.5 fill-current" /> Play Series
                        </button>
                      )}
                      {onDeleteCollection && (
                        <button
                          type="button"
                          onClick={() => onDeleteCollection(col.id)}
                          className="min-h-[36px] rounded-xl border border-rose-500/30 px-3 text-xs font-medium text-rose-500"
                        >
                          Delete Series
                        </button>
                      )}
                    </div>
                  </div>
                  {seasonNumbers.length === 0 ? (
                    <p className="text-xs text-slate-500">
                      Assign episodes via any video&apos;s menu (&ldquo;Set Series / Episode&rdquo;).
                    </p>
                  ) : (
                    seasonNumbers.map((sNum) => (
                      <div key={sNum} className="space-y-3">
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-semibold text-cyan-600 dark:text-cyan-400">
                            Season {sNum}
                          </span>
                          <button
                            type="button"
                            onClick={() => seasons[sNum][0] && onPlayVideo(seasons[sNum][0], seasons[sNum])}
                            className="text-xs font-medium text-cyan-600 dark:text-cyan-400 hover:underline"
                          >
                            Play Season {sNum}
                          </button>
                        </div>
                        <div className="grid gap-3 sm:grid-cols-2">
                          {seasons[sNum].map((ep) => (
                            <button
                              key={ep.id}
                              type="button"
                              onClick={() => onPlayVideo(ep, seasons[sNum])}
                              className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/[0.08] p-3.5 text-left hover:border-cyan-500/40"
                            >
                              <div className="min-w-0">
                                <div className="truncate text-sm font-medium text-slate-900 dark:text-white">
                                  {formatSeasonEpisode(ep.seasonNumber, ep.episodeNumber)} · {ep.title}
                                </div>
                                <div className="text-xs text-slate-500 tabular-nums">
                                  {formatTimecode(ep.durationMs)}
                                </div>
                              </div>
                              <Play className="h-4 w-4 text-cyan-500 shrink-0" />
                            </button>
                          ))}
                        </div>
                      </div>
                    ))
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      {subTab === 'history' && (
        <div className="space-y-4">
          <div className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
            <History className="h-5 w-5 text-cyan-500" /> Recently Played History
          </div>
          {historyVideos.length === 0 ? (
            <p className="text-sm text-slate-500">Play any video to populate your watch history timeline.</p>
          ) : (
            <div className="space-y-3">
              {historyVideos.map((v) => (
                <VideoCard
                  key={v.id}
                  video={v}
                  layout="list"
                  onPlay={(item) => onPlayVideo(item, historyVideos)}
                  onShowDetails={onShowDetails}
                  onToggleFavorite={onToggleFavorite}
                  onAddToPlaylist={onAddToPlaylist}
                  onAssignSeries={onAssignSeries}
                  onTogglePrivate={onTogglePrivate}
                  onRename={onRenameVideo}
                  onDelete={onDeleteVideo}
                />
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};

interface FoldersViewProps {
  videos: VideoItem[];
  excludedFolders: string[];
  vaultPinHash: string | null;
  requestedFolderPath?: string | null;
  onPlayVideo: (video: VideoItem, queue?: VideoItem[]) => void;
  onShowDetails?: (video: VideoItem) => void;
  onToggleExcludeFolder: (path: string) => void;
  onSetVaultPinHash: (hash: string) => void;
  onTogglePrivate: (video: VideoItem) => void;
  onOpenFolder: () => void;
}

export const FoldersView: React.FC<FoldersViewProps> = ({
  videos,
  excludedFolders,
  vaultPinHash,
  requestedFolderPath,
  onPlayVideo,
  onShowDetails,
  onToggleExcludeFolder,
  onSetVaultPinHash,
  onTogglePrivate,
  onOpenFolder,
}) => {
  const [selectedFolder, setSelectedFolder] = useState<string | null>(requestedFolderPath ?? null);
  const [folderQuery, setFolderQuery] = useState('');
  const [showVault, setShowVault] = useState(false);
  const [vaultUnlocked, setVaultUnlocked] = useState(false);
  const [changingPin, setChangingPin] = useState(false);
  const [pinInput, setPinInput] = useState('');
  const [pinError, setPinError] = useState<string | null>(null);
  const [pinNotice, setPinNotice] = useState<string | null>(null);

  useEffect(() => {
    if (requestedFolderPath) {
      setShowVault(false);
      setSelectedFolder(requestedFolderPath);
    }
  }, [requestedFolderPath]);

  const folders = useMemo(() => aggregateFolders(videos, excludedFolders), [videos, excludedFolders]);
  const privateVideos = useMemo(() => videos.filter((v) => v.isPrivate), [videos]);

  const folderVideos = useMemo(() => {
    if (!selectedFolder) return [];
    const q = folderQuery.trim().toLowerCase();
    return videos.filter(
      (v) =>
        !v.isPrivate &&
        v.folderPath === selectedFolder &&
        (!q || v.title.toLowerCase().includes(q) || v.fileName.toLowerCase().includes(q)),
    );
  }, [videos, selectedFolder, folderQuery]);

  async function handlePinSubmit(e: React.FormEvent) {
    e.preventDefault();
    setPinError(null);
    setPinNotice(null);
    if (!isValidPinFormat(pinInput)) {
      setPinError('Enter a 4 to 8 digit PIN');
      return;
    }
    if (!vaultPinHash || changingPin) {
      const h = await hashPin(pinInput);
      onSetVaultPinHash(h);
      setVaultUnlocked(true);
      setChangingPin(false);
      setPinInput('');
      setPinNotice('Vault PIN updated securely.');
      return;
    }
    const ok = await verifyPin(pinInput, vaultPinHash);
    if (ok) {
      setVaultUnlocked(true);
      setPinInput('');
    } else {
      setPinError('Incorrect Private Vault PIN');
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 dark:border-white/[0.08] pb-3">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => {
              setShowVault(false);
              setSelectedFolder(null);
            }}
            className={`min-h-[40px] rounded-xl px-4 py-2 text-xs font-semibold transition ${
              !showVault
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-200 dark:border-white/10 text-slate-600 dark:text-slate-300'
            }`}
          >
            Folders ({folders.filter((f) => !f.isExcluded).length})
          </button>
          <button
            type="button"
            onClick={() => setShowVault(true)}
            className={`inline-flex min-h-[40px] items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-semibold transition ${
              showVault
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-200 dark:border-white/10 text-slate-600 dark:text-slate-300'
            }`}
          >
            <Lock className="h-3.5 w-3.5" /> Private Vault ({privateVideos.length})
          </button>
        </div>

        <button
          type="button"
          onClick={onOpenFolder}
          className="inline-flex min-h-[40px] items-center gap-2 rounded-xl border border-slate-200 dark:border-white/10 px-4 py-2 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
        >
          <FolderOpen className="h-4 w-4 text-cyan-500" /> Scan Device Folder
        </button>
      </div>

      {showVault ? (
        <section className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6">
          {!vaultUnlocked || changingPin ? (
            <form onSubmit={(e) => void handlePinSubmit(e)} className="mx-auto max-w-sm space-y-4 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                {changingPin ? <KeyRound className="h-6 w-6" /> : <Lock className="h-6 w-6" />}
              </div>
              <h3 className="text-lg font-semibold text-slate-900 dark:text-white">
                {changingPin
                  ? 'Set New Vault PIN'
                  : vaultPinHash
                    ? 'Unlock Private Vault'
                    : 'Create Private Vault PIN'}
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {changingPin
                  ? 'Enter a new 4–8 digit PIN to replace your current vault PIN.'
                  : vaultPinHash
                    ? 'Enter your 4–8 digit PIN to access hidden private videos.'
                    : 'Set a 4–8 digit PIN hashed with SHA-256 to guard private clips.'}
              </p>
              <input
                type="password"
                inputMode="numeric"
                value={pinInput}
                onChange={(e) => setPinInput(e.target.value)}
                placeholder="4–8 digit PIN"
                className="w-full min-h-[44px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-4 text-center font-mono text-base tracking-widest"
              />
              {pinError && <p className="text-xs font-medium text-rose-500">{pinError}</p>}
              <div className="flex gap-2">
                {changingPin && (
                  <button
                    type="button"
                    onClick={() => {
                      setChangingPin(false);
                      setPinInput('');
                      setPinError(null);
                    }}
                    className="flex-1 min-h-[44px] rounded-xl border border-slate-200 dark:border-slate-700 text-sm font-medium"
                  >
                    Cancel
                  </button>
                )}
                <button
                  type="submit"
                  className="flex-1 min-h-[44px] rounded-xl bg-cyan-500 font-semibold text-sm text-slate-950"
                >
                  {changingPin ? 'Save New PIN' : vaultPinHash ? 'Unlock Vault' : 'Save PIN & Open Vault'}
                </button>
              </div>
            </form>
          ) : (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                    Unlocked Private Vault ({privateVideos.length})
                  </h3>
                  {pinNotice && <p className="text-xs text-emerald-500">{pinNotice}</p>}
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      setChangingPin(true);
                      setPinInput('');
                    }}
                    className="inline-flex min-h-[36px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 py-1.5 text-xs font-medium"
                  >
                    <KeyRound className="h-3.5 w-3.5" /> Change PIN
                  </button>
                  <button
                    type="button"
                    onClick={() => setVaultUnlocked(false)}
                    className="inline-flex min-h-[36px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-3 py-1.5 text-xs font-medium"
                  >
                    <Lock className="h-3.5 w-3.5" /> Lock Vault
                  </button>
                </div>
              </div>
              {privateVideos.length === 0 ? (
                <p className="text-sm text-slate-500">
                  No videos in Private Vault. Move any video here from its card menu.
                </p>
              ) : (
                <div className="grid gap-3 sm:grid-cols-2">
                  {privateVideos.map((v) => (
                    <div
                      key={v.id}
                      className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/[0.08] p-3.5"
                    >
                      <button
                        type="button"
                        onClick={() => onPlayVideo(v, privateVideos)}
                        className="min-w-0 flex-1 text-left"
                      >
                        <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                          {v.title}
                        </div>
                        <div className="text-xs text-slate-500 tabular-nums">
                          {formatTimecode(v.durationMs)} · {formatFileSize(v.sizeBytes)}
                        </div>
                      </button>
                      <div className="ml-2 flex items-center gap-1">
                        {onShowDetails && (
                          <button
                            type="button"
                            aria-label={`Details for ${v.title}`}
                            onClick={() => onShowDetails(v)}
                            className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                          >
                            <Info className="h-4 w-4" />
                          </button>
                        )}
                        <button
                          type="button"
                          aria-label={`Restore ${v.title} from vault`}
                          onClick={() => onTogglePrivate(v)}
                          className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                        >
                          <Unlock className="h-4 w-4" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </section>
      ) : selectedFolder ? (
        <section className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <button
              type="button"
              onClick={() => setSelectedFolder(null)}
              className="text-sm font-semibold text-cyan-600 dark:text-cyan-400 hover:underline"
            >
              ← All Folders / {selectedFolder}
            </button>
            <input
              type="search"
              value={folderQuery}
              onChange={(e) => setFolderQuery(e.target.value)}
              placeholder="Filter folder videos..."
              className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] px-3.5 text-xs"
            />
          </div>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {folderVideos.map((v) => (
              <div
                key={v.id}
                className="flex items-center justify-between rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-4"
              >
                <button
                  type="button"
                  onClick={() => onPlayVideo(v, folderVideos)}
                  className="min-w-0 flex-1 text-left"
                >
                  <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                    {v.title}
                  </div>
                  <div className="text-xs text-slate-500 tabular-nums">
                    {formatTimecode(v.durationMs)} · {formatFileSize(v.sizeBytes)}
                  </div>
                </button>
                <div className="ml-2 flex items-center gap-1 shrink-0">
                  {onShowDetails && (
                    <button
                      type="button"
                      aria-label={`Details for ${v.title}`}
                      onClick={() => onShowDetails(v)}
                      className="rounded-lg p-2 text-slate-400 hover:text-cyan-400"
                    >
                      <Info className="h-4 w-4" />
                    </button>
                  )}
                  <button
                    type="button"
                    aria-label={`Play ${v.title}`}
                    onClick={() => onPlayVideo(v, folderVideos)}
                    className="rounded-lg p-2 text-cyan-500 hover:bg-cyan-500/10"
                  >
                    <Play className="h-4 w-4" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        </section>
      ) : (
        <div className="space-y-4">
          {folders.filter((f) => !f.isExcluded).length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 dark:border-slate-800 p-10 text-center space-y-3">
              <p className="text-sm text-slate-500">
                No visible folders. Restore excluded folders below or scan a device folder.
              </p>
              <button
                type="button"
                onClick={onOpenFolder}
                className="inline-flex min-h-[40px] items-center gap-2 rounded-xl bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950"
              >
                <FolderOpen className="h-4 w-4" /> Scan Device Folder
              </button>
            </div>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {folders
                .filter((f) => !f.isExcluded)
                .map((f) => (
                  <div
                    key={f.path}
                    className="flex items-center justify-between rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-4"
                  >
                    <button
                      type="button"
                      onClick={() => setSelectedFolder(f.path)}
                      className="flex min-w-0 flex-1 items-center gap-3.5 text-left"
                    >
                      <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-cyan-500/10 text-cyan-500">
                        <Folder className="h-5 w-5" />
                      </div>
                      <div className="min-w-0">
                        <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                          {f.name}
                        </div>
                        <div className="text-xs text-slate-500 tabular-nums">
                          {f.videoCount} videos · {formatFileSize(f.totalSizeBytes)} ·{' '}
                          {formatDurationCompact(f.totalDurationMs)}
                        </div>
                      </div>
                    </button>
                    <button
                      type="button"
                      aria-label={`Hide folder ${f.name}`}
                      onClick={() => onToggleExcludeFolder(f.path)}
                      className="ml-2 rounded-lg p-2 text-slate-400 hover:text-rose-500"
                      title="Exclude folder"
                    >
                      <EyeOff className="h-4 w-4" />
                    </button>
                  </div>
                ))}
            </div>
          )}

          {excludedFolders.length > 0 && (
            <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-4 space-y-2">
              <div className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Excluded Folders ({excludedFolders.length})
              </div>
              <div className="flex flex-wrap gap-2">
                {excludedFolders.map((path) => (
                  <button
                    key={path}
                    type="button"
                    onClick={() => onToggleExcludeFolder(path)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 dark:border-slate-700 px-3 py-1.5 text-xs hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    Restore {path}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

interface OnlineViewProps {
  settings: PlayerSettings;
  shares: NetworkShareConfig[];
  streamHistory: StreamHistoryItem[];
  onPlayStream: (url: string, title: string, authHeader?: string) => void;
  onClearStreamHistory?: () => void;
  onAddShare: (share: NetworkShareConfig) => void;
  onDeleteShare: (id: string) => void;
}

export const OnlineView: React.FC<OnlineViewProps> = ({
  settings,
  shares,
  streamHistory,
  onPlayStream,
  onClearStreamHistory,
  onAddShare,
  onDeleteShare,
}) => {
  const [subTab, setSubTab] = useState<'streams' | 'webdav' | 'subtitles' | 'metadata'>('streams');
  const [streamUrl, setStreamUrl] = useState('');
  const [streamTitle, setStreamTitle] = useState('');
  const [authUser, setAuthUser] = useState('');
  const [authPass, setAuthPass] = useState('');
  const [urlError, setUrlError] = useState<string | null>(null);

  const [shareName, setShareName] = useState('');
  const [shareUrl, setShareUrl] = useState('');
  const [shareUser, setShareUser] = useState('');
  const [shareSecret, setShareSecret] = useState('');
  const [shareStatus, setShareStatus] = useState<string | null>(null);
  const [webDavXmlInput, setWebDavXmlInput] = useState('');
  const [webDavEntries, setWebDavEntries] = useState<ReturnType<typeof parseWebDavPropfindXml>>([]);
  const [webDavStatus, setWebDavStatus] = useState<string | null>(null);
  const [decryptedNote, setDecryptedNote] = useState<string | null>(null);

  const [omdbQuery, setOmdbQuery] = useState('');
  const [omdbResult, setOmdbResult] = useState<ReturnType<typeof mapOmdbResponse>>(null);
  const [omdbStatus, setOmdbStatus] = useState<string | null>(null);

  const [parsedSubTrack, setParsedSubTrack] = useState<SubtitleTrack | null>(null);

  function handleLaunchStream(e: React.FormEvent) {
    e.preventDefault();
    const check = validateStreamUrl(streamUrl);
    if (!check.valid) {
      setUrlError(check.error ?? 'Invalid stream URL');
      return;
    }
    setUrlError(null);
    const header = authUser ? buildBasicAuthHeader(authUser, authPass) : undefined;
    onPlayStream(streamUrl.trim(), streamTitle.trim() || 'Network Stream', header);
  }

  async function handleSaveShare(e: React.FormEvent) {
    e.preventDefault();
    setShareStatus(null);
    if (!shareName.trim()) {
      setShareStatus('Enter a share name first.');
      return;
    }
    const urlCheck = validateStreamUrl(shareUrl);
    if (!urlCheck.valid) {
      setShareStatus(urlCheck.error ?? 'Enter a valid http:// or https:// WebDAV URL.');
      return;
    }
    let encryptedSecret: string | undefined;
    if (shareSecret) {
      encryptedSecret = await encryptVaultSecret(shareSecret, 'psk-share-local-key');
    }
    onAddShare({
      id: `sh_${Date.now()}`,
      name: shareName.trim(),
      protocol: 'webdav',
      url: shareUrl.trim(),
      username: shareUser.trim() || undefined,
      encryptedSecret,
      createdAt: Date.now(),
    });
    setShareStatus(`Saved encrypted share "${shareName.trim()}".`);
    setShareName('');
    setShareUrl('');
    setShareUser('');
    setShareSecret('');
  }

  async function handleOmdbLookup(e: React.FormEvent) {
    e.preventDefault();
    if (!omdbQuery.trim()) {
      setOmdbStatus('Enter a movie or series title to search.');
      return;
    }
    if (!settings.omdbApiKey.trim()) {
      setOmdbStatus('Add your own free OMDb key in Settings to enable optional metadata lookup.');
      return;
    }
    try {
      setOmdbStatus('Fetching metadata...');
      const res = await fetch(
        `https://www.omdbapi.com/?t=${encodeURIComponent(omdbQuery.trim())}&apikey=${encodeURIComponent(settings.omdbApiKey.trim())}`,
      );
      const data = (await res.json()) as Record<string, unknown>;
      const mapped = mapOmdbResponse(data);
      if (!mapped) {
        setOmdbStatus('No OMDb match found');
      } else {
        setOmdbResult(mapped);
        setOmdbStatus(null);
      }
    } catch (err) {
      setOmdbStatus(err instanceof Error ? err.message : 'Lookup failed');
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap gap-1 rounded-xl bg-slate-200/75 dark:bg-slate-900 p-1 w-fit">
        {(
          [
            ['streams', 'Network Streams'],
            ['webdav', 'Encrypted WebDAV Shares'],
            ['subtitles', 'Subtitles Parser'],
            ['metadata', 'Cast & Metadata'],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            onClick={() => setSubTab(id)}
            className={`min-h-[38px] rounded-lg px-4 py-1.5 text-xs font-semibold transition whitespace-nowrap ${
              subTab === id
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {subTab === 'streams' && (
        <div className="grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={handleLaunchStream}
            className="lg:col-span-7 rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4"
          >
            <div className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
              <Globe className="h-5 w-5 text-cyan-500" /> Open HTTP / HTTPS / HLS Stream
            </div>
            <div className="space-y-3 text-sm">
              <input
                type="text"
                inputMode="url"
                value={streamUrl}
                onChange={(e) => {
                  setStreamUrl(e.target.value);
                  setUrlError(null);
                }}
                placeholder="https://example.com/movie.mp4 or .m3u8"
                className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5"
              />
              <input
                type="text"
                value={streamTitle}
                onChange={(e) => setStreamTitle(e.target.value)}
                placeholder="Stream display title (optional)"
                className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5"
              />
              <div className="grid grid-cols-2 gap-3">
                <input
                  type="text"
                  value={authUser}
                  onChange={(e) => setAuthUser(e.target.value)}
                  placeholder="Basic Auth username (optional)"
                  className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3 text-xs"
                />
                <input
                  type="password"
                  value={authPass}
                  onChange={(e) => setAuthPass(e.target.value)}
                  placeholder="Basic Auth password (optional)"
                  className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3 text-xs"
                />
              </div>
              {urlError && <p className="text-xs font-medium text-rose-500">{urlError}</p>}
              <button
                type="submit"
                className="inline-flex min-h-[44px] items-center gap-2 rounded-xl bg-cyan-500 px-5 text-sm font-semibold text-slate-950"
              >
                <Play className="h-4 w-4 fill-current" /> Play Stream
              </button>
            </div>
          </form>

          <div className="lg:col-span-5 rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-3">
            <div className="flex items-center justify-between">
              <div className="text-sm font-semibold text-slate-900 dark:text-white">Recent Stream URLs</div>
              {streamHistory.length > 0 && onClearStreamHistory && (
                <button
                  type="button"
                  onClick={onClearStreamHistory}
                  className="text-xs text-rose-500 hover:underline"
                >
                  Clear
                </button>
              )}
            </div>
            {streamHistory.length === 0 ? (
              <p className="text-xs text-slate-500">Opened network streams are saved here for 1-tap replay.</p>
            ) : (
              <div className="space-y-2">
                {streamHistory.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => onPlayStream(item.url, item.title, item.authHeader)}
                    className="flex w-full items-center justify-between rounded-xl border border-slate-200 dark:border-white/[0.08] p-3 text-left hover:border-cyan-500/40"
                  >
                    <div className="min-w-0">
                      <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                        {item.title}
                      </div>
                      <div className="truncate font-mono text-[11px] text-slate-500">{item.url}</div>
                    </div>
                    <Link2 className="ml-2 h-4 w-4 text-cyan-500 shrink-0" />
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'webdav' && (
        <div className="grid gap-6 lg:grid-cols-2">
          <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4">
            <div className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
              <Server className="h-5 w-5 text-cyan-500" /> Save AES-256-GCM Encrypted Share
            </div>
            <form onSubmit={(e) => void handleSaveShare(e)} className="space-y-3 text-sm">
              <input
                type="text"
                value={shareName}
                onChange={(e) => setShareName(e.target.value)}
                placeholder="Share Name (e.g. Home NAS)"
                className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5"
              />
              <input
                type="text"
                inputMode="url"
                value={shareUrl}
                onChange={(e) => setShareUrl(e.target.value)}
                placeholder="https://nas.local/webdav/movies"
                className="w-full min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5"
              />
              <div className="grid grid-cols-2 gap-3">
                <input
                  type="text"
                  value={shareUser}
                  onChange={(e) => setShareUser(e.target.value)}
                  placeholder="Username (optional)"
                  className="min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5 text-xs"
                />
                <input
                  type="password"
                  value={shareSecret}
                  onChange={(e) => setShareSecret(e.target.value)}
                  placeholder="Password / Token"
                  className="min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5 text-xs"
                />
              </div>
              {shareStatus && <p className="text-xs text-cyan-500">{shareStatus}</p>}
              <button
                type="submit"
                className="min-h-[42px] rounded-xl bg-cyan-500 px-4 text-xs font-semibold text-slate-950"
              >
                Save Encrypted Share
              </button>
            </form>

            {shares.map((s) => (
              <div
                key={s.id}
                className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/[0.08] p-3 text-xs"
              >
                <div className="min-w-0">
                  <div className="font-semibold text-slate-900 dark:text-white">{s.name}</div>
                  <div className="truncate font-mono text-slate-500">{s.url}</div>
                </div>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => onPlayStream(s.url, s.name)}
                    className="rounded-lg bg-cyan-500/15 px-2.5 py-1 font-medium text-cyan-400"
                  >
                    Open
                  </button>
                  {s.encryptedSecret && (
                    <button
                      type="button"
                      onClick={() =>
                        void decryptVaultSecret(s.encryptedSecret!, 'psk-share-local-key')
                          .then((plain) =>
                            setDecryptedNote(
                              `Verified AES-256-GCM secret (${plain.length} chars) for ${s.name}`,
                            ),
                          )
                          .catch(() => setDecryptedNote(`Unable to decrypt key for ${s.name}`))
                      }
                      className="rounded-lg bg-slate-100 dark:bg-slate-800 px-2.5 py-1"
                    >
                      Verify Key
                    </button>
                  )}
                  <button
                    type="button"
                    aria-label={`Delete share ${s.name}`}
                    onClick={() => onDeleteShare(s.id)}
                    className="rounded-lg p-1.5 text-rose-500"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            ))}
            {decryptedNote && <p className="text-xs text-emerald-500">{decryptedNote}</p>}
          </div>

          <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-3">
            <div className="text-sm font-semibold text-slate-900 dark:text-white">
              WebDAV PROPFIND XML Parser
            </div>
            <textarea
              rows={5}
              value={webDavXmlInput}
              onChange={(e) => {
                setWebDavXmlInput(e.target.value);
                setWebDavStatus(null);
              }}
              placeholder="Paste WebDAV multistatus PROPFIND XML response to parse files..."
              className="w-full rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] p-3 font-mono text-xs"
            />
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => {
                  if (!webDavXmlInput.trim()) {
                    setWebDavEntries([]);
                    setWebDavStatus('Paste a WebDAV PROPFIND XML response or load the sample XML first.');
                    return;
                  }
                  const entries = parseWebDavPropfindXml(webDavXmlInput);
                  setWebDavEntries(entries);
                  setWebDavStatus(
                    entries.length > 0
                      ? `Parsed ${entries.length} WebDAV entry(s).`
                      : 'No WebDAV <response> entries found in XML.',
                  );
                }}
                className="rounded-xl bg-slate-900 dark:bg-slate-800 px-4 py-2 text-xs font-medium text-white hover:bg-slate-700"
              >
                Parse WebDAV Entries
              </button>
              <button
                type="button"
                onClick={() => {
                  setWebDavXmlInput(
                    `<d:multistatus xmlns:d="DAV:">\n  <d:response>\n    <d:href>/webdav/Movies/</d:href>\n    <d:propstat><d:prop><d:displayname>Movies</d:displayname><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>\n  </d:response>\n  <d:response>\n    <d:href>/webdav/Movies/Cinema_HDR.mp4</d:href>\n    <d:propstat><d:prop><d:displayname>Cinema_HDR.mp4</d:displayname><d:getcontentlength>42800128</d:getcontentlength></d:prop></d:propstat>\n  </d:response>\n</d:multistatus>`,
                  );
                  setWebDavStatus('Sample WebDAV PROPFIND XML loaded — click Parse WebDAV Entries.');
                }}
                className="rounded-xl border border-slate-200 dark:border-slate-700 px-3 py-2 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                Load Sample XML
              </button>
            </div>
            {webDavStatus && <p className="text-xs text-cyan-500">{webDavStatus}</p>}
            {webDavEntries.length > 0 && (
              <div className="space-y-1.5 pt-2">
                {webDavEntries.map((ent) => (
                  <div
                    key={ent.href}
                    className="flex items-center justify-between rounded-lg border border-slate-200 dark:border-white/[0.08] px-3 py-2 text-xs"
                  >
                    <span className="truncate">{ent.displayName}</span>
                    <div className="flex items-center gap-2 shrink-0">
                      <span className="text-slate-500">
                        {ent.isCollection ? 'Folder' : formatFileSize(ent.contentLength)}
                      </span>
                      {!ent.isCollection && (
                        <button
                          type="button"
                          onClick={() => {
                            const resolvedUrl = ent.href.startsWith('http')
                              ? ent.href
                              : `${(shareUrl || shares[0]?.url || 'https://localhost').replace(/\/$/, '')}${ent.href.startsWith('/') ? '' : '/'}${ent.href}`;
                            onPlayStream(resolvedUrl, ent.displayName);
                          }}
                          className="rounded-md bg-cyan-500/15 px-2 py-1 text-cyan-400 font-medium"
                        >
                          Play
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'subtitles' && (
        <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4">
          <div className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
            <Subtitles className="h-5 w-5 text-cyan-500" /> Quick Sidecar Subtitle Inspector
          </div>
          <p className="text-xs text-slate-500">
            Select any local <code>.srt</code>, <code>.vtt</code>, <code>.ass/.ssa</code>, or <code>.ttml</code> file to validate timing cues offline.
          </p>
          <label className="inline-flex min-h-[42px] cursor-pointer items-center gap-2 rounded-xl bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950">
            <Upload className="h-4 w-4" /> Inspect Subtitle File
            <input
              type="file"
              accept=".srt,.vtt,.ass,.ssa,.ttml,.xml"
              className="sr-only"
              onChange={(e) => {
                const file = e.target.files?.[0];
                e.target.value = '';
                if (!file) return;
                void file.text().then((txt) => {
                  const track = parseSubtitleFile(file.name, txt);
                  setParsedSubTrack(track);
                });
              }}
            />
          </label>
          {parsedSubTrack && (
            <div className="space-y-2 pt-2">
              <p className="text-sm font-medium text-cyan-500">
                Parsed {parsedSubTrack.cues.length} cues ({parsedSubTrack.format.toUpperCase()},{' '}
                {parsedSubTrack.language})
              </p>
              <div className="max-h-64 overflow-y-auto divide-y divide-slate-200 dark:divide-white/[0.06] rounded-xl border border-slate-200 dark:border-white/[0.08] px-3 text-xs">
                {parsedSubTrack.cues.slice(0, 12).map((cue, idx) => (
                  <div key={cue.id} className="flex items-start gap-3 py-2">
                    <span className="font-mono text-slate-400 shrink-0 tabular-nums">
                      #{idx + 1} · {formatTimecode(cue.startMs)}–{formatTimecode(cue.endMs)}
                    </span>
                    <span className="text-slate-700 dark:text-slate-200">{cue.text}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {subTab === 'metadata' && (
        <div className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4">
          <div className="text-base font-semibold text-slate-900 dark:text-white">
            Optional OMDb Poster &amp; Synopsis Lookup
          </div>
          <form onSubmit={(e) => void handleOmdbLookup(e)} className="flex max-w-md gap-2">
            <input
              type="text"
              value={omdbQuery}
              onChange={(e) => setOmdbQuery(e.target.value)}
              placeholder="Movie or series title..."
              className="flex-1 min-h-[42px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3.5 text-sm"
            />
            <button
              type="submit"
              className="min-h-[42px] rounded-xl bg-cyan-500 px-4 text-xs font-semibold text-slate-950"
            >
              Lookup
            </button>
          </form>
          {omdbStatus && <p className="text-xs text-slate-500">{omdbStatus}</p>}
          {omdbResult && (
            <div className="flex gap-4 rounded-xl border border-slate-200 dark:border-white/[0.08] p-4 text-sm">
              {omdbResult.posterUrl && (
                <img
                  src={omdbResult.posterUrl}
                  alt={omdbResult.title}
                  referrerPolicy="no-referrer"
                  className="h-28 w-20 rounded-lg object-cover shrink-0"
                />
              )}
              <div>
                <div className="font-semibold text-slate-900 dark:text-white">
                  {omdbResult.title} ({omdbResult.year})
                </div>
                <p className="mt-1 text-xs leading-relaxed text-slate-500">{omdbResult.plot}</p>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

interface SettingsViewProps {
  settings: PlayerSettings;
  onUpdateSettings: (patch: Partial<PlayerSettings>) => void;
  onReplayOnboarding: () => void;
  onExportBackup: () => void;
  onImportBackup: (jsonText: string) => void;
  onClearAllData: () => void;
}

export const SettingsView: React.FC<SettingsViewProps> = ({
  settings,
  onUpdateSettings,
  onReplayOnboarding,
  onExportBackup,
  onImportBackup,
  onClearAllData,
}) => {
  const [confirmClear, setConfirmClear] = useState(false);
  const [backupNotice, setBackupNotice] = useState<string | null>(null);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 dark:border-white/[0.08] pb-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900 dark:text-white">Settings &amp; Android Companion</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            100% Free · Zero Ads · Zero Paid APIs · Offline-first storage
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onReplayOnboarding}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/10 px-4 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <Sparkles className="h-3.5 w-3.5 text-cyan-500" /> Replay Setup Wizard
          </button>
          <PWAInstallButton />
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Appearance, Playback & Gesture Preferences */}
        <section className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-4">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-white">
            <Settings2 className="h-4 w-4 text-cyan-500" /> Theme, Decoder &amp; Gestures
          </div>

          <div className="divide-y divide-slate-200/70 dark:divide-white/[0.06] text-xs">
            <label className="flex items-center justify-between py-2.5">
              <span>Appearance Theme</span>
              <select
                value={settings.theme}
                onChange={(e) => onUpdateSettings({theme: e.target.value as ThemeMode})}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                <option value="amoled">AMOLED True Black (#000)</option>
                <option value="dark">Dark Cinema</option>
                <option value="light">Light Daylight</option>
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Decoder Priority</span>
              <select
                value={settings.decoderPreference}
                onChange={(e) =>
                  onUpdateSettings({decoderPreference: e.target.value as DecoderPreference})
                }
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                <option value="auto">Auto (HW + SW fallback)</option>
                <option value="hardware">Prefer Hardware</option>
                <option value="software">Prefer Software</option>
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Brightness Swipe Side</span>
              <select
                value={settings.brightnessSide}
                onChange={(e) =>
                  onUpdateSettings({brightnessSide: e.target.value as 'left' | 'right'})
                }
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                <option value="left">Left Side (Volume Right)</option>
                <option value="right">Right Side (Volume Left)</option>
              </select>
            </label>

            <label className="flex items-center justify-between gap-4 py-2.5">
              <span>Gesture Sensitivity ({settings.gestureSensitivity.toFixed(1)}x)</span>
              <input
                type="range"
                min={0.5}
                max={2.0}
                step={0.1}
                value={settings.gestureSensitivity}
                onChange={(e) => onUpdateSettings({gestureSensitivity: Number(e.target.value)})}
                className="w-36"
              />
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Double-Tap Seek Step</span>
              <select
                value={settings.seekStepSeconds}
                onChange={(e) => onUpdateSettings({seekStepSeconds: Number(e.target.value)})}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                {[5, 10, 15, 30].map((s) => (
                  <option key={s} value={s}>{s} seconds</option>
                ))}
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Long-Press Hold Speed</span>
              <select
                value={settings.longPressSpeed}
                onChange={(e) => onUpdateSettings({longPressSpeed: Number(e.target.value)})}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                {[1.5, 2.0, 2.5, 3.0].map((s) => (
                  <option key={s} value={s}>{s}x</option>
                ))}
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Auto-Next Countdown</span>
              <select
                value={settings.autoNextCountdownSeconds}
                onChange={(e) => onUpdateSettings({autoNextCountdownSeconds: Number(e.target.value)})}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                {[0, 3, 5, 10].map((s) => (
                  <option key={s} value={s}>{s === 0 ? 'Off' : `${s} seconds`}</option>
                ))}
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Mark Completed Threshold</span>
              <select
                value={settings.completionThresholdPercent}
                onChange={(e) => onUpdateSettings({completionThresholdPercent: Number(e.target.value)})}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                {[80, 85, 90, 95].map((p) => (
                  <option key={p} value={p}>{p}%</option>
                ))}
              </select>
            </label>

            <label className="flex items-center justify-between py-2.5">
              <span>Audio Equalizer Preset</span>
              <select
                value={settings.eqPreset}
                onChange={(e) => {
                  const p = e.target.value as Exclude<EqPreset, 'custom'>;
                  onUpdateSettings({
                    eqPreset: p,
                    eqBands: [...EQ_PRESET_BANDS[p]],
                  });
                }}
                className="rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B101A] px-2.5 py-1.5"
              >
                <option value="flat">Flat</option>
                <option value="cinema">Cinema</option>
                <option value="bassBoost">Bass Boost</option>
                <option value="vocal">Vocal Clarity</option>
                <option value="night">Night Mode</option>
              </select>
            </label>
          </div>
        </section>

        {/* Toggles, Backup, Optional Keys & Clear */}
        <section className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-5">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-white">
            <HardDrive className="h-4 w-4 text-cyan-500" /> Player Controls, Backup &amp; Endpoints
          </div>

          <div className="space-y-4 text-xs">
            <div className="grid grid-cols-2 gap-y-2.5 gap-x-4">
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.gestureBrightnessEnabled}
                  onChange={(e) => onUpdateSettings({gestureBrightnessEnabled: e.target.checked})}
                />
                <span>Swipe Brightness</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.gestureVolumeEnabled}
                  onChange={(e) => onUpdateSettings({gestureVolumeEnabled: e.target.checked})}
                />
                <span>Swipe Volume</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.gestureSeekEnabled}
                  onChange={(e) => onUpdateSettings({gestureSeekEnabled: e.target.checked})}
                />
                <span>Horizontal Seek</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.gestureDoubleTapEnabled}
                  onChange={(e) => onUpdateSettings({gestureDoubleTapEnabled: e.target.checked})}
                />
                <span>Double-Tap Seek</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.gestureLongPressEnabled}
                  onChange={(e) => onUpdateSettings({gestureLongPressEnabled: e.target.checked})}
                />
                <span>Long-Press Speed</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.ambientGlowEnabled}
                  onChange={(e) => onUpdateSettings({ambientGlowEnabled: e.target.checked})}
                />
                <span>Ambient Cinema Glow</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.showFrameStepButton}
                  onChange={(e) => onUpdateSettings({showFrameStepButton: e.target.checked})}
                />
                <span>Frame-Step Buttons</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.showSpeedButton}
                  onChange={(e) => onUpdateSettings({showSpeedButton: e.target.checked})}
                />
                <span>Speed Control Button</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.showLockButton}
                  onChange={(e) => onUpdateSettings({showLockButton: e.target.checked})}
                />
                <span>Screen Lock Button</span>
              </label>
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={settings.showPipButton}
                  onChange={(e) => onUpdateSettings({showPipButton: e.target.checked})}
                />
                <span>Picture-in-Picture Button</span>
              </label>
            </div>

            <div className="space-y-2.5 border-t border-slate-200/70 dark:border-white/[0.06] pt-4">
              <input
                type="text"
                value={settings.omdbApiKey}
                onChange={(e) => onUpdateSettings({omdbApiKey: e.target.value})}
                placeholder="Optional User OMDb Key (kept local only)"
                className="w-full min-h-[38px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3"
              />
              <input
                type="url"
                value={settings.libreTranslateUrl}
                onChange={(e) => onUpdateSettings({libreTranslateUrl: e.target.value})}
                placeholder="Optional Self-Hosted LibreTranslate URL"
                className="w-full min-h-[38px] rounded-xl border border-slate-200 dark:border-white/[0.08] bg-slate-50 dark:bg-[#0B101A] px-3"
              />
            </div>

            <div className="flex flex-wrap gap-2 border-t border-slate-200/70 dark:border-white/[0.06] pt-4">
              <button
                type="button"
                onClick={() => {
                  onExportBackup();
                  setBackupNotice('JSON library backup downloaded.');
                }}
                className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl bg-cyan-500 px-4 py-2 font-semibold text-slate-950"
              >
                <Download className="h-3.5 w-3.5" /> Export JSON Backup
              </button>

              <label className="inline-flex min-h-[38px] cursor-pointer items-center gap-1.5 rounded-xl border border-slate-200 dark:border-slate-700 px-4 py-2 font-medium">
                <Upload className="h-3.5 w-3.5" /> Restore JSON Backup
                <input
                  type="file"
                  accept=".json,application/json"
                  className="sr-only"
                  onChange={(e) => {
                    const file = e.target.files?.[0];
                    e.target.value = '';
                    if (!file) return;
                    void file.text().then((txt) => {
                      try {
                        onImportBackup(txt);
                        setBackupNotice('Library backup restored cleanly.');
                      } catch (err) {
                        setBackupNotice(err instanceof Error ? err.message : 'Invalid backup file');
                      }
                    });
                  }}
                />
              </label>

              {!confirmClear ? (
                <button
                  type="button"
                  onClick={() => setConfirmClear(true)}
                  className="min-h-[38px] rounded-xl border border-rose-500/30 px-4 py-2 font-medium text-rose-500"
                >
                  Reset Local Library
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => {
                    onClearAllData();
                    setConfirmClear(false);
                    setBackupNotice('Local library reset to clean defaults.');
                  }}
                  className="min-h-[38px] rounded-xl bg-rose-600 px-4 py-2 font-semibold text-white"
                >
                  Confirm Reset
                </button>
              )}
            </div>
            {backupNotice && <p className="text-xs text-cyan-500">{backupNotice}</p>}
          </div>
        </section>
      </div>

      {/* Native Android Kotlin/Compose/Media3 Project Architecture Section */}
      <section className="rounded-2xl border border-slate-200 dark:border-white/[0.08] bg-white dark:bg-[#101622] p-6 space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-white">
            <Smartphone className="h-4 w-4 text-cyan-500" /> Native Android App (Kotlin · Jetpack Compose · Media3)
          </div>
          <span className="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-500">
            <CheckCircle2 className="h-3.5 w-3.5" /> Source Ready in /app &amp; .github/workflows/android-release.yml
          </span>
        </div>
        <p className="text-xs leading-relaxed text-slate-600 dark:text-slate-400">
          Alongside this installable PWA/Web application, the repository includes the complete native Android project
          (<code className="text-cyan-500">com.psk.videoplayer</code>, SDK 26–35, 17 Room entities, Hilt DI, Media3 ExoPlayer,
          AES-256-GCM Keystore Private Vault, and Android unit/UI tests) built via GitHub Actions into signed Debug/Release APKs and AABs.
        </p>
      </section>
    </div>
  );
};
