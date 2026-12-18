export interface TrimRangeValidation {
  valid: boolean;
  startMs: number;
  endMs: number;
  clipDurationMs: number;
  reason?: string;
}

export function validateTrimRange(startMs: number, endMs: number, totalDurationMs: number): TrimRangeValidation {
  const safeDur = Math.max(0, totalDurationMs);
  const s = Math.max(0, Math.min(safeDur, Math.round(startMs)));
  const e = Math.max(0, Math.min(safeDur, Math.round(endMs)));
  if (e <= s) {
    return {
      valid: false,
      startMs: s,
      endMs: e,
      clipDurationMs: 0,
      reason: 'End time must be after start time.',
    };
  }
  const clipDurationMs = e - s;
  if (clipDurationMs < 500) {
    return {
      valid: false,
      startMs: s,
      endMs: e,
      clipDurationMs,
      reason: 'Clip must be at least 0.5 seconds long.',
    };
  }
  return {
    valid: true,
    startMs: s,
    endMs: e,
    clipDurationMs,
  };
}

export interface ClipExportOptions {
  sourceVideo: HTMLVideoElement | null;
  sourceCanvas: HTMLCanvasElement | null;
  startMs: number;
  endMs: number;
  onProgress?: (fraction: number) => void;
  signal?: AbortSignal;
}

/**
 * Exports a real downloadable video clip between [startMs, endMs] using MediaRecorder
 * fed from an offscreen canvas (mirrored from HTMLVideoElement or Canvas cinema stage).
 */
export async function exportVideoClip(opts: ClipExportOptions): Promise<Blob> {
  const {sourceVideo, sourceCanvas, startMs, endMs, onProgress, signal} = opts;
  const clipDurationMs = Math.max(500, endMs - startMs);

  if (typeof MediaRecorder === 'undefined') {
    throw new Error('MediaRecorder API is not supported in this browser.');
  }

  const recordCanvas = document.createElement('canvas');
  const w = sourceVideo && sourceVideo.videoWidth > 0 ? sourceVideo.videoWidth : sourceCanvas?.width || 1280;
  const h = sourceVideo && sourceVideo.videoHeight > 0 ? sourceVideo.videoHeight : sourceCanvas?.height || 720;
  recordCanvas.width = Math.min(1920, w);
  recordCanvas.height = Math.min(1080, h);
  const ctx = recordCanvas.getContext('2d');
  if (!ctx) throw new Error('Unable to initialize 2D export context.');

  const stream = recordCanvas.captureStream(30);
  if (sourceVideo) {
    try {
      const vidWithCapture = sourceVideo as HTMLVideoElement & {captureStream?: () => MediaStream};
      const audioTracks = vidWithCapture.captureStream?.().getAudioTracks() ?? [];
      audioTracks.forEach((t) => stream.addTrack(t));
    } catch {
      // Ignore CORS-tainted audio capture restrictions
    }
  }

  const mime =
    MediaRecorder.isTypeSupported('video/webm;codecs=vp9,opus')
      ? 'video/webm;codecs=vp9,opus'
      : MediaRecorder.isTypeSupported('video/webm;codecs=vp8')
        ? 'video/webm;codecs=vp8'
        : 'video/webm';

  const recorder = new MediaRecorder(stream, {mimeType: mime});
  const chunks: Blob[] = [];
  recorder.ondataavailable = (ev) => {
    if (ev.data.size > 0) chunks.push(ev.data);
  };

  if (sourceVideo) {
    sourceVideo.currentTime = startMs / 1000;
    await sourceVideo.play().catch(() => undefined);
  }

  return new Promise<Blob>((resolve, reject) => {
    let rafId = 0;
    const startedAt = performance.now();

    const cleanup = () => {
      window.cancelAnimationFrame(rafId);
      stream.getTracks().forEach((t) => t.stop());
    };

    const onAbort = () => {
      if (recorder.state !== 'inactive') recorder.stop();
      cleanup();
      reject(new Error('Clip export cancelled.'));
    };
    signal?.addEventListener('abort', onAbort, {once: true});

    recorder.onerror = () => {
      cleanup();
      reject(new Error('Failed to record trimmed video clip.'));
    };
    recorder.onstop = () => {
      cleanup();
      signal?.removeEventListener('abort', onAbort);
      resolve(new Blob(chunks, {type: mime}));
    };

    const drawStep = () => {
      if (signal?.aborted) return;
      const elapsed = performance.now() - startedAt;
      const frac = Math.min(1, elapsed / clipDurationMs);
      onProgress?.(frac);

      try {
        if (sourceVideo && sourceVideo.videoWidth > 0) {
          ctx.drawImage(sourceVideo, 0, 0, recordCanvas.width, recordCanvas.height);
        } else if (sourceCanvas) {
          ctx.drawImage(sourceCanvas, 0, 0, recordCanvas.width, recordCanvas.height);
        }
      } catch {
        // Cross-origin frame safety guard
        ctx.fillStyle = '#0B0F17';
        ctx.fillRect(0, 0, recordCanvas.width, recordCanvas.height);
      }

      if (elapsed >= clipDurationMs) {
        if (recorder.state === 'recording') recorder.stop();
        return;
      }
      rafId = window.requestAnimationFrame(drawStep);
    };

    recorder.start(150);
    rafId = window.requestAnimationFrame(drawStep);
  });
}
