import React, {useEffect, useRef, useState} from 'react';
import {
  AlertTriangle,
  BookmarkPlus,
  Cast,
  Check,
  ChevronRight,
  Download,
  FileText,
  Scissors,
  Sliders,
  Timer,
  X,
} from 'lucide-react';
import {formatTimecode} from '../core/formatters';
import {formatBookmarksAsText} from '../core/libraryEngine';
import {
  decrementSubtitleDownloads,
  downloadOpenSubtitleTrack,
  getRemainingSubtitleDownloads,
  ONLINE_SUBTITLE_LANGUAGES,
  type OnlineSubtitleSearchItem,
  searchOpenSubtitles,
} from '../core/onlineSubtitles';
import {EQ_FREQUENCIES, EQ_PRESET_BANDS} from '../core/playerDsp';
import {exportVideoClip, validateTrimRange} from '../core/videoTrimmer';
import type {
  BookmarkItem,
  DecoderPreference,
  EqPreset,
  PlayerSettings,
  SubtitleTrack,
  VideoItem,
} from '../types/media';

export type ActivePlayerModal =
  | 'none'
  | 'onlineSubtitles'
  | 'audioTrack'
  | 'equalizer'
  | 'cut'
  | 'bookmark'
  | 'timer'
  | 'editPlayer'
  | 'tutorials'
  | 'fileInfo'
  | 'feedback'
  | 'cast'
  | 'decoder';

interface OnlineSubtitlesModalProps {
  video: VideoItem;
  settings: PlayerSettings;
  onUpdateSettings: (patch: Partial<PlayerSettings>) => void;
  onApplySubtitleTrack: (track: SubtitleTrack) => void;
  onClose: () => void;
  onStatus: (msg: string) => void;
}

