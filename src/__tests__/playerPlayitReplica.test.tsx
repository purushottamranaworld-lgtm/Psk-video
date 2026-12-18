import {fireEvent, render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {FullScreenPlayer} from '../components/FullScreenPlayer';
import {resolveNextQueueVideo} from '../core/libraryEngine';
import {
  decrementSubtitleDownloads,
  getRemainingSubtitleDownloads,
  ONLINE_SUBTITLE_LANGUAGES,
  searchOpenSubtitles,
} from '../core/onlineSubtitles';
import {buildVideoCssFilter} from '../core/playerDsp';
import {createInitialLibrary, DEFAULT_SETTINGS} from '../core/sampleMedia';
import {validateTrimRange} from '../core/videoTrimmer';
import {buildEquirectangularSphere, clampVrCamera, createDefaultVrCameraState} from '../core/vrSphereRenderer';

describe('PLAYit Replica Engines: Night Mode, VR Sphere, Trimmer, Shuffle & Online Subtitles', () => {
  it('applies warm blue-light reduction CSS filter when nightMode is enabled', () => {
    const standard = buildVideoCssFilter(1, 'auto', false);
    const night = buildVideoCssFilter(1, 'auto', true);
    expect(standard).toBe('brightness(1.00)');
    expect(night).toContain('sepia(');
    expect(night).toContain('brightness(');
  });

  it('builds a valid inside-facing 360° equirectangular sphere mesh and clamps pitch', () => {
    const mesh = buildEquirectangularSphere(10, 20);
    expect(mesh.positions.length).toBe((10 + 1) * (20 + 1) * 3);
    expect(mesh.uvs.length).toBe((10 + 1) * (20 + 1) * 2);
    expect(mesh.indices.length).toBe(10 * 20 * 6);

    const clamped = clampVrCamera({
      ...createDefaultVrCameraState(),
      yawDeg: -30,
      pitchDeg: 140,
      fovDeg: 20,
    });
    expect(clamped.yawDeg).toBe(330);
    expect(clamped.pitchDeg).toBe(85);
    expect(clamped.fovDeg).toBe(40);
  });

  it('validates video clip trim ranges accurately', () => {
    expect(validateTrimRange(5000, 3000, 60_000).valid).toBe(false);
    expect(validateTrimRange(5000, 5200, 60_000).valid).toBe(false);
    const ok = validateTrimRange(5000, 20_000, 60_000);
    expect(ok.valid).toBe(true);
    expect(ok.clipDurationMs).toBe(15_000);
  });

  it('supports shuffle queue navigation without immediately repeating the current video', () => {
    const lib = createInitialLibrary();
    const next = resolveNextQueueVideo(lib.videos, lib.videos[0].id, 'shuffle');
    expect(next).not.toBeNull();
    expect(next?.id).not.toBe(lib.videos[0].id);
  });

  it('tracks daily OpenSubtitles quota cleanly and validates missing API key', async () => {
    window.localStorage.clear();
    expect(getRemainingSubtitleDownloads()).toBe(5);
    expect(decrementSubtitleDownloads()).toBe(4);
    expect(getRemainingSubtitleDownloads()).toBe(4);

    const res = await searchOpenSubtitles('Inception', 'en', '');
    expect(res.ok).toBe(false);
    if (!res.ok) {
      expect(res.reason).toBe('missing_key');
    }
    expect(ONLINE_SUBTITLE_LANGUAGES.length).toBeGreaterThanOrEqual(15);
  });
});

describe('PLAYit Replica UI: Right Drawer, Subtitle Submenu & Online Subtitles Modal', () => {
  it('opens right drawer, toggles Night/Mirror/Loop/Decoder/VR, navigates Subtitle -> Online subtitles', () => {
    const lib = createInitialLibrary();
    const onUpdateSettings = vi.fn();

    render(
      <FullScreenPlayer
        video={lib.videos[0]}
        queue={lib.videos}
        settings={DEFAULT_SETTINGS}
        bookmarks={lib.bookmarks}
        onClose={vi.fn()}
        onMinimize={vi.fn()}
        onLaunchFloating={vi.fn()}
        onUpdateProgress={vi.fn()}
        onSelectVideo={vi.fn()}
        onUpdateSettings={onUpdateSettings}
        onToggleFavorite={vi.fn()}
        onAddSubtitleTrack={vi.fn()}
        onAddBookmark={vi.fn()}
        onUpdateMarkers={vi.fn()}
      />,
    );

    // Open main right drawer via MoreVertical menu button
    fireEvent.click(screen.getByRole('button', {name: 'Open player menu drawer'}));
    expect(screen.getByText('Audio track')).toBeInTheDocument();
    expect(screen.getByText('Equalizer')).toBeInTheDocument();
    expect(screen.getByText('Play settings')).toBeInTheDocument();
    expect(screen.getByText('AB Repeat')).toBeInTheDocument();
    expect(screen.getByText('Night mode')).toBeInTheDocument();
    expect(screen.getByText('Mirror mode')).toBeInTheDocument();
    expect(screen.getByText('HW Decoder')).toBeInTheDocument();
    expect(screen.getByText('SW Decoder')).toBeInTheDocument();

    // Toggle Night mode & Mirror mode & Loop shuffle
    fireEvent.click(screen.getByText('Night mode'));
    fireEvent.click(screen.getByText('Mirror mode'));
    fireEvent.click(screen.getByLabelText('Shuffle loop'));
    expect(onUpdateSettings).toHaveBeenCalledWith({repeatMode: 'shuffle'});

    // Switch decoder
    fireEvent.click(screen.getByText('SW Decoder'));
    expect(onUpdateSettings).toHaveBeenCalledWith({decoderPreference: 'software'});

    // Open Subtitle drawer submenu
    fireEvent.click(screen.getByRole('button', {name: /Subtitles/i}));
    expect(screen.getByText('None')).toBeInTheDocument();
    expect(screen.getByText('Select files')).toBeInTheDocument();
    expect(screen.getByText('AI subtitle translation')).toBeInTheDocument();
    expect(screen.getByText('Online subtitles')).toBeInTheDocument();

    // Open Online subtitles modal
    fireEvent.click(screen.getByText('Online subtitles'));
    expect(screen.getByText('Search subtitle from:')).toBeInTheDocument();
    expect(screen.getByText('opensubtitles.com')).toBeInTheDocument();
    expect(screen.getByText('Remaining downloads')).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Search'})).toBeInTheDocument();
  });
});
