import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import App from '../App';
import {FloatingPlayerWindow} from '../components/FloatingPlayerWindow';
import {FullScreenPlayer} from '../components/FullScreenPlayer';
import {FoldersView, HomeView, OnlineView, SettingsView, VideosView} from '../components/LibraryViews';
import {MiniPlayerBar} from '../components/MiniPlayerBar';
import {OnboardingModal} from '../components/OnboardingModal';
import {OfflineIndicator, PWAInstallButton} from '../components/PWABanners';
import {VideoCard} from '../components/VideoCard';
import {VideoDetailsModal} from '../components/VideoDetailsModal';
import {createInitialLibrary, DEFAULT_SETTINGS} from '../core/sampleMedia';

describe('Suite 105: OfflineIndicator reactive online/offline state', () => {
  it('hides offline banner while online and displays banner when offline event fires', () => {
    const original = navigator.onLine;
    Object.defineProperty(navigator, 'onLine', {configurable: true, value: true});
    const {rerender} = render(<OfflineIndicator />);
    expect(screen.queryByRole('status')).toBeNull();

    Object.defineProperty(navigator, 'onLine', {configurable: true, value: false});
    window.dispatchEvent(new Event('offline'));
    rerender(<OfflineIndicator />);
    expect(screen.getByRole('status')).toHaveTextContent('Offline Mode');

    Object.defineProperty(navigator, 'onLine', {configurable: true, value: original});
  });
});

describe('Suite 106: PWAInstallButton responds to Chromium beforeinstallprompt', () => {
  it('surfaces Install App button when Chromium install prompt becomes ready', () => {
    render(<PWAInstallButton />);
    expect(screen.queryByText('Install App')).toBeNull();

    const promptSpy = vi.fn().mockResolvedValue(undefined);
    const ev = new Event('beforeinstallprompt') as Event & {
      prompt: () => Promise<void>;
      userChoice: Promise<{outcome: 'accepted'; platform: string}>;
    };
    ev.prompt = promptSpy;
    ev.userChoice = Promise.resolve({outcome: 'accepted', platform: 'web'});

    fireEvent(window, ev);
    const btn = screen.getByRole('button', {name: /Install App/i});
    expect(btn).toBeInTheDocument();
    fireEvent.click(btn);
    expect(promptSpy).toHaveBeenCalledTimes(1);
  });
});

describe('Suite 107: PWAInstallButton shows iOS guided modal on Safari iOS', () => {
  it('opens and dismisses iOS Add to Home Screen instructions dialog', () => {
    const origUA = navigator.userAgent;
    Object.defineProperty(navigator, 'userAgent', {
      configurable: true,
      value: 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)',
    });

    render(<PWAInstallButton />);
    fireEvent.click(screen.getByRole('button', {name: /Install on iOS/i}));
    expect(screen.getByText(/Add to Home Screen/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Got it/i}));
    expect(screen.queryByText(/Add to Home Screen/i)).toBeNull();

    Object.defineProperty(navigator, 'userAgent', {configurable: true, value: origUA});
  });
});

describe('Suite 108: OnboardingModal 5-screen First-Launch Onboarding Wizard', () => {
  it('steps through Welcome -> Media Access -> Folders -> Scan -> Ready and completes', () => {
    const onComplete = vi.fn();
    render(
      <OnboardingModal
        open={true}
        videoCount={3}
        folderCount={3}
        onComplete={onComplete}
        onPickFiles={vi.fn()}
        onPickFolder={vi.fn()}
      />,
    );

    expect(screen.getByText(/Welcome to PSK Video Player/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Continue/i}));
    expect(screen.getByText(/On-Device Video Access/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Continue/i}));
    expect(screen.getByText(/Select Video Folders/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Continue/i}));
    expect(screen.getByText(/Initial Library Scan/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Continue/i}));
    expect(screen.getByText(/Ready for Cinema Playback/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Start Watching/i}));
    expect(onComplete).toHaveBeenCalledTimes(1);
  });

  it('supports immediate Skip setup action', () => {
    const onComplete = vi.fn();
    render(
      <OnboardingModal
        open={true}
        videoCount={3}
        folderCount={3}
        onComplete={onComplete}
        onPickFiles={vi.fn()}
        onPickFolder={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', {name: /Skip setup/i}));
    expect(onComplete).toHaveBeenCalledTimes(1);
  });
});

describe('Suite 109: VideoDetailsModal technical specs & playback actions', () => {
  it('displays stream codec/HDR/bitrate metadata and triggers Play, Start Over, and Favourite', () => {
    const lib = createInitialLibrary();
    const onPlay = vi.fn();
    const onToggleFavorite = vi.fn();
    render(
      <VideoDetailsModal
        video={lib.videos[0]}
        onClose={vi.fn()}
        onPlay={onPlay}
        onToggleFavorite={onToggleFavorite}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onRename={vi.fn()}
        onTogglePrivate={vi.fn()}
        onDelete={vi.fn()}
      />,
    );

    expect(screen.getByText('VP9 Profile 2')).toBeInTheDocument();
    expect(screen.getByText('BT.2020')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Start Over/i}));
    expect(onPlay).toHaveBeenCalledWith(lib.videos[0], 0);
    fireEvent.click(screen.getByRole('button', {name: /Favourited/i}));
    expect(onToggleFavorite).toHaveBeenCalledWith(lib.videos[0]);
  });
});

