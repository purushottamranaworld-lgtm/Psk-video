import {clampNumber} from './formatters';
import type {AspectMode, EqPreset, HdrMode} from '../types/media';

export const EQ_PRESET_BANDS: Record<Exclude<EqPreset, 'custom'>, [number, number, number, number, number]> = {
  flat: [0, 0, 0, 0, 0],
  cinema: [3, 1.5, 0, 2, 3.5],
  bassBoost: [6, 4, 0, -1, 0],
  vocal: [-2, 0, 4.5, 3, 1],
  night: [-3, 1, 3, 1, -2],
};

export const EQ_FREQUENCIES = [60, 230, 910, 3600, 14000] as const;

export function clampChannelBalance(balance: number): number {
  return clampNumber(balance, -1, 1);
}

export function computeStereoChannelGains(balance: number): {left: number; right: number} {
  const b = clampChannelBalance(balance);
  return {
    left: b <= 0 ? 1 : Number((1 - b).toFixed(3)),
    right: b >= 0 ? 1 : Number((1 + b).toFixed(3)),
  };
}

export function clampEqBands(bands: [number, number, number, number, number]): [number, number, number, number, number] {
  return [
    clampNumber(bands[0], -12, 12),
    clampNumber(bands[1], -12, 12),
    clampNumber(bands[2], -12, 12),
    clampNumber(bands[3], -12, 12),
    clampNumber(bands[4], -12, 12),
  ];
}

export function buildVideoCssFilter(brightness: number, hdrMode: HdrMode, nightMode = false): string {
  const effectiveBrightness = nightMode ? clampNumber(brightness * 0.82, 0.2, 1.35) : clampNumber(brightness, 0.25, 1.6);
  const bStr = effectiveBrightness.toFixed(2);
  const nightSuffix = nightMode ? ' sepia(0.28) hue-rotate(-8deg)' : '';
  switch (hdrMode) {
    case 'sdrToneMap':
      return `brightness(${bStr}) contrast(1.06) saturate(0.95)${nightSuffix}`;
    case 'vividCinema':
      return `brightness(${bStr}) contrast(1.12) saturate(1.18)${nightSuffix}`;
    case 'filmmaker':
      return `brightness(${bStr}) contrast(1.02) saturate(0.98)${nightSuffix}`;
    case 'auto':
    default:
      return `brightness(${bStr})${nightSuffix}`;
  }
}

export function buildVideoTransform(
  zoomScale: number,
  rotationDeg: number,
  mirrored: boolean,
  panX = 0,
  panY = 0,
): string {
  const z = clampNumber(zoomScale, 0.5, 3.0);
  const rot = ((rotationDeg % 360) + 360) % 360;
  const scaleX = mirrored ? -z : z;
  const tx = Math.round(clampNumber(panX, -400, 400));
  const ty = Math.round(clampNumber(panY, -400, 400));
  if (tx !== 0 || ty !== 0) {
    return `translate(${tx}px, ${ty}px) scale(${scaleX.toFixed(2)}, ${z.toFixed(2)}) rotate(${rot}deg)`;
  }
  return `scale(${scaleX.toFixed(2)}, ${z.toFixed(2)}) rotate(${rot}deg)`;
}

export function resolveAspectContainerStyle(mode: AspectMode): string {
  switch (mode) {
    case 'fill':
      return 'object-cover w-full h-full';
    case 'stretch':
      return 'object-fill w-full h-full';
    case 'original':
      return 'object-none max-w-full max-h-full';
    case '16:9':
      return 'object-cover aspect-video max-h-full max-w-full';
    case '4:3':
      return 'object-cover aspect-[4/3] max-h-full max-w-full';
    case '21:9':
      return 'object-cover aspect-[21/9] max-h-full max-w-full';
    case 'fit':
    default:
      return 'object-contain w-full h-full';
  }
}

export function stepFramePositionMs(
  currentMs: number,
  fps: number,
  direction: 1 | -1,
  durationMs: number,
): number {
  const safeFps = fps > 0 ? fps : 30;
  const frameStepMs = 1000 / safeFps;
  return clampNumber(Math.round(currentMs + direction * frameStepMs), 0, Math.max(0, durationMs));
}

export function computeGestureBrightness(
  startBrightness: number,
  deltaY: number,
  heightPx: number,
  sensitivity = 1.0,
): number {
  const h = Math.max(120, heightPx);
  const ratio = (-deltaY / (h * 0.75)) * clampNumber(sensitivity, 0.4, 2.5);
  return Number(clampNumber(startBrightness + ratio, 0.25, 1.5).toFixed(2));
}

export function computeGestureVolume(
  startVolume: number,
  deltaY: number,
  heightPx: number,
  sensitivity = 1.0,
): number {
  const h = Math.max(120, heightPx);
  const ratio = (-deltaY / (h * 0.75)) * 200 * clampNumber(sensitivity, 0.4, 2.5);
  return Math.round(clampNumber(startVolume + ratio, 0, 200));
}

