import {describe, expect, it} from 'vitest';
import {
  buildLibreTranslatePayload,
  buildSubtitleOverlayCss,
  exportCuesToSrt,
  exportCuesToVtt,
  findActiveCues,
  inferSubtitleLanguage,
  matchSidecarSubtitles,
  normalizeCues,
  parseAssContent,
  parseSrtContent,
  parseSubtitleFile,
  parseTtmlContent,
  parseVttContent,
  shiftSubtitleCues,
  stripSubtitleMarkup,
} from '../core/subtitles';

describe('Suite 15: stripSubtitleMarkup HTML, ASS & linebreak cleaner', () => {
  it('strips ASS positional/style overrides and HTML inline tags', () => {
    expect(stripSubtitleMarkup('{\\an8}<i>Hello\\NWorld</i>')).toBe('Hello\nWorld');
    expect(stripSubtitleMarkup('{\\b1\\c&HFFFFFF&}Bold Text')).toBe('Bold Text');
  });

  it('normalizes lowercase \\n escape tokens into real newlines', () => {
    expect(stripSubtitleMarkup('Line A\\nLine B')).toBe('Line A\nLine B');
  });
});

describe('Suite 16: parseSrtContent standard & multi-line cue parsing', () => {
  it('extracts indexed multi-line SRT cues accurately', () => {
    const cues = parseSrtContent(
      '1\n00:00:01,000 --> 00:00:04,000\nFirst line\nSecond line\n\n2\n00:00:05,500 --> 00:00:08,000\nThird line',
    );
    expect(cues).toHaveLength(2);
    expect(cues[0].startMs).toBe(1000);
    expect(cues[0].text).toBe('First line\nSecond line');
    expect(cues[1].endMs).toBe(8000);
  });

  it('supports Unicode Devanagari Hindi & CJK dialogue cleanly', () => {
    const cues = parseSrtContent('1\n00:00:00,500 --> 00:00:03,500\nनमस्ते दुनिया · 日本語');
    expect(cues).toHaveLength(1);
    expect(cues[0].text).toBe('नमस्ते दुनिया · 日本語');
  });
});

describe('Suite 17: parseSrtContent BOM & CRLF resilience', () => {
  it('handles UTF-8 BOM and Windows CRLF line endings', () => {
    const cues = parseSrtContent('\uFEFF1\r\n00:00:02,000 --> 00:00:03,000\r\nWindows line\r\n');
    expect(cues).toHaveLength(1);
    expect(cues[0].text).toBe('Windows line');
  });

  it('handles bare CR legacy Mac line endings cleanly', () => {
    const cues = parseSrtContent('1\r00:00:01,000 --> 00:00:02,000\rMac line');
    expect(cues).toHaveLength(1);
    expect(cues[0].text).toBe('Mac line');
  });
});

describe('Suite 18: parseSrtContent malformed block filtering', () => {
  it('skips blocks with reversed or invalid timestamps', () => {
    const cues = parseSrtContent('1\n00:00:10,000 --> 00:00:05,000\nInvalid\n\n2\nbad\nNope');
    expect(cues).toHaveLength(0);
  });

  it('ignores blank text blocks after timing lines', () => {
    const cues = parseSrtContent('1\n00:00:01,000 --> 00:00:03,000\n   \n\n2\n00:00:04,000 --> 00:00:05,000\nValid');
    expect(cues).toHaveLength(1);
    expect(cues[0].text).toBe('Valid');
  });
});

describe('Suite 19: parseVttContent WebVTT header & cue settings', () => {
  it('strips WEBVTT header, NOTE metadata, and positioning attributes', () => {
    const cues = parseVttContent(
      'WEBVTT - Demo\n\n00:00:01.200 --> 00:00:03.400 align:center position:50%\nHello VTT',
    );
    expect(cues).toHaveLength(1);
    expect(cues[0].startMs).toBe(1200);
    expect(cues[0].endMs).toBe(3400);
    expect(cues[0].text).toBe('Hello VTT');
  });

  it('handles MM:SS.mmm compact VTT timings', () => {
    const cues = parseVttContent('WEBVTT\n\n01:05.500 --> 01:08.000\nCompact VTT');
    expect(cues).toHaveLength(1);
    expect(cues[0].startMs).toBe(65_500);
  });
});

describe('Suite 20: parseAssContent ASS/SSA Dialogue event parsing', () => {
  it('parses Dialogue timestamps and preserves commas inside text payload', () => {
    const ass = `[Events]\nDialogue: 0,0:00:02.50,0:00:06.00,Default,,0,0,0,,{\\b1}Line with, comma, and more`;
    const cues = parseAssContent(ass);
    expect(cues).toHaveLength(1);
    expect(cues[0].startMs).toBe(2500);
    expect(cues[0].endMs).toBe(6000);
    expect(cues[0].text).toBe('Line with, comma, and more');
  });

  it('ignores non-Dialogue metadata lines safely', () => {
    const ass = `[Script Info]\nTitle: Demo\nComment: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,Hidden`;
    expect(parseAssContent(ass)).toHaveLength(0);
  });
});

