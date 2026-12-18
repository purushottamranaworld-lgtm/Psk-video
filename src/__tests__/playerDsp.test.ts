import {describe, expect, it} from 'vitest';
import {
  buildVideoCssFilter,
  buildVideoTransform,
  clampChannelBalance,
  clampEqBands,
  computeGestureBrightness,
  computeGestureLongPressSpeed,
  computeGestureSeekMs,
  computeGestureVolume,
  computeStereoChannelGains,
  EQ_FREQUENCIES,
  EQ_PRESET_BANDS,
  resolveAspectContainerStyle,
  resolveKeyboardShortcut,
  stepFramePositionMs,
} from '../core/playerDsp';

describe('Suite 33: EQ_PRESET_BANDS 5-band definitions', () => {
  it('defines 5 frequency bands across all cinema presets', () => {
    expect(EQ_FREQUENCIES).toEqual([60, 230, 910, 3600, 14000]);
    expect(EQ_PRESET_BANDS.flat).toEqual([0, 0, 0, 0, 0]);
    expect(EQ_PRESET_BANDS.bassBoost[0]).toBeGreaterThan(0);
    expect(EQ_PRESET_BANDS.vocal[2]).toBeGreaterThan(0);
    expect(EQ_PRESET_BANDS.night[2]).toBeGreaterThan(0);
  });
});

describe('Suite 34: clampChannelBalance stereo pan bounds', () => {
  it('restricts balance strictly within [-1, 1]', () => {
    expect(clampChannelBalance(-3)).toBe(-1);
    expect(clampChannelBalance(2.5)).toBe(1);
    expect(clampChannelBalance(0.25)).toBe(0.25);
    expect(clampChannelBalance(0)).toBe(0);
  });
});

describe('Suite 35: computeStereoChannelGains left/right attenuation', () => {
  it('attenuates opposite channel symmetrically for L/R pan positions', () => {
    expect(computeStereoChannelGains(0)).toEqual({left: 1, right: 1});
    expect(computeStereoChannelGains(-0.5)).toEqual({left: 1, right: 0.5});
    expect(computeStereoChannelGains(0.75)).toEqual({left: 0.25, right: 1});
    expect(computeStereoChannelGains(-1)).toEqual({left: 1, right: 0});
    expect(computeStereoChannelGains(1)).toEqual({left: 0, right: 1});
  });
});

describe('Suite 36: clampEqBands decibel range protection', () => {
  it('clamps extreme dB sliders to safe [-12, +12] dB envelope', () => {
    expect(clampEqBands([-20, -12, 0, 12, 25])).toEqual([-12, -12, 0, 12, 12]);
    expect(clampEqBands([-12.5, 4.5, -3.5, 9, 13])).toEqual([-12, 4.5, -3.5, 9, 12]);
  });
});

describe('Suite 37: buildVideoCssFilter HDR preset output', () => {
  it('generates distinct tone-map filters for auto, sdrToneMap, vividCinema, and filmmaker', () => {
    expect(buildVideoCssFilter(1.0, 'auto')).toBe('brightness(1.00)');
    expect(buildVideoCssFilter(1.1, 'sdrToneMap')).toContain('contrast(1.06)');
    expect(buildVideoCssFilter(0.9, 'vividCinema')).toContain('saturate(1.18)');
    expect(buildVideoCssFilter(1.0, 'filmmaker')).toContain('contrast(1.02)');
  });
});

describe('Suite 38: buildVideoCssFilter brightness clamping', () => {
  it('guards extreme brightness values to preserve visibility', () => {
    expect(buildVideoCssFilter(0.01, 'auto')).toBe('brightness(0.25)');
    expect(buildVideoCssFilter(5.0, 'auto')).toBe('brightness(1.60)');
  });
});

