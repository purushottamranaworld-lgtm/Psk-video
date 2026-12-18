import React, {useEffect, useRef, useState} from 'react';
import {
  CheckSquare,
  Film,
  FolderInput,
  Heart,
  Info,
  ListPlus,
  Lock,
  MoreHorizontal,
  Play,
  Square,
  Trash2,
  Tv,
  Unlock,
} from 'lucide-react';
import {
  formatFileSize,
  formatFpsLabel,
  formatResolutionLabel,
  formatSeasonEpisode,
  formatTimecode,
} from '../core/formatters';
import type {VideoItem, VideoLayoutMode} from '../types/media';

interface VideoCardProps {
  video: VideoItem;
  layout?: VideoLayoutMode;
  selectionMode?: boolean;
  isSelected?: boolean;
  onToggleSelect?: (videoId: string) => void;
  onPlay: (video: VideoItem) => void;
  onShowDetails?: (video: VideoItem) => void;
  onToggleFavorite?: (video: VideoItem) => void;
  onAddToPlaylist: (video: VideoItem) => void;
  onAssignSeries: (video: VideoItem) => void;
  onTogglePrivate: (video: VideoItem) => void;
  onRename: (video: VideoItem) => void;
  onDelete: (video: VideoItem) => void;
}

export const VideoCard: React.FC<VideoCardProps> = ({
  video,
  layout = 'grid',
  selectionMode = false,
  isSelected = false,
  onToggleSelect,
  onPlay,
  onShowDetails,
  onToggleFavorite,
  onAddToPlaylist,
  onAssignSeries,
  onTogglePrivate,
  onRename,
  onDelete,
}) => {
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!menuOpen) return;
    const onDown = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', onDown);
    return () => document.removeEventListener('mousedown', onDown);
  }, [menuOpen]);

  const progressRatio =
    video.durationMs > 0 ? Math.min(1, Math.max(0, video.positionMs / video.durationMs)) : 0;
  const seasonEp = formatSeasonEpisode(video.seasonNumber, video.episodeNumber);
  const resLabel = formatResolutionLabel(video.width, video.height);
  const poster = video.thumbnailUrl || video.omdbPosterUrl;

  const handlePrimaryClick = () => {
    if (selectionMode && onToggleSelect) {
      onToggleSelect(video.id);
    } else {
      onPlay(video);
    }
  };

  return (
    <article
      className={`group relative rounded-2xl border transition duration-200 ${
        menuOpen ? 'z-30' : ''
      } ${
        isSelected
          ? 'border-cyan-400 bg-cyan-500/[0.08]'
          : 'border-slate-200/75 dark:border-white/[0.06] bg-white dark:bg-[#0F1521] hover:border-cyan-500/35'
      } ${
        layout === 'list'
          ? 'flex items-center gap-4 p-2.5'
          : layout === 'compact'
            ? 'flex items-center gap-3 px-3.5 py-2.5'
            : 'flex flex-col'
      }`}
    >
      {layout !== 'compact' && (
        <button
          type="button"
          onClick={handlePrimaryClick}
          className={`relative overflow-hidden bg-slate-950 text-left focus-visible:outline-2 focus-visible:outline-cyan-400 ${
            layout === 'list'
              ? 'h-22 w-40 shrink-0 rounded-xl'
              : 'aspect-video w-full rounded-t-2xl'
          }`}
        >
          {poster ? (
            <img
              src={poster}
              alt={video.title}
              referrerPolicy="no-referrer"
              className="h-full w-full object-cover transition duration-300 group-hover:scale-[1.03]"
            />
          ) : (
            <div className="flex h-full w-full flex-col items-center justify-center bg-gradient-to-br from-slate-900 via-[#0d192b] to-[#08101c] p-3">
              <Film className="h-6 w-6 text-cyan-400/70" />
            </div>
          )}

          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/80 via-black/15 to-transparent" />

          {selectionMode && (
            <span className="absolute left-2.5 top-2.5 flex h-7 w-7 items-center justify-center rounded-lg bg-black/75 text-cyan-300">
              {isSelected ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4" />}
            </span>
          )}

          {!selectionMode && (
            <div className="absolute inset-0 flex items-center justify-center opacity-0 transition duration-200 group-hover:opacity-100">
              <span className="flex h-11 w-11 items-center justify-center rounded-full bg-white/95 text-slate-950 shadow-xl transition-transform group-hover:scale-105">
                <Play className="ml-0.5 h-5 w-5 fill-current" />
              </span>
            </div>
          )}

          <div className="absolute bottom-2 left-3 right-3 flex items-center justify-between text-[11px] font-medium text-white/90 tabular-nums">
            <span className="drop-shadow">
              {resLabel}
              {video.isHdr ? ` · ${video.hdrFormat || 'HDR'}` : ''}
            </span>
            <span className="rounded bg-black/65 px-1.5 py-0.5 font-mono text-[11px] text-white">
              {formatTimecode(video.durationMs)}
            </span>
          </div>

          {progressRatio > 0 && (
            <div className="absolute bottom-0 left-0 right-0 h-0.5 bg-white/20">
              <div
                className="h-full bg-cyan-400 transition-all"
                style={{width: `${Math.round(progressRatio * 100)}%`}}
              />
            </div>
          )}
        </button>
      )}

      {layout === 'compact' && (
        <button
          type="button"
          onClick={handlePrimaryClick}
          className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-cyan-500/12 text-cyan-400"
        >
          {selectionMode ? (
            isSelected ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4" />
          ) : (
            <Play className="h-4 w-4 fill-current" />
          )}
        </button>
      )}

      <div
        className={`flex flex-1 items-start justify-between gap-2 ${
          layout === 'grid' ? 'px-3.5 py-3' : 'pr-1 min-w-0'
        }`}
      >
        <div className="min-w-0 flex-1">
          <button
            type="button"
            onClick={handlePrimaryClick}
            className="block w-full text-left text-sm font-semibold text-slate-900 dark:text-slate-100 group-hover:text-cyan-500 dark:group-hover:text-cyan-300 transition-colors truncate"
          >
            {video.title}
          </button>

          <div className="mt-1 flex flex-wrap items-center gap-x-1.5 gap-y-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
            {seasonEp && (
              <>
                <span className="font-semibold text-cyan-600 dark:text-cyan-400">{seasonEp}</span>
                <span aria-hidden="true">·</span>
              </>
            )}
            <span>{formatFileSize(video.sizeBytes)}</span>
            <span aria-hidden="true">·</span>
            <span>{formatFpsLabel(video.fps)}</span>
            {layout === 'compact' && (
              <>
                <span aria-hidden="true">·</span>
                <span className="font-mono">{formatTimecode(video.durationMs)}</span>
              </>
            )}
            {video.positionMs > 0 && !video.isCompleted && (
              <>
                <span aria-hidden="true">·</span>
                <span className="font-medium text-cyan-600 dark:text-cyan-400">
                  {formatTimecode(video.positionMs)}
                </span>
              </>
            )}
          </div>
        </div>

        <div className="flex items-center gap-0.5 shrink-0">
          {onToggleFavorite && (
            <button
              type="button"
              aria-label={video.isFavorite ? `Remove ${video.title} from favourites` : `Add ${video.title} to favourites`}
              onClick={() => onToggleFavorite(video)}
              className={`flex h-9 w-9 items-center justify-center rounded-lg transition ${
                video.isFavorite
                  ? 'text-rose-500 hover:bg-rose-500/10'
                  : 'text-slate-400/70 opacity-65 group-hover:opacity-100 hover:bg-slate-100 dark:hover:bg-white/[0.08]'
              }`}
            >
              <Heart className={`h-4 w-4 ${video.isFavorite ? 'fill-current' : ''}`} />
            </button>
          )}

          <div ref={menuRef} className="relative">
            <button
              type="button"
              aria-label={`Actions for ${video.title}`}
              onClick={() => setMenuOpen((prev) => !prev)}
              className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-white/[0.08] transition"
            >
              <MoreHorizontal className="h-4 w-4" />
            </button>

            {menuOpen && (
              <div
                role="menu"
                className="absolute right-0 top-10 z-40 w-52 rounded-2xl border border-slate-200 dark:border-slate-700/80 bg-white dark:bg-[#141B29] p-1.5 shadow-2xl text-xs"
              >
                {onShowDetails && (
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => {
                      setMenuOpen(false);
                      onShowDetails(video);
                    }}
                    className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                  >
                    <Info className="h-3.5 w-3.5 text-cyan-500" /> File Info &amp; Quality
                  </button>
                )}
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    onAddToPlaylist(video);
                  }}
                  className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                >
                  <ListPlus className="h-3.5 w-3.5 text-cyan-500" /> Add to Playlist
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    onAssignSeries(video);
                  }}
                  className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                >
                  <Tv className="h-3.5 w-3.5 text-cyan-500" /> Set Series / Episode
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    onTogglePrivate(video);
                  }}
                  className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                >
                  {video.isPrivate ? (
                    <>
                      <Unlock className="h-3.5 w-3.5 text-amber-400" /> Remove from Vault
                    </>
                  ) : (
                    <>
                      <Lock className="h-3.5 w-3.5 text-amber-400" /> Move to Private Vault
                    </>
                  )}
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    onRename(video);
                  }}
                  className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/[0.06]"
                >
                  <FolderInput className="h-3.5 w-3.5 text-slate-400" /> Rename Title
                </button>
                <div className="my-1 border-t border-slate-200 dark:border-white/[0.07]" />
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    onDelete(video);
                  }}
                  className="flex w-full min-h-[38px] items-center gap-2.5 rounded-xl px-3 py-2 text-left text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/50"
                >
                  <Trash2 className="h-3.5 w-3.5" /> Remove from Library
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </article>
  );
};
