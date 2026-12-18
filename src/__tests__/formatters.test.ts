import {describe, expect, it} from 'vitest';
import {
  clampNumber,
  formatDurationCompact,
  formatFileSize,
  formatFpsLabel,
  formatResolutionLabel,
  formatSeasonEpisode,
  formatSeekDelta,
  formatSrtTimestamp,
  formatTimecode,
  formatVttTimestamp,
  parseTimestampToMs,
  sanitizeFileName,
  stripExtension,
} from '../core/formatters';

describe('Suite 01: formatTimecode zero & negative boundaries', () => {
  it('returns 00:00 for zero and negative numbers', () => {
    expect(formatTimecode(0)).toBe('00:00');
    expect(formatTimecode(-1)).toBe('00:00');
    expect(formatTimecode(-500_000)).toBe('00:00');
  });

  it('guards NaN and Infinity safely', () => {
    expect(formatTimecode(Number.NaN)).toBe('00:00');
    expect(formatTimecode(Number.POSITIVE_INFINITY)).toBe('00:00');
  });

  it('floors partial milliseconds accurately', () => {
    expect(formatTimecode(999)).toBe('00:00');
    expect(formatTimecode(1000)).toBe('00:01');
  });
});

describe('Suite 02: formatTimecode minute and second rendering', () => {
  it('formats sub-minute durations with leading zeros', () => {
    expect(formatTimecode(5_000)).toBe('00:05');
    expect(formatTimecode(45_000)).toBe('00:45');
  });

  it('formats multi-minute MM:SS strings up to 59:59', () => {
    expect(formatTimecode(65_000)).toBe('01:05');
    expect(formatTimecode(3_599_000)).toBe('59:59');
  });
});

describe('Suite 03: formatTimecode multi-hour cinema rendering', () => {
  it('switches to HH:MM:SS cleanly at exactly 1 hour', () => {
    expect(formatTimecode(3_600_000)).toBe('01:00:00');
    expect(formatTimecode(3_661_000)).toBe('01:01:01');
  });

  it('supports extended 10+ hour marathons', () => {
    expect(formatTimecode(36_000_000)).toBe('10:00:00');
    expect(formatTimecode(39_845_000)).toBe('11:04:05');
  });
});

describe('Suite 04: formatSrtTimestamp millisecond precision', () => {
  it('formats zero epoch with comma delimiter', () => {
    expect(formatSrtTimestamp(0)).toBe('00:00:00,000');
  });

  it('preserves exact sub-second millisecond padding', () => {
    expect(formatSrtTimestamp(3_723_045)).toBe('01:02:03,045');
    expect(formatSrtTimestamp(12_009)).toBe('00:00:12,009');
  });
});

describe('Suite 05: formatVttTimestamp WebVTT formatting', () => {
  it('uses dot delimiter required by W3C WebVTT', () => {
    expect(formatVttTimestamp(0)).toBe('00:00:00.000');
    expect(formatVttTimestamp(92_500)).toBe('00:01:32.500');
  });

  it('handles multi-hour cue timestamps accurately', () => {
    expect(formatVttTimestamp(7_205_010)).toBe('02:00:05.010');
  });
});

describe('Suite 06: parseTimestampToMs SRT & VTT parsing', () => {
  it('parses full HH:MM:SS,mmm SRT timestamps', () => {
    expect(parseTimestampToMs('00:02:15,250')).toBe(135_250);
    expect(parseTimestampToMs('02:00:00,000')).toBe(7_200_000);
  });

  it('parses WebVTT dot-delimited timestamps with or without hours', () => {
    expect(parseTimestampToMs('01:00:00.500')).toBe(3_600_500);
    expect(parseTimestampToMs('05:10.025')).toBe(310_025);
  });

  it('returns NaN for malformed timestamps', () => {
    expect(Number.isNaN(parseTimestampToMs('bad'))).toBe(true);
    expect(Number.isNaN(parseTimestampToMs('99'))).toBe(true);
  });
});

describe('Suite 07: formatFileSize binary unit scaling', () => {
  it('renders B and KB units accurately', () => {
    expect(formatFileSize(0)).toBe('0 B');
    expect(formatFileSize(-100)).toBe('0 B');
    expect(formatFileSize(512)).toBe('512 B');
    expect(formatFileSize(2048)).toBe('2.0 KB');
  });

  it('scales up through MB, GB, and TB for 4K remux files', () => {
    expect(formatFileSize(1024 * 1024 * 5.5)).toBe('5.5 MB');
    expect(formatFileSize(1024 ** 3 * 2.25)).toBe('2.3 GB');
    expect(formatFileSize(1024 ** 4 * 1.5)).toBe('1.5 TB');
  });
});