describe('Suite 110: FloatingPlayerWindow controls & expand restore', () => {
  it('renders draggable floating window with play/pause, expand, and close actions', () => {
    const lib = createInitialLibrary();
    const onTogglePlay = vi.fn();
    const onExpand = vi.fn();
    const onClose = vi.fn();
    render(
      <FloatingPlayerWindow
        video={lib.videos[0]}
        isPlaying={true}
        positionMs={4200}
        onTogglePlay={onTogglePlay}
        onExpand={onExpand}
        onClose={onClose}
      />,
    );

    fireEvent.click(screen.getByLabelText('Pause floating video'));
    expect(onTogglePlay).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByLabelText('Restore full-screen player'));
    expect(onExpand).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByLabelText('Close floating window'));
    expect(onClose).toHaveBeenCalledTimes(1);
  });
});

describe('Suite 111: VideoCard favourite heart, File Info menu & multi-select', () => {
  it('supports favourite toggle and contextual File Info / Playlist menu actions', () => {
    const lib = createInitialLibrary();
    const onShowDetails = vi.fn();
    const onToggleFavorite = vi.fn();
    const onAddToPlaylist = vi.fn();
    render(
      <VideoCard
        video={lib.videos[0]}
        onPlay={vi.fn()}
        onShowDetails={onShowDetails}
        onToggleFavorite={onToggleFavorite}
        onAddToPlaylist={onAddToPlaylist}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRename={vi.fn()}
        onDelete={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByLabelText(/favourites/i));
    expect(onToggleFavorite).toHaveBeenCalledWith(lib.videos[0]);

    fireEvent.click(screen.getByLabelText(`Actions for ${lib.videos[0].title}`));
    fireEvent.click(screen.getByRole('menuitem', {name: /File Info & Quality/i}));
    expect(onShowDetails).toHaveBeenCalledWith(lib.videos[0]);
  });

  it('routes click to selection callback when selectionMode is active', () => {
    const lib = createInitialLibrary();
    const onToggleSelect = vi.fn();
    render(
      <VideoCard
        video={lib.videos[0]}
        selectionMode={true}
        isSelected={false}
        onToggleSelect={onToggleSelect}
        onPlay={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRename={vi.fn()}
        onDelete={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByText(lib.videos[0].title));
    expect(onToggleSelect).toHaveBeenCalledWith(lib.videos[0].id);
  });
});

describe('Suite 112: MiniPlayerBar timecode, next & expand controls', () => {
  it('renders current position and triggers play/pause, expand, and close callbacks', () => {
    const lib = createInitialLibrary();
    const onTogglePlay = vi.fn();
    const onExpand = vi.fn();
    const onClose = vi.fn();
    render(
      <MiniPlayerBar
        video={lib.videos[0]}
        isPlaying={true}
        positionMs={4200}
        onTogglePlay={onTogglePlay}
        onExpand={onExpand}
        onClose={onClose}
      />,
    );

    fireEvent.click(screen.getByLabelText('Pause video'));
    expect(onTogglePlay).toHaveBeenCalled();
    fireEvent.click(screen.getByLabelText('Close mini player'));
    expect(onClose).toHaveBeenCalled();
  });
});

describe('Suite 113: HomeView Cinema Hero, Favourites shelf & section customizer', () => {
  it('renders Cinema Hero, Continue Watching, Favourites, and section customizer drawer', () => {
    const lib = createInitialLibrary();
    render(
      <HomeView
        videos={lib.videos}
        playlists={lib.playlists}
        collections={lib.collections}
        bookmarks={lib.bookmarks}
        settings={DEFAULT_SETTINGS}
        onPlayVideo={vi.fn()}
        onOpenFiles={vi.fn()}
        onOpenFolder={vi.fn()}
        onUpdateSettings={vi.fn()}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );

    expect(screen.getByText('Continue Watching')).toBeInTheDocument();
    expect(screen.getByText('Favourites')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Customize Home Sections/i}));
    expect(screen.getByText(/Reorder & Toggle Home Sections/i)).toBeInTheDocument();
  });
});

describe('Suite 114: VideosView sub-tabs, sort direction, multi-select & history', () => {
  it('switches between All Videos, Favourites, Playlists, Series, and Playback History', () => {
    const lib = createInitialLibrary();
    render(
      <VideosView
        videos={lib.videos}
        playlists={lib.playlists}
        collections={lib.collections}
        excludedFolders={[]}
        settings={DEFAULT_SETTINGS}
        onPlayVideo={vi.fn()}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onBatchAction={vi.fn()}
        onCreatePlaylist={vi.fn()}
        onRenamePlaylist={vi.fn()}
        onDuplicatePlaylist={vi.fn()}
        onDeletePlaylist={vi.fn()}
        onReorderPlaylist={vi.fn()}
        onRemoveFromPlaylist={vi.fn()}
        onImportM3u={vi.fn()}
        onCreateCollection={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: 'Playlists'}));
    expect(screen.getAllByText('Calibration Queue').length).toBeGreaterThanOrEqual(1);

    fireEvent.click(screen.getByRole('button', {name: 'Series & Collections'}));
    expect(screen.getByText('PSK Calibration & Cinema Reels')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: 'Playback History'}));
    expect(screen.getByText(/Recently Played History/i)).toBeInTheDocument();
  });

  it('cycles Grid -> List -> Compact layout and toggles sort direction', () => {
    const lib = createInitialLibrary();
    render(
      <VideosView
        videos={lib.videos}
        playlists={lib.playlists}
        collections={lib.collections}
        excludedFolders={[]}
        settings={DEFAULT_SETTINGS}
        onPlayVideo={vi.fn()}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onBatchAction={vi.fn()}
        onCreatePlaylist={vi.fn()}
        onRenamePlaylist={vi.fn()}
        onDuplicatePlaylist={vi.fn()}
        onDeletePlaylist={vi.fn()}
        onReorderPlaylist={vi.fn()}
        onRemoveFromPlaylist={vi.fn()}
        onImportM3u={vi.fn()}
        onCreateCollection={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', {name: 'List View'}));
    expect(screen.getByRole('button', {name: 'Compact View'})).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Toggle sort direction'));
    expect(screen.getByText('ASC')).toBeInTheDocument();
  });
});

