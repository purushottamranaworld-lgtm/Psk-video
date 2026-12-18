import {describe, expect, it} from 'vitest';
import {
  aggregateFolders,
  buildBasicAuthHeader,
  buildSeriesMap,
  checkIntroOutroState,
  computeCompletionReached,
  duplicatePlaylistRecord,
  exportPlaylistToM3u,
  filterAndSortVideos,
  formatBookmarksAsText,
  fuzzyMatchesQuery,
  groupSeriesEpisodes,
  moveHomeSectionOrder,
  parseM3uContent,
  reorderPlaylistTrack,
  resolveNextQueueVideo,
  shuffleVideoIds,
} from '../core/libraryEngine';
import type {PlaylistItem, VideoItem} from '../types/media';

const makeVideo = (overrides: Partial<VideoItem> = {}): VideoItem => ({
  id: 'v1',
  title: 'Sample Video',
  fileName: 'sample.mp4',
  folderPath: '/Movies',
  sourceType: 'local',
  uri: 'file:///sample.mp4',
  mimeType: 'video/mp4',
  durationMs: 120_000,
  positionMs: 0,
  sizeBytes: 10_000_000,
  width: 1920,
  height: 1080,
  fps: 30,
  videoCodec: 'H.264',
  audioCodec: 'AAC',
  isHdr: false,
  dateAdded: 1000,
  lastPlayedAt: null,
  playCount: 0,
  isCompleted: false,
  isFavorite: false,
  isPrivate: false,
  subtitles: [],
  audioTracks: [],
  ...overrides,
});

describe('Suite 51: filterAndSortVideos hides private & excluded folders', () => {
  it('excludes private vault items and user-excluded folder paths by default', () => {
    const items = [
      makeVideo({id: '1', folderPath: '/Movies'}),
      makeVideo({id: '2', folderPath: '/Hidden', isPrivate: false}),
      makeVideo({id: '3', folderPath: '/Movies', isPrivate: true}),
    ];
    expect(filterAndSortVideos(items, {excludedFolders: ['/Hidden']}).map((v) => v.id)).toEqual(['1']);
  });
});

describe('Suite 52: fuzzyMatchesQuery & metadata search accuracy', () => {
  it('matches case-insensitively across title, fileName, folder, and codec', () => {
    const items = [
      makeVideo({id: '1', title: 'Alpine Hike', videoCodec: 'HEVC'}),
      makeVideo({id: '2', title: 'City Walk', videoCodec: 'VP9', folderPath: '/Travel'}),
    ];
    expect(filterAndSortVideos(items, {query: 'hevc'}).map((v) => v.id)).toEqual(['1']);
    expect(filterAndSortVideos(items, {query: 'travel'}).map((v) => v.id)).toEqual(['2']);
  });

  it('supports subsequence typo tolerance for queries >= 3 chars', () => {
    expect(fuzzyMatchesQuery('Alpine Twilight Calibration', 'apntw')).toBe(true);
    expect(fuzzyMatchesQuery('Alpine Twilight', 'zzz')).toBe(false);
  });
});

describe('Suite 53: filterAndSortVideos unwatched, inProgress & favorites filters', () => {
  it('separates unwatched, inProgress, and favourited items cleanly', () => {
    const items = [
      makeVideo({id: '1', positionMs: 0, isCompleted: false, isFavorite: false}),
      makeVideo({id: '2', positionMs: 30_000, isCompleted: false, isFavorite: true}),
      makeVideo({id: '3', positionMs: 118_000, isCompleted: true, isFavorite: true}),
    ];
    expect(filterAndSortVideos(items, {filter: 'unwatched'}).map((v) => v.id)).toEqual(['1']);
    expect(filterAndSortVideos(items, {filter: 'inProgress'}).map((v) => v.id)).toEqual(['2']);
    expect(filterAndSortVideos(items, {filter: 'favorites'}).map((v) => v.id)).toEqual(['2', '3']);
  });
});