describe('Suite 21: parseTtmlContent Netflix/TTML/XML subtitle parsing', () => {
  it('parses TTML <p begin="..." end="..."> with seconds, ms, and clock times', () => {
    const xml = `<tt xmlns="http://www.w3.org/ns/ttml"><body><div>
      <p begin="1.5s" end="4.2s">First <br/> Line</p>
      <p begin="5000ms" dur="2500ms">Duration based cue</p>
      <p begin="00:00:10.000" end="00:00:12.500">Clock cue</p>
    </div></body></tt>`;
    const cues = parseTtmlContent(xml);
    expect(cues).toHaveLength(3);
    expect(cues[0]).toMatchObject({startMs: 1500, endMs: 4200, text: 'First \n Line'});
    expect(cues[1]).toMatchObject({startMs: 5000, endMs: 7500, text: 'Duration based cue'});
    expect(cues[2]).toMatchObject({startMs: 10000, endMs: 12500, text: 'Clock cue'});
  });

  it('ignores malformed TTML nodes missing begin attributes', () => {
    expect(parseTtmlContent('<tt><p end="2s">Bad</p></tt>')).toHaveLength(0);
  });
});

describe('Suite 22: parseSubtitleFile auto-dispatch by format extension', () => {
  it('dispatches .vtt, .ass, .ttml, and .srt into normalized tracks', () => {
    const vtt = parseSubtitleFile('inception.en.vtt', 'WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nDream');
    const ttml = parseSubtitleFile('film.hi.ttml', '<tt><p begin="1s" end="3s">नमस्ते</p></tt>');
    expect(vtt.format).toBe('vtt');
    expect(vtt.language).toBe('English');
    expect(vtt.isExternal).toBe(true);
    expect(ttml.format).toBe('ttml');
    expect(ttml.language).toBe('Hindi');
    expect(ttml.cues[0].text).toBe('नमस्ते');
  });
});

describe('Suite 23: normalizeCues chronological sorting', () => {
  it('sorts unordered cues chronologically and renumbers 1-based indices', () => {
    const sorted = normalizeCues([
      {id: 'c', index: 3, startMs: 9000, endMs: 10000, text: 'Third'},
      {id: 'a', index: 1, startMs: 1000, endMs: 2000, text: 'First'},
      {id: 'b', index: 2, startMs: 1000, endMs: 1500, text: 'Shorter First'},
    ]);
    expect(sorted.map((c) => c.text)).toEqual(['Shorter First', 'First', 'Third']);
    expect(sorted.map((c) => c.index)).toEqual([1, 2, 3]);
  });
});

describe('Suite 24: shiftSubtitleCues positive and negative offset sync', () => {
  it('clamps negative start times cleanly to zero without losing cue duration', () => {
    const cues = [{id: '1', index: 1, startMs: 1000, endMs: 3000, text: 'Hi'}];
    const shiftedBack = shiftSubtitleCues(cues, -2000);
    const shiftedFwd = shiftSubtitleCues(cues, 1500);
    expect(shiftedBack[0].startMs).toBe(0);
    expect(shiftedBack[0].endMs).toBe(1000);
    expect(shiftedFwd[0]).toMatchObject({startMs: 2500, endMs: 4500});
  });
});

describe('Suite 25: findActiveCues concurrent cues & sync delay', () => {
  it('returns active single or overlapping cues within playback window', () => {
    const cues = [
      {id: '1', index: 1, startMs: 2000, endMs: 5000, text: 'Cue A'},
      {id: '2', index: 2, startMs: 4000, endMs: 6000, text: 'Cue B'},
      {id: '3', index: 3, startMs: 7000, endMs: 9000, text: 'Cue C'},
    ];
    expect(findActiveCues(cues, 4500, 0).map((c) => c.text)).toEqual(['Cue A', 'Cue B']);
    expect(findActiveCues(cues, 3000, 1500)).toHaveLength(0);
    expect(findActiveCues(cues, 7500, 500).map((c) => c.text)).toEqual(['Cue C']);
  });
});

describe('Suite 26: exportCuesToSrt formatting & offset baking', () => {
  it('serializes multi-cue SRT blocks with baked positive/negative offsets', () => {
    const out = exportCuesToSrt(
      [
        {id: '1', index: 1, startMs: 1000, endMs: 2500, text: 'Hello'},
        {id: '2', index: 2, startMs: 3000, endMs: 4500, text: 'World'},
      ],
      500,
    );
    expect(out).toContain('00:00:01,500 --> 00:00:03,000');
    expect(out).toContain('00:00:03,500 --> 00:00:05,000');
    expect(out).toContain('World');
  });
});