describe('Suite 08: formatResolutionLabel cinema resolution tiers', () => {
  it('classifies 4K UHD, QHD, FHD, HD, SD, and portrait variants', () => {
    expect(formatResolutionLabel(3840, 2160)).toBe('4K UHD');
    expect(formatResolutionLabel(2560, 1440)).toBe('1440p QHD');
    expect(formatResolutionLabel(1920, 1080)).toBe('1080p FHD');
    expect(formatResolutionLabel(1280, 720)).toBe('720p HD');
    expect(formatResolutionLabel(854, 480)).toBe('480p SD');
  });

  it('returns Unknown when dimensions are missing or invalid', () => {
    expect(formatResolutionLabel(0, 0)).toBe('Unknown');
    expect(formatResolutionLabel(-1, 720)).toBe('Unknown');
  });
});

describe('Suite 09: formatFpsLabel integer & fractional frame rates', () => {
  it('formats standard cinema and broadcast integer rates', () => {
    expect(formatFpsLabel(24)).toBe('24 fps');
    expect(formatFpsLabel(60)).toBe('60 fps');
  });

  it('rounds NTSC fractional frame rates to 2 decimals and falls back at 0', () => {
    expect(formatFpsLabel(23.976)).toBe('23.98 fps');
    expect(formatFpsLabel(29.97)).toBe('29.97 fps');
    expect(formatFpsLabel(0)).toBe('Auto FPS');
  });
});

describe('Suite 10: formatSeasonEpisode TV series metadata codes', () => {
  it('zero-pads single-digit seasons and episodes into SxxExx', () => {
    expect(formatSeasonEpisode(1, 2)).toBe('S01E02');
    expect(formatSeasonEpisode(4, 9)).toBe('S04E09');
  });

  it('preserves double-digit numbers and returns null when unassigned', () => {
    expect(formatSeasonEpisode(12, 10)).toBe('S12E10');
    expect(formatSeasonEpisode(undefined, undefined)).toBeNull();
    expect(formatSeasonEpisode(1, undefined)).toBe('S01');
  });
});

describe('Suite 11: formatDurationCompact folder & shelf summaries', () => {
  it('formats hours+minutes, minutes only, and seconds cleanly', () => {
    expect(formatDurationCompact(5_400_000)).toBe('1h 30m');
    expect(formatDurationCompact(180_000)).toBe('3m');
    expect(formatDurationCompact(15_000)).toBe('15s');
    expect(formatDurationCompact(-100)).toBe('0m');
  });
});

describe('Suite 12: clampNumber bounds enforcement', () => {
  it('clamps below minimum and above maximum strictly', () => {
    expect(clampNumber(5, 0, 10)).toBe(5);
    expect(clampNumber(-4, 0, 10)).toBe(0);
    expect(clampNumber(42, 0, 10)).toBe(10);
  });

  it('substitutes min when input is NaN or non-finite', () => {
    expect(clampNumber(Number.NaN, 1, 10)).toBe(1);
    expect(clampNumber(Number.POSITIVE_INFINITY, 2, 10)).toBe(2);
  });
});

describe('Suite 13: sanitizeFileName & stripExtension filesystem safety', () => {
  it('replaces reserved OS filename characters safely', () => {
    expect(sanitizeFileName('clip:01/test?.mp4')).toBe('clip_01_test_.mp4');
    expect(sanitizeFileName('a<b>c|d*e.mkv')).toBe('a_b_c_d_e.mkv');
  });

  it('strips only the final media extension cleanly', () => {
    expect(stripExtension('movie.2026.1080p.mkv')).toBe('movie.2026.1080p');
    expect(stripExtension('noext')).toBe('noext');
  });
});

describe('Suite 14: formatSeekDelta gesture HUD formatting', () => {
  it('prepends + on forward seeks and - on backward seeks', () => {
    expect(formatSeekDelta(10_000)).toBe('+00:10');
    expect(formatSeekDelta(0)).toBe('+00:00');
    expect(formatSeekDelta(-65_000)).toBe('-01:05');
  });
});