describe('Suite 54: filterAndSortVideos shorts & HDR filters', () => {
  it('filters by shortVideoMaxSeconds threshold and HDR flag', () => {
    const items = [
      makeVideo({id: '1', durationMs: 25_000, isHdr: false}),
      makeVideo({id: '2', durationMs: 300_000, isHdr: true}),
    ];
    expect(filterAndSortVideos(items, {filter: 'shorts', shortVideoMaxSeconds: 45}).map((v) => v.id)).toEqual(['1']);
    expect(filterAndSortVideos(items, {filter: 'hdr'}).map((v) => v.id)).toEqual(['2']);
  });
});

describe('Suite 55: filterAndSortVideos 7 sort keys with asc/desc direction', () => {
  it('sorts by title, duration, size, lastPlayed, fps, and watch progress', () => {
    const items = [
      makeVideo({id: 'a', title: 'Zeta', durationMs: 500, sizeBytes: 100, lastPlayedAt: 10, fps: 24, positionMs: 400}),
      makeVideo({id: 'b', title: 'Alpha', durationMs: 900, sizeBytes: 300, lastPlayedAt: 50, fps: 60, positionMs: 180}),
    ];
    expect(filterAndSortVideos(items, {sortBy: 'title', sortDirection: 'asc'}).map((v) => v.id)).toEqual(['b', 'a']);
    expect(filterAndSortVideos(items, {sortBy: 'title', sortDirection: 'desc'}).map((v) => v.id)).toEqual(['a', 'b']);
    expect(filterAndSortVideos(items, {sortBy: 'duration', sortDirection: 'asc'}).map((v) => v.id)).toEqual(['a', 'b']);
    expect(filterAndSortVideos(items, {sortBy: 'size', sortDirection: 'desc'}).map((v) => v.id)).toEqual(['b', 'a']);
    expect(filterAndSortVideos(items, {sortBy: 'fps', sortDirection: 'desc'}).map((v) => v.id)).toEqual(['b', 'a']);
    expect(filterAndSortVideos(items, {sortBy: 'progress', sortDirection: 'desc'}).map((v) => v.id)).toEqual(['a', 'b']);
  });
});

describe('Suite 56: aggregateFolders directory metrics & exclusion marking', () => {
  it('groups public videos by folderPath and sums bytes & duration', () => {
    const items = [
      makeVideo({id: '1', folderPath: '/Anime', sizeBytes: 100, durationMs: 1000}),
      makeVideo({id: '2', folderPath: '/Anime', sizeBytes: 250, durationMs: 2000}),
      makeVideo({id: '3', folderPath: '/Blocked', sizeBytes: 50, durationMs: 500}),
      makeVideo({id: '4', folderPath: '/Vault', sizeBytes: 99, durationMs: 99, isPrivate: true}),
    ];
    const folders = aggregateFolders(items, ['/Blocked']);
    expect(folders).toHaveLength(2);
    const anime = folders.find((f) => f.name === 'Anime');
    const blocked = folders.find((f) => f.name === 'Blocked');
    expect(anime).toMatchObject({videoCount: 2, totalSizeBytes: 350, totalDurationMs: 3000, isExcluded: false});
    expect(blocked?.isExcluded).toBe(true);
  });
});

describe('Suite 57: groupSeriesEpisodes season & episode sorting', () => {
  it('groups episodes by seasonNumber and sorts ascending by episodeNumber', () => {
    const items = [
      makeVideo({id: 'e2', seriesId: 's1', seasonNumber: 1, episodeNumber: 2}),
      makeVideo({id: 'e1', seriesId: 's1', seasonNumber: 1, episodeNumber: 1}),
      makeVideo({id: 's2e1', seriesId: 's1', seasonNumber: 2, episodeNumber: 1}),
    ];
    const grouped = groupSeriesEpisodes(items, 's1');
    expect(grouped[1].map((v) => v.id)).toEqual(['e1', 'e2']);
    expect(grouped[2].map((v) => v.id)).toEqual(['s2e1']);
  });
});

describe('Suite 58: checkIntroOutroState active intro detection', () => {
  it('detects inIntro when playback position falls inside intro bounds', () => {
    const v = makeVideo({introStartMs: 2000, introEndMs: 12000, outroStartMs: 100000, durationMs: 120000});
    expect(checkIntroOutroState(v, 5000)).toBe('inIntro');
    expect(checkIntroOutroState(v, 1999)).toBe('none');
  });
});

