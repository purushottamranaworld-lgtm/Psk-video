import React, {useEffect, useMemo, useRef, useState} from 'react';
import {
  AlertTriangle,
  AppWindow,
  BookmarkPlus,
  Camera,
  Cast,
  ChevronLeft,
  Cpu,
  FastForward,
  FlipHorizontal,
  Gauge,
  Heart,
  Lock,
  Maximize,
  Minimize2,
  Pause,
  PictureInPicture2,
  Play,
  MoreVertical,
  Repeat,
  RotateCcw,
  RotateCw,
  SkipBack,
  SkipForward,
  Sliders,
  StepBack,
  StepForward,
  Subtitles,
  Sun,
  Timer,
  Unlock,
  Upload,
  Volume2,
  VolumeX,
  X,
} from 'lucide-react';
import {formatSeekDelta, formatTimecode} from '../core/formatters';
import {
  checkIntroOutroState,
  classifyPlaybackError,
  formatBookmarksAsText,
  resolveNextQueueVideo,
} from '../core/libraryEngine';
import {
  buildVideoCssFilter,
  buildVideoTransform,
  computeGestureBrightness,
  computeGestureLongPressSpeed,
  computeGestureSeekMs,
  computeGestureVolume,
  EQ_FREQUENCIES,
  EQ_PRESET_BANDS,
  resolveAspectContainerStyle,
  resolveKeyboardShortcut,
  stepFramePositionMs,
  WebAudioDspController,
} from '../core/playerDsp';
import {
  buildLibreTranslatePayload,
  buildSubtitleOverlayCss,
  exportCuesToSrt,
  exportCuesToVtt,
  findActiveCues,
  parseSubtitleFile,
} from '../core/subtitles';
import {
  clampVrCamera,
  createDefaultVrCameraState,
  type VrCameraState,
  VrSphereRenderer,
} from '../core/vrSphereRenderer';
import {PlayerSubModalsHost, type ActivePlayerModal} from './PlayerModals';
import {PlayerRightDrawer} from './PlayerRightDrawer';
import type {
  AspectMode,
  BookmarkItem,
  DecoderPreference,
  EqPreset,
  HdrMode,
  PlayerSettings,
  RepeatMode,
  StructuredPlaybackError,
  SubtitleTrack,
  VideoItem,
} from '../types/media';

interface FullScreenPlayerProps {
  video: VideoItem;
  queue: VideoItem[];
  settings: PlayerSettings;
  bookmarks: BookmarkItem[];
  onClose: () => void;
  onMinimize: (positionMs: number, isPlaying: boolean) => void;
  onLaunchFloating: (positionMs: number, isPlaying: boolean) => void;
  onUpdateProgress: (videoId: string, positionMs: number, durationMs?: number) => void;
  onSelectVideo: (video: VideoItem) => void;
  onUpdateSettings: (patch: Partial<PlayerSettings>) => void;
  onToggleFavorite: (video: VideoItem) => void;
  onAddSubtitleTrack: (videoId: string, track: SubtitleTrack) => void;
  onAddBookmark: (videoId: string, positionMs: number, label: string) => void;
  onDeleteBookmark?: (bookmarkId: string) => void;
  onUpdateMarkers: (videoId: string, introEndMs?: number, outroStartMs?: number) => void;
}

type StudioTab = 'none' | 'subtitles' | 'audio' | 'video' | 'tools' | 'decoder';