describe('Suite 27: exportCuesToVtt WebVTT serialization', () => {
  it('prepends WEBVTT header and outputs dot-separated timestamps', () => {
    const out = exportCuesToVtt([{id: '1', index: 1, startMs: 1000, endMs: 2000, text: 'VTT Cue'}]);
    expect(out.startsWith('WEBVTT')).toBe(true);
    expect(out).toContain('00:00:01.000 --> 00:00:02.000');
  });
});

describe('Suite 28: inferSubtitleLanguage ISO & Indic language detection', () => {
  it('maps global & Indic ISO codes reliably', () => {
    expect(inferSubtitleLanguage('movie.es.srt')).toBe('Spanish');
    expect(inferSubtitleLanguage('anime_jpn.ass')).toBe('Japanese');
    expect(inferSubtitleLanguage('bollywood.hi.srt')).toBe('Hindi');
    expect(inferSubtitleLanguage('cinema.ta.vtt')).toBe('Tamil');
    expect(inferSubtitleLanguage('drama.bn.srt')).toBe('Bengali');
    expect(inferSubtitleLanguage('unknown.srt')).toBe('Custom');
  });
});

describe('Suite 29: matchSidecarSubtitles automatic filename matching', () => {
  it('matches exact, dotted language, underscore suffixes including TTML', () => {
    const matched = matchSidecarSubtitles('Dune.Part2.mkv', [
      'Dune.Part2.srt',
      'Dune.Part2.en.vtt',
      'Dune.Part2_es.ass',
      'Dune.Part2.hi.ttml',
      'Dune.Part1.srt',
      'readme.txt',
    ]);
    expect(matched).toEqual([
      'Dune.Part2.srt',
      'Dune.Part2.en.vtt',
      'Dune.Part2_es.ass',
      'Dune.Part2.hi.ttml',
    ]);
  });
});

describe('Suite 30: buildSubtitleOverlayCss bounds, fonts, bold & edge styles', () => {
  it('clamps extremes and renders outline, dropShadow, fontFamily, and bold weight', () => {
    const css = buildSubtitleOverlayCss({
      fontSizePx: 60,
      textColor: '#FFFF00',
      bgOpacity: 0.5,
      edgeStyle: 'outline',
      verticalOffsetPx: 20,
      fontFamily: 'serif',
      isBold: true,
    });
    expect(css.fontSize).toBe('42px');
    expect(css.fontWeight).toBe(700);
    expect(String(css.fontFamily)).toContain('Georgia');
    expect(css.color).toBe('#FFFF00');
    expect(String(css.textShadow)).toContain('#000');
  });

  it('supports monospace and normal weight cleanly', () => {
    const css = buildSubtitleOverlayCss({
      fontSizePx: 8,
      textColor: '#FFFFFF',
      bgOpacity: 0.8,
      edgeStyle: 'none',
      verticalOffsetPx: 0,
      fontFamily: 'mono',
      isBold: false,
    });
    expect(css.fontSize).toBe('12px');
    expect(css.fontWeight).toBe(500);
    expect(String(css.fontFamily)).toContain('monospace');
    expect(css.textShadow).toBe('none');
  });
});

describe('Suite 31: buildLibreTranslatePayload optional free key & auto-detect', () => {
  it('formats batch payload with optional api_key and auto source language', () => {
    const withKey = buildLibreTranslatePayload(
      [{id: '1', index: 1, startMs: 0, endMs: 1000, text: 'Hola'}],
      'es',
      'en',
      'free-key',
    );
    const noKey = buildLibreTranslatePayload(
      [{id: '1', index: 1, startMs: 0, endMs: 1000, text: 'Bonjour'}],
      '',
      'hi',
    );
    expect(withKey.q).toEqual(['Hola']);
    expect(withKey.api_key).toBe('free-key');
    expect(noKey.source).toBe('auto');
    expect(noKey.api_key).toBeUndefined();
  });
});

describe('Suite 32: SRT round-trip fidelity (parse -> shift -> export -> reparse)', () => {
  it('preserves cue counts, text, and shifted timing across full serialization round-trip', () => {
    const src = '1\n00:00:02,000 --> 00:00:05,000\nRound trip cue\n\n2\n00:00:06,000 --> 00:00:09,000\nCue 2';
    const parsed = parseSrtContent(src);
    const exported = exportCuesToSrt(parsed, 1000);
    const reparsed = parseSrtContent(exported);
    expect(reparsed).toHaveLength(2);
    expect(reparsed[0].startMs).toBe(3000);
    expect(reparsed[1].endMs).toBe(10000);
    expect(reparsed[0].text).toBe('Round trip cue');
  });
});