describe('Suite 39: buildVideoTransform zoom, rotate, mirror & pan', () => {
  it('computes scaleX flip and modular 360° rotation', () => {
    expect(buildVideoTransform(1.5, 90, false)).toBe('scale(1.50, 1.50) rotate(90deg)');
    expect(buildVideoTransform(1.0, 450, true)).toBe('scale(-1.00, 1.00) rotate(90deg)');
  });

  it('includes bounded pan translation when panned during pinch zoom', () => {
    expect(buildVideoTransform(2.0, 0, false, 45, -30)).toBe(
      'translate(45px, -30px) scale(2.00, 2.00) rotate(0deg)',
    );
    expect(buildVideoTransform(2.0, 0, false, 999, -999)).toContain('translate(400px, -400px)');
  });
});

describe('Suite 40: resolveAspectContainerStyle Tailwind aspect modes', () => {
  it('maps every AspectMode including original and 21:9 ultrawide', () => {
    expect(resolveAspectContainerStyle('fit')).toContain('object-contain');
    expect(resolveAspectContainerStyle('fill')).toContain('object-cover');
    expect(resolveAspectContainerStyle('stretch')).toContain('object-fill');
    expect(resolveAspectContainerStyle('original')).toContain('object-none');
    expect(resolveAspectContainerStyle('16:9')).toContain('aspect-video');
    expect(resolveAspectContainerStyle('4:3')).toContain('aspect-[4/3]');
    expect(resolveAspectContainerStyle('21:9')).toContain('aspect-[21/9]');
  });
});

describe('Suite 41: stepFramePositionMs forward frame step', () => {
  it('steps exact frame intervals at 24fps, 30fps, and 60fps', () => {
    expect(stepFramePositionMs(1000, 30, 1, 10_000)).toBe(1033);
    expect(stepFramePositionMs(1000, 60, 1, 10_000)).toBe(1017);
    expect(stepFramePositionMs(9990, 30, 1, 10_000)).toBe(10_000);
  });
});

describe('Suite 42: stepFramePositionMs backward frame step', () => {
  it('steps back by one frame cleanly and clamps at 0ms', () => {
    expect(stepFramePositionMs(1000, 24, -1, 10_000)).toBe(958);
    expect(stepFramePositionMs(10, 24, -1, 10_000)).toBe(0);
    expect(stepFramePositionMs(1000, 0, -1, 10_000)).toBe(967);
  });
});

describe('Suite 43: computeGestureBrightness vertical swipe & sensitivity', () => {
  it('scales brightness smoothly by swipe distance and sensitivity multiplier', () => {
    const brighter = computeGestureBrightness(1.0, -150, 400, 1.0);
    const brighterFast = computeGestureBrightness(1.0, -150, 400, 2.0);
    const dimmer = computeGestureBrightness(1.0, 150, 400, 1.0);
    expect(brighter).toBeGreaterThan(1.0);
    expect(brighterFast).toBeGreaterThanOrEqual(brighter);
    expect(dimmer).toBeLessThan(1.0);
  });
});

describe('Suite 44: computeGestureVolume vertical boost up to 200%', () => {
  it('scales volume cleanly between 0 and 200% boost with sensitivity', () => {
    const up = computeGestureVolume(100, -120, 400, 1.0);
    const down = computeGestureVolume(100, 250, 400, 1.0);
    const highSens = computeGestureVolume(100, -60, 400, 2.0);
    expect(up).toBeGreaterThan(100);
    expect(up).toBeLessThanOrEqual(200);
    expect(down).toBeLessThan(100);
    expect(down).toBeGreaterThanOrEqual(0);
    expect(highSens).toBeGreaterThan(100);
  });
});

describe('Suite 45: computeGestureSeekMs horizontal drag scrubbing', () => {
  it('seeks forward on right swipe and clamps inside [0, durationMs]', () => {
    const fwd = computeGestureSeekMs(10_000, 100, 500, 120_000, 1.0);
    const fwdSensitive = computeGestureSeekMs(10_000, 100, 500, 120_000, 2.0);
    const back = computeGestureSeekMs(5_000, -300, 500, 120_000, 1.0);
    expect(fwd).toBeGreaterThan(10_000);
    expect(fwdSensitive).toBeGreaterThan(fwd);
    expect(back).toBe(0);
  });
});