export const OnlineSubtitlesModal: React.FC<OnlineSubtitlesModalProps> = ({
  video,
  settings,
  onUpdateSettings,
  onApplySubtitleTrack,
  onClose,
  onStatus,
}) => {
  const [query, setQuery] = useState(video.fileName.replace(/\.[^.]+$/, '') || video.title);
  const [languageCode, setLanguageCode] = useState('en');
  const [langPickerOpen, setLangPickerOpen] = useState(false);
  const [remainingDownloads, setRemainingDownloads] = useState(() => getRemainingSubtitleDownloads());
  const [searching, setSearching] = useState(false);
  const [downloadingId, setDownloadingId] = useState<number | null>(null);
  const [results, setResults] = useState<OnlineSubtitleSearchItem[]>([]);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [showKeyInput, setShowKeyInput] = useState(false);
  const [apiKeyDraft, setApiKeyDraft] = useState(settings.openSubtitlesApiKey);

  const selectedLangLabel =
    ONLINE_SUBTITLE_LANGUAGES.find((l) => l.code === languageCode)?.label ?? 'English';

  async function handleSearch() {
    setSearching(true);
    setStatusMessage(null);
    const activeKey = apiKeyDraft.trim() || settings.openSubtitlesApiKey;
    const outcome = await searchOpenSubtitles(query, languageCode, activeKey);
    setSearching(false);
    if (!outcome.ok) {
      setStatusMessage(outcome.message);
      if (outcome.reason === 'missing_key') {
        setShowKeyInput(true);
      }
      return;
    }
    setResults(outcome.results);
    if (outcome.results.length === 0) {
      setStatusMessage('No matching subtitles found for this query.');
    }
  }

  async function handleDownload(item: OnlineSubtitleSearchItem) {
    if (remainingDownloads <= 0) {
      setStatusMessage('Daily download allowance reached for today.');
      return;
    }
    setDownloadingId(item.fileId);
    try {
      const track = await downloadOpenSubtitleTrack(item, apiKeyDraft.trim() || settings.openSubtitlesApiKey);
      const nextCount = decrementSubtitleDownloads();
      setRemainingDownloads(nextCount);
      onApplySubtitleTrack(track);
      onStatus(`Applied subtitle: ${track.label}`);
      onClose();
    } catch (err) {
      setStatusMessage(err instanceof Error ? err.message : 'Subtitle download failed.');
    } finally {
      setDownloadingId(null);
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Online subtitles"
      onPointerDown={(e) => e.stopPropagation()}
      onClick={(e) => e.stopPropagation()}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4"
    >
      <div className="w-full max-w-[390px] rounded-xl bg-[#202022] p-5 text-white shadow-2xl ring-1 ring-white/10">
        {/* Header */}
        <div className="flex items-center justify-between">
          <h3 className="text-[17px] font-semibold tracking-tight text-white">Online subtitles</h3>
          <button
            type="button"
            aria-label="Close online subtitles"
            onClick={onClose}
            className="flex h-8 w-8 items-center justify-center rounded-full text-slate-300 hover:bg-white/10 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Metadata Info Matching Reference Screenshot 7 */}
        <div className="mt-4 space-y-3 text-sm">
          <div>
            <div className="text-slate-200">Search subtitle from:</div>
            <a
              href="https://www.opensubtitles.com"
              target="_blank"
              rel="noreferrer"
              className="inline-block pt-0.5 text-sm font-medium text-[#22C55E] underline underline-offset-2 hover:text-[#34D399]"
            >
              opensubtitles.com
            </a>
          </div>

          <div>
            <div className="flex items-center gap-1.5 text-slate-200">
              <span>Remaining downloads</span>
              <AlertTriangle className="h-4 w-4 fill-amber-400 text-amber-950" />
            </div>
            <div className="pt-0.5 text-sm font-medium text-[#22C55E] tabular-nums">
              {remainingDownloads}
            </div>
          </div>

          <div className="relative">
            <div className="text-slate-200">Language:</div>
            <button
              type="button"
              onClick={() => setLangPickerOpen((o) => !o)}
              className="mt-0.5 inline-flex items-center gap-1 text-sm font-medium text-[#22C55E] hover:text-[#34D399]"
            >
              <span>{selectedLangLabel}</span>
              <ChevronRight className="h-3.5 w-3.5" />
            </button>
            {langPickerOpen && (
              <div className="mt-2 max-h-40 overflow-y-auto rounded-lg bg-[#2A2A2E] p-1.5 ring-1 ring-white/15">
                <div className="grid grid-cols-2 gap-1">
                  {ONLINE_SUBTITLE_LANGUAGES.map((lang) => (
                    <button
                      key={lang.code}
                      type="button"
                      onClick={() => {
                        setLanguageCode(lang.code);
                        setLangPickerOpen(false);
                      }}
                      className={`flex items-center justify-between rounded-md px-2.5 py-1.5 text-left text-xs ${
                        languageCode === lang.code
                          ? 'bg-[#22C55E]/20 text-[#22C55E] font-medium'
                          : 'text-slate-200 hover:bg-white/10'
                      }`}
                    >
                      <span>{lang.label}</span>
                      {languageCode === lang.code && <Check className="h-3 w-3" />}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          {/* Search Query with Emerald Underline and Clear Button */}
          <div className="pt-2">
            <div className="flex items-center border-b-[1.5px] border-[#22C55E] pb-1.5">
              <input
                type="text"
                aria-label="Subtitle search query"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Enter movie or video title"
                className="min-w-0 flex-1 bg-transparent text-sm text-white placeholder:text-slate-500 focus:outline-none"
              />
              {query.length > 0 && (
                <button
                  type="button"
                  aria-label="Clear subtitle search"
                  onClick={() => setQuery('')}
                  className="ml-2 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-white/30 text-[#202022] hover:bg-white/50"
                >
                  <X className="h-3 w-3 stroke-[2.5]" />
                </button>
              )}
            </div>
          </div>

          {/* Optional free API key inline input when unconfigured */}
          {showKeyInput && (
            <div className="rounded-lg bg-white/[0.05] p-2.5 space-y-1.5 text-xs">
              <div className="text-slate-300">
                Free OpenSubtitles API Key (stored locally on your device):
              </div>
              <div className="flex gap-1.5">
                <input
                  type="password"
                  value={apiKeyDraft}
                  onChange={(e) => setApiKeyDraft(e.target.value)}
                  placeholder="Paste free OpenSubtitles API key"
                  className="min-w-0 flex-1 rounded bg-black/40 px-2.5 py-1.5 text-xs text-white ring-1 ring-white/15 focus:outline-none focus:ring-[#22C55E]"
                />
                <button
                  type="button"
                  onClick={() => {
                    onUpdateSettings({openSubtitlesApiKey: apiKeyDraft.trim()});
                    onStatus('Saved OpenSubtitles API key locally');
                  }}
                  className="rounded bg-[#22C55E] px-2.5 py-1 text-xs font-semibold text-black"
                >
                  Save
                </button>
              </div>
            </div>
          )}

          {statusMessage && (
            <p className="text-xs leading-relaxed text-amber-300">{statusMessage}</p>
          )}

          {results.length > 0 && (
            <div className="max-h-44 space-y-1.5 overflow-y-auto pt-1">
              {results.map((item) => (
                <div
                  key={item.fileId}
                  className="flex items-center justify-between gap-2 rounded-lg bg-white/[0.06] px-2.5 py-2 text-xs"
                >
                  <div className="min-w-0 flex-1">
                    <div className="truncate font-medium text-white">{item.releaseName}</div>
                    <div className="text-[11px] text-slate-400">
                      {item.language.toUpperCase()} · {item.format} · {item.downloadCount} downloads
                    </div>
                  </div>
                  <button
                    type="button"
                    disabled={downloadingId === item.fileId}
                    onClick={() => void handleDownload(item)}
                    className="inline-flex shrink-0 items-center gap-1 rounded-md bg-[#22C55E] px-2.5 py-1 text-xs font-semibold text-black hover:bg-[#34D399] disabled:opacity-50"
                  >
                    <Download className="h-3 w-3" />
                    {downloadingId === item.fileId ? '...' : 'Apply'}
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Bottom Cancel / Search Actions matching Reference Screenshot 7 */}
        <div className="mt-5 flex items-center justify-end gap-6 text-sm font-medium">
          <button
            type="button"
            onClick={onClose}
            className="text-white hover:text-slate-300"
          >
            Cancel
          </button>
          <button
            type="button"
            disabled={searching}
            onClick={() => void handleSearch()}
            className="font-semibold text-[#22C55E] hover:text-[#34D399] disabled:opacity-50"
          >
            {searching ? 'Searching...' : 'Search'}
          </button>
        </div>
      </div>
    </div>
  );
};

interface PlayerSubModalsHostProps {
  activeModal: ActivePlayerModal;
  video: VideoItem;
  settings: PlayerSettings;
  bookmarks: BookmarkItem[];
  positionMs: number;
  durationMs: number;
  volumePercent: number;
  muted: boolean;
  activeAudioTrackId: string;
  sleepMinutes: number | null;
  vrStereoSplit: boolean;
  vrMode: boolean;
  videoRef: React.RefObject<HTMLVideoElement | null>;
  canvasRef: React.RefObject<HTMLCanvasElement | null>;
  onClose: () => void;
  onUpdateSettings: (patch: Partial<PlayerSettings>) => void;
  onSetVolumePercent: (v: number) => void;
  onSetMuted: (m: boolean) => void;
  onSelectAudioTrack: (id: string) => void;
  onSetSleepMinutes: (m: number | null) => void;
  onSeekTo: (ms: number) => void;
  onAddBookmark: (videoId: string, positionMs: number, label: string) => void;
  onDeleteBookmark?: (id: string) => void;
  onUpdateMarkers: (videoId: string, introEndMs?: number, outroStartMs?: number) => void;
  onApplySubtitleTrack: (track: SubtitleTrack) => void;
  onToggleVrStereo: () => void;
  onStatus: (msg: string) => void;
}

export const PlayerSubModalsHost: React.FC<PlayerSubModalsHostProps> = ({
  activeModal,
  video,
  settings,
  bookmarks,
  positionMs,
  durationMs,
  volumePercent,
  muted,
  activeAudioTrackId,
  sleepMinutes,
  videoRef,
  canvasRef,
  onClose,
  onUpdateSettings,
  onSetVolumePercent,
  onSetMuted,
  onSelectAudioTrack,
  onSetSleepMinutes,
  onSeekTo,
  onAddBookmark,
  onDeleteBookmark,
  onUpdateMarkers,
  onApplySubtitleTrack,
  onStatus,
}) => {
  const [trimStartMs, setTrimStartMs] = useState(0);
  const [trimEndMs, setTrimEndMs] = useState(Math.min(durationMs || 10_000, Math.max(3000, Math.min(durationMs, 10_000))));
  const [trimProgress, setTrimProgress] = useState<number | null>(null);
  const [exportedClipUrl, setExportedClipUrl] = useState<string | null>(null);
  const trimAbortRef = useRef<AbortController | null>(null);

  const [bookmarkLabel, setBookmarkLabel] = useState('');
  const [feedbackNote, setFeedbackNote] = useState('');

  useEffect(() => {
    setTrimStartMs(Math.max(0, Math.min(positionMs, Math.max(0, durationMs - 2000))));
    setTrimEndMs(Math.min(durationMs || 10_000, Math.max(2000, positionMs + 5000)));
    setExportedClipUrl(null);
    setTrimProgress(null);
  }, [activeModal, video.id, durationMs, positionMs]);

  if (activeModal === 'none') return null;

  if (activeModal === 'onlineSubtitles') {
    return (
      <OnlineSubtitlesModal
        video={video}
        settings={settings}
        onUpdateSettings={onUpdateSettings}
        onApplySubtitleTrack={onApplySubtitleTrack}
        onClose={onClose}
        onStatus={onStatus}
      />
    );
  }

  const videoBookmarks = bookmarks.filter((b) => b.videoId === video.id);
  const trimValidation = validateTrimRange(trimStartMs, trimEndMs, durationMs);

  async function startClipExport() {
    if (!trimValidation.valid) {
      onStatus(trimValidation.reason || 'Invalid clip trim range');
      return;
    }
    trimAbortRef.current?.abort();
    const ac = new AbortController();
    trimAbortRef.current = ac;
    setTrimProgress(0);
    setExportedClipUrl(null);
    try {
      const blob = await exportVideoClip({
        sourceVideo: videoRef.current,
        sourceCanvas: canvasRef.current,
        startMs: trimValidation.startMs,
        endMs: trimValidation.endMs,
        onProgress: (f) => setTrimProgress(f),
        signal: ac.signal,
      });
      const url = URL.createObjectURL(blob);
      setExportedClipUrl(url);
      setTrimProgress(1);
      onStatus('Trimmed video clip ready to download');
    } catch (err) {
      setTrimProgress(null);
      onStatus(err instanceof Error ? err.message : 'Clip export failed');
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Player ${activeModal} modal`}
      onPointerDown={(e) => e.stopPropagation()}
      onClick={onClose}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="max-h-[84vh] w-full max-w-lg overflow-y-auto rounded-2xl bg-[#1D1D20] p-5 text-white shadow-2xl ring-1 ring-white/15"
      >
        <div className="mb-4 flex items-center justify-between">
          <h3 className="text-base font-semibold capitalize">
            {activeModal === 'audioTrack' && 'Audio Track & Boost'}
            {activeModal === 'equalizer' && '5-Band Equalizer & Presets'}
            {activeModal === 'cut' && 'Cut & Export Video Clip'}
            {activeModal === 'bookmark' && 'Bookmarks & Chapters'}
            {activeModal === 'timer' && 'Sleep Timer'}
            {activeModal === 'editPlayer' && 'Edit Player Controls'}
            {activeModal === 'tutorials' && 'Player Gesture Tutorials'}
            {activeModal === 'fileInfo' && 'File Info & Decoder Telemetry'}
            {activeModal === 'feedback' && 'Offline Diagnostic Feedback'}
            {activeModal === 'cast' && 'Cast to External Display'}
            {activeModal === 'decoder' && 'Decoder Pipeline & Stream Telemetry'}
          </h3>
          <button
            type="button"
            aria-label="Close modal"
            onClick={onClose}
            className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-white/10"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {activeModal === 'audioTrack' && (
          <div className="space-y-4 text-xs">
            <div className="flex flex-wrap gap-1.5">
              {video.audioTracks.map((t, idx) => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => {
                    onSelectAudioTrack(t.id);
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
                    onStatus(`Audio track: ${t.label}`);
                  }}
                  className={`rounded-lg px-3 py-1.5 ${
                    activeAudioTrackId === t.id
                      ? 'bg-[#22C55E] text-black font-semibold'
                      : 'bg-white/10 text-slate-200'
                  }`}
                >
                  {t.label} ({t.channels})
                </button>
              ))}
            </div>
            <div className="space-y-1">
              <div className="flex justify-between">
                <span>Volume Boost</span>
                <span className="font-mono tabular-nums">{muted ? 'Muted' : `${volumePercent}%`}</span>
              </div>
              <input
                type="range"
                min={0}
                max={200}
                value={volumePercent}
                onChange={(e) => {
                  onSetVolumePercent(Number(e.target.value));
                  onSetMuted(false);
                }}
                className="w-full accent-[#22C55E]"
              />
            </div>
            <div className="space-y-1">
              <div className="flex justify-between">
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
                className="w-full accent-[#22C55E]"
              />
            </div>
          </div>
        )}

        {activeModal === 'equalizer' && (
          <div className="space-y-4 text-xs">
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
                  className={`rounded-lg px-3 py-1.5 capitalize ${
                    settings.eqPreset === p
                      ? 'bg-[#22C55E] text-black font-semibold'
                      : 'bg-white/10 text-slate-200'
                  }`}
                >
                  {p}
                </button>
              ))}
            </div>
            <div className="grid grid-cols-5 gap-2 pt-2">
              {EQ_FREQUENCIES.map((freq, idx) => (
                <div key={freq} className="flex flex-col items-center gap-1.5">
                  <span className="font-mono text-[11px] text-[#22C55E] tabular-nums">
                    {settings.eqBands[idx] > 0 ? `+${settings.eqBands[idx]}` : settings.eqBands[idx]}dB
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
                    className="w-16 accent-[#22C55E]"
                  />
                  <span className="font-mono text-[10px] text-slate-400">
                    {freq >= 1000 ? `${freq / 1000}k` : freq}Hz
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}

        {activeModal === 'cut' && (
          <div className="space-y-4 text-xs">
            <p className="text-slate-300">
              Select a segment to cut and export directly offline using WebCodecs / MediaRecorder.
            </p>
            <div className="space-y-2">
              <div className="flex justify-between font-mono tabular-nums">
                <span>Start: {formatTimecode(trimStartMs)}</span>
                <span>End: {formatTimecode(trimEndMs)}</span>
              </div>
              <label className="block space-y-1">
                <span className="text-slate-400">Trim Start</span>
                <input
                  type="range"
                  min={0}
                  max={Math.max(1000, durationMs)}
                  value={trimStartMs}
                  onChange={(e) => setTrimStartMs(Number(e.target.value))}
                  className="w-full accent-[#22C55E]"
                />
              </label>
              <label className="block space-y-1">
                <span className="text-slate-400">Trim End</span>
                <input
                  type="range"
                  min={0}
                  max={Math.max(1000, durationMs)}
                  value={trimEndMs}
                  onChange={(e) => setTrimEndMs(Number(e.target.value))}
                  className="w-full accent-[#22C55E]"
                />
              </label>
            </div>
            {trimProgress != null && trimProgress < 1 && (
              <div className="space-y-1">
                <div className="flex justify-between text-[#22C55E]">
                  <span>Recording clip...</span>
                  <span className="tabular-nums">{Math.round(trimProgress * 100)}%</span>
                </div>
                <div className="h-1.5 w-full overflow-hidden rounded-full bg-white/10">
                  <div
                    className="h-full bg-[#22C55E] transition-all"
                    style={{width: `${Math.round(trimProgress * 100)}%`}}
                  />
                </div>
              </div>
            )}
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={!trimValidation.valid || (trimProgress != null && trimProgress < 1)}
                onClick={() => void startClipExport()}
                className="inline-flex items-center gap-1.5 rounded-lg bg-[#22C55E] px-3.5 py-2 font-semibold text-black disabled:opacity-50"
              >
                <Scissors className="h-3.5 w-3.5" />
                Export Clip ({(trimValidation.clipDurationMs / 1000).toFixed(1)}s)
              </button>
              {exportedClipUrl && (
                <a
                  href={exportedClipUrl}
                  download={`${video.title.replace(/\s+/g, '_')}_clip.webm`}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-white/15 px-3.5 py-2 font-medium text-white hover:bg-white/25"
                >
                  <Download className="h-3.5 w-3.5" /> Download .webm
                </a>
              )}
            </div>
          </div>
        )}

        {activeModal === 'bookmark' && (
          <div className="space-y-3 text-xs">
            <div className="flex gap-2">
              <input
                type="text"
                value={bookmarkLabel}
                onChange={(e) => setBookmarkLabel(e.target.value)}
                placeholder={`Bookmark at ${formatTimecode(positionMs)}`}
                className="flex-1 rounded-lg bg-black/40 px-3 py-2 text-white ring-1 ring-white/15 focus:outline-none focus:ring-[#22C55E]"
              />
              <button
                type="button"
                onClick={() => {
                  onAddBookmark(
                    video.id,
                    positionMs,
                    bookmarkLabel.trim() || `Bookmark @ ${formatTimecode(positionMs)}`,
                  );
                  setBookmarkLabel('');
                  onStatus('Bookmark added');
                }}
                className="inline-flex items-center gap-1 rounded-lg bg-[#22C55E] px-3 py-2 font-semibold text-black"
              >
                <BookmarkPlus className="h-3.5 w-3.5" /> Add
              </button>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => {
                  onUpdateMarkers(video.id, positionMs, video.outroStartMs);
                  onStatus('Intro end marker saved');
                }}
                className="rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
              >
                Mark Intro End
              </button>
              <button
                type="button"
                onClick={() => {
                  onUpdateMarkers(video.id, video.introEndMs, positionMs);
                  onStatus('Outro start marker saved');
                }}
                className="rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
              >
                Mark Outro Start
              </button>
            </div>
            {videoBookmarks.length > 0 && (
              <div className="space-y-1.5 pt-1">
                {videoBookmarks.map((bm) => (
                  <div
                    key={bm.id}
                    className="flex items-center justify-between rounded-lg bg-white/[0.06] px-3 py-2"
                  >
                    <button
                      type="button"
                      onClick={() => {
                        onSeekTo(bm.positionMs);
                        onClose();
                      }}
                      className="text-left text-[#22C55E] hover:underline"
                    >
                      {formatTimecode(bm.positionMs)} · {bm.label}
                    </button>
                    {onDeleteBookmark && (
                      <button
                        type="button"
                        aria-label={`Delete bookmark ${bm.label}`}
                        onClick={() => onDeleteBookmark(bm.id)}
                        className="text-slate-400 hover:text-rose-400"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                ))}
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
                  }}
                  className="rounded-lg bg-white/10 px-3 py-1.5 hover:bg-white/20"
                >
                  Export Bookmarks (.txt)
                </button>
              </div>
            )}
          </div>
        )}

        {activeModal === 'timer' && (
          <div className="space-y-3 text-xs">
            <p className="text-slate-300">Automatically pause playback after a countdown:</p>
            <div className="grid grid-cols-3 gap-2">
              {[null, 15, 30, 45, 60, 90].map((m) => (
                <button
                  key={String(m)}
                  type="button"
                  onClick={() => {
                    onSetSleepMinutes(m);
                    onStatus(m ? `Sleep timer: ${m} minutes` : 'Sleep timer off');
                    onClose();
                  }}
                  className={`inline-flex items-center justify-center gap-1.5 rounded-lg py-2.5 font-medium ${
                    sleepMinutes === m
                      ? 'bg-[#22C55E] text-black font-semibold'
                      : 'bg-white/10 text-slate-200 hover:bg-white/15'
                  }`}
                >
                  <Timer className="h-3.5 w-3.5" />
                  {m ? `${m} min` : 'Off'}
                </button>
              ))}
            </div>
          </div>
        )}

        {activeModal === 'editPlayer' && (
          <div className="space-y-3 text-xs">
            <div className="flex items-center justify-between">
              <span>Show Lock Button</span>
              <input
                type="checkbox"
                checked={settings.showLockButton}
                onChange={(e) => onUpdateSettings({showLockButton: e.target.checked})}
                className="accent-[#22C55E]"
              />
            </div>
            <div className="flex items-center justify-between">
              <span>Show Speed Button</span>
              <input
                type="checkbox"
                checked={settings.showSpeedButton}
                onChange={(e) => onUpdateSettings({showSpeedButton: e.target.checked})}
                className="accent-[#22C55E]"
              />
            </div>
            <div className="flex items-center justify-between">
              <span>Show PiP Button</span>
              <input
                type="checkbox"
                checked={settings.showPipButton}
                onChange={(e) => onUpdateSettings({showPipButton: e.target.checked})}
                className="accent-[#22C55E]"
              />
            </div>
            <div className="flex items-center justify-between">
              <span>Show Frame-Step (-1F / +1F)</span>
              <input
                type="checkbox"
                checked={settings.showFrameStepButton}
                onChange={(e) => onUpdateSettings({showFrameStepButton: e.target.checked})}
                className="accent-[#22C55E]"
              />
            </div>
            <div className="space-y-1 pt-2">
              <div className="flex justify-between">
                <span>Gesture Sensitivity</span>
                <span className="font-mono tabular-nums">{settings.gestureSensitivity.toFixed(1)}x</span>
              </div>
              <input
                type="range"
                min={0.4}
                max={2.0}
                step={0.1}
                value={settings.gestureSensitivity}
                onChange={(e) => onUpdateSettings({gestureSensitivity: Number(e.target.value)})}
                className="w-full accent-[#22C55E]"
              />
            </div>
          </div>
        )}

        {activeModal === 'tutorials' && (
          <div className="space-y-2.5 text-xs text-slate-200">
            <div className="rounded-lg bg-white/[0.06] p-3">
              <div className="font-semibold text-[#22C55E]">Left Edge Vertical Swipe</div>
              <div className="text-slate-300">Adjusts screen brightness smoothly.</div>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3">
              <div className="font-semibold text-[#22C55E]">Right Edge Vertical Swipe</div>
              <div className="text-slate-300">Controls audio volume up to 200% boost.</div>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3">
              <div className="font-semibold text-[#22C55E]">Horizontal Swipe / Double Tap</div>
              <div className="text-slate-300">Scrubs timeline or jumps ±{settings.seekStepSeconds}s.</div>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3">
              <div className="font-semibold text-[#22C55E]">Long Press &amp; Slide Left / Right</div>
              <div className="text-slate-300">Hold to boost speed, then slide right to speed up or left to slow down directly.</div>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3">
              <div className="font-semibold text-[#22C55E]">Two-Finger Tap / VR Drag</div>
              <div className="text-slate-300">Locks/unlocks player touch gestures, or pans around 360° VR spheres.</div>
            </div>
          </div>
        )}

        {(activeModal === 'fileInfo' || activeModal === 'decoder') && (
          <div className="space-y-3 text-xs">
            <div className="space-y-1.5">
              <div className="font-medium text-slate-300">Decoder Preference (HW / SW)</div>
              <div className="flex flex-wrap gap-1.5">
                {(['auto', 'hardware', 'software'] as DecoderPreference[]).map((dec) => (
                  <button
                    key={dec}
                    type="button"
                    onClick={() => {
                      onUpdateSettings({decoderPreference: dec});
                      onStatus(`Decoder set to ${dec.toUpperCase()}`);
                    }}
                    className={`rounded-lg px-3 py-1.5 uppercase ${
                      settings.decoderPreference === dec
                        ? 'bg-[#22C55E] text-black font-semibold'
                        : 'bg-white/10 text-slate-300'
                    }`}
                  >
                    {dec}
                  </button>
                ))}
              </div>
            </div>
            <div className="space-y-1.5 rounded-xl bg-white/[0.05] p-3">
              <div className="font-semibold text-[#22C55E]">Decoder Pipeline &amp; Stream Telemetry</div>
              <div>Title: <span className="font-mono">{video.title}</span></div>
              <div>File: <span className="font-mono">{video.fileName}</span></div>
              <div>Codec: <span className="font-mono">{video.videoCodec} ({video.bitDepth ?? 8}-bit)</span></div>
              <div>Resolution: <span className="font-mono">{video.width}x{video.height} @ {video.fps}fps</span></div>
              <div>Container: <span className="font-mono">{video.container || video.mimeType}</span></div>
              <div>Bitrate: <span className="font-mono">{video.bitrateKbps ? `${video.bitrateKbps} kbps` : 'Variable'}</span></div>
            </div>
          </div>
        )}

        {activeModal === 'feedback' && (
          <div className="space-y-3 text-xs">
            <p className="text-slate-300">
              Generate an offline, zero-tracking local diagnostic snapshot for playback troubleshooting.
            </p>
            <textarea
              rows={3}
              value={feedbackNote}
              onChange={(e) => setFeedbackNote(e.target.value)}
              placeholder="Optional note about codec, subtitle sync, or playback behaviour..."
              className="w-full rounded-lg bg-black/40 p-2.5 text-white ring-1 ring-white/15 focus:outline-none focus:ring-[#22C55E]"
            />
            <button
              type="button"
              onClick={() => {
                const payload = [
                  'PSK Video Player — Offline Diagnostic Report',
                  `Title: ${video.title}`,
                  `File: ${video.fileName}`,
                  `Codec: ${video.videoCodec} | ${video.width}x${video.height} @ ${video.fps}fps`,
                  `Decoder: ${settings.decoderPreference}`,
                  `Note: ${feedbackNote || 'None'}`,
                ].join('\n');
                const blob = new Blob([payload], {type: 'text/plain'});
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = `psk_diagnostic_report.txt`;
                document.body.appendChild(a);
                a.click();
                a.remove();
                URL.revokeObjectURL(url);
                onStatus('Offline diagnostic report exported');
                onClose();
              }}
              className="inline-flex items-center gap-1.5 rounded-lg bg-[#22C55E] px-3.5 py-2 font-semibold text-black"
            >
              <FileText className="h-3.5 w-3.5" /> Save Diagnostic Report (.txt)
            </button>
          </div>
        )}

        {activeModal === 'cast' && (
          <div className="space-y-3 text-xs">
            <p className="text-slate-300">
              Uses browser Remote Playback / Cast session routing when available on external displays.
            </p>
            <button
              type="button"
              onClick={() => {
                const el = videoRef.current as
                  | (HTMLVideoElement & {remote?: {prompt?: () => Promise<void>}})
                  | null;
                if (el?.remote?.prompt) {
                  void el.remote.prompt().catch(() => onStatus('No external Cast receiver detected'));
                } else {
                  onStatus('Remote Playback API requires Chromium Cast-enabled screen');
                }
              }}
              className="inline-flex items-center gap-1.5 rounded-lg bg-[#22C55E] px-3.5 py-2 font-semibold text-black"
            >
              <Cast className="h-4 w-4" /> Prompt Cast Target
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