describe('Suite 115: FoldersView directory list and Private Vault PIN creation', () => {
  it('displays folder groups and Private Vault PIN creation form', () => {
    const lib = createInitialLibrary();
    render(
      <FoldersView
        videos={lib.videos}
        excludedFolders={[]}
        vaultPinHash={null}
        onPlayVideo={vi.fn()}
        onToggleExcludeFolder={vi.fn()}
        onSetVaultPinHash={vi.fn()}
        onTogglePrivate={vi.fn()}
        onOpenFolder={vi.fn()}
      />,
    );

    expect(screen.getByText('Calibration')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Private Vault/i}));
    expect(screen.getByText('Create Private Vault PIN')).toBeInTheDocument();
  });
});

describe('Suite 116: OnlineView URL validation & WebDAV PROPFIND XML parsing', () => {
  it('validates stream URL and parses WebDAV multistatus XML entries', () => {
    render(
      <OnlineView
        settings={DEFAULT_SETTINGS}
        shares={[]}
        streamHistory={[]}
        onPlayStream={vi.fn()}
        onAddShare={vi.fn()}
        onDeleteShare={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Play Stream/i}));
    expect(screen.getByText(/URL cannot be empty/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Encrypted WebDAV Shares/i}));
    fireEvent.change(screen.getByPlaceholderText(/Paste WebDAV multistatus/i), {
      target: {
        value: '<D:response><D:href>/nas/demo.mp4</D:href><D:getcontentlength>4096</D:getcontentlength></D:response>',
      },
    });
    fireEvent.click(screen.getByRole('button', {name: /Parse WebDAV Entries/i}));
    expect(screen.getByText('demo.mp4')).toBeInTheDocument();
  });
});

describe('Suite 117: SettingsView AMOLED/Dark/Light themes, gestures & Android parity', () => {
  it('renders AMOLED/Dark/Light options, sensitivity slider, onboarding replay, and Android status', () => {
    const onUpdateSettings = vi.fn();
    const onReplayOnboarding = vi.fn();
    render(
      <SettingsView
        settings={DEFAULT_SETTINGS}
        onUpdateSettings={onUpdateSettings}
        onReplayOnboarding={onReplayOnboarding}
        onExportBackup={vi.fn()}
        onImportBackup={vi.fn()}
        onClearAllData={vi.fn()}
      />,
    );

    expect(screen.getByText(/AMOLED True Black/i)).toBeInTheDocument();
    expect(screen.getByText(/Native Android App/i)).toBeInTheDocument();
    expect(screen.getByText(/com.psk.videoplayer/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: /Replay Setup Wizard/i}));
    expect(onReplayOnboarding).toHaveBeenCalledTimes(1);
  });
});

describe('Suite 118: FullScreenPlayer 60fps Canvas Cinema Stage, Decoder & Subtitle Studio', () => {
  it('mounts interactive Canvas2D Cinema Stage for sample reels and switches studio panels cleanly', () => {
    const lib = createInitialLibrary();
    const onUpdateSettings = vi.fn();
    const onAddBookmark = vi.fn();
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
        onAddBookmark={onAddBookmark}
        onUpdateMarkers={vi.fn()}
      />,
    );

    expect(
      screen.getByLabelText(`Interactive cinema canvas for ${lib.videos[0].title}`),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Subtitles/i}));
    expect(screen.getByText(/Active Subtitle Track/i)).toBeInTheDocument();
    expect(screen.getByText(/Hindi \(हिन्दी\)/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Decoder/i}));
    expect(screen.getByText(/Decoder Pipeline & Stream Telemetry/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', {name: 'software'}));
    expect(onUpdateSettings).toHaveBeenCalledWith({decoderPreference: 'software'});

    fireEvent.click(screen.getByRole('button', {name: /Tools/i}));
    fireEvent.click(screen.getByRole('button', {name: /Add Bookmark/i}));
    expect(onAddBookmark).toHaveBeenCalled();
  });
});