export const FullScreenPlayer: React.FC<FullScreenPlayerProps> = ({
  video,
  queue,
  settings,
  bookmarks,
  onClose,
  onMinimize,
  onLaunchFloating,
  onUpdateProgress,
  onSelectVideo,
  onUpdateSettings,
  onToggleFavorite,
  onAddSubtitleTrack,
  onAddBookmark,
  onDeleteBookmark,
  onUpdateMarkers,
}) => {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const posterImgRef = useRef<HTMLImageElement | null>(null);
  const dspRef = useRef<WebAudioDspController | null>(null);
  const subtitleInputRef = useRef<HTMLInputElement | null>(null);
  const positionRef = useRef<number>(video.positionMs);

  const isSampleReel = video.sourceType === 'sample' || video.uri.startsWith('psk-sample://');
  const [resolvedSrc, setResolvedSrc] = useState<string>(() => (isSampleReel ? '' : video.uri));
  const [playbackError, setPlaybackError] = useState<StructuredPlaybackError | null>(null);
  const [isPlaying, setIsPlaying] = useState(true);
  const [positionMs, setPositionMs] = useState(video.positionMs);
  const [durationMs, setDurationMs] = useState(video.durationMs || 14_000);
  const [showRemaining, setShowRemaining] = useState(false);
  const [speed, setSpeed] = useState(1.0);
  const [isLongPressBoost, setIsLongPressBoost] = useState(false);
  const [longPressDynamicSpeed, setLongPressDynamicSpeed] = useState(settings.longPressSpeed);
  const [isLocked, setIsLocked] = useState(false);
  const [controlsVisible, setControlsVisible] = useState(true);
  const [studioTab, setStudioTab] = useState<StudioTab>('none');
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [drawerView, setDrawerView] = useState<'main' | 'subtitle'>('main');
  const [activeModal, setActiveModal] = useState<ActivePlayerModal>('none');
  const [nightMode, setNightMode] = useState(false);
  const [vrMode, setVrMode] = useState(false);
  const [vrCamera, setVrCamera] = useState<VrCameraState>(() => createDefaultVrCameraState());
  const vrCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const vrRendererRef = useRef<VrSphereRenderer | null>(null);
  const vrCameraRef = useRef<VrCameraState>(vrCamera);
  vrCameraRef.current = vrCamera;

  // Visual / audio transforms
  const [brightness, setBrightness] = useState(1.0);
  const [volumePercent, setVolumePercent] = useState(settings.volumeBoostPercent);
  const [muted, setMuted] = useState(false);
  const [zoomScale, setZoomScale] = useState(1.0);
  const [panX, setPanX] = useState(0);
  const [panY, setPanY] = useState(0);
  const [rotationDeg, setRotationDeg] = useState(0);
  const [mirrored, setMirrored] = useState(false);
  const [aspectMode, setAspectMode] = useState<AspectMode>(settings.aspectMode);
  const [hdrMode, setHdrMode] = useState<HdrMode>(settings.hdrMode);

  // Subtitles & Audio
  const [activeSubtitleId, setActiveSubtitleId] = useState<string | null>(
    video.subtitles[0]?.id ?? null,
  );
  const [subtitleSyncMs, setSubtitleSyncMs] = useState(0);
  const [activeAudioTrackId, setActiveAudioTrackId] = useState<string>(
    video.audioTracks[0]?.id ?? '',
  );
  const [translatedStatus, setTranslatedStatus] = useState<string | null>(null);

  // A-B Loop & Sleep Timer & Auto-Next
  const [loopA, setLoopA] = useState<number | null>(null);
  const [loopB, setLoopB] = useState<number | null>(null);
  const [sleepMinutes, setSleepMinutes] = useState<number | null>(null);
  const [hudMessage, setHudMessage] = useState<string | null>(null);
  const [statusToast, setStatusToast] = useState<string | null>(null);
  const [autoNextCountdown, setAutoNextCountdown] = useState<number | null>(null);

  // Multi-pointer tracking for 2-finger tap lock
  const activePointersRef = useRef<Set<number>>(new Set());
  const gestureRef = useRef<{
    startX: number;
    startY: number;
    lastX: number;
    mode: 'none' | 'brightness' | 'volume' | 'seek';
    startBrightness: number;
    startVolume: number;
    startPosMs: number;
    longPressTimer: number | null;
    longPressActive: boolean;
    longPressOriginX: number;
    longPressBaseSpeed: number;
    didDrag: boolean;
  }>({
    startX: 0,
    startY: 0,
    lastX: 0,
    mode: 'none',
    startBrightness: 1,
    startVolume: 100,
    startPosMs: 0,
    longPressTimer: null,
    longPressActive: false,
    longPressOriginX: 0,
    longPressBaseSpeed: settings.longPressSpeed,
    didDrag: false,
  });
  const lastTapRef = useRef<{time: number; x: number}>({time: 0, x: 0});

  const currentIdx = queue.findIndex((v) => v.id === video.id);
  const nextVideo = resolveNextQueueVideo(queue, video.id, settings.repeatMode);
  const prevVideo = currentIdx > 0 ? queue[currentIdx - 1] : null;

  const videoBookmarks = useMemo(
    () => bookmarks.filter((b) => b.videoId === video.id),
    [bookmarks, video.id],
  );

  const isHlsStream =
    Boolean(resolvedSrc) &&
    (resolvedSrc.toLowerCase().includes('.m3u8') || video.mimeType === 'application/x-mpegURL');
  const onUpdateProgressRef = useRef(onUpdateProgress);
  onUpdateProgressRef.current = onUpdateProgress;

  // Sync only when switching to a different video.id so progress/track updates never wipe player state
  useEffect(() => {
    setPlaybackError(null);
    positionRef.current = video.positionMs;
    setPositionMs(video.positionMs);
    setDurationMs(video.durationMs || 14_000);
    setActiveSubtitleId(video.subtitles[0]?.id ?? null);
    setActiveAudioTrackId(video.audioTracks[0]?.id ?? '');
    setLoopA(null);
    setLoopB(null);
    setAutoNextCountdown(null);
    setIsPlaying(true);
    setZoomScale(1.0);
    setPanX(0);
    setPanY(0);
    setResolvedSrc(isSampleReel ? '' : video.uri);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [video.id]);

  // Wire HLS.js for .m3u8 / HLS manifests on non-Safari browsers
  useEffect(() => {
    const el = videoRef.current;
    if (!el || !resolvedSrc || !isHlsStream) return;

    if (el.canPlayType('application/vnd.apple.mpegurl')) {
      el.src = resolvedSrc;
      return;
    }

    let cancelled = false;
    let hls: {destroy: () => void} | null = null;
    void import('hls.js')
      .then(({default: Hls}) => {
        if (cancelled) return;
        if (Hls.isSupported()) {
          const instance = new Hls({enableWorker: true});
          hls = instance;
          instance.loadSource(resolvedSrc);
          instance.attachMedia(el);
          instance.on(Hls.Events.ERROR, (_evt, data) => {
            if (data.fatal) {
              setPlaybackError(classifyPlaybackError('NETWORK_INTERRUPTED hls fatal error'));
              instance.destroy();
            }
          });
        } else {
          setPlaybackError(classifyPlaybackError('MEDIA_ERR_SRC_NOT_SUPPORTED hls unsupported'));
        }
      })
      .catch(() => {
        if (!cancelled) {
          setPlaybackError(classifyPlaybackError('MEDIA_ERR_SRC_NOT_SUPPORTED hls load failed'));
        }
      });

    return () => {
      cancelled = true;
      hls?.destroy();
    };
  }, [resolvedSrc, isHlsStream]);

  // Preload poster artwork for Cinema Canvas Stage
  useEffect(() => {
    posterImgRef.current = null;
    const posterUrl = video.thumbnailUrl || video.omdbPosterUrl;
    if (!posterUrl || typeof Image === 'undefined') return;
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      posterImgRef.current = img;
    };
    img.src = posterUrl;
  }, [video.thumbnailUrl, video.omdbPosterUrl]);

  // Interactive 60fps HTML5 Canvas Cinema Stage for sample reels
  useEffect(() => {
    if (!isSampleReel) return;
    let rafId = 0;
    let lastTick = performance.now();

    const renderFrame = (now: number) => {
      const dt = Math.min(100, now - lastTick);
      lastTick = now;

      let currentPos = positionRef.current;
      if (isPlaying) {
        const effectiveSpeed = isLongPressBoost ? longPressDynamicSpeed : speed;
        currentPos += dt * effectiveSpeed;

        if (loopA != null && loopB != null && loopB > loopA && currentPos >= loopB) {
          currentPos = loopA;
        }

        if (currentPos >= durationMs) {
          if (settings.repeatMode === 'one') {
            currentPos = 0;
          } else {
            currentPos = durationMs;
            setIsPlaying(false);
            if (nextVideo && settings.autoNextCountdownSeconds > 0) {
              setAutoNextCountdown(settings.autoNextCountdownSeconds);
            }
          }
        }
        positionRef.current = currentPos;
        setPositionMs(Math.round(currentPos));
      }

      const canvas = canvasRef.current;
      const ctx = canvas?.getContext('2d');
      if (canvas && ctx) {
        const w = canvas.width;
        const h = canvas.height;
        ctx.clearRect(0, 0, w, h);

        // Background poster or cinema gradient
        const poster = posterImgRef.current;
        if (poster && poster.complete && poster.naturalWidth > 0) {
          ctx.save();
          ctx.globalAlpha = 0.88;
          ctx.drawImage(poster, 0, 0, w, h);
          ctx.restore();
        } else {
          const grad = ctx.createLinearGradient(0, 0, w, h);
          grad.addColorStop(0, '#091426');
          grad.addColorStop(0.55, '#0D243C');
          grad.addColorStop(1, '#05080F');
          ctx.fillStyle = grad;
          ctx.fillRect(0, 0, w, h);
        }

        // Dynamic cinema motion vignette & calibration sweep
        const t = currentPos / 1000;
        const sweepX = ((t * 140) % (w + 300)) - 150;
        const glow = ctx.createRadialGradient(sweepX, h * 0.48, 12, sweepX, h * 0.48, w * 0.42);
        glow.addColorStop(0, 'rgba(34, 211, 238, 0.24)');
        glow.addColorStop(1, 'rgba(0, 0, 0, 0)');
        ctx.fillStyle = glow;
        ctx.fillRect(0, 0, w, h);

        // Subtle cinema waveform bar at bottom above subtitle zone
        const bars = 28;
        const barW = 8;
        const startBarX = (w - bars * (barW + 6)) / 2;
        ctx.fillStyle = 'rgba(34, 211, 238, 0.42)';
        for (let i = 0; i < bars; i++) {
          const amp = isPlaying ? 8 + Math.abs(Math.sin(t * 4.5 + i * 0.55)) * 24 : 6;
          ctx.fillRect(startBarX + i * (barW + 6), h - 42 - amp, barW, amp);
        }
      }

      rafId = window.requestAnimationFrame(renderFrame);
    };

    rafId = window.requestAnimationFrame(renderFrame);
    return () => window.cancelAnimationFrame(rafId);
  }, [
    isSampleReel,
    isPlaying,
    speed,
    isLongPressBoost,
    longPressDynamicSpeed,
    settings.repeatMode,
    settings.autoNextCountdownSeconds,
    durationMs,
    loopA,
    loopB,
    nextVideo,
  ]);

  // Periodically flush progress on sample reels without thrashing interval every rAF frame
  useEffect(() => {
    if (!isSampleReel || !isPlaying) return;
    const id = window.setInterval(() => {
      onUpdateProgressRef.current(video.id, Math.round(positionRef.current), durationMs);
    }, 800);
    return () => window.clearInterval(id);
  }, [isSampleReel, isPlaying, video.id, durationMs]);

  // Attach Web Audio DSP when video element mounts
  useEffect(() => {
    const el = videoRef.current;
    if (!el || !resolvedSrc) return;
    if (!dspRef.current) {
      dspRef.current = new WebAudioDspController();
    }
    dspRef.current.attach(el);
    dspRef.current.applySettings(settings.channelBalance, volumePercent, settings.eqBands);
  }, [resolvedSrc, settings.channelBalance, settings.eqBands, volumePercent]);

  // Real WebGL 360° VR Sphere Render Loop when VR mode is active
  useEffect(() => {
    if (!vrMode) {
      vrRendererRef.current?.dispose();
      vrRendererRef.current = null;
      return;
    }
    const vrCanvas = vrCanvasRef.current;
    if (!vrCanvas) return;
    const renderer = new VrSphereRenderer();
    if (!renderer.init(vrCanvas)) {
      return;
    }
    vrRendererRef.current = renderer;

    let rafId = 0;
    const drawVr = () => {
      const source: TexImageSource | null =
        resolvedSrc && videoRef.current && videoRef.current.readyState >= 2
          ? videoRef.current
          : canvasRef.current;
      renderer.renderFrame(
        source,
        {...vrCameraRef.current, mirrored},
        vrCanvas.width,
        vrCanvas.height,
      );
      rafId = window.requestAnimationFrame(drawVr);
    };
    rafId = window.requestAnimationFrame(drawVr);
    return () => {
      window.cancelAnimationFrame(rafId);
      renderer.dispose();
      vrRendererRef.current = null;
    };
  }, [vrMode, resolvedSrc, mirrored]);

  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;
    el.playbackRate = isLongPressBoost ? longPressDynamicSpeed : speed;
  }, [speed, isLongPressBoost, longPressDynamicSpeed]);

  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;
    el.muted = muted;
    el.volume = Math.min(1, Math.max(0, volumePercent / 100));
    dspRef.current?.applySettings(settings.channelBalance, muted ? 0 : volumePercent, settings.eqBands);
  }, [muted, volumePercent, settings.channelBalance, settings.eqBands]);

  // MediaSession OS metadata & handlers
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return;
    try {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: video.title,
        artist: 'PSK Video Player',
        album: video.folderPath,
      });
      navigator.mediaSession.setActionHandler('play', () => {
        void videoRef.current?.play();
        setIsPlaying(true);
      });
      navigator.mediaSession.setActionHandler('pause', () => {
        videoRef.current?.pause();
        setIsPlaying(false);
      });
      navigator.mediaSession.setActionHandler('seekbackward', () =>
        seekBy(-settings.seekStepSeconds * 1000),
      );
      navigator.mediaSession.setActionHandler('seekforward', () =>
        seekBy(settings.seekStepSeconds * 1000),
      );
    } catch {
      // Ignore environments without MediaSession actions
    }
  }, [video.title, video.folderPath, settings.seekStepSeconds]);

  // Sleep timer countdown
  useEffect(() => {
    if (sleepMinutes == null) return;
    const timer = window.setTimeout(() => {
      videoRef.current?.pause();
      setIsPlaying(false);
      setSleepMinutes(null);
      flashStatus('Sleep timer paused playback');
    }, sleepMinutes * 60_000);
    return () => window.clearTimeout(timer);
  }, [sleepMinutes]);

  // Auto-next countdown
  useEffect(() => {
    if (autoNextCountdown == null || !nextVideo) return;
    if (autoNextCountdown <= 0) {
      onSelectVideo(nextVideo);
      return;
    }
    const timer = window.setTimeout(() => {
      setAutoNextCountdown((prev) => (prev != null ? prev - 1 : null));
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [autoNextCountdown, nextVideo, onSelectVideo]);

  // Keyboard shortcuts
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (
        e.target instanceof HTMLInputElement ||
        e.target instanceof HTMLTextAreaElement ||
        e.target instanceof HTMLSelectElement
      ) {
        return;
      }
      const action = resolveKeyboardShortcut(e.key);
      if (!action) return;
      e.preventDefault();
      if (action === 'toggleLock') {
        setIsLocked((prev) => !prev);
        return;
      }
      if (isLocked) return;

      switch (action) {
        case 'togglePlay':
          togglePlay();
          break;
        case 'seekBackward':
          seekBy(-settings.seekStepSeconds * 1000);
          break;
        case 'seekForward':
          seekBy(settings.seekStepSeconds * 1000);
          break;
        case 'volumeUp': {
          const next = Math.min(200, volumePercent + 10);
          setVolumePercent(next);
          flashHud(`Volume ${next}%`);
          break;
        }
        case 'volumeDown': {
          const next = Math.max(0, volumePercent - 10);
          setVolumePercent(next);
          flashHud(`Volume ${next}%`);
          break;
        }
        case 'toggleMute':
          setMuted((m) => !m);
          break;
        case 'toggleFullscreen':
          void toggleFullscreen();
          break;
        case 'toggleSubtitles':
          setActiveSubtitleId((prev) => (prev ? null : video.subtitles[0]?.id ?? null));
          break;
        case 'speedDown':
          setSpeed((s) => Math.max(0.25, Number((s - 0.25).toFixed(2))));
          break;
        case 'speedUp':
          setSpeed((s) => Math.min(4.0, Number((s + 0.25).toFixed(2))));
          break;
        case 'framePrev':
          stepFrame(-1);
          break;
        case 'frameNext':
          stepFrame(1);
          break;
        case 'screenshot':
          captureScreenshot();
          break;
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  function flashHud(msg: string) {
    setHudMessage(msg);
    window.setTimeout(() => {
      setHudMessage((curr) => (curr === msg ? null : curr));
    }, 1100);
  }

  function flashStatus(msg: string) {
    setStatusToast(msg);
    window.setTimeout(() => {
      setStatusToast((curr) => (curr === msg ? null : curr));
    }, 2400);
  }

  function togglePlay() {
    dspRef.current?.resume();
    const el = videoRef.current;
    if (!el || !resolvedSrc) {
      setIsPlaying((p) => !p);
      return;
    }
    if (el.paused) {
      void el.play().catch(() => undefined);
      setIsPlaying(true);
    } else {
      el.pause();
      setIsPlaying(false);
    }
  }

  function seekTo(targetMs: number) {
    const clamped = Math.max(0, Math.min(durationMs, targetMs));
    positionRef.current = clamped;
    setPositionMs(clamped);
    onUpdateProgress(video.id, clamped, durationMs);
    const el = videoRef.current;
    if (el && Number.isFinite(el.duration) && el.duration > 0) {
      el.currentTime = Math.min(el.duration, clamped / 1000);
    }
  }

  function seekBy(deltaMs: number) {
    seekTo(positionRef.current + deltaMs);
    flashHud(formatSeekDelta(deltaMs));
  }

  function stepFrame(dir: -1 | 1) {
    if (videoRef.current && !videoRef.current.paused) {
      videoRef.current.pause();
    }
    setIsPlaying(false);
    const nextMs = stepFramePositionMs(positionRef.current, video.fps || 30, dir, durationMs);
    seekTo(nextMs);
    flashHud(dir > 0 ? '+1 Frame' : '-1 Frame');
  }

  async function toggleFullscreen() {
    const host = containerRef.current;
    if (!host) return;
    try {
      if (document.fullscreenElement) {
        await document.exitFullscreen();
      } else if (host.requestFullscreen) {
        await host.requestFullscreen();
      } else {
        flashStatus('Fullscreen API unavailable on this browser');
      }
    } catch {
      flashStatus('Fullscreen blocked by embedded preview frame');
    }
  }

  async function triggerPip() {
    const el = videoRef.current;
    if (!el) {
      onLaunchFloating(Math.round(positionRef.current), isPlaying);
      return;
    }
    try {
      if (document.pictureInPictureElement) {
        await document.exitPictureInPicture();
      } else if (typeof el.requestPictureInPicture === 'function') {
        await el.requestPictureInPicture();
      } else {
        onLaunchFloating(Math.round(positionRef.current), isPlaying);
      }
    } catch {
      onLaunchFloating(Math.round(positionRef.current), isPlaying);
    }
  }

  function captureScreenshot() {
    const canvasSource = canvasRef.current;
    const videoEl = videoRef.current;
    try {
      const target = document.createElement('canvas');
      if (videoEl && videoEl.videoWidth > 0) {
        target.width = videoEl.videoWidth;
        target.height = videoEl.videoHeight;
        target.getContext('2d')?.drawImage(videoEl, 0, 0);
      } else if (canvasSource) {
        target.width = canvasSource.width;
        target.height = canvasSource.height;
        target.getContext('2d')?.drawImage(canvasSource, 0, 0);
      } else {
        flashStatus('Video frame not initialized');
        return;
      }
      const url = target.toDataURL('image/png');
      const a = document.createElement('a');
      a.href = url;
      a.download = `${video.title.replace(/\s+/g, '_')}_${formatTimecode(positionRef.current)}.png`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      flashStatus('PNG screenshot captured');
    } catch {
      flashStatus('Frame capture blocked by cross-origin CORS headers');
    }
  }

  async function handleSubtitleFileUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const text = await file.text();
    const track = parseSubtitleFile(file.name, text);
    onAddSubtitleTrack(video.id, track);
    setActiveSubtitleId(track.id);
    flashStatus(`Loaded ${track.cues.length} cues (${track.format.toUpperCase()})`);
  }

  function downloadSubtitleExport(fmt: 'srt' | 'vtt') {
    const track = video.subtitles.find((t) => t.id === activeSubtitleId);
    if (!track) return;
    const content =
      fmt === 'srt'
        ? exportCuesToSrt(track.cues, subtitleSyncMs)
        : exportCuesToVtt(track.cues, subtitleSyncMs);
    const blob = new Blob([content], {type: 'text/plain;charset=utf-8'});
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${video.title}.${fmt}`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
    flashStatus(`Exported .${fmt.toUpperCase()} subtitle file`);
  }

  async function translateActiveSubtitles() {
    const track = video.subtitles.find((t) => t.id === activeSubtitleId);
    if (!track) return;
    if (!settings.libreTranslateUrl.trim()) {
      setTranslatedStatus('Configure your free LibreTranslate server URL in Settings to translate cues.');
      return;
    }
    try {
      setTranslatedStatus('Translating via LibreTranslate...');
      const payload = buildLibreTranslatePayload(
        track.cues.slice(0, 25),
        'auto',
        'en',
        settings.libreTranslateApiKey || undefined,
      );
      const res = await fetch(`${settings.libreTranslateUrl.replace(/\/$/, '')}/translate`, {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify(payload),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const json = (await res.json()) as {translatedText?: string | string[]};
      const translatedArr = Array.isArray(json.translatedText)
        ? json.translatedText
        : [String(json.translatedText ?? '')];
      const newTrack: SubtitleTrack = {
        id: `sub_tr_${Date.now()}`,
        label: `${track.label} (Translated)`,
        language: 'Translated',
        format: track.format,
        cues: track.cues.map((c, idx) => ({
          ...c,
          text: translatedArr[idx] || c.text,
        })),
        isExternal: true,
      };
      onAddSubtitleTrack(video.id, newTrack);
      setActiveSubtitleId(newTrack.id);
      setTranslatedStatus('Translated subtitle track added');
    } catch (err) {
      setTranslatedStatus(
        err instanceof Error ? `Translation failed: ${err.message}` : 'Translation request failed',
      );
    }
  }

  // Pointer Gesture Handlers (respects toggles, brightnessSide, sensitivity, long-press slide speed, and 2-finger lock)
  function handleSurfacePointerDown(e: React.PointerEvent<HTMLDivElement>) {
    activePointersRef.current.add(e.pointerId);
    if (activePointersRef.current.size === 2) {
      if (gestureRef.current.longPressTimer) {
        window.clearTimeout(gestureRef.current.longPressTimer);
        gestureRef.current.longPressTimer = null;
      }
      gestureRef.current.longPressActive = false;
      setIsLongPressBoost(false);
      setIsLocked((prev) => !prev);
      flashHud(isLocked ? 'Controls Unlocked' : 'Two-Finger Lock Enabled');
      return;
    }
    if (isLocked) return;

    const g = gestureRef.current;
    g.startX = e.clientX;
    g.startY = e.clientY;
    g.lastX = e.clientX;
    g.mode = 'none';
    g.startBrightness = brightness;
    g.startVolume = volumePercent;
    g.startPosMs = positionRef.current;
    g.longPressActive = false;
    g.longPressOriginX = e.clientX;
    g.longPressBaseSpeed = settings.longPressSpeed;
    g.didDrag = false;

    if (g.longPressTimer) window.clearTimeout(g.longPressTimer);
    if (settings.gestureLongPressEnabled) {
      g.longPressTimer = window.setTimeout(() => {
        if (!g.didDrag) {
          g.longPressActive = true;
          g.longPressOriginX = g.lastX;
          g.longPressBaseSpeed = settings.longPressSpeed;
          setLongPressDynamicSpeed(settings.longPressSpeed);
          setIsLongPressBoost(true);
          setHudMessage(`${settings.longPressSpeed}x Speed · Slide ←/→`);
        }
      }, 450);
    }
  }

  function handleSurfacePointerMove(e: React.PointerEvent<HTMLDivElement>) {
    if (isLocked) return;
    const g = gestureRef.current;
    g.lastX = e.clientX;

    // While long-press speed hold is active, horizontal sliding directly adjusts playback speed
    if (g.longPressActive) {
      const rect = e.currentTarget.getBoundingClientRect();
      const nextSpeed = computeGestureLongPressSpeed(
        g.longPressBaseSpeed,
        e.clientX - g.longPressOriginX,
        rect.width,
        settings.gestureSensitivity,
      );
      setLongPressDynamicSpeed(nextSpeed);
      setHudMessage(`${nextSpeed}x Speed · Slide ←/→`);
      return;
    }

    const dx = e.clientX - g.startX;
    const dy = e.clientY - g.startY;
    if (Math.abs(dx) < 14 && Math.abs(dy) < 14) return;

    g.didDrag = true;
    if (g.longPressTimer) {
      window.clearTimeout(g.longPressTimer);
      g.longPressTimer = null;
    }

    // In 360° VR Sphere mode, dragging pans the 3D camera orientation
    if (vrMode) {
      const stepYaw = (e.clientX - g.lastX) * -0.28;
      const rect = e.currentTarget.getBoundingClientRect();
      const pitchDelta = -(dy / Math.max(200, rect.height)) * 2.5;
      setVrCamera((prev) =>
        clampVrCamera({
          ...prev,
          yawDeg: prev.yawDeg + stepYaw,
          pitchDeg: prev.pitchDeg + pitchDelta,
        }),
      );
      return;
    }

    const rect = e.currentTarget.getBoundingClientRect();
    if (g.mode === 'none') {
      if (Math.abs(dx) > Math.abs(dy)) {
        if (!settings.gestureSeekEnabled) return;
        g.mode = 'seek';
      } else {
        const isLeftHalf = g.startX - rect.left < rect.width / 2;
        const wantBrightness =
          settings.brightnessSide === 'left' ? isLeftHalf : !isLeftHalf;
        if (wantBrightness && settings.gestureBrightnessEnabled) {
          g.mode = 'brightness';
        } else if (!wantBrightness && settings.gestureVolumeEnabled) {
          g.mode = 'volume';
        } else {
          return;
        }
      }
    }

    if (g.mode === 'brightness') {
      const nextB = computeGestureBrightness(
        g.startBrightness,
        dy,
        rect.height,
        settings.gestureSensitivity,
      );
      setBrightness(nextB);
      flashHud(`Brightness ${Math.round(nextB * 100)}%`);
    } else if (g.mode === 'volume') {
      const nextV = computeGestureVolume(
        g.startVolume,
        dy,
        rect.height,
        settings.gestureSensitivity,
      );
      setVolumePercent(nextV);
      setMuted(nextV === 0);
      flashHud(`Volume ${nextV}%`);
    } else if (g.mode === 'seek') {
      const nextPos = computeGestureSeekMs(
        g.startPosMs,
        dx,
        rect.width,
        durationMs,
        settings.gestureSensitivity,
      );
      seekTo(nextPos);
      flashHud(`${formatTimecode(nextPos)} (${formatSeekDelta(nextPos - g.startPosMs)})`);
    }
  }

  function handleSurfacePointerUp(e: React.PointerEvent<HTMLDivElement>) {
    activePointersRef.current.delete(e.pointerId);
    const g = gestureRef.current;
    if (g.longPressTimer) {
      window.clearTimeout(g.longPressTimer);
      g.longPressTimer = null;
    }
    if (g.longPressActive || isLongPressBoost) {
      g.longPressActive = false;
      setIsLongPressBoost(false);
      setHudMessage(null);
      return;
    }
    if (isLocked || g.didDrag) return;

    const rect = e.currentTarget.getBoundingClientRect();
    const now = Date.now();
    const isDoubleTap = settings.gestureDoubleTapEnabled && now - lastTapRef.current.time < 280;
    lastTapRef.current = {time: now, x: e.clientX};

    if (isDoubleTap) {
      const relX = e.clientX - rect.left;
      if (relX < rect.width * 0.4) {
        seekBy(-settings.seekStepSeconds * 1000);
      } else if (relX > rect.width * 0.6) {
        seekBy(settings.seekStepSeconds * 1000);
      } else {
        togglePlay();
      }
    } else {
      setControlsVisible((v) => !v);
    }
  }

  function handleSurfacePointerCancel(e: React.PointerEvent<HTMLDivElement>) {
    activePointersRef.current.delete(e.pointerId);
    const g = gestureRef.current;
    if (g.longPressTimer) {
      window.clearTimeout(g.longPressTimer);
      g.longPressTimer = null;
    }
    if (g.longPressActive || isLongPressBoost) {
      g.longPressActive = false;
      setIsLongPressBoost(false);
      setHudMessage(null);
    }
  }

  const activeTrack = video.subtitles.find((t) => t.id === activeSubtitleId) ?? null;
  const activeCues = activeTrack
    ? findActiveCues(activeTrack.cues, positionMs, subtitleSyncMs)
    : [];
  const introOutroState = checkIntroOutroState(video, positionMs);
  const posterBg = video.thumbnailUrl || video.omdbPosterUrl;

  return (
    <div
      ref={containerRef}
      role="region"
      aria-label="Full-screen video player"
      className="fixed inset-0 z-50 flex flex-col bg-black text-white select-none"
    >
      <input
        ref={subtitleInputRef}
        type="file"
        accept=".srt,.vtt,.ass,.ssa,.ttml,.xml"
        className="sr-only"
        aria-label="Upload local subtitle file"
        onChange={(e) => void handleSubtitleFileUpload(e)}
      />

      {/* Video Surface & Gesture Canvas */}
      <div
        onPointerDown={handleSurfacePointerDown}
        onPointerMove={handleSurfacePointerMove}
        onPointerUp={handleSurfacePointerUp}
        onPointerCancel={handleSurfacePointerCancel}
        onContextMenu={(e) => e.preventDefault()}
        className="relative flex flex-1 items-center justify-center overflow-hidden bg-black touch-none"
      >
        {/* Ambient Cinema Glow Backdrop (YouTube Premium style) */}
        {settings.ambientGlowEnabled && posterBg && (
          <img
            src={posterBg}
            alt=""
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 h-full w-full scale-110 object-cover opacity-25 blur-3xl"
          />
        )}

        {resolvedSrc && !playbackError ? (
          <video
            ref={videoRef}
            src={isHlsStream ? undefined : resolvedSrc}
            autoPlay
            playsInline
            crossOrigin={video.sourceType === 'stream' ? 'anonymous' : undefined}
            className={`relative z-10 transition-transform duration-150 ${resolveAspectContainerStyle(aspectMode)} ${
              vrMode ? 'opacity-0 pointer-events-none' : ''
            }`}
            style={{
              filter: buildVideoCssFilter(brightness, hdrMode, nightMode),
              transform: buildVideoTransform(zoomScale, rotationDeg, mirrored, panX, panY),
            }}
            onLoadedMetadata={(e) => {
              const el = e.currentTarget;
              const d =
                Number.isFinite(el.duration) && el.duration > 0
                  ? Math.round(el.duration * 1000)
                  : durationMs;
              setDurationMs(d);
              if (video.positionMs > 0 && video.positionMs < d - 1000) {
                el.currentTime = video.positionMs / 1000;
              }
            }}
            onTimeUpdate={(e) => {
              const ms = Math.round(e.currentTarget.currentTime * 1000);
              positionRef.current = ms;
              setPositionMs(ms);
              onUpdateProgress(video.id, ms, durationMs);
              if (loopA != null && loopB != null && loopB > loopA && ms >= loopB) {
                seekTo(loopA);
              }
            }}
            onEnded={() => {
              if (settings.repeatMode === 'one') {
                seekTo(0);
                void videoRef.current?.play().catch(() => undefined);
                return;
              }
              setIsPlaying(false);
              if (nextVideo && settings.autoNextCountdownSeconds > 0) {
                setAutoNextCountdown(settings.autoNextCountdownSeconds);
              }
            }}
            onError={() => {
              setPlaybackError(
                classifyPlaybackError(
                  video.sourceType === 'stream'
                    ? 'NETWORK_INTERRUPTED fetch cors error'
                    : 'MEDIA_ERR_SRC_NOT_SUPPORTED codec profile',
                ),
              );
            }}
          />
        ) : playbackError ? (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            onPointerMove={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            className="relative z-20 mx-4 max-w-md rounded-3xl border border-amber-500/30 bg-[#0D131F]/95 p-6 text-center shadow-2xl space-y-4"
          >
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-amber-500/15 text-amber-400">
              <AlertTriangle className="h-6 w-6" />
            </div>
            <div className="space-y-1">
              <div className="text-[11px] font-mono uppercase tracking-wider text-amber-300">
                {playbackError.category}
              </div>
              <h3 className="text-base font-bold text-white">{playbackError.title}</h3>
              <p className="text-xs leading-relaxed text-slate-300">{playbackError.message}</p>
            </div>
            <div className="flex flex-wrap justify-center gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  onUpdateSettings({decoderPreference: 'software'});
                  setPlaybackError(null);
                  setResolvedSrc(video.uri);
                  flashStatus('Retrying with Software Decoder hint');
                }}
                className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-cyan-400 px-4 text-xs font-semibold text-slate-950"
              >
                <RotateCcw className="h-3.5 w-3.5" /> {playbackError.recoverableAction}
              </button>
              {nextVideo && (
                <button
                  type="button"
                  onClick={() => onSelectVideo(nextVideo)}
                  className="min-h-[40px] rounded-xl border border-white/15 px-4 text-xs font-medium text-white hover:bg-white/10"
                >
                  Skip to Next
                </button>
              )}
            </div>
          </div>
        ) : (
          /* Interactive 60fps HTML5 Cinema Stage for offline sample calibration reels */
          <canvas
            ref={canvasRef}
            width={1280}
            height={720}
            aria-label={`Interactive cinema canvas for ${video.title}`}
            className={`relative z-10 transition-transform duration-150 ${resolveAspectContainerStyle(aspectMode)} ${
              vrMode ? 'opacity-0 pointer-events-none' : ''
            }`}
            style={{
              filter: buildVideoCssFilter(brightness, hdrMode, nightMode),
              transform: buildVideoTransform(zoomScale, rotationDeg, mirrored, panX, panY),
            }}
          />
        )}

        {/* Real WebGL 360° VR Sphere Surface */}
        {vrMode && !playbackError && (
          <canvas
            ref={vrCanvasRef}
            width={1280}
            height={720}
            aria-label="360 degree VR sphere viewport"
            className="absolute inset-0 z-10 h-full w-full object-contain"
            style={{filter: buildVideoCssFilter(brightness, hdrMode, nightMode)}}
          />
        )}

        {/* Night mode warm low-blue-light filter overlay */}
        {nightMode && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 z-10 bg-amber-950/20 mix-blend-multiply"
          />
        )}

        {/* Active Subtitle Overlay */}
        {activeCues.length > 0 && (
          <div className="pointer-events-none absolute bottom-24 left-4 right-4 z-20 flex flex-col items-center text-center">
            <div
              className="max-w-3xl rounded-lg px-3.5 py-1.5 leading-snug whitespace-pre-line"
              style={buildSubtitleOverlayCss(settings.subtitleStyle)}
            >
              {activeCues.map((c) => c.text).join('\n')}
            </div>
          </div>
        )}

        {/* Gesture HUD */}
        {hudMessage && (
          <div className="pointer-events-none absolute top-1/2 left-1/2 z-30 -translate-x-1/2 -translate-y-1/2 rounded-2xl bg-black/80 px-5 py-3 text-base font-semibold text-cyan-300 backdrop-blur-md">
            {hudMessage}
          </div>
        )}

        {/* Status Toast */}
        {statusToast && (
          <div className="pointer-events-none absolute top-16 left-1/2 z-30 -translate-x-1/2 rounded-xl bg-slate-900/90 px-4 py-2 text-xs font-medium text-white ring-1 ring-white/15">
            {statusToast}
          </div>
        )}

        {/* Skip Intro / Next Episode Buttons */}
        {!isLocked && introOutroState === 'inIntro' && video.introEndMs && (
          <button
            type="button"
            onPointerDown={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => {
              e.stopPropagation();
              seekTo(video.introEndMs!);
              flashHud('Skipped Intro');
            }}
            className="absolute bottom-28 right-5 z-20 rounded-xl bg-white/95 px-4 py-2.5 text-xs font-semibold text-slate-950 shadow-xl hover:bg-cyan-300 transition"
          >
            Skip Intro
          </button>
        )}

        {!isLocked && introOutroState === 'inOutro' && nextVideo && (
          <button
            type="button"
            onPointerDown={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => {
              e.stopPropagation();
              onSelectVideo(nextVideo);
            }}
            className="absolute bottom-28 right-5 z-20 rounded-xl bg-cyan-400 px-4 py-2.5 text-xs font-semibold text-slate-950 shadow-xl hover:bg-cyan-300 transition"
          >
            Next: {nextVideo.title}
          </button>
        )}

        {/* Auto-Next Countdown Card */}
        {autoNextCountdown != null && nextVideo && (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            className="absolute bottom-28 right-5 z-30 flex items-center gap-3 rounded-2xl bg-slate-950/95 p-4 ring-1 ring-white/15 shadow-2xl"
          >
            <div className="text-left">
              <div className="text-xs text-slate-400 tabular-nums">
                Up next in {autoNextCountdown}s
              </div>
              <div className="max-w-[180px] truncate text-sm font-semibold text-white">
                {nextVideo.title}
              </div>
            </div>
            <button
              type="button"
              onClick={() => onSelectVideo(nextVideo)}
              className="rounded-xl bg-cyan-400 px-3 py-2 text-xs font-semibold text-slate-950"
            >
              Play Now
            </button>
            <button
              type="button"
              onClick={() => setAutoNextCountdown(null)}
              className="rounded-xl border border-white/20 px-2.5 py-2 text-xs text-slate-300"
            >
              Cancel
            </button>
          </div>
        )}

        {/* Screen Lock Overlay */}
        {isLocked && (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            className="absolute inset-0 z-30 flex items-end justify-center p-8"
          >
            <button
              type="button"
              onClick={() => {
                setIsLocked(false);
                setControlsVisible(true);
              }}
              className="inline-flex min-h-[44px] items-center gap-2 rounded-2xl bg-slate-950/85 px-5 py-3 text-sm font-semibold text-cyan-300 ring-1 ring-cyan-400/40 backdrop-blur-md"
            >
              <Unlock className="h-4 w-4" />
              Tap to Unlock Controls
            </button>
          </div>
        )}

        {/* Top Player Chrome */}
        {!isLocked && controlsVisible && (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            onPointerMove={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            className="absolute top-0 left-0 right-0 z-20 flex items-center justify-between gap-4 bg-gradient-to-b from-black/85 via-black/45 to-transparent px-4 py-3.5"
          >
            <div className="flex min-w-0 items-center gap-2.5">
              <button
                type="button"
                aria-label="Back to library"
                onClick={onClose}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/10 hover:bg-white/20 transition"
              >
                <ChevronLeft className="h-5 w-5" />
              </button>
              <div className="min-w-0">
                <h2 className="truncate text-sm font-semibold text-white">{video.title}</h2>
                <div className="flex items-center gap-1.5 text-[11px] text-slate-300 tabular-nums">
                  <span>{video.videoCodec}</span>
                  <span aria-hidden="true">·</span>
                  <span>{isLongPressBoost ? longPressDynamicSpeed : speed}x</span>
                  <span aria-hidden="true">·</span>
                  <span className="uppercase">{settings.decoderPreference}</span>
                  {loopA != null && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span className="text-cyan-300">
                        Loop {formatTimecode(loopA)}–{loopB != null ? formatTimecode(loopB) : '...'}
                      </span>
                    </>
                  )}
                </div>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <div className="inline-flex items-center gap-0.5 rounded-xl bg-white/[0.08] p-0.5 backdrop-blur-md">
                <button
                  type="button"
                  aria-label={video.isFavorite ? 'Remove from favourites' : 'Add to favourites'}
                  onClick={() => onToggleFavorite(video)}
                  className={`flex h-9 w-9 items-center justify-center rounded-lg hover:bg-white/15 transition ${
                    video.isFavorite ? 'text-[#22C55E]' : 'text-white'
                  }`}
                >
                  <Heart className={`h-4 w-4 ${video.isFavorite ? 'fill-current' : ''}`} />
                </button>
                <button
                  type="button"
                  aria-label="Repeat queue mode"
                  onClick={() => {
                    const modes: RepeatMode[] = ['off', 'one', 'all', 'shuffle'];
                    const nextMode = modes[(modes.indexOf(settings.repeatMode) + 1) % modes.length];
                    onUpdateSettings({repeatMode: nextMode});
                    flashHud(`Repeat: ${nextMode.toUpperCase()}`);
                  }}
                  className={`flex h-9 px-2.5 items-center gap-1 rounded-lg text-xs font-medium transition ${
                    settings.repeatMode !== 'off'
                      ? 'bg-[#22C55E]/20 text-[#22C55E]'
                      : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Repeat className="h-3.5 w-3.5" />
                  <span className="uppercase">{settings.repeatMode}</span>
                </button>
                {settings.showLockButton && (
                  <button
                    type="button"
                    aria-label="Lock player controls"
                    onClick={() => setIsLocked(true)}
                    className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-200 hover:bg-white/15 transition"
                  >
                    <Lock className="h-4 w-4" />
                  </button>
                )}
              </div>

              <div className="inline-flex items-center gap-0.5 rounded-xl bg-white/[0.08] p-0.5 backdrop-blur-md">
                <button
                  type="button"
                  aria-label="Open floating window"
                  onClick={() => onLaunchFloating(Math.round(positionRef.current), isPlaying)}
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-200 hover:bg-white/15 transition"
                >
                  <AppWindow className="h-4 w-4" />
                </button>
                {settings.showPipButton && (
                  <button
                    type="button"
                    aria-label="Picture in Picture"
                    onClick={() => void triggerPip()}
                    className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-200 hover:bg-white/15 transition"
                  >
                    <PictureInPicture2 className="h-4 w-4" />
                  </button>
                )}
                <button
                  type="button"
                  aria-label="Minimize to mini player"
                  onClick={() => onMinimize(Math.round(positionRef.current), isPlaying)}
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-200 hover:bg-white/15 transition"
                >
                  <Minimize2 className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  aria-label="Toggle fullscreen"
                  onClick={() => void toggleFullscreen()}
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-200 hover:bg-white/15 transition"
                >
                  <Maximize className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  aria-label="Open player menu drawer"
                  onClick={() => {
                    setDrawerView('main');
                    setDrawerOpen((o) => !o);
                  }}
                  className={`flex h-9 w-9 items-center justify-center rounded-lg transition ${
                    drawerOpen ? 'bg-[#22C55E] text-black' : 'text-white hover:bg-white/15'
                  }`}
                >
                  <MoreVertical className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Bottom Player Transport & Studio Toolbar */}
        {!isLocked && controlsVisible && (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            onPointerMove={(e) => e.stopPropagation()}
            onPointerUp={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            className="absolute bottom-0 left-0 right-0 z-20 bg-gradient-to-t from-black/95 via-black/75 to-transparent px-4 pb-4 pt-8"
          >
            {/* Scrubber with Bookmark ticks + Elapsed/Remaining Toggle */}
            <div className="relative mb-3 flex items-center gap-3">
              <span className="w-12 text-right font-mono text-xs text-slate-200 tabular-nums">
                {formatTimecode(positionMs)}
              </span>
              <div className="relative flex-1">
                <input
                  type="range"
                  aria-label="Seek video timeline"
                  min={0}
                  max={Math.max(1000, durationMs)}
                  value={Math.min(durationMs, positionMs)}
                  onChange={(e) => seekTo(Number(e.target.value))}
                  className="psk-slider w-full bg-white/20 rounded-full"
                />
                {videoBookmarks.map((b) => {
                  const pct = durationMs > 0 ? (b.positionMs / durationMs) * 100 : 0;
                  return (
                    <span
                      key={b.id}
                      title={`${b.label} (${formatTimecode(b.positionMs)})`}
                      className="pointer-events-none absolute top-1/2 h-2.5 w-2.5 -translate-y-1/2 rounded-full bg-amber-400 ring-2 ring-black"
                      style={{left: `calc(${Math.min(99, Math.max(0, pct))}% - 5px)`}}
                    />
                  );
                })}
              </div>
              <button
                type="button"
                aria-label="Toggle remaining timecode"
                onClick={() => setShowRemaining((r) => !r)}
                className="w-14 text-left font-mono text-xs text-slate-300 hover:text-white tabular-nums"
              >
                {showRemaining
                  ? `-${formatTimecode(Math.max(0, durationMs - positionMs))}`
                  : formatTimecode(durationMs)}
              </button>
            </div>

            {/* Unified Transport Dock + Unified Studio Rail */}
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div className="inline-flex items-center gap-0.5 rounded-2xl bg-white/[0.08] p-1 backdrop-blur-md">
                {prevVideo && (
                  <button
                    type="button"
                    aria-label="Previous video"
                    onClick={() => onSelectVideo(prevVideo)}
                    className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-200 hover:bg-white/15 transition"
                  >
                    <SkipBack className="h-4 w-4" />
                  </button>
                )}
                <button
                  type="button"
                  aria-label={`Seek back ${settings.seekStepSeconds} seconds`}
                  onClick={() => seekBy(-settings.seekStepSeconds * 1000)}
                  className="flex h-9 px-2.5 items-center rounded-xl text-xs font-medium text-slate-200 hover:bg-white/15 tabular-nums transition"
                >
                  -{settings.seekStepSeconds}s
                </button>
                {settings.showFrameStepButton && (
                  <button
                    type="button"
                    aria-label="Previous frame"
                    onClick={() => stepFrame(-1)}
                    className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-200 hover:bg-white/15 transition"
                  >
                    <StepBack className="h-4 w-4" />
                  </button>
                )}
                <button
                  type="button"
                  onClick={togglePlay}
                  aria-label={isPlaying ? 'Pause' : 'Play'}
                  className="mx-0.5 flex h-10 w-10 items-center justify-center rounded-xl bg-[#22C55E] text-black hover:bg-[#34D399] transition"
                >
                  {isPlaying ? <Pause className="h-5 w-5" /> : <Play className="ml-0.5 h-5 w-5 fill-current" />}
                </button>
                {settings.showFrameStepButton && (
                  <button
                    type="button"
                    aria-label="Next frame"
                    onClick={() => stepFrame(1)}
                    className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-200 hover:bg-white/15 transition"
                  >
                    <StepForward className="h-4 w-4" />
                  </button>
                )}
                <button
                  type="button"
                  aria-label={`Seek forward ${settings.seekStepSeconds} seconds`}
                  onClick={() => seekBy(settings.seekStepSeconds * 1000)}
                  className="flex h-9 px-2.5 items-center rounded-xl text-xs font-medium text-slate-200 hover:bg-white/15 tabular-nums transition"
                >
                  +{settings.seekStepSeconds}s
                </button>
                {nextVideo && (
                  <button
                    type="button"
                    aria-label="Next video"
                    onClick={() => onSelectVideo(nextVideo)}
                    className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-200 hover:bg-white/15 transition"
                  >
                    <SkipForward className="h-4 w-4" />
                  </button>
                )}
              </div>

              <div className="inline-flex flex-wrap items-center gap-0.5 rounded-2xl bg-white/[0.08] p-1 backdrop-blur-md">
                {settings.showSpeedButton && (
                  <button
                    type="button"
                    onClick={() => {
                      const speeds = [0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0, 4.0];
                      const next = speeds[(speeds.indexOf(speed) + 1) % speeds.length] ?? 1.0;
                      setSpeed(next);
                      flashHud(`${next}x`);
                    }}
                    className="inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium text-slate-200 hover:bg-white/15 tabular-nums transition"
                  >
                    <Gauge className="h-3.5 w-3.5" /> {speed}x
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => {
                    setDrawerView('subtitle');
                    setDrawerOpen(true);
                  }}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium transition ${
                    drawerOpen && drawerView === 'subtitle'
                      ? 'bg-[#22C55E] text-black font-semibold'
                      : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Subtitles className="h-3.5 w-3.5" /> Subtitles
                </button>
                <button
                  type="button"
                  onClick={() => setStudioTab((t) => (t === 'audio' ? 'none' : 'audio'))}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium transition ${
                    studioTab === 'audio' ? 'bg-[#22C55E] text-black font-semibold' : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Volume2 className="h-3.5 w-3.5" /> Audio &amp; EQ
                </button>
                <button
                  type="button"
                  onClick={() => setStudioTab((t) => (t === 'video' ? 'none' : 'video'))}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium transition ${
                    studioTab === 'video' ? 'bg-[#22C55E] text-black font-semibold' : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Sliders className="h-3.5 w-3.5" /> Video &amp; HDR
                </button>
                <button
                  type="button"
                  onClick={() => setStudioTab((t) => (t === 'tools' ? 'none' : 'tools'))}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium transition ${
                    studioTab === 'tools' ? 'bg-[#22C55E] text-black font-semibold' : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <FastForward className="h-3.5 w-3.5" /> Tools
                </button>
                <button
                  type="button"
                  onClick={() => setStudioTab((t) => (t === 'decoder' ? 'none' : 'decoder'))}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-xl px-2.5 text-xs font-medium transition ${
                    studioTab === 'decoder' ? 'bg-[#22C55E] text-black font-semibold' : 'text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Cpu className="h-3.5 w-3.5" /> Decoder
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Right-Side Frosted Control Drawer & Subtitle Submenu (Screenshots 1-4) */}
        {!isLocked && (
          <PlayerRightDrawer
            open={drawerOpen}
            view={drawerView}
            video={video}
            settings={settings}
            brightness={brightness}
            mirrored={mirrored}
            nightMode={nightMode}
            vrMode={vrMode}
            vrStereoSplit={vrCamera.stereoSplit}
            loopA={loopA}
            loopB={loopB}
            positionMs={positionMs}
            sleepMinutes={sleepMinutes}
            activeSubtitleId={activeSubtitleId}
            subtitleSyncMs={subtitleSyncMs}
            translatedStatus={translatedStatus}
            onChangeView={setDrawerView}
            onClose={() => setDrawerOpen(false)}
            onOpenModal={(modal) => setActiveModal(modal)}
            onShare={() => {
              if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
                void navigator.share({title: video.title, text: `Watching ${video.title} in PSK Video Player`}).catch(() => undefined);
              } else {
                flashStatus(`Share ready: ${video.fileName}`);
              }
            }}
            onToggleFavorite={() => onToggleFavorite(video)}
            onToggleVr={() => {
              setVrMode((v) => {
                const next = !v;
                flashHud(next ? 'VR 360° Sphere On' : 'VR Mode Off');
                return next;
              });
            }}
            onToggleVrStereo={() =>
              setVrCamera((prev) => ({...prev, stereoSplit: !prev.stereoSplit}))
            }
            onAbRepeatAction={() => {
              if (loopA == null) {
                setLoopA(positionMs);
                flashHud(`Loop A: ${formatTimecode(positionMs)}`);
              } else if (loopB == null) {
                if (positionMs <= loopA) {
                  setLoopB(loopA);
                  setLoopA(positionMs);
                  flashHud(`Loop A-B: ${formatTimecode(positionMs)}–${formatTimecode(loopA)}`);
                } else {
                  setLoopB(positionMs);
                  flashHud(`Loop B: ${formatTimecode(positionMs)}`);
                }
              } else {
                setLoopA(null);
                setLoopB(null);
                flashHud('A-B Loop cleared');
              }
            }}
            onClearAbRepeat={() => {
              setLoopA(null);
              setLoopB(null);
              flashHud('A-B Loop cleared');
            }}
            onToggleNightMode={() => {
              setNightMode((n) => {
                const next = !n;
                flashHud(next ? 'Night mode On' : 'Night mode Off');
                return next;
              });
            }}
            onToggleMirror={() => {
              setMirrored((m) => {
                const next = !m;
                flashHud(next ? 'Mirror mode On' : 'Mirror mode Off');
                return next;
              });
            }}
            onSetRepeatMode={(mode) => {
              onUpdateSettings({repeatMode: mode});
              flashHud(`Loop: ${mode.toUpperCase()}`);
            }}
            onSetBrightness={(b) => setBrightness(b)}
            onSetDecoderPreference={(pref) => {
              onUpdateSettings({decoderPreference: pref});
              flashStatus(`${pref.toUpperCase()} Decoder selected`);
            }}
            onSelectSubtitle={(id) => setActiveSubtitleId(id)}
            onSelectSubtitleFile={() => subtitleInputRef.current?.click()}
            onTranslateSubtitle={() => void translateActiveSubtitles()}
            onAdjustSubSync={(delta) =>
              setSubtitleSyncMs((prev) => (delta === 0 ? 0 : prev + delta))
            }
            onSetSubFontSize={(px) =>
              onUpdateSettings({subtitleStyle: {...settings.subtitleStyle, fontSizePx: px}})
            }
          />
        )}

        {/* Centered Modals (Online subtitles Screenshot 7, Equalizer, Cut, Timer, Tutorials, Info, etc.) */}
        <PlayerSubModalsHost
          activeModal={activeModal}
          video={video}
          settings={settings}
          bookmarks={bookmarks}
          positionMs={positionMs}
          durationMs={durationMs}
          volumePercent={volumePercent}
          muted={muted}
          activeAudioTrackId={activeAudioTrackId}
          sleepMinutes={sleepMinutes}
          vrStereoSplit={vrCamera.stereoSplit}
          vrMode={vrMode}
          videoRef={videoRef}
          canvasRef={canvasRef}
          onClose={() => setActiveModal('none')}
          onUpdateSettings={onUpdateSettings}
          onSetVolumePercent={setVolumePercent}
          onSetMuted={setMuted}
          onSelectAudioTrack={setActiveAudioTrackId}
          onSetSleepMinutes={setSleepMinutes}
          onSeekTo={seekTo}
          onAddBookmark={onAddBookmark}
          onDeleteBookmark={onDeleteBookmark}
          onUpdateMarkers={onUpdateMarkers}
          onApplySubtitleTrack={(track) => {
            onAddSubtitleTrack(video.id, track);
            setActiveSubtitleId(track.id);
          }}
          onToggleVrStereo={() =>
            setVrCamera((prev) => ({...prev, stereoSplit: !prev.stereoSplit}))
          }
          onStatus={flashStatus}
        />
      </div>

      {/* Expandable Player Studio Drawer */}
      {studioTab !== 'none' && !isLocked && (
        <div
          aria-label="Player studio panel"
          className="max-h-[46vh] overflow-y-auto border-t border-white/10 bg-[#0C111C] px-5 py-4"
        >
          <div className="mx-auto max-w-5xl">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="text-sm font-semibold text-white capitalize">
                {studioTab === 'audio'
                  ? 'Audio Tracks, Balance & 5-Band EQ'
                  : studioTab === 'decoder'
                    ? 'Decoder Pipeline & Stream Telemetry'
                    : `${studioTab} Studio`}
              </h3>
              <button
                type="button"
                aria-label="Close studio drawer"
                onClick={() => setStudioTab('none')}
                className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/10 hover:bg-white/20"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {studioTab === 'subtitles' && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Active Subtitle Track</div>
                  <div className="flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      onClick={() => setActiveSubtitleId(null)}
                      className={`rounded-lg px-2.5 py-1.5 ${
                        activeSubtitleId === null ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 text-slate-300'
                      }`}
                    >
                      Off
                    </button>
                    {video.subtitles.map((track) => (
                      <button
                        key={track.id}
                        type="button"
                        onClick={() => setActiveSubtitleId(track.id)}
                        className={`rounded-lg px-2.5 py-1.5 ${
                          activeSubtitleId === track.id
                            ? 'bg-cyan-400 text-slate-950 font-medium'
                            : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {track.label}
                      </button>
                    ))}
                  </div>
                  <button
                    type="button"
                    onClick={() => subtitleInputRef.current?.click()}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 px-3 py-1.5 text-slate-200 hover:bg-white/10"
                  >
                    <Upload className="h-3.5 w-3.5" /> Load Local SRT / VTT / ASS / TTML
                  </button>
                </div>

                <div className="space-y-2">
                  <div className="flex items-center justify-between text-slate-300">
                    <span>Sync Offset</span>
                    <span className="font-mono tabular-nums">{(subtitleSyncMs / 1000).toFixed(1)}s</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => setSubtitleSyncMs((s) => s - 200)}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      -0.2s
                    </button>
                    <button
                      type="button"
                      onClick={() => setSubtitleSyncMs(0)}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      Reset
                    </button>
                    <button
                      type="button"
                      onClick={() => setSubtitleSyncMs((s) => s + 200)}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      +0.2s
                    </button>
                  </div>

                  <div className="flex items-center justify-between text-slate-300 pt-1">
                    <span>Font Size</span>
                    <span className="font-mono tabular-nums">{settings.subtitleStyle.fontSizePx}px</span>
                  </div>
                  <input
                    type="range"
                    min={14}
                    max={36}
                    value={settings.subtitleStyle.fontSizePx}
                    onChange={(e) =>
                      onUpdateSettings({
                        subtitleStyle: {
                          ...settings.subtitleStyle,
                          fontSizePx: Number(e.target.value),
                        },
                      })
                    }
                    className="w-full"
                  />

                  <div className="flex items-center gap-2 pt-1">
                    {(['sans', 'serif', 'mono'] as const).map((ff) => (
                      <button
                        key={ff}
                        type="button"
                        onClick={() =>
                          onUpdateSettings({
                            subtitleStyle: {...settings.subtitleStyle, fontFamily: ff},
                          })
                        }
                        className={`rounded-lg px-2.5 py-1 capitalize ${
                          settings.subtitleStyle.fontFamily === ff
                            ? 'bg-cyan-400 text-slate-950 font-medium'
                            : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {ff}
                      </button>
                    ))}
                    <button
                      type="button"
                      onClick={() =>
                        onUpdateSettings({
                          subtitleStyle: {
                            ...settings.subtitleStyle,
                            isBold: !settings.subtitleStyle.isBold,
                          },
                        })
                      }
                      className={`rounded-lg px-2.5 py-1 ${
                        settings.subtitleStyle.isBold
                          ? 'bg-cyan-400 text-slate-950 font-bold'
                          : 'bg-white/10 text-slate-300'
                      }`}
                    >
                      Bold
                    </button>
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Export &amp; Translate</div>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      disabled={!activeTrack}
                      onClick={() => downloadSubtitleExport('srt')}
                      className="rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20 disabled:opacity-40"
                    >
                      Export .SRT
                    </button>
                    <button
                      type="button"
                      disabled={!activeTrack}
                      onClick={() => downloadSubtitleExport('vtt')}
                      className="rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20 disabled:opacity-40"
                    >
                      Export .VTT
                    </button>
                    <button
                      type="button"
                      disabled={!activeTrack}
                      onClick={() => void translateActiveSubtitles()}
                      className="rounded-lg bg-cyan-500/20 px-3 py-1.5 text-cyan-300 hover:bg-cyan-500/30 disabled:opacity-40"
                    >
                      Translate (LibreTranslate)
                    </button>
                  </div>
                  {translatedStatus && <p className="text-[11px] text-slate-400">{translatedStatus}</p>}
                </div>
              </div>
            )}

            {studioTab === 'audio' && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Audio Track &amp; Volume Boost</div>
                  <div className="flex flex-wrap gap-1.5">
                    {video.audioTracks.map((t, idx) => (
                      <button
                        key={t.id}
                        type="button"
                        onClick={() => {
                          setActiveAudioTrackId(t.id);
                          const nativeTracks = (
                            videoRef.current as
                              | (HTMLVideoElement & {audioTracks?: ArrayLike<{enabled: boolean}>})
                              | null
                          )?.audioTracks;
                          if (nativeTracks && nativeTracks.length > 0) {
                            for (let i = 0; i < nativeTracks.length; i += 1) {
                              nativeTracks[i].enabled = i === idx;
                            }
                          }
                          flashStatus(`Audio track: ${t.label}`);
                        }}
                        className={`rounded-lg px-2.5 py-1.5 ${
                          activeAudioTrackId === t.id
                            ? 'bg-cyan-400 text-slate-950 font-medium'
                            : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {t.label} ({t.channels})
                      </button>
                    ))}
                  </div>
                  <div className="flex items-center justify-between pt-2">
                    <span>Volume Boost</span>
                    <span className="font-mono tabular-nums">{muted ? 'Muted' : `${volumePercent}%`}</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      aria-label="Toggle mute"
                      onClick={() => setMuted((m) => !m)}
                      className="rounded-lg bg-white/10 p-1.5"
                    >
                      {muted ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
                    </button>
                    <input
                      type="range"
                      min={0}
                      max={200}
                      value={volumePercent}
                      onChange={(e) => {
                        setVolumePercent(Number(e.target.value));
                        setMuted(false);
                      }}
                      className="w-full"
                    />
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="flex items-center justify-between text-slate-300">
                    <span>Stereo L/R Balance</span>
                    <span className="font-mono tabular-nums">{settings.channelBalance.toFixed(2)}</span>
                  </div>
                  <input
                    type="range"
                    min={-1}
                    max={1}
                    step={0.05}
                    value={settings.channelBalance}
                    onChange={(e) => onUpdateSettings({channelBalance: Number(e.target.value)})}
                    className="w-full"
                  />
                  <div className="font-medium text-slate-300 pt-1">Equalizer Preset</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(['flat', 'cinema', 'bassBoost', 'vocal', 'night'] as Exclude<EqPreset, 'custom'>[]).map((p) => (
                      <button
                        key={p}
                        type="button"
                        onClick={() =>
                          onUpdateSettings({
                            eqPreset: p,
                            eqBands: [...EQ_PRESET_BANDS[p]],
                          })
                        }
                        className={`rounded-lg px-2.5 py-1 capitalize ${
                          settings.eqPreset === p ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {p}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="font-medium text-slate-300">5-Band Equalizer (dB)</div>
                  <div className="grid grid-cols-5 gap-2">
                    {EQ_FREQUENCIES.map((freq, idx) => (
                      <div key={freq} className="flex flex-col items-center gap-1">
                        <span className="font-mono text-[10px] text-slate-400 tabular-nums">
                          {settings.eqBands[idx] > 0 ? `+${settings.eqBands[idx]}` : settings.eqBands[idx]}
                        </span>
                        <input
                          type="range"
                          min={-12}
                          max={12}
                          step={0.5}
                          value={settings.eqBands[idx]}
                          onChange={(e) => {
                            const next: [number, number, number, number, number] = [...settings.eqBands];
                            next[idx] = Number(e.target.value);
                            onUpdateSettings({eqPreset: 'custom', eqBands: next});
                          }}
                          className="w-16"
                        />
                        <span className="font-mono text-[10px] text-slate-400">
                          {freq >= 1000 ? `${freq / 1000}k` : freq}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {studioTab === 'video' && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Aspect Ratio</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(['fit', 'fill', 'original', '16:9', '4:3', '21:9', 'stretch'] as AspectMode[]).map((mode) => (
                      <button
                        key={mode}
                        type="button"
                        onClick={() => {
                          setAspectMode(mode);
                          onUpdateSettings({aspectMode: mode});
                          flashHud(`Aspect: ${mode.toUpperCase()}`);
                        }}
                        className={`rounded-lg px-2.5 py-1.5 uppercase ${
                          aspectMode === mode ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {mode}
                      </button>
                    ))}
                  </div>

                  <div className="font-medium text-slate-300 pt-1">HDR / Color Profile</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(['auto', 'sdrToneMap', 'vividCinema', 'filmmaker'] as HdrMode[]).map((m) => (
                      <button
                        key={m}
                        type="button"
                        onClick={() => {
                          setHdrMode(m);
                          onUpdateSettings({hdrMode: m});
                          flashHud(`Color: ${m}`);
                        }}
                        className={`rounded-lg px-2.5 py-1.5 ${
                          hdrMode === m ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {m}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="inline-flex items-center gap-1"><Sun className="h-3.5 w-3.5" /> Brightness</span>
                    <span className="font-mono tabular-nums">{Math.round(brightness * 100)}%</span>
                  </div>
                  <input
                    type="range"
                    min={0.3}
                    max={1.5}
                    step={0.05}
                    value={brightness}
                    onChange={(e) => setBrightness(Number(e.target.value))}
                    className="w-full"
                  />

                  <div className="flex items-center justify-between pt-1">
                    <span>Zoom Scale</span>
                    <span className="font-mono tabular-nums">{Math.round(zoomScale * 100)}%</span>
                  </div>
                  <input
                    type="range"
                    min={1}
                    max={2.5}
                    step={0.1}
                    value={zoomScale}
                    onChange={(e) => setZoomScale(Number(e.target.value))}
                    className="w-full"
                  />

                  <label className="flex items-center justify-between pt-1">
                    <span>Ambient Glow Backdrop</span>
                    <input
                      type="checkbox"
                      checked={settings.ambientGlowEnabled}
                      onChange={(e) => onUpdateSettings({ambientGlowEnabled: e.target.checked})}
                    />
                  </label>
                </div>

                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Geometry &amp; Capture</div>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => setRotationDeg((r) => (r + 90) % 360)}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
                    >
                      <RotateCw className="h-3.5 w-3.5" /> Rotate ({rotationDeg}°)
                    </button>
                    <button
                      type="button"
                      onClick={() => setMirrored((m) => !m)}
                      className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 ${
                        mirrored ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 hover:bg-white/20'
                      }`}
                    >
                      <FlipHorizontal className="h-3.5 w-3.5" /> Mirror
                    </button>
                    <button
                      type="button"
                      onClick={captureScreenshot}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
                    >
                      <Camera className="h-3.5 w-3.5" /> Screenshot
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setBrightness(1.0);
                        setZoomScale(1.0);
                        setPanX(0);
                        setPanY(0);
                        setRotationDeg(0);
                        setMirrored(false);
                        setAspectMode('fit');
                        setHdrMode('auto');
                        onUpdateSettings({aspectMode: 'fit', hdrMode: 'auto'});
                        flashStatus('Picture transforms reset');
                      }}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
                    >
                      <RotateCcw className="h-3.5 w-3.5" /> Reset Picture
                    </button>
                  </div>
                  <div className="grid grid-cols-2 gap-2 pt-1">
                    <label className="space-y-1">
                      <span className="text-[11px] text-slate-400">Pan X ({panX}px)</span>
                      <input
                        type="range"
                        min={-150}
                        max={150}
                        step={5}
                        value={panX}
                        onChange={(e) => setPanX(Number(e.target.value))}
                        className="w-full"
                      />
                    </label>
                    <label className="space-y-1">
                      <span className="text-[11px] text-slate-400">Pan Y ({panY}px)</span>
                      <input
                        type="range"
                        min={-150}
                        max={150}
                        step={5}
                        value={panY}
                        onChange={(e) => setPanY(Number(e.target.value))}
                        className="w-full"
                      />
                    </label>
                  </div>
                </div>
              </div>
            )}

            {studioTab === 'tools' && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
                <div className="space-y-2">
                  <div className="flex items-center justify-between">
                    <span>Playback Speed</span>
                    <span className="font-mono tabular-nums">{speed.toFixed(2)}x</span>
                  </div>
                  <input
                    type="range"
                    min={0.25}
                    max={4.0}
                    step={0.05}
                    value={speed}
                    onChange={(e) => setSpeed(Number(e.target.value))}
                    className="w-full"
                  />

                  <div className="font-medium text-slate-300 pt-1">A-B Loop</div>
                  <div className="flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      onClick={() => {
                        setLoopA(positionMs);
                        flashHud(`Loop A: ${formatTimecode(positionMs)}`);
                      }}
                      className="inline-flex items-center gap-1 rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      <Repeat className="h-3 w-3" /> Set A ({loopA != null ? formatTimecode(loopA) : '--'})
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        if (loopA != null && positionMs <= loopA) {
                          setLoopB(loopA);
                          setLoopA(positionMs);
                          flashHud(`Loop A-B: ${formatTimecode(positionMs)}–${formatTimecode(loopA)}`);
                        } else {
                          setLoopB(positionMs);
                          flashHud(`Loop B: ${formatTimecode(positionMs)}`);
                        }
                      }}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      Set B ({loopB != null ? formatTimecode(loopB) : '--'})
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setLoopA(null);
                        setLoopB(null);
                        flashHud('A-B Loop cleared');
                      }}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      Clear
                    </button>
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Bookmarks &amp; Intro/Outro</div>
                  <div className="flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      onClick={() => {
                        onAddBookmark(video.id, positionMs, `Bookmark @ ${formatTimecode(positionMs)}`);
                        flashStatus('Bookmark added');
                      }}
                      className="inline-flex items-center gap-1 rounded-lg bg-cyan-500/20 px-2.5 py-1.5 text-cyan-300 hover:bg-cyan-500/30"
                    >
                      <BookmarkPlus className="h-3.5 w-3.5" /> Add Bookmark
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onUpdateMarkers(video.id, positionMs, video.outroStartMs);
                        flashStatus('Intro end marker updated');
                      }}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      Mark Intro End
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onUpdateMarkers(video.id, video.introEndMs, positionMs);
                        flashStatus('Outro start marker updated');
                      }}
                      className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                    >
                      Mark Outro Start
                    </button>
                  </div>
                  {videoBookmarks.length > 0 && (
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap gap-1.5">
                        {videoBookmarks.map((bm) => (
                          <div
                            key={bm.id}
                            className="inline-flex items-center gap-1 rounded-lg bg-white/10 pl-2 pr-1 py-1"
                          >
                            <button
                              type="button"
                              onClick={() => {
                                seekTo(bm.positionMs);
                                flashHud(bm.label);
                              }}
                              className="text-left text-cyan-300 hover:underline"
                            >
                              {formatTimecode(bm.positionMs)} {bm.label}
                            </button>
                            {onDeleteBookmark && (
                              <button
                                type="button"
                                aria-label={`Delete bookmark ${bm.label}`}
                                onClick={() => onDeleteBookmark(bm.id)}
                                className="rounded p-0.5 text-slate-400 hover:text-rose-400"
                              >
                                <X className="h-3 w-3" />
                              </button>
                            )}
                          </div>
                        ))}
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          const txt = formatBookmarksAsText(video.title, videoBookmarks);
                          const blob = new Blob([txt], {type: 'text/plain'});
                          const url = URL.createObjectURL(blob);
                          const a = document.createElement('a');
                          a.href = url;
                          a.download = `${video.title}_bookmarks.txt`;
                          document.body.appendChild(a);
                          a.click();
                          a.remove();
                          URL.revokeObjectURL(url);
                          flashStatus('Bookmarks exported');
                        }}
                        className="rounded-lg bg-white/10 px-2.5 py-1.5 hover:bg-white/20"
                      >
                        Export {videoBookmarks.length} Bookmark(s)
                      </button>
                    </div>
                  )}
                </div>

                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Sleep Timer &amp; Remote Cast</div>
                  <div className="flex flex-wrap gap-1.5">
                    {[null, 15, 30, 60].map((m) => (
                      <button
                        key={String(m)}
                        type="button"
                        onClick={() => {
                          setSleepMinutes(m);
                          flashStatus(m ? `Sleep timer: ${m} min` : 'Sleep timer cleared');
                        }}
                        className={`inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 ${
                          sleepMinutes === m ? 'bg-cyan-400 text-slate-950 font-medium' : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        <Timer className="h-3 w-3" /> {m ? `${m}m` : 'Off'}
                      </button>
                    ))}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      const el = videoRef.current as
                        | (HTMLVideoElement & {remote?: {prompt?: () => Promise<void>}})
                        | null;
                      if (el?.remote?.prompt) {
                        void el.remote.prompt().catch(() => flashStatus('No external Cast target available'));
                      } else {
                        flashStatus('Remote Playback API requires Chromium Cast-enabled screen');
                      }
                    }}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
                  >
                    <Cast className="h-3.5 w-3.5" /> Cast to External Display
                  </button>
                </div>
              </div>
            )}

            {studioTab === 'decoder' && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
                <div className="space-y-2">
                  <div className="font-medium text-slate-300">Decoder Preference (HW / SW)</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(['auto', 'hardware', 'software'] as DecoderPreference[]).map((dec) => (
                      <button
                        key={dec}
                        type="button"
                        onClick={() => {
                          onUpdateSettings({decoderPreference: dec});
                          flashStatus(`Decoder set to ${dec.toUpperCase()}`);
                        }}
                        className={`rounded-lg px-3 py-1.5 uppercase ${
                          settings.decoderPreference === dec
                            ? 'bg-cyan-400 text-slate-950 font-semibold'
                            : 'bg-white/10 text-slate-300'
                        }`}
                      >
                        {dec}
                      </button>
                    ))}
                  </div>
                  <p className="text-[11px] text-slate-400">
                    Controls Media3 HW/SW codec priority on Native Android and fallback preference in Web PWA.
                  </p>
                </div>

                <div className="space-y-1.5 rounded-xl border border-white/10 bg-white/[0.03] p-3">
                  <div className="font-semibold text-white">Video Stream Metadata</div>
                  <div className="text-slate-300">
                    Codec: <span className="font-mono">{video.videoCodec}</span> ({video.bitDepth ?? 8}-bit)
                  </div>
                  <div className="text-slate-300">
                    Resolution: <span className="font-mono">{video.width}x{video.height} @ {video.fps}fps</span>
                  </div>
                  <div className="text-slate-300">
                    Color: <span className="font-mono">{video.colorPrimaries || 'BT.709'} · {video.transferCharacteristics || 'SDR'}</span>
                  </div>
                </div>

                <div className="space-y-1.5 rounded-xl border border-white/10 bg-white/[0.03] p-3">
                  <div className="font-semibold text-white">Render Pipeline</div>
                  <div className="text-slate-300">
                    Surface: <span className="font-mono">{isSampleReel ? 'Canvas2D Cinema Synth' : 'HTMLMediaElement + WebAudio DSP'}</span>
                  </div>
                  <div className="text-slate-300">
                    Bitrate: <span className="font-mono">{video.bitrateKbps ? `${video.bitrateKbps} kbps` : 'Variable'}</span>
                  </div>
                  <div className="text-slate-300">
                    Container: <span className="font-mono">{video.container || video.mimeType}</span>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
