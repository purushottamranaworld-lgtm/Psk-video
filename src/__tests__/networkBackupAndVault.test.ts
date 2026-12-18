import {describe, expect, it} from 'vitest';
import {
  classifyPlaybackError,
  mapOmdbResponse,
  parseLibraryBackup,
  parseWebDavPropfindXml,
  serializeLibraryBackup,
  validateStreamUrl,
} from '../core/libraryEngine';
import {DEFAULT_SETTINGS} from '../core/sampleMedia';
import {
  decryptVaultSecret,
  encryptVaultSecret,
  hashPin,
  isValidPinFormat,
  verifyPin,
} from '../core/securityVault';

describe('Suite 73: validateStreamUrl accepts valid HTTP/HTTPS/RTSP URLs', () => {
  it('validates https, http, rtsp, and blob stream addresses', () => {
    expect(validateStreamUrl('https://cdn.example.com/stream.m3u8')).toEqual({valid: true, protocol: 'https'});
    expect(validateStreamUrl('http://192.168.1.50:8080/video.mp4')).toEqual({valid: true, protocol: 'http'});
    expect(validateStreamUrl('rtsp://cam.local:554/live')).toEqual({valid: true, protocol: 'rtsp'});
    expect(validateStreamUrl('blob:https://localhost:3000/uuid')).toEqual({valid: true, protocol: 'blob'});
  });
});

describe('Suite 74: validateStreamUrl rejects empty & unsafe schemes', () => {
  it('rejects empty inputs, malformed URLs, ftp, data, and javascript: schemes', () => {
    expect(validateStreamUrl('').valid).toBe(false);
    expect(validateStreamUrl('not a url').valid).toBe(false);
    expect(validateStreamUrl('javascript:alert(1)').valid).toBe(false);
    expect(validateStreamUrl('data:text/html,<script>').valid).toBe(false);
  });
});

describe('Suite 75: parseWebDavPropfindXml extracts folders & media files', () => {
  it('parses multistatus XML with namespace prefixes cleanly', () => {
    const xml = `<?xml version="1.0" encoding="utf-8"?>
      <D:multistatus xmlns:D="DAV:">
        <D:response>
          <D:href>/webdav/Movies/</D:href>
          <D:propstat><D:prop>
            <D:displayname>Movies</D:displayname>
            <D:resourcetype><D:collection/></D:resourcetype>
          </D:prop></D:propstat>
        </D:response>
        <D:response>
          <D:href>/webdav/Movies/sample%20film.mkv</D:href>
          <D:propstat><D:prop>
            <D:getcontentlength>10485760</D:getcontentlength>
            <D:getcontenttype>video/x-matroska</D:getcontenttype>
          </D:prop></D:propstat>
        </D:response>
      </D:multistatus>`;
    const entries = parseWebDavPropfindXml(xml);
    expect(entries).toHaveLength(2);
    expect(entries[0]).toMatchObject({displayName: 'Movies', isCollection: true});
    expect(entries[1]).toMatchObject({
      displayName: 'sample film.mkv',
      isCollection: false,
      contentLength: 10485760,
      contentType: 'video/x-matroska',
    });
  });
});

describe('Suite 76: parseWebDavPropfindXml URL decoding & invalid XML fallback', () => {
  it('decodes percent-encoded paths and returns empty array for invalid XML', () => {
    const entries = parseWebDavPropfindXml(`<response><href>/media/My%20Vacation%204K.mp4</href></response>`);
    expect(entries[0].displayName).toBe('My Vacation 4K.mp4');
    expect(parseWebDavPropfindXml('<invalid></invalid>')).toEqual([]);
  });
});

describe('Suite 77: serializeLibraryBackup JSON schema', () => {
  it('embeds schemaVersion, app identity, settings, and bookmarks', () => {
    const raw = serializeLibraryBackup({
      settings: DEFAULT_SETTINGS,
      playlists: [],
      collections: [],
      bookmarks: [{id: 'b1', videoId: 'v1', positionMs: 5000, label: 'Hook', createdAt: 1}],
      excludedFolders: ['/Trash'],
      streamHistory: [],
    });
    const parsed = JSON.parse(raw);
    expect(parsed.app).toBe('PSK Video Player');
    expect(parsed.schemaVersion).toBe(1);
    expect(parsed.excludedFolders).toEqual(['/Trash']);
    expect(parsed.bookmarks).toHaveLength(1);
  });
});

describe('Suite 78: parseLibraryBackup round-trip restore', () => {
  it('restores complete backup payload including playlists, collections, and theme settings', () => {
    const raw = serializeLibraryBackup({
      settings: {...DEFAULT_SETTINGS, theme: 'amoled', seekStepSeconds: 15},
      playlists: [{id: 'p1', name: 'Test', videoIds: ['v1'], createdAt: 1, updatedAt: 1}],
      collections: [{id: 'c1', title: 'Sci-Fi', description: '', createdAt: 1}],
      bookmarks: [],
      excludedFolders: ['/Temp'],
      streamHistory: [{id: 's1', url: 'https://a.test/1.mp4', title: 'Stream', lastOpenedAt: 1}],
    });
    const restored = parseLibraryBackup(raw);
    expect(restored.settings.theme).toBe('amoled');
    expect(restored.settings.seekStepSeconds).toBe(15);
    expect(restored.playlists[0].name).toBe('Test');
    expect(restored.collections[0].title).toBe('Sci-Fi');
  });
});

