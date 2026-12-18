import React, {useEffect, useRef, useState} from 'react';
import {Film, Maximize2, Move, Pause, Play, SkipForward, X} from 'lucide-react';
import {formatTimecode} from '../core/formatters';
import type {VideoItem} from '../types/media';

interface FloatingPlayerWindowProps {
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

export const FloatingPlayerWindow: React.FC<FloatingPlayerWindowProps> = ({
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
  const [coords, setCoords] = useState({x: 24, y: 88});
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const dragRef = useRef<{dragging: boolean; startX: number; startY: number; origX: number; origY: number}>({
    dragging: false,
    startX: 0,
    startY: 0,
    origX: 24,
    origY: 88,
  });

  const isSampleReel = video.sourceType === 'sample' || video.uri.startsWith('psk-sample://');
  const poster = video.thumbnailUrl || video.omdbPosterUrl;

  // Keep real <video> element synchronized with isPlaying & positionMs when not a sample reel
  useEffect(() => {
    const el = videoRef.current;
    if (!el || isSampleReel) return;
    if (isPlaying) {
      void el.play().catch(() => undefined);
    } else {
      el.pause();
    }
  }, [isPlaying, isSampleReel, video.id]);

  useEffect(() => {
    const el = videoRef.current;
    if (!el || isSampleReel) return;
    if (Number.isFinite(el.duration) && el.duration > 0) {
      const diff = Math.abs(el.currentTime * 1000 - positionMs);
      if (diff > 1500) {
        el.currentTime = positionMs / 1000;
      }
    }
  }, [positionMs, isSampleReel]);

  function handlePointerDown(e: React.PointerEvent<HTMLDivElement>) {
    dragRef.current = {
      dragging: true,
      startX: e.clientX,
      startY: e.clientY,
      origX: coords.x,
      origY: coords.y,
    };
    e.currentTarget.setPointerCapture?.(e.pointerId);
  }

  function handlePointerMove(e: React.PointerEvent<HTMLDivElement>) {
    if (!dragRef.current.dragging) return;
    const dx = e.clientX - dragRef.current.startX;
    const dy = e.clientY - dragRef.current.startY;
    setCoords({
      x: Math.max(8, dragRef.current.origX + dx),
      y: Math.max(8, dragRef.current.origY + dy),
    });
  }

  function handlePointerUp() {
    dragRef.current.dragging = false;
  }

  return (
    <div
      role="region"
      aria-label="Floating video player"
      style={{left: `${coords.x}px`, top: `${coords.y}px`}}
      className="fixed z-40 w-80 overflow-hidden rounded-2xl border border-cyan-500/30 bg-[#0B101A]/95 text-white shadow-2xl backdrop-blur-lg"
    >
      {/* Drag Handle Bar */}
      <div
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        className="flex cursor-grab items-center justify-between bg-black/60 px-3 py-2 text-xs active:cursor-grabbing touch-none"
      >
        <div className="flex min-w-0 items-center gap-1.5">
          <Move className="h-3.5 w-3.5 text-cyan-400 shrink-0" />
          <span className="truncate font-semibold">{video.title}</span>
        </div>
        <button
          type="button"
          aria-label="Close floating window"
          onPointerDown={(e) => e.stopPropagation()}
          onClick={onClose}
          className="rounded-lg p-1 text-slate-400 hover:bg-white/10 hover:text-white"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>

      {/* Live Preview Stage */}
      <div className="relative aspect-video w-full bg-black">
        {!isSampleReel && video.uri ? (
          <video
            ref={videoRef}
            src={video.uri}
            playsInline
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
            className="h-full w-full object-contain bg-black"
          />
        ) : poster ? (
          <img
            src={poster}
            alt={video.title}
            className={`h-full w-full object-cover transition-opacity ${isPlaying ? 'opacity-90' : 'opacity-65'}`}
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center bg-slate-950">
            <Film className="h-8 w-8 text-cyan-400/70" />
          </div>
        )}
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/85 via-transparent to-transparent" />
        <div className="absolute bottom-2 left-3 right-3 space-y-1.5">
          {onSeek && video.durationMs > 0 && (
            <input
              type="range"
              aria-label="Seek floating video"
              min={0}
              max={Math.max(1000, video.durationMs)}
              value={Math.min(video.durationMs, positionMs)}
              onChange={(e) => {
                const nextMs = Number(e.target.value);
                if (videoRef.current && Number.isFinite(videoRef.current.duration)) {
                  videoRef.current.currentTime = nextMs / 1000;
                }
                onSeek(nextMs);
              }}
              className="psk-slider w-full cursor-pointer bg-white/25 rounded-full"
            />
          )}
          <div className="flex items-center justify-between">
            <span className="font-mono text-[11px] text-slate-200 tabular-nums">
              {formatTimecode(positionMs)} / {formatTimecode(video.durationMs)}
            </span>
            <div className="flex items-center gap-1">
              <button
                type="button"
                aria-label={isPlaying ? 'Pause floating video' : 'Play floating video'}
                onClick={onTogglePlay}
                className="flex h-8 w-8 items-center justify-center rounded-lg bg-cyan-400 text-slate-950 hover:bg-cyan-300"
              >
                {isPlaying ? <Pause className="h-3.5 w-3.5" /> : <Play className="ml-0.5 h-3.5 w-3.5 fill-current" />}
              </button>
              {onNext && (
                <button
                  type="button"
                  aria-label="Next in floating queue"
                  onClick={onNext}
                  className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/15 hover:bg-white/25"
                >
                  <SkipForward className="h-3.5 w-3.5" />
                </button>
              )}
              <button
                type="button"
                aria-label="Restore full-screen player"
                onClick={onExpand}
                className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/15 hover:bg-white/25"
              >
                <Maximize2 className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