describe('Suite 59: checkIntroOutroState active outro & neutral zones', () => {
  it('detects inOutro near end and none in middle content', () => {
    const v = makeVideo({introStartMs: 2000, introEndMs: 12000, outroStartMs: 100000, durationMs: 120000});
    expect(checkIntroOutroState(v, 105000)).toBe('inOutro');
    expect(checkIntroOutroState(v, 50000)).toBe('none');
  });
});

describe('Suite 60: resolveNextQueueVideo repeat off, one & all queue routing', () => {
  it('handles off, repeat-one, and repeat-all circular wrapping', () => {
    const q = [makeVideo({id: '1'}), makeVideo({id: '2'})];
    expect(resolveNextQueueVideo(q, '1', 'off')?.id).toBe('2');
    expect(resolveNextQueueVideo(q, '2', 'off')).toBeNull();
    expect(resolveNextQueueVideo(q, '2', 'one')?.id).toBe('2');
    expect(resolveNextQueueVideo(q, '2', 'all')?.id).toBe('1');
    expect(resolveNextQueueVideo([], '1', 'all')).toBeNull();
  });
});

describe('Suite 61: computeCompletionReached threshold evaluation', () => {
  it('marks completed once playback reaches configured percentage and guards zero duration', () => {
    expect(computeCompletionReached(90_000, 100_000, 90)).toBe(true);
    expect(computeCompletionReached(85_000, 100_000, 90)).toBe(false);
    expect(computeCompletionReached(0, 0, 90)).toBe(false);
  });
});

describe('Suite 62: exportPlaylistToM3u valid #EXTM3U output', () => {
  it('writes #EXTM3U header, #PLAYLIST tag, #EXTINF durations, and URIs', () => {
    const pl: PlaylistItem = {id: 'p1', name: 'Favorites', videoIds: ['v1'], createdAt: 1, updatedAt: 1};
    const m3u = exportPlaylistToM3u(pl, [makeVideo({id: 'v1', title: 'Clip One', durationMs: 45_000, uri: 'https://cdn.test/1.mp4'})]);
    expect(m3u).toContain('#EXTM3U');
    expect(m3u).toContain('#PLAYLIST:Favorites');
    expect(m3u).toContain('#EXTINF:45,Clip One');
    expect(m3u).toContain('https://cdn.test/1.mp4');
  });
});

describe('Suite 63: parseM3uContent #EXTINF extraction', () => {
  it('parses stream titles, durations, and URLs cleanly', () => {
    const parsed = parseM3uContent('#EXTM3U\n#EXTINF:120,News Feed\nhttps://stream.test/live.m3u8');
    expect(parsed).toEqual([
      {title: 'News Feed', durationSec: 120, uri: 'https://stream.test/live.m3u8'},
    ]);
  });
});

describe('Suite 64: parseM3uContent raw URL fallback without #EXTINF', () => {
  it('supports bare URLs with default title and -1 duration', () => {
    const parsed = parseM3uContent('https://stream.test/video.mp4');
    expect(parsed).toEqual([{title: 'Stream Item', durationSec: -1, uri: 'https://stream.test/video.mp4'}]);
  });
});

describe('Suite 65: reorderPlaylistTrack move up and move down', () => {
  it('swaps adjacent elements safely without mutating source array', () => {
    const ids = ['a', 'b', 'c'];
    expect(reorderPlaylistTrack(ids, 1, -1)).toEqual(['b', 'a', 'c']);
    expect(reorderPlaylistTrack(ids, 1, 1)).toEqual(['a', 'c', 'b']);
    expect(reorderPlaylistTrack(ids, 0, -1)).toEqual(['a', 'b', 'c']);
  });
});

describe('Suite 66: duplicatePlaylistRecord unique copy naming', () => {
  it('generates non-colliding copy names', () => {
    const src: PlaylistItem = {id: 'p1', name: 'Watchlist', videoIds: ['v1'], createdAt: 1, updatedAt: 1};
    const copy1 = duplicatePlaylistRecord(src, ['Watchlist']);
    const copy2 = duplicatePlaylistRecord(src, ['Watchlist', 'Watchlist (Copy)']);
    expect(copy1.name).toBe('Watchlist (Copy)');
    expect(copy2.name).toBe('Watchlist (Copy 2)');
    expect(copy1.videoIds).toEqual(['v1']);
  });
});