describe('Suite 79: parseLibraryBackup rejects foreign & incomplete JSON', () => {
  it('throws clear errors on foreign signatures or missing library arrays', () => {
    expect(() => parseLibraryBackup('{"app":"OtherApp","schemaVersion":1}')).toThrow();
    expect(() => parseLibraryBackup('{"app":"PSK Video Player","schemaVersion":1,"settings":{}}')).toThrow();
  });
});

describe('Suite 80: mapOmdbResponse maps valid OMDb response', () => {
  it('extracts title, year, plot, and poster URL cleanly', () => {
    const res = mapOmdbResponse({
      Response: 'True',
      Title: 'Interstellar',
      Year: '2014',
      Plot: 'Space exploration',
      Poster: 'https://img.test/poster.jpg',
    });
    expect(res).toEqual({
      title: 'Interstellar',
      year: '2014',
      plot: 'Space exploration',
      posterUrl: 'https://img.test/poster.jpg',
    });
  });
});

describe('Suite 81: mapOmdbResponse omits N/A poster & failed lookups', () => {
  it('returns null when Response is False and undefined poster when N/A', () => {
    expect(mapOmdbResponse({Response: 'False'})).toBeNull();
    const res = mapOmdbResponse({Response: 'True', Title: 'Short', Year: '2020', Plot: 'x', Poster: 'N/A'});
    expect(res?.posterUrl).toBeUndefined();
  });
});

describe('Suite 82: classifyPlaybackError Section 44 structured error categories', () => {
  it('classifies codec, network/CORS, decode/corrupt, permission, and unknown errors without crashing', () => {
    expect(classifyPlaybackError('MEDIA_ERR_SRC_NOT_SUPPORTED codec').category).toBe('UNSUPPORTED_CODEC');
    expect(classifyPlaybackError('NETWORK_INTERRUPTED fetch timeout').category).toBe('NETWORK_INTERRUPTED');
    expect(classifyPlaybackError('corrupt container decode failed').category).toBe('CORRUPT_FILE');
    expect(classifyPlaybackError('storage permission denied').category).toBe('PERMISSION_DENIED');
    expect(classifyPlaybackError('something strange').category).toBe('UNKNOWN');
  });

  it('always returns actionable recovery button labels', () => {
    const err = classifyPlaybackError('codec error');
    expect(err.title.length).toBeGreaterThan(5);
    expect(err.recoverableAction.length).toBeGreaterThan(3);
  });
});

describe('Suite 83: isValidPinFormat enforces 4–8 digit numeric PIN', () => {
  it('accepts 4 to 8 digits and rejects short, overlong, or alphanumeric inputs', () => {
    expect(isValidPinFormat('1234')).toBe(true);
    expect(isValidPinFormat('98765432')).toBe(true);
    expect(isValidPinFormat('123')).toBe(false);
    expect(isValidPinFormat('123456789')).toBe(false);
    expect(isValidPinFormat('12ab')).toBe(false);
  });
});

describe('Suite 84: hashPin deterministic SHA-256 hashing', () => {
  it('hashes identical PINs consistently and differentiates distinct PINs', async () => {
    const h1 = await hashPin('2468');
    const h2 = await hashPin('2468');
    const h3 = await hashPin('1357');
    expect(h1).toBe(h2);
    expect(h1).not.toBe(h3);
    expect(h1.length).toBeGreaterThanOrEqual(16);
  });
});

describe('Suite 85: verifyPin validates candidate against stored hash', () => {
  it('returns true only on exact match and guards empty hashes', async () => {
    const stored = await hashPin('4321');
    expect(await verifyPin('4321', stored)).toBe(true);
    expect(await verifyPin('0000', stored)).toBe(false);
    expect(await verifyPin('4321', '')).toBe(false);
  });
});

describe('Suite 86: encryptVaultSecret & decryptVaultSecret AES-256-GCM round-trip', () => {
  it('encrypts secret into AES-256-GCM envelope without plaintext leakage', async () => {
    const envelope = await encryptVaultSecret('webdav-pass-2026', 'master-passphrase');
    const parsed = JSON.parse(envelope);
    expect(parsed.alg).toBe('AES-256-GCM');
    expect(parsed.data).not.toContain('webdav-pass-2026');
    const plain = await decryptVaultSecret(envelope, 'master-passphrase');
    expect(plain).toBe('webdav-pass-2026');
  });
});

describe('Suite 87: encryptVaultSecret uses unique random IV & salt', () => {
  it('produces distinct ciphertexts for identical plaintexts', async () => {
    const e1 = await encryptVaultSecret('same-secret', 'key');
    const e2 = await encryptVaultSecret('same-secret', 'key');
    expect(e1).not.toBe(e2);
  });
});

describe('Suite 88: decryptVaultSecret rejects wrong passphrase', () => {
  it('throws authentication error on wrong key', async () => {
    const envelope = await encryptVaultSecret('private-token', 'correct-key');
    await expect(decryptVaultSecret(envelope, 'wrong-key')).rejects.toThrow();
  });
});

describe('Suite 89: decryptVaultSecret rejects unsupported envelope version', () => {
  it('throws clear error on invalid envelope version', async () => {
    await expect(decryptVaultSecret('{"v":99,"alg":"NONE"}', 'k')).rejects.toThrow();
  });
});

describe('Suite 90: Private Vault Unicode passphrase & secret preservation', () => {
  it('encrypts and decrypts multi-script UTF-8 tokens cleanly', async () => {
    const secret = 'पासवर्ड-🔑-2026';
    const envelope = await encryptVaultSecret(secret, 'मुख्य-कुंजी');
    const plain = await decryptVaultSecret(envelope, 'मुख्य-कुंजी');
    expect(plain).toBe(secret);
  });
});