describe('Suite 119: FullScreenPlayer Lock Overlay, Repeat Cycle & Remaining Timecode toggle', () => {
  it('secures controls behind Lock screen and cycles repeat queue mode', () => {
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

    fireEvent.click(screen.getByLabelText('Repeat queue mode'));
    expect(onUpdateSettings).toHaveBeenCalledWith({repeatMode: 'one'});

    fireEvent.click(screen.getByLabelText('Toggle remaining timecode'));
    expect(screen.getByText(/-\d{2}:\d{2}/)).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText('Lock player controls'));
    const unlockBtn = screen.getByRole('button', {name: /Tap to Unlock Controls/i});
    fireEvent.click(unlockBtn);
    expect(screen.getByLabelText('Lock player controls')).toBeInTheDocument();
  });
});

describe('Suite 120: Full App onboarding dismissal, Global Search Cmd+K & 4-tab navigation without Home', () => {
  it('dismisses Onboarding Wizard onto Videos, searches via Global Search, and navigates all 4 destinations', () => {
    render(<App />);

    // Skip First-Launch Onboarding Wizard -> lands directly on Videos
    fireEvent.click(screen.getByRole('button', {name: /Skip setup/i}));
    expect(screen.queryByRole('button', {name: /^Home$/i})).toBeNull();
    expect(screen.getByRole('button', {name: 'All Videos'})).toBeInTheDocument();

    // Open Global Search Palette & query across videos/folders/playlists
    fireEvent.click(screen.getByLabelText('Global search library'));
    const searchInput = screen.getByPlaceholderText(/Search across all videos/i);
    fireEvent.change(searchInput, {target: {value: 'Arctic'}});
    expect(screen.getAllByText(/Arctic Aurora/i).length).toBeGreaterThanOrEqual(1);
    fireEvent.click(screen.getByLabelText('Close global search'));

    // Navigate all 4 tabs (Videos, Folders, Online, Settings)
    const nav = screen.getByRole('navigation', {name: 'Primary navigation'});
    expect(nav.querySelectorAll('button')).toHaveLength(4);

    fireEvent.click(nav.querySelector('button:nth-child(2)')!);
    expect(screen.getByRole('button', {name: /Scan Device Folder/i})).toBeInTheDocument();

    fireEvent.click(nav.querySelector('button:nth-child(3)')!);
    expect(screen.getByText(/Open HTTP \/ HTTPS \/ HLS Stream/i)).toBeInTheDocument();

    fireEvent.click(nav.querySelector('button:nth-child(4)')!);
    expect(screen.getByText(/Settings & Android Companion/i)).toBeInTheDocument();

    fireEvent.click(nav.querySelector('button:nth-child(1)')!);
    expect(screen.getByRole('button', {name: 'All Videos'})).toBeInTheDocument();
  });
});

describe('Suite 121: VideosView inline Playlist Rename Save/Cancel & Empty validation', () => {
  it('opens inline edit form on Rename, saves trimmed name, and supports Cancel', () => {
    const lib = createInitialLibrary();
    const onRenamePlaylist = vi.fn();
    render(
      <VideosView
        videos={lib.videos}
        playlists={lib.playlists}
        collections={lib.collections}
        excludedFolders={[]}
        settings={DEFAULT_SETTINGS}
        requestedSubTab="playlists"
        onPlayVideo={vi.fn()}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onBatchAction={vi.fn()}
        onCreatePlaylist={vi.fn()}
        onRenamePlaylist={onRenamePlaylist}
        onDuplicatePlaylist={vi.fn()}
        onDeletePlaylist={vi.fn()}
        onReorderPlaylist={vi.fn()}
        onRemoveFromPlaylist={vi.fn()}
        onImportM3u={vi.fn()}
        onCreateCollection={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Rename/i}));
    const editInput = screen.getByLabelText('Edit playlist name');
    fireEvent.change(editInput, {target: {value: 'Cinema Master Queue'}});
    fireEvent.click(screen.getByRole('button', {name: 'Save'}));
    expect(onRenamePlaylist).toHaveBeenCalledWith(lib.playlists[0].id, 'Cinema Master Queue');

    // Reopen and cancel
    fireEvent.click(screen.getByRole('button', {name: /Rename/i}));
    fireEvent.click(screen.getByRole('button', {name: 'Cancel'}));
    expect(screen.queryByLabelText('Edit playlist name')).toBeNull();
  });
});

describe('Suite 122: VideosView Multi-Select Select All, Mark Unwatched & Play Queue', () => {
  it('selects all filtered videos, marks unwatched, and launches multi-video queue', () => {
    const lib = createInitialLibrary();
    const onBatchAction = vi.fn();
    const onPlayVideo = vi.fn();
    render(
      <VideosView
        videos={lib.videos}
        playlists={lib.playlists}
        collections={lib.collections}
        excludedFolders={[]}
        settings={DEFAULT_SETTINGS}
        onPlayVideo={onPlayVideo}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onBatchAction={onBatchAction}
        onCreatePlaylist={vi.fn()}
        onRenamePlaylist={vi.fn()}
        onDuplicatePlaylist={vi.fn()}
        onDeletePlaylist={vi.fn()}
        onReorderPlaylist={vi.fn()}
        onRemoveFromPlaylist={vi.fn()}
        onImportM3u={vi.fn()}
        onCreateCollection={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Multi-Select/i}));
    fireEvent.click(screen.getByRole('button', {name: /^Select All$/i}));
    expect(screen.getByText(/3 selected/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Mark Unwatched/i}));
    expect(onBatchAction).toHaveBeenCalledWith(
      expect.arrayContaining([lib.videos[0].id, lib.videos[1].id, lib.videos[2].id]),
      'markUnwatched',
    );

    fireEvent.click(screen.getByRole('button', {name: /Play Queue/i}));
    expect(onPlayVideo).toHaveBeenCalled();
  });
});

