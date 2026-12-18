import React from 'react';
import {
  Edit3,
  Heart,
  ListPlus,
  Lock,
  Play,
  RotateCcw,
  Trash2,
  Tv,
  Unlock,
  X,
} from 'lucide-react';
import {
  formatFileSize,
  formatFpsLabel,
  formatResolutionLabel,
  formatSeasonEpisode,
  formatTimecode,
} from '../core/formatters';
import type {VideoItem} from '../types/media';

interface VideoDetailsModalProps {
  video: VideoItem | null;
  onClose: () => void;
  onPlay: (video: VideoItem, startPosMs?: number) => void;
  onToggleFavorite: (video: VideoItem) => void;
  onAddToPlaylist: (video: VideoItem) => void;
  onAssignSeries: (video: VideoItem) => void;
  onRename: (video: VideoItem) => void;
  onTogglePrivate: (video: VideoItem) => void;
  onDelete: (video: VideoItem) => void;
}

export const VideoDetailsModal: React.FC<VideoDetailsModalProps> = ({
  video,
  onClose,
  onPlay,
  onToggleFavorite,
  onAddToPlaylist,
  onAssignSeries,
  onRename,
  onTogglePrivate,
  onDelete,
}) => {
  if (!video) return null;

  const ep = formatSeasonEpisode(video.seasonNumber, video.episodeNumber);
  const res = formatResolutionLabel(video.width, video.height);
  const poster = video.thumbnailUrl || video.omdbPosterUrl;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Details for ${video.title}`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-md"
    >
      <div className="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-3xl border border-slate-200 dark:border-white/10 bg-white dark:bg-[#0E1420] text-slate-900 dark:text-slate-100 shadow-2xl">
        {/* Header artwork strip */}
        <div className="relative h-44 w-full overflow-hidden bg-slate-950">
          {poster ? (
            <img
              src={poster}
              alt={video.title}
              className="h-full w-full object-cover opacity-80"
            />
          ) : (
            <div className="h-full w-full bg-gradient-to-br from-slate-900 via-[#0d1f35] to-black" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#0E1420] via-black/45 to-transparent" />
          <button
            type="button"
            aria-label="Close details"
            onClick={onClose}
            className="absolute right-4 top-4 flex h-10 w-10 items-center justify-center rounded-full bg-black/60 text-white hover:bg-black/80"
          >
            <X className="h-4 w-4" />
          </button>
          <div className="absolute bottom-4 left-6 right-6">
            <h2 className="text-xl font-bold text-white truncate">{video.title}</h2>
            <p className="mt-0.5 text-xs text-slate-300 truncate font-mono">{video.fileName}</p>
          </div>
        </div>

        <div className="p-6 space-y-6">
          {/* Primary playback action row */}
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => {
                onClose();
                onPlay(video);
              }}
              className="inline-flex min-h-[42px] items-center gap-2 rounded-xl bg-cyan-500 px-5 py-2 text-sm font-semibold text-slate-950 hover:bg-cyan-400"
            >
              <Play className="h-4 w-4 fill-current" />
              {video.positionMs > 0 ? `Resume (${formatTimecode(video.positionMs)})` : 'Play Now'}
            </button>
            {video.positionMs > 0 && (
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onPlay(video, 0);
                }}
                className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/15 px-4 py-2 text-xs font-medium hover:bg-slate-100 dark:hover:bg-white/10"
              >
                <RotateCcw className="h-3.5 w-3.5" /> Start Over
              </button>
            )}
            <button
              type="button"
              onClick={() => onToggleFavorite(video)}
              className={`inline-flex min-h-[42px] items-center gap-1.5 rounded-xl border px-4 py-2 text-xs font-medium transition ${
                video.isFavorite
                  ? 'border-rose-500/40 bg-rose-500/15 text-rose-400'
                  : 'border-slate-200 dark:border-white/15 hover:bg-slate-100 dark:hover:bg-white/10'
              }`}
            >
              <Heart className={`h-3.5 w-3.5 ${video.isFavorite ? 'fill-current' : ''}`} />
              {video.isFavorite ? 'Favourited' : 'Favourite'}
            </button>
          </div>

          {/* Technical stream metadata grid */}
          <div className="space-y-3 border-t border-slate-200 dark:border-white/[0.08] pt-5">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Media Stream Specifications
            </h3>
            <dl className="grid grid-cols-2 gap-x-4 gap-y-3.5 sm:grid-cols-3 text-xs">
              <div>
                <dt className="text-slate-500">Container</dt>
                <dd className="mt-0.5 font-medium">{video.container || video.mimeType}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Video Codec</dt>
                <dd className="mt-0.5 font-medium font-mono">{video.videoCodec}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Audio Codec</dt>
                <dd className="mt-0.5 font-medium font-mono">{video.audioCodec}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Resolution &amp; FPS</dt>
                <dd className="mt-0.5 font-medium tabular-nums">
                  {video.width}x{video.height} ({res}) · {formatFpsLabel(video.fps)}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Duration &amp; Size</dt>
                <dd className="mt-0.5 font-medium tabular-nums">
                  {formatTimecode(video.durationMs)} · {formatFileSize(video.sizeBytes)}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Bitrate &amp; Color</dt>
                <dd className="mt-0.5 font-medium tabular-nums">
                  {video.bitrateKbps ? `${(video.bitrateKbps / 1000).toFixed(1)} Mbps` : 'Adaptive'} ·{' '}
                  {video.isHdr ? `${video.hdrFormat || 'HDR'} (${video.bitDepth ?? 10}-bit)` : 'SDR'}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Color Primaries</dt>
                <dd className="mt-0.5 font-medium">{video.colorPrimaries || 'BT.709'}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Transfer Function</dt>
                <dd className="mt-0.5 font-medium">{video.transferCharacteristics || 'SDR Gamma'}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Folder Path</dt>
                <dd className="mt-0.5 font-mono truncate">{video.folderPath}{ep ? ` · ${ep}` : ''}</dd>
              </div>
            </dl>
          </div>

          {/* Tracks summary */}
          <div className="grid gap-5 sm:grid-cols-2 border-t border-slate-200 dark:border-white/[0.08] pt-5 text-xs">
            <div className="space-y-1.5">
              <div className="font-semibold">Audio Tracks ({video.audioTracks.length})</div>
              {video.audioTracks.map((a) => (
                <div key={a.id} className="text-slate-500 dark:text-slate-400">
                  {a.label} · {a.codec} ({a.channels})
                </div>
              ))}
            </div>
            <div className="space-y-1.5">
              <div className="font-semibold">Subtitle Tracks ({video.subtitles.length})</div>
              {video.subtitles.length === 0 ? (
                <div className="text-slate-500">None attached</div>
              ) : (
                video.subtitles.map((s) => (
                  <div key={s.id} className="text-slate-500 dark:text-slate-400">
                    {s.label} · {s.format.toUpperCase()} ({s.cues.length} cues)
                  </div>
                ))
              )}
            </div>
          </div>

          {/* Management actions */}
          <div className="flex flex-wrap items-center gap-2 border-t border-slate-200 dark:border-white/[0.08] pt-4 text-xs">
            <button
              type="button"
              onClick={() => {
                onClose();
                onAddToPlaylist(video);
              }}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/15 px-3 py-1.5 font-medium hover:bg-slate-100 dark:hover:bg-white/10"
            >
              <ListPlus className="h-3.5 w-3.5 text-cyan-500" /> Add to Playlist
            </button>
            <button
              type="button"
              onClick={() => {
                onClose();
                onAssignSeries(video);
              }}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/15 px-3 py-1.5 font-medium hover:bg-slate-100 dark:hover:bg-white/10"
            >
              <Tv className="h-3.5 w-3.5 text-cyan-500" /> Set Series / Episode
            </button>
            <button
              type="button"
              onClick={() => {
                onClose();
                onRename(video);
              }}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/15 px-3 py-1.5 font-medium hover:bg-slate-100 dark:hover:bg-white/10"
            >
              <Edit3 className="h-3.5 w-3.5" /> Rename Title
            </button>
            <button
              type="button"
              onClick={() => onTogglePrivate(video)}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-slate-200 dark:border-white/15 px-3 py-1.5 font-medium hover:bg-slate-100 dark:hover:bg-white/10"
            >
              {video.isPrivate ? (
                <>
                  <Unlock className="h-3.5 w-3.5 text-amber-400" /> Remove from Vault
                </>
              ) : (
                <>
                  <Lock className="h-3.5 w-3.5 text-amber-400" /> Move to Vault
                </>
              )}
            </button>
            <button
              type="button"
              onClick={() => {
                onClose();
                onDelete(video);
              }}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-xl border border-rose-500/30 px-3 py-1.5 font-medium text-rose-500 hover:bg-rose-500/10 ml-auto"
            >
              <Trash2 className="h-3.5 w-3.5" /> Remove from Library
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