describe('Suite 46: resolveKeyboardShortcut playback & YouTube J/K/L keys', () => {
  it('maps Space, K, J, L, and arrow keys accurately', () => {
    expect(resolveKeyboardShortcut(' ')).toBe('togglePlay');
    expect(resolveKeyboardShortcut('K')).toBe('togglePlay');
    expect(resolveKeyboardShortcut('j')).toBe('seekBackward');
    expect(resolveKeyboardShortcut('ArrowLeft')).toBe('seekBackward');
    expect(resolveKeyboardShortcut('ArrowRight')).toBe('seekForward');
    expect(resolveKeyboardShortcut('l')).toBe('seekForward');
  });
});

describe('Suite 47: resolveKeyboardShortcut mpv speed, frame-step & lock keys', () => {
  it('maps C, F, M, [, ], comma, period, S, X, and Up/Down volume keys', () => {
    expect(resolveKeyboardShortcut('c')).toBe('toggleSubtitles');
    expect(resolveKeyboardShortcut('f')).toBe('toggleFullscreen');
    expect(resolveKeyboardShortcut('m')).toBe('toggleMute');
    expect(resolveKeyboardShortcut('ArrowUp')).toBe('volumeUp');
    expect(resolveKeyboardShortcut('ArrowDown')).toBe('volumeDown');
    expect(resolveKeyboardShortcut('[')).toBe('speedDown');
    expect(resolveKeyboardShortcut(']')).toBe('speedUp');
    expect(resolveKeyboardShortcut(',')).toBe('framePrev');
    expect(resolveKeyboardShortcut('.')).toBe('frameNext');
    expect(resolveKeyboardShortcut('s')).toBe('screenshot');
    expect(resolveKeyboardShortcut('x')).toBe('toggleLock');
  });
});

describe('Suite 48: resolveKeyboardShortcut ignores unmapped keys', () => {
  it('returns null for unmapped characters', () => {
    expect(resolveKeyboardShortcut('q')).toBeNull();
    expect(resolveKeyboardShortcut('z')).toBeNull();
    expect(resolveKeyboardShortcut('Tab')).toBeNull();
  });
});

describe('Suite 49: EQ preset tuple integrity across all presets', () => {
  it('ensures every EQ preset defines finite dB gains within [-12, +12]', () => {
    for (const bands of Object.values(EQ_PRESET_BANDS)) {
      expect(bands).toHaveLength(5);
      for (const db of bands) {
        expect(db).toBeGreaterThanOrEqual(-12);
        expect(db).toBeLessThanOrEqual(12);
      }
    }
  });
});

describe('Suite 50: Gesture safety on tiny viewports', () => {
  it('guards division by zero when container height or width is zero', () => {
    expect(computeGestureBrightness(1.0, -50, 0)).toBeGreaterThan(1.0);
    expect(computeGestureVolume(100, -50, 0)).toBeGreaterThan(100);
    expect(computeGestureSeekMs(1000, 50, 0, 60_000)).toBeGreaterThan(1000);
  });
});

describe('Suite 134: computeGestureLongPressSpeed horizontal slide speed control', () => {
  it('increases speed when sliding right and decreases speed when sliding left', () => {
    const base = 2.0;
    const width = 500;
    expect(computeGestureLongPressSpeed(base, 0, width, 1.0)).toBe(2.0);
    const faster = computeGestureLongPressSpeed(base, 80, width, 1.0);
    const maxFast = computeGestureLongPressSpeed(base, 500, width, 1.0);
    const slower = computeGestureLongPressSpeed(base, -80, width, 1.0);
    const minSlow = computeGestureLongPressSpeed(base, -500, width, 1.0);

    expect(faster).toBeGreaterThan(base);
    expect(maxFast).toBe(4.0);
    expect(slower).toBeLessThan(base);
    expect(minSlow).toBe(0.25);
    expect(computeGestureLongPressSpeed(base, 40, width, 2.0)).toBeGreaterThanOrEqual(
      computeGestureLongPressSpeed(base, 40, width, 1.0),
    );
  });
});