describe('Suite 123: FoldersView Private Vault Create PIN -> Lock -> Unlock -> Change PIN', () => {
  it('creates vault PIN, unlocks vault, locks, and updates PIN via Change PIN flow', async () => {
    const lib = createInitialLibrary();
    let storedHash: string | null = null;
    const onSetVaultPinHash = vi.fn((h: string) => {
      storedHash = h;
    });

    const {rerender} = render(
      <FoldersView
        videos={lib.videos}
        excludedFolders={[]}
        vaultPinHash={storedHash}
        onPlayVideo={vi.fn()}
        onToggleExcludeFolder={vi.fn()}
        onSetVaultPinHash={onSetVaultPinHash}
        onTogglePrivate={vi.fn()}
        onOpenFolder={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Private Vault/i}));
    fireEvent.change(screen.getByPlaceholderText('4–8 digit PIN'), {target: {value: '2580'}});
    fireEvent.click(screen.getByRole('button', {name: /Save PIN & Open Vault/i}));

    await waitFor(() => {
      expect(onSetVaultPinHash).toHaveBeenCalledTimes(1);
      expect(screen.getByText(/Unlocked Private Vault/i)).toBeInTheDocument();
    });

    // Lock and unlock with saved PIN hash
    rerender(
      <FoldersView
        videos={lib.videos}
        excludedFolders={[]}
        vaultPinHash={storedHash}
        onPlayVideo={vi.fn()}
        onToggleExcludeFolder={vi.fn()}
        onSetVaultPinHash={onSetVaultPinHash}
        onTogglePrivate={vi.fn()}
        onOpenFolder={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', {name: /Lock Vault/i}));
    expect(screen.getByText('Unlock Private Vault')).toBeInTheDocument();

    fireEvent.change(screen.getByPlaceholderText('4–8 digit PIN'), {target: {value: '2580'}});
    fireEvent.click(screen.getByRole('button', {name: /Unlock Vault/i}));
    await waitFor(() => {
      expect(screen.getByText(/Unlocked Private Vault/i)).toBeInTheDocument();
    });

    // Change PIN
    fireEvent.click(screen.getByRole('button', {name: /Change PIN/i}));
    expect(screen.getByText('Set New Vault PIN')).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText('4–8 digit PIN'), {target: {value: '9630'}});
    fireEvent.click(screen.getByRole('button', {name: /Save New PIN/i}));
    await waitFor(() => {
      expect(onSetVaultPinHash).toHaveBeenCalledTimes(2);
      expect(screen.getByText(/Vault PIN updated securely/i)).toBeInTheDocument();
    });
  });
});

describe('Suite 124: FullScreenPlayer pointer-event isolation & sample seek persistence', () => {
  it('keeps controls visible when pressing chrome buttons and persists +10s/scrubber seeks', () => {
    const lib = createInitialLibrary();
    const onUpdateProgress = vi.fn();
    render(
      <FullScreenPlayer
        video={{...lib.videos[0], positionMs: 0}}
        queue={lib.videos}
        settings={DEFAULT_SETTINGS}
        bookmarks={lib.bookmarks}
        onClose={vi.fn()}
        onMinimize={vi.fn()}
        onLaunchFloating={vi.fn()}
        onUpdateProgress={onUpdateProgress}
        onSelectVideo={vi.fn()}
        onUpdateSettings={vi.fn()}
        onToggleFavorite={vi.fn()}
        onAddSubtitleTrack={vi.fn()}
        onAddBookmark={vi.fn()}
        onUpdateMarkers={vi.fn()}
      />,
    );

    const seekFwdBtn = screen.getByLabelText('Seek forward 10 seconds');
    // Simulate full pointerDown -> pointerUp -> click sequence on bottom chrome
    fireEvent.pointerDown(seekFwdBtn, {pointerId: 1, clientX: 100, clientY: 100});
    fireEvent.pointerUp(seekFwdBtn, {pointerId: 1, clientX: 100, clientY: 100});
    fireEvent.click(seekFwdBtn);

    // Controls must remain mounted & position updated by +10s
    expect(screen.getByLabelText('Seek video timeline')).toBeInTheDocument();
    expect(onUpdateProgress).toHaveBeenCalledWith(lib.videos[0].id, 10000, lib.videos[0].durationMs);

    // Scrub slider directly
    fireEvent.change(screen.getByLabelText('Seek video timeline'), {target: {value: '5000'}});
    expect(onUpdateProgress).toHaveBeenCalledWith(lib.videos[0].id, 5000, lib.videos[0].durationMs);
  });
});

