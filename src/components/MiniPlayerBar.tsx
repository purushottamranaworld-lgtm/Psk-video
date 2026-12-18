import React, {useEffect, useRef} from 'react';
import {Maximize2, Pause, Play, SkipForward, X} from 'lucide-react';
import {formatTimecode} from '../core/formatters';
import type {VideoItem} from '../types/media';

interface MiniPlayerBarProps {
  video: VideoItem;
  isPlaying: boolean;
  positionMs: number;
  onTogglePlay: () => void;
  onSeek?: (positionMs: number) => void;
  onUpdateProgress?: (videoId: string, positionMs: number, durationMs?: number) => void;
  onNext?: () => void;
  onExpand: () => void;
  onClose: () => void;
}

export const MiniPlayerBar: React.FC<MiniPlayerBarProps> = ({
  video,
  isPlaying,
  positionMs,
  onTogglePlay,
  onSeek,
  onUpdateProgress,
  onNext,
  onExpand,
  onClose,
}) => {
  const audioVideoRef = useRef<HTMLVideoElement | null>(null);
  const isSampleReel = video.sourceType === 'sample' || video.uri.startsWith('psk-sample://');
  const progress =
    video.durationMs > 0 ? Math.min(100, Math.max(0, (positionMs / video.durationMs) * 100)) : 0;

  useEffect(() => {
    const el = audioVideoRef.current;
    if (!el || isSampleReel) return;
    if (isPlaying) {
      void el.play().catch(() => undefined);
    } else {
      el.pause();
    }
  }, [isPlaying, isSampleReel, video.id]);

  return (
    <aside
      aria-label="Mini video player"
      className="fixed bottom-16 left-3 right-3 z-30 lg:bottom-4 lg:left-auto lg:right-5 lg:w-96 overflow-hidden rounded-2xl border border-slate-200 dark:border-slate-700/80 bg-white/95 dark:bg-[#111827]/95 shadow-2xl backdrop-blur-md"
    >
      {!isSampleReel && video.uri && (
        <video
          ref={audioVideoRef}
          src={video.uri}
          playsInline
          className="hidden"
          onLoadedMetadata={(e) => {
            const el = e.currentTarget;
            if (positionMs > 0 && Number.isFinite(el.duration) && positionMs < el.duration * 1000) {
              el.currentTime = positionMs / 1000;
            }
          }}
          onTimeUpdate={(e) => {
            const el = e.currentTarget;
            const d = Number.isFinite(el.duration) && el.duration > 0 ? Math.round(el.duration * 1000) : video.durationMs;
            onUpdateProgress?.(video.id, Math.round(el.currentTime * 1000), d);
          }}
        />
      )}

      <div
        role={onSeek ? 'slider' : undefined}
        aria-label={onSeek ? 'Seek mini player timeline' : undefined}
        aria-valuemin={0}
        aria-valuemax={Math.max(1000, video.durationMs)}
        aria-valuenow={positionMs}
        tabIndex={onSeek ? 0 : undefined}
        onClick={(e) => {
          if (!onSeek || video.durationMs <= 0) return;
          const rect = e.currentTarget.getBoundingClientRect();
          const ratio = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
          const target = Math.round(ratio * video.durationMs);
          if (audioVideoRef.current && Number.isFinite(audioVideoRef.current.duration)) {
            audioVideoRef.current.currentTime = target / 1000;
          }
          onSeek(target);
        }}
        className={`h-1.5 w-full bg-slate-200 dark:bg-slate-800 ${onSeek ? 'cursor-pointer' : ''}`}
      >
        <div className="h-full bg-cyan-400 transition-all" style={{width: `${progress}%`}} />
      </div>

      <div className="flex items-center gap-3 p-2.5">
        <button
          type="button"
          onClick={onExpand}
          className="flex min-w-0 flex-1 items-center gap-3 text-left focus-visible:outline-2 focus-visible:outline-cyan-400"
        >
          <div className="flex h-11 w-16 shrink-0 items-center justify-center rounded-xl bg-slate-900 text-cyan-400">
            <Maximize2 className="h-4 w-4" />
          </div>
          <div className="min-w-0 flex-1">
            <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
              {video.title}
            </div>
            <div className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
              {formatTimecode(positionMs)} / {formatTimecode(video.durationMs)}
            </div>
          </div>
        </button>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            aria-label={isPlaying ? 'Pause video' : 'Play video'}
            onClick={onTogglePlay}
            className="flex h-10 w-10 items-center justify-center rounded-xl bg-cyan-500 text-slate-950 hover:bg-cyan-400 transition"
          >
            {isPlaying ? <Pause className="h-4 w-4" /> : <Play className="ml-0.5 h-4 w-4 fill-current" />}
          </button>
          {onNext && (
            <button
              type="button"
              aria-label="Play next video"
              onClick={onNext}
              className="flex h-10 w-10 items-center justify-center rounded-xl text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
            >
              <SkipForward className="h-4 w-4" />
            </button>
          )}
          <button
            type="button"
            aria-label="Close mini player"
            onClick={onClose}
            className="flex h-10 w-10 items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-slate-800 transition"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      </div>
    </aside>
  );
};