describe('Suite 67: shuffleVideoIds permutation integrity', () => {
  it('preserves exact set and length of video IDs', () => {
    const ids = ['v1', 'v2', 'v3', 'v4', 'v5'];
    const shuffled = shuffleVideoIds(ids);
    expect(shuffled).toHaveLength(5);
    expect([...shuffled].sort()).toEqual([...ids].sort());
  });
});

describe('Suite 68: formatBookmarksAsText chronological export & empty state', () => {
  it('sorts bookmarks chronologically and handles empty list clearly', () => {
    const out = formatBookmarksAsText('Doc', [
      {id: '2', videoId: 'v1', positionMs: 120_000, label: 'Climax', createdAt: 2},
      {id: '1', videoId: 'v1', positionMs: 15_000, label: 'Opening', createdAt: 1},
    ]);
    expect(out.indexOf('Opening')).toBeLessThan(out.indexOf('Climax'));
    expect(out).toContain('[00:15] Opening');
    expect(formatBookmarksAsText('Clip', [])).toContain('No bookmarks saved');
  });
});

describe('Suite 69: buildBasicAuthHeader base64 encoding', () => {
  it('encodes credentials into RFC 7617 Basic auth header', () => {
    expect(buildBasicAuthHeader('admin', 'secret')).toBe('Basic YWRtaW46c2VjcmV0');
  });
});

describe('Suite 70: moveHomeSectionOrder reorder bounds', () => {
  it('moves sections up or down without exceeding array limits', () => {
    const order = [
      'continueWatching',
      'recentlyAdded',
      'favorites',
      'bookmarks',
      'collections',
    ] as const;
    const moved = moveHomeSectionOrder([...order], 'bookmarks', -1);
    expect(moved).toEqual(['continueWatching', 'recentlyAdded', 'bookmarks', 'favorites', 'collections']);
    expect(moveHomeSectionOrder([...order], 'continueWatching', -1)).toEqual([...order]);
  });
});

describe('Suite 71: buildSeriesMap fast lookup table', () => {
  it('indexes series collections by id cleanly', () => {
    const map = buildSeriesMap([{id: 's1', title: 'Tech Talks', description: '', createdAt: 1}]);
    expect(map.get('s1')?.title).toBe('Tech Talks');
    expect(map.get('missing')).toBeUndefined();
  });
});

describe('Suite 72: Section 41 Large-Library Stress Test (1,000 & 10,000 videos)', () => {
  it('filters, searches, and sorts 1,000 videos in well under 100ms', () => {
    const items = Array.from({length: 1000}, (_, i) =>
      makeVideo({
        id: `vid_${i}`,
        title: i % 50 === 0 ? `Cinema HDR Master ${i}` : `Local Recording ${i}`,
        folderPath: `/Folder_${i % 12}`,
        isHdr: i % 50 === 0,
        sizeBytes: (i + 1) * 1024,
        dateAdded: i,
      }),
    );
    const t0 = performance.now();
    const res = filterAndSortVideos(items, {query: 'HDR Master', filter: 'hdr', sortBy: 'size'});
    const elapsed = performance.now() - t0;
    expect(res).toHaveLength(20);
    expect(res[0].sizeBytes).toBeGreaterThan(res[1].sizeBytes);
    expect(elapsed).toBeLessThan(100);
  });

  it('aggregates 10,000 videos across 100 folders rapidly without frame stutter', () => {
    const huge = Array.from({length: 10_000}, (_, i) =>
      makeVideo({id: `h_${i}`, folderPath: `/Media/Dir_${i % 100}`, sizeBytes: 1000, durationMs: 5000}),
    );
    const t0 = performance.now();
    const folders = aggregateFolders(huge, []);
    const elapsed = performance.now() - t0;
    expect(folders).toHaveLength(100);
    expect(folders[0].videoCount).toBe(100);
    expect(elapsed).toBeLessThan(200);
  });
});