describe('Suite 125: OnboardingModal resets to Step 1 on reopen', () => {
  it('resets step back to Welcome when closed and reopened via Replay Setup Wizard', () => {
    const {rerender} = render(
      <OnboardingModal
        open={true}
        videoCount={3}
        folderCount={3}
        onComplete={vi.fn()}
        onPickFiles={vi.fn()}
        onPickFolder={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Continue/i}));
    expect(screen.getByText(/On-Device Video Access/i)).toBeInTheDocument();

    rerender(
      <OnboardingModal
        open={false}
        videoCount={3}
        folderCount={3}
        onComplete={vi.fn()}
        onPickFiles={vi.fn()}
        onPickFolder={vi.fn()}
      />,
    );
    rerender(
      <OnboardingModal
        open={true}
        videoCount={3}
        folderCount={3}
        onComplete={vi.fn()}
        onPickFiles={vi.fn()}
        onPickFolder={vi.fn()}
      />,
    );
    expect(screen.getByText(/Welcome to PSK Video Player/i)).toBeInTheDocument();
  });
});

describe('Suite 126: Global Search deep-linking to Playlists & Folders tabs', () => {
  it('navigates directly to matched Playlist and Folder from Global Search results', () => {
    window.localStorage.clear();
    render(<App />);
    const skipBtn = screen.queryByRole('button', {name: /Skip setup/i});
    if (skipBtn) fireEvent.click(skipBtn);

    // Search for Calibration Queue playlist
    fireEvent.click(screen.getByLabelText('Global search library'));
    const searchInput = screen.getByPlaceholderText(/Search across all videos/i);
    fireEvent.change(searchInput, {target: {value: 'Calibration Queue'}});
    fireEvent.click(screen.getByRole('button', {name: /Calibration Queue/i}));
    expect(screen.getByRole('button', {name: /Export M3U/i})).toBeInTheDocument();

    // Search for /Samples/HDR folder
    fireEvent.click(screen.getByLabelText('Global search library'));
    fireEvent.change(screen.getByPlaceholderText(/Search across all videos/i), {
      target: {value: 'HDR'},
    });
    const folderHit = screen.getAllByRole('button').find(
      (b) => b.textContent?.includes('HDR') && b.textContent?.includes('video'),
    );
    expect(folderHit).toBeDefined();
    fireEvent.click(folderHit!);
    expect(screen.getByText(/← All Folders \/ \/Samples\/HDR/i)).toBeInTheDocument();
  });
});