export function computeGestureSeekMs(
  startMs: number,
  deltaX: number,
  widthPx: number,
  durationMs: number,
  sensitivity = 1.0,
): number {
  const w = Math.max(180, widthPx);
  const windowMs = Math.min(180_000, Math.max(30_000, durationMs * 0.45));
  const deltaMs = (deltaX / w) * windowMs * clampNumber(sensitivity, 0.4, 2.5);
  return Math.round(clampNumber(startMs + deltaMs, 0, Math.max(0, durationMs)));
}

export function computeGestureLongPressSpeed(
  baseSpeed: number,
  deltaX: number,
  widthPx: number,
  sensitivity = 1.0,
): number {
  const w = Math.max(180, widthPx);
  const clampedBase = clampNumber(baseSpeed, 0.25, 4.0);
  const deltaSpeed = (deltaX / (w * 0.4)) * 2.0 * clampNumber(sensitivity, 0.4, 2.5);
  const raw = clampNumber(clampedBase + deltaSpeed, 0.25, 4.0);
  return Number(clampNumber(Math.round(raw * 4) / 4, 0.25, 4.0).toFixed(2));
}

export type PlayerShortcutAction =
  | 'togglePlay'
  | 'seekBackward'
  | 'seekForward'
  | 'volumeUp'
  | 'volumeDown'
  | 'toggleMute'
  | 'toggleFullscreen'
  | 'toggleSubtitles'
  | 'speedDown'
  | 'speedUp'
  | 'framePrev'
  | 'frameNext'
  | 'screenshot'
  | 'toggleLock';

export function resolveKeyboardShortcut(key: string): PlayerShortcutAction | null {
  switch (key.toLowerCase()) {
    case ' ':
    case 'k':
      return 'togglePlay';
    case 'arrowleft':
    case 'j':
      return 'seekBackward';
    case 'arrowright':
    case 'l':
      return 'seekForward';
    case 'arrowup':
      return 'volumeUp';
    case 'arrowdown':
      return 'volumeDown';
    case 'm':
      return 'toggleMute';
    case 'f':
      return 'toggleFullscreen';
    case 'c':
      return 'toggleSubtitles';
    case '[':
      return 'speedDown';
    case ']':
      return 'speedUp';
    case ',':
      return 'framePrev';
    case '.':
      return 'frameNext';
    case 's':
      return 'screenshot';
    case 'x':
      return 'toggleLock';
    default:
      return null;
  }
}

export class WebAudioDspController {
  private ctx: AudioContext | null = null;
  private source: MediaElementAudioSourceNode | null = null;
  private panner: StereoPannerNode | null = null;
  private gainNode: GainNode | null = null;
  private filters: BiquadFilterNode[] = [];
  private attachedEl: HTMLMediaElement | null = null;

  attach(videoEl: HTMLMediaElement): boolean {
    if (typeof window === 'undefined') return false;
    if (this.attachedEl === videoEl && this.ctx) return true;
    const AudioCtx =
      window.AudioContext ||
      (window as unknown as {webkitAudioContext?: typeof AudioContext}).webkitAudioContext;
    if (!AudioCtx) return false;

    try {
      const ctx = new AudioCtx();
      const source = ctx.createMediaElementSource(videoEl);
      const panner = ctx.createStereoPanner();
      const gain = ctx.createGain();
      const filters = EQ_FREQUENCIES.map((freq, idx) => {
        const filter = ctx.createBiquadFilter();
        filter.type = idx === 0 ? 'lowshelf' : idx === EQ_FREQUENCIES.length - 1 ? 'highshelf' : 'peaking';
        filter.frequency.value = freq;
        filter.Q.value = 1.0;
        filter.gain.value = 0;
        return filter;
      });

      let node: AudioNode = source;
      for (const f of filters) {
        node.connect(f);
        node = f;
      }
      node.connect(panner);
      panner.connect(gain);
      gain.connect(ctx.destination);

      this.ctx = ctx;
      this.source = source;
      this.panner = panner;
      this.gainNode = gain;
      this.filters = filters;
      this.attachedEl = videoEl;
      return true;
    } catch {
      return false;
    }
  }

  resume() {
    if (this.ctx && this.ctx.state === 'suspended') {
      void this.ctx.resume();
    }
  }

  applySettings(balance: number, volumePercent: number, eqBands: [number, number, number, number, number]) {
    if (this.panner) {
      this.panner.pan.value = clampChannelBalance(balance);
    }
    if (this.gainNode) {
      this.gainNode.gain.value = clampNumber(volumePercent / 100, 0, 2);
    }
    const clamped = clampEqBands(eqBands);
    this.filters.forEach((f, idx) => {
      f.gain.value = clamped[idx] ?? 0;
    });
  }

  dispose() {
    if (this.ctx && this.ctx.state !== 'closed') {
      void this.ctx.close();
    }
    this.ctx = null;
    this.source = null;
    this.panner = null;
    this.gainNode = null;
    this.filters = [];
    this.attachedEl = null;
  }
}