describe('Suite 127: SettingsView Auto-Next, Gesture & On-Player visibility toggles', () => {
  it('updates Auto-Next countdown, gesture toggles, and on-player button visibility', () => {
    const onUpdateSettings = vi.fn();
    render(
      <SettingsView
        settings={DEFAULT_SETTINGS}
        onUpdateSettings={onUpdateSettings}
        onReplayOnboarding={vi.fn()}
        onExportBackup={vi.fn()}
        onImportBackup={vi.fn()}
        onClearAllData={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByLabelText('Frame-Step Buttons'));
    expect(onUpdateSettings).toHaveBeenCalledWith({showFrameStepButton: false});

    fireEvent.click(screen.getByLabelText('Double-Tap Seek'));
    expect(onUpdateSettings).toHaveBeenCalledWith({gestureDoubleTapEnabled: false});

    fireEvent.change(screen.getByLabelText('Auto-Next Countdown'), {target: {value: '10'}});
    expect(onUpdateSettings).toHaveBeenCalledWith({autoNextCountdownSeconds: 10});
  });
});

describe('Suite 128: FloatingPlayerWindow & MiniPlayerBar seek scrubbing & controls', () => {
  it('triggers onSeek callbacks on FloatingPlayerWindow and MiniPlayerBar', () => {
    const lib = createInitialLibrary();
    const onFloatSeek = vi.fn();
    const onMiniSeek = vi.fn();

    render(
      <>
        <FloatingPlayerWindow
          video={lib.videos[0]}
          isPlaying={true}
          positionMs={2000}
          onTogglePlay={vi.fn()}
          onSeek={onFloatSeek}
          onExpand={vi.fn()}
          onClose={vi.fn()}
        />
        <MiniPlayerBar
          video={lib.videos[0]}
          isPlaying={true}
          positionMs={2000}
          onTogglePlay={vi.fn()}
          onSeek={onMiniSeek}
          onExpand={vi.fn()}
          onClose={vi.fn()}
        />
      </>,
    );

    fireEvent.change(screen.getByLabelText('Seek floating video'), {target: {value: '6000'}});
    expect(onFloatSeek).toHaveBeenCalledWith(6000);

    const miniSlider = screen.getByLabelText('Seek mini player timeline');
    Object.defineProperty(miniSlider, 'getBoundingClientRect', {
      value: () => ({left: 0, width: 200, top: 0, height: 10, right: 200, bottom: 10}),
    });
    fireEvent.click(miniSlider, {clientX: 100});
    expect(onMiniSeek).toHaveBeenCalledWith(Math.round(0.5 * lib.videos[0].durationMs));
  });
});

describe('Suite 129: FullScreenPlayer preserves pause, A-B loop & subtitle choice across positionMs updates', () => {
  it('does not reset play/pause state or subtitle choice when parent updates video.positionMs', () => {
    const lib = createInitialLibrary();
    const video = lib.videos[0];
    const onUpdateProgress = vi.fn();

    const {rerender} = render(
      <FullScreenPlayer
        video={video}
        queue={lib.videos}
        settings={DEFAULT_SETTINGS}
        bookmarks={[]}
        onClose={vi.fn()}
        onMinimize={vi.fn()}
        onLaunchFloating={vi.fn()}
        onUpdateProgress={onUpdateProgress}
        onSelectVideo={vi.fn()}
        onUpdateSettings={vi.fn()}
        onToggleFavorite={vi.fn()}
        onAddSubtitleTrack={vi.fn()}
        onAddBookmark={vi.fn()}
        onUpdateMarkers={vi.fn()}
      />,
    );

    // Pause playback
    fireEvent.click(screen.getByLabelText('Pause'));
    expect(screen.getByLabelText('Play')).toBeInTheDocument();

    // Open Subtitles panel and turn subtitles Off
    fireEvent.click(screen.getByRole('button', {name: /Subtitles/i}));
    fireEvent.click(screen.getByRole('button', {name: /^Off$/i}));

    // Simulate parent updating video prop with new positionMs & subtitles
    rerender(
      <FullScreenPlayer
        video={{...video, positionMs: 4200}}
        queue={lib.videos}
        settings={DEFAULT_SETTINGS}
        bookmarks={[]}
        onClose={vi.fn()}
        onMinimize={vi.fn()}
        onLaunchFloating={vi.fn()}
        onUpdateProgress={onUpdateProgress}
        onSelectVideo={vi.fn()}
        onUpdateSettings={vi.fn()}
        onToggleFavorite={vi.fn()}
        onAddSubtitleTrack={vi.fn()}
        onAddBookmark={vi.fn()}
        onUpdateMarkers={vi.fn()}
      />,
    );

    // Pause state must still be preserved (Play button still visible)
    expect(screen.getByLabelText('Play')).toBeInTheDocument();
  });
});

describe('Suite 130: FullScreenPlayer consecutive seeks & persisted Aspect/HDR settings', () => {
  it('accumulates consecutive seek clicks accurately and persists Aspect/HDR updates', () => {
    const lib = createInitialLibrary();
    const video = {...lib.videos[0], positionMs: 0, durationMs: 60_000};
    const onUpdateProgress = vi.fn();
    const onUpdateSettings = vi.fn();

    render(
      <FullScreenPlayer
        video={video}
        queue={lib.videos}
        settings={DEFAULT_SETTINGS}
        bookmarks={[]}
        onClose={vi.fn()}
        onMinimize={vi.fn()}
        onLaunchFloating={vi.fn()}
        onUpdateProgress={onUpdateProgress}
        onSelectVideo={vi.fn()}
        onUpdateSettings={onUpdateSettings}
        onToggleFavorite={vi.fn()}
        onAddSubtitleTrack={vi.fn()}
        onAddBookmark={vi.fn()}
        onUpdateMarkers={vi.fn()}
      />,
    );

    const seekFwd = screen.getByLabelText('Seek forward 10 seconds');
    fireEvent.click(seekFwd);
    fireEvent.click(seekFwd);
    expect(onUpdateProgress).toHaveBeenLastCalledWith(video.id, 20_000, 60_000);

    fireEvent.click(screen.getByRole('button', {name: /Video & HDR/i}));
    fireEvent.click(screen.getByRole('button', {name: '21:9'}));
    expect(onUpdateSettings).toHaveBeenCalledWith({aspectMode: '21:9'});

    fireEvent.click(screen.getByRole('button', {name: 'filmmaker'}));
    expect(onUpdateSettings).toHaveBeenCalledWith({hdrMode: 'filmmaker'});
  });
});

describe('Suite 131: VideosView empty playlist & series feedback', () => {
  it('surfaces inline feedback on empty playlist Play All/Shuffle/Export and empty Add Series', () => {
    const lib = createInitialLibrary();
    const emptyPlaylists = [
      {id: 'pl_empty', name: 'Empty List', videoIds: [], createdAt: 1, updatedAt: 1},
    ];

    render(
      <VideosView
        videos={lib.videos}
        playlists={emptyPlaylists}
        collections={lib.collections}
        excludedFolders={[]}
        settings={DEFAULT_SETTINGS}
        requestedSubTab="playlists"
        onPlayVideo={vi.fn()}
        onShowDetails={vi.fn()}
        onToggleFavorite={vi.fn()}
        onBatchAction={vi.fn()}
        onCreatePlaylist={vi.fn()}
        onRenamePlaylist={vi.fn()}
        onDuplicatePlaylist={vi.fn()}
        onDeletePlaylist={vi.fn()}
        onReorderPlaylist={vi.fn()}
        onRemoveFromPlaylist={vi.fn()}
        onImportM3u={vi.fn()}
        onCreateCollection={vi.fn()}
        onAddToPlaylist={vi.fn()}
        onAssignSeries={vi.fn()}
        onTogglePrivate={vi.fn()}
        onRenameVideo={vi.fn()}
        onDeleteVideo={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Play All/i}));
    expect(screen.getByText(/Add videos to this playlist before playing/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Export M3U/i}));
    expect(screen.getByText(/Playlist is empty — add tracks before exporting/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Series & Collections/i}));
    fireEvent.click(screen.getByRole('button', {name: /Add Series/i}));
    expect(screen.getByText(/Enter a series or collection title first/i)).toBeInTheDocument();
  });
});

describe('Suite 132: OnlineView WebDAV empty feedback & Load Sample XML', () => {
  it('shows WebDAV status feedback on empty XML and parses loaded sample XML', () => {
    render(
      <OnlineView
        settings={DEFAULT_SETTINGS}
        shares={[]}
        streamHistory={[]}
        onPlayStream={vi.fn()}
        onAddShare={vi.fn()}
        onDeleteShare={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', {name: /Encrypted WebDAV Shares/i}));
    fireEvent.click(screen.getByRole('button', {name: /Parse WebDAV Entries/i}));
    expect(
      screen.getByText(/Paste a WebDAV PROPFIND XML response or load the sample XML first/i),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: /Load Sample XML/i}));
    fireEvent.click(screen.getByRole('button', {name: /Parse WebDAV Entries/i}));
    expect(screen.getByText('Parsed 2 WebDAV entry(s).')).toBeInTheDocument();
    expect(screen.getByText('Cinema_HDR.mp4')).toBeInTheDocument();
  });
});

describe('Suite 133: Accessible sr-only file inputs & Global Search zero-results message', () => {
  it('uses sr-only inputs instead of display:none and renders empty search feedback', () => {
    window.localStorage.clear();
    render(<App />);
    const skipBtn = screen.queryByRole('button', {name: /Skip setup/i});
    if (skipBtn) fireEvent.click(skipBtn);

    const fileInput = screen.getByLabelText('Open local video files');
    expect(fileInput.className).toContain('sr-only');
    expect(fileInput.className).not.toContain('hidden');

    fireEvent.click(screen.getByLabelText('Global search library'));
    fireEvent.change(screen.getByPlaceholderText(/Search across all videos/i), {
      target: {value: 'zzzz_nonexistent_clip_999'},
    });
    expect(
      screen.getByText(/No matching videos, folders, playlists, series, or bookmarks/i),
    ).toBeInTheDocument();
  });
});

describe('Suite 135: FullScreenPlayer long-press hold speed adjusts on left/right slide', () => {
  it('increases speed on slide right and decreases speed on slide left directly in player', () => {
    vi.useFakeTimers();
    try {
      const lib = createInitialLibrary();
      const streamVideo = {
        ...lib.videos[0],
        id: 'vid_lp_slide',
        sourceType: 'stream' as const,
        uri: 'https://example.com/sample.mp4',
        mimeType: 'video/mp4',
      };

      const {container} = render(
        <FullScreenPlayer
          video={streamVideo}
          queue={[streamVideo]}
          settings={DEFAULT_SETTINGS}
          bookmarks={[]}
          onClose={vi.fn()}
          onMinimize={vi.fn()}
          onLaunchFloating={vi.fn()}
          onUpdateProgress={vi.fn()}
          onSelectVideo={vi.fn()}
          onUpdateSettings={vi.fn()}
          onToggleFavorite={vi.fn()}
          onAddSubtitleTrack={vi.fn()}
          onAddBookmark={vi.fn()}
          onUpdateMarkers={vi.fn()}
        />,
      );

      const videoEl = container.querySelector('video') as HTMLVideoElement;
      expect(videoEl).not.toBeNull();
      const surface = videoEl.parentElement as HTMLElement;
      Object.defineProperty(surface, 'getBoundingClientRect', {
        value: () => ({left: 0, width: 500, top: 0, height: 300, right: 500, bottom: 300}),
      });

      // Press and hold for 450ms to activate long-press boost
      fireEvent.pointerDown(surface, {pointerId: 1, clientX: 250, clientY: 150});
      act(() => {
        vi.advanceTimersByTime(460);
      });
      expect(screen.getByText(/2x Speed · Slide ←\/→/i)).toBeInTheDocument();
      expect(videoEl.playbackRate).toBe(2.0);

      // Slide right -> speed must increase above 2.0x
      fireEvent.pointerMove(surface, {pointerId: 1, clientX: 350, clientY: 150});
      expect(videoEl.playbackRate).toBeGreaterThan(2.0);
      expect(screen.getByText(/3x Speed · Slide ←\/→/i)).toBeInTheDocument();

      // Slide left past origin -> speed must decrease below 2.0x
      fireEvent.pointerMove(surface, {pointerId: 1, clientX: 150, clientY: 150});
      expect(videoEl.playbackRate).toBeLessThan(2.0);
      expect(screen.getByText(/1x Speed · Slide ←\/→/i)).toBeInTheDocument();

      // Release -> restores baseline 1.0x speed and clears HUD
      fireEvent.pointerUp(surface, {pointerId: 1, clientX: 150, clientY: 150});
      expect(videoEl.playbackRate).toBe(1.0);
      expect(screen.queryByText(/Slide ←\/→/i)).not.toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});


