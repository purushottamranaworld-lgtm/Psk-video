import React, {useState} from 'react';
import {
  Bookmark,
  BookOpen,
  Cast,
  ChevronLeft,
  Clock,
  FlipHorizontal,
  Globe,
  HelpCircle,
  Info,
  ListOrdered,
  MessageSquareText,
  MoonStar,
  Music,
  PencilLine,
  Repeat,
  Repeat1,
  Share2,
  Shuffle,
  SlidersHorizontal,
  Star,
  Sun,
  Video,
} from 'lucide-react';
import {formatTimecode} from '../core/formatters';
import type {
  DecoderPreference,
  PlayerSettings,
  RepeatMode,
  SubtitleTrack,
  VideoItem,
} from '../types/media';
import type {ActivePlayerModal} from './PlayerModals';

interface PlayerRightDrawerProps {
  open: boolean;
  view: 'main' | 'subtitle';
  video: VideoItem;
  settings: PlayerSettings;
  brightness: number;
  mirrored: boolean;
  nightMode: boolean;
  vrMode: boolean;
  vrStereoSplit: boolean;
  loopA: number | null;
  loopB: number | null;
  positionMs: number;
  sleepMinutes: number | null;
  activeSubtitleId: string | null;
  subtitleSyncMs: number;
  translatedStatus: string | null;
  onChangeView: (view: 'main' | 'subtitle') => void;
  onClose: () => void;
  onOpenModal: (modal: ActivePlayerModal) => void;
  onShare: () => void;
  onToggleFavorite: () => void;
  onToggleVr: () => void;
  onToggleVrStereo: () => void;
  onAbRepeatAction: () => void;
  onClearAbRepeat: () => void;
  onToggleNightMode: () => void;
  onToggleMirror: () => void;
  onSetRepeatMode: (mode: RepeatMode) => void;
  onSetBrightness: (b: number) => void;
  onSetDecoderPreference: (pref: DecoderPreference) => void;
  onSelectSubtitle: (id: string | null) => void;
  onSelectSubtitleFile: () => void;
  onTranslateSubtitle: () => void;
  onAdjustSubSync: (deltaMs: number | 0) => void;
  onSetSubFontSize: (px: number) => void;
}

const CircleActionTile: React.FC<{
  label: string;
  active?: boolean;
  badge?: string;
  onClick: () => void;
  children: React.ReactNode;
}> = ({label, active = false, badge, onClick, children}) => (
  <button
    type="button"
    onClick={onClick}
    className="group flex flex-col items-center gap-1.5 text-center focus:outline-none"
  >
    <span
      className={`relative flex h-12 w-12 items-center justify-center rounded-full border transition-colors ${
        active
          ? 'border-[#22C55E] bg-[#22C55E]/20 text-[#22C55E]'
          : 'border-white/75 text-white group-hover:border-[#22C55E] group-hover:text-[#22C55E]'
      }`}
    >
      {children}
      {badge && (
        <span className="absolute -bottom-1 rounded bg-[#22C55E] px-1 text-[9px] font-bold text-black">
          {badge}
        </span>
      )}
    </span>
    <span className={`text-[11px] leading-tight ${active ? 'text-[#22C55E] font-medium' : 'text-white/90'}`}>
      {label}
    </span>
  </button>
);

export const PlayerRightDrawer: React.FC<PlayerRightDrawerProps> = ({
  open,
  view,
  video,
  settings,
  brightness,
  mirrored,
  nightMode,
  vrMode,
  vrStereoSplit,
  loopA,
  loopB,
  sleepMinutes,
  activeSubtitleId,
  subtitleSyncMs,
  translatedStatus,
  onChangeView,
  onClose,
  onOpenModal,
  onShare,
  onToggleFavorite,
  onToggleVr,
  onToggleVrStereo,
  onAbRepeatAction,
  onClearAbRepeat,
  onToggleNightMode,
  onToggleMirror,
  onSetRepeatMode,
  onSetBrightness,
  onSetDecoderPreference,
  onSelectSubtitle,
  onSelectSubtitleFile,
  onTranslateSubtitle,
  onAdjustSubSync,
  onSetSubFontSize,
}) => {
  const [showAiTip, setShowAiTip] = useState(false);

  if (!open) return null;

  const isHwDecoder = settings.decoderPreference !== 'software';
  const abActive = loopA != null;

  return (
    <div
      role="dialog"
      aria-label="Player controls drawer"
      onPointerDown={(e) => e.stopPropagation()}
      onPointerMove={(e) => e.stopPropagation()}
      onPointerUp={(e) => e.stopPropagation()}
      onClick={(e) => e.stopPropagation()}
      className="absolute inset-y-0 right-0 z-40 w-[86vw] sm:w-[400px] md:w-[48%] lg:w-[44%] max-w-[460px] overflow-y-auto bg-[#161618]/88 text-white backdrop-blur-2xl shadow-2xl"
    >
      {view === 'subtitle' ? (
        <div className="flex min-h-full flex-col">
          {/* < Subtitle Header (Screenshot 4) */}
          <button
            type="button"
            onClick={() => onChangeView('main')}
            className="flex w-full items-center gap-2 border-b border-white/10 px-5 py-4 text-left text-base font-medium text-white hover:bg-white/5"
          >
            <ChevronLeft className="h-5 w-5 text-white" />
            <span>Subtitle</span>
          </button>

          {/* None row */}
          <button
            type="button"
            onClick={() => onSelectSubtitle(null)}
            className={`flex w-full items-center justify-between border-b border-white/10 px-5 py-4 text-left text-sm transition ${
              activeSubtitleId === null ? 'text-[#22C55E] font-medium' : 'text-slate-300 hover:bg-white/5'
            }`}
          >
            <span>None</span>
            {activeSubtitleId === null && <span className="text-xs text-[#22C55E]">Active</span>}
          </button>

          {/* Embedded & Imported Subtitle Tracks */}
          {video.subtitles.length > 0 && (
            <div aria-label="Active Subtitle Track" className="border-b border-white/10 px-5 py-3 space-y-2">
              <div className="text-xs text-slate-400">Active Subtitle Track</div>
              <div className="flex flex-wrap gap-1.5">
                <button
                  type="button"
                  onClick={() => onSelectSubtitle(null)}
                  className={`rounded-lg px-2.5 py-1.5 text-xs transition ${
                    activeSubtitleId === null
                      ? 'bg-[#22C55E] text-black font-semibold'
                      : 'bg-white/10 text-slate-200 hover:bg-white/15'
                  }`}
                >
                  Off
                </button>
                {video.subtitles.map((track: SubtitleTrack) => (
                  <button
                    key={track.id}
                    type="button"
                    onClick={() => onSelectSubtitle(track.id)}
                    className={`rounded-lg px-2.5 py-1.5 text-xs transition ${
                      activeSubtitleId === track.id
                        ? 'bg-[#22C55E] text-black font-semibold'
                        : 'bg-white/10 text-slate-200 hover:bg-white/15'
                    }`}
                  >
                    {track.label}
                  </button>
                ))}
              </div>
              {activeSubtitleId && (
                <div className="pt-1.5 space-y-2 text-[11px] text-slate-300">
                  <div className="flex items-center justify-between">
                    <span>Sync offset: {(subtitleSyncMs / 1000).toFixed(1)}s</span>
                    <div className="flex gap-1">
                      <button
                        type="button"
                        onClick={() => onAdjustSubSync(-200)}
                        className="rounded bg-white/10 px-2 py-0.5 hover:bg-white/20"
                      >
                        -0.2s
                      </button>
                      <button
                        type="button"
                        onClick={() => onAdjustSubSync(0)}
                        className="rounded bg-white/10 px-2 py-0.5 hover:bg-white/20"
                      >
                        Reset
                      </button>
                      <button
                        type="button"
                        onClick={() => onAdjustSubSync(200)}
                        className="rounded bg-white/10 px-2 py-0.5 hover:bg-white/20"
                      >
                        +0.2s
                      </button>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <span>Size {settings.subtitleStyle.fontSizePx}px</span>
                    <input
                      type="range"
                      min={14}
                      max={36}
                      value={settings.subtitleStyle.fontSizePx}
                      onChange={(e) => onSetSubFontSize(Number(e.target.value))}
                      className="flex-1 accent-[#22C55E]"
                    />
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Select files */}
          <button
            type="button"
            onClick={onSelectSubtitleFile}
            className="w-full border-b border-white/10 px-5 py-4 text-left text-sm font-medium text-white hover:bg-white/5"
          >
            Select files
          </button>

          {/* AI subtitle translation with (?) */}
          <div className="border-b border-white/10 px-5 py-4">
            <div className="flex items-center justify-between">
              <button
                type="button"
                onClick={onTranslateSubtitle}
                className="flex-1 text-left text-sm text-white/80 hover:text-white"
              >
                AI subtitle translation
              </button>
              <button
                type="button"
                aria-label="Subtitle translation info"
                onClick={() => setShowAiTip((t) => !t)}
                className="ml-2 text-slate-400 hover:text-white"
              >
                <HelpCircle className="h-4 w-4" />
              </button>
            </div>
            {showAiTip && (
              <p className="mt-2 text-[11px] leading-relaxed text-slate-300">
                100% free translation powered by your local or open LibreTranslate endpoint (configurable in Settings). Select or load a subtitle track first.
              </p>
            )}
            {translatedStatus && (
              <p className="mt-1.5 text-[11px] text-[#22C55E]">{translatedStatus}</p>
            )}
          </div>

          {/* Online subtitles (opens Screenshot 7 centered modal) */}
          <button
            type="button"
            onClick={() => onOpenModal('onlineSubtitles')}
            className="w-full px-5 py-4 text-left text-sm font-medium text-white hover:bg-white/5"
          >
            Online subtitles
          </button>
        </div>
      ) : (
        <div className="space-y-5 px-5 py-6">
          {/* Top 3-column Tools Grid (Screenshots 1 & 2) */}
          <div className="grid grid-cols-3 gap-x-3 gap-y-5">
            <CircleActionTile label="Audio track" onClick={() => onOpenModal('audioTrack')}>
              <Music className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile
              label="Equalizer"
              active={settings.eqPreset !== 'flat'}
              onClick={() => onOpenModal('equalizer')}
            >
              <SlidersHorizontal className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile label="Cast" onClick={() => onOpenModal('cast')}>
              <Cast className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile label="Share" onClick={onShare}>
              <Share2 className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile label="Cut" onClick={() => onOpenModal('cut')}>
              <Video className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile
              label="Favorite"
              active={video.isFavorite}
              onClick={onToggleFavorite}
            >
              <Star className={`h-5 w-5 ${video.isFavorite ? 'fill-[#22C55E]' : ''}`} />
            </CircleActionTile>

            <CircleActionTile label="Bookmark" onClick={() => onOpenModal('bookmark')}>
              <Bookmark className="h-5 w-5" />
            </CircleActionTile>

            <CircleActionTile
              label={vrMode ? (vrStereoSplit ? 'VR Stereo' : 'VR 360°') : 'VR'}
              active={vrMode}
              onClick={onToggleVr}
            >
              <span className="text-[11px] font-bold tracking-tight">360°</span>
            </CircleActionTile>
          </div>

          {vrMode && (
            <div className="flex items-center justify-between rounded-xl bg-white/[0.06] px-3 py-2 text-xs">
              <span className="text-slate-200">360° VR Sphere Mode Active (Drag to look)</span>
              <button
                type="button"
                onClick={onToggleVrStereo}
                className={`rounded-md px-2.5 py-1 font-medium ${
                  vrStereoSplit ? 'bg-[#22C55E] text-black' : 'bg-white/10 text-white'
                }`}
              >
                {vrStereoSplit ? 'Cardboard Stereo' : 'Mono 360°'}
              </button>
            </div>
          )}

          <div className="h-px bg-white/12" />

          {/* Play settings */}
          <div className="space-y-4">
            <h4 className="text-sm font-normal text-slate-300">Play settings</h4>
            <div className="grid grid-cols-3 gap-x-3 gap-y-5">
              <CircleActionTile
                label="AB Repeat"
                active={abActive}
                badge={
                  loopA != null
                    ? loopB != null
                      ? 'A-B'
                      : 'A'
                    : undefined
                }
                onClick={onAbRepeatAction}
              >
                <Repeat className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile
                label="Night mode"
                active={nightMode}
                onClick={onToggleNightMode}
              >
                <MoonStar className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile
                label="Mirror mode"
                active={mirrored}
                onClick={onToggleMirror}
              >
                <FlipHorizontal className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile
                label={sleepMinutes ? `Timer ${sleepMinutes}m` : 'Timer'}
                active={sleepMinutes != null}
                onClick={() => onOpenModal('timer')}
              >
                <Clock className="h-5 w-5" />
              </CircleActionTile>
            </div>

            {loopA != null && (
              <div className="flex items-center justify-between rounded-xl bg-white/[0.06] px-3 py-2 text-xs">
                <span className="font-mono text-[#22C55E] tabular-nums">
                  A: {formatTimecode(loopA)} · B: {loopB != null ? formatTimecode(loopB) : 'Tap AB Repeat to set B'}
                </span>
                <button
                  type="button"
                  onClick={onClearAbRepeat}
                  className="text-slate-300 hover:text-white"
                >
                  Clear
                </button>
              </div>
            )}
          </div>

          {/* Loop 4-mode green pill capsule (Screenshots 1 & 3) */}
          <div className="space-y-2.5">
            <h4 className="text-sm font-normal text-slate-300">Loop</h4>
            <div className="grid grid-cols-4 rounded-full bg-white/[0.08] p-1">
              {[
                {mode: 'shuffle' as RepeatMode, label: 'Shuffle loop', icon: <Shuffle className="h-4 w-4" />},
                {mode: 'one' as RepeatMode, label: 'Repeat one', icon: <Repeat1 className="h-4 w-4" />},
                {mode: 'all' as RepeatMode, label: 'Play in order', icon: <ListOrdered className="h-4 w-4" />},
                {
                  mode: 'off' as RepeatMode,
                  label: 'No loop',
                  icon: (
                    <span className="relative flex items-center justify-center">
                      <Repeat className="h-4 w-4 opacity-80" />
                      <span className="absolute h-[1.5px] w-5 rotate-45 bg-current" />
                    </span>
                  ),
                },
              ].map((item) => {
                const isActive = settings.repeatMode === item.mode;
                return (
                  <button
                    key={item.mode}
                    type="button"
                    aria-label={item.label}
                    aria-pressed={isActive}
                    onClick={() => onSetRepeatMode(item.mode)}
                    className={`flex h-10 items-center justify-center rounded-full transition-colors ${
                      isActive ? 'bg-[#22C55E] text-white' : 'text-white/85 hover:bg-white/10'
                    }`}
                  >
                    {item.icon}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Brightness slider with small & large sun icons (Screenshot 3) */}
          <div className="space-y-2.5">
            <h4 className="text-sm font-normal text-slate-300">Brightness</h4>
            <div className="flex items-center gap-3">
              <Sun className="h-3.5 w-3.5 shrink-0 text-white/80" />
              <input
                type="range"
                aria-label="Player brightness slider"
                min={0.25}
                max={1.5}
                step={0.05}
                value={brightness}
                onChange={(e) => onSetBrightness(Number(e.target.value))}
                className="flex-1 accent-[#22C55E]"
              />
              <Sun className="h-5 w-5 shrink-0 text-white" />
            </div>
          </div>

          {/* Decoder HW / SW inline text selector (Screenshot 3) */}
          <div className="space-y-2.5">
            <h4 className="text-sm font-normal text-slate-300">Decoder</h4>
            <div className="flex items-center gap-6 text-sm font-medium">
              <button
                type="button"
                onClick={() => onSetDecoderPreference('hardware')}
                className={isHwDecoder ? 'text-[#22C55E]' : 'text-white/85 hover:text-white'}
              >
                HW Decoder
              </button>
              <button
                type="button"
                onClick={() => onSetDecoderPreference('software')}
                className={!isHwDecoder ? 'text-[#22C55E]' : 'text-white/85 hover:text-white'}
              >
                SW Decoder
              </button>
            </div>
          </div>

          <div className="h-px bg-white/12" />

          {/* More 3-column Grid (Screenshot 3) */}
          <div className="space-y-4 pb-2">
            <h4 className="text-sm font-normal text-slate-300">More</h4>
            <div className="grid grid-cols-3 gap-x-3 gap-y-5">
              <CircleActionTile label="Edit player" onClick={() => onOpenModal('editPlayer')}>
                <PencilLine className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile label="Tutorials" onClick={() => onOpenModal('tutorials')}>
                <BookOpen className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile label="File info" onClick={() => onOpenModal('fileInfo')}>
                <Info className="h-5 w-5" />
              </CircleActionTile>

              <CircleActionTile label="Feedback" onClick={() => onOpenModal('feedback')}>
                <MessageSquareText className="h-5 w-5" />
              </CircleActionTile>
            </div>

            <div className="flex items-center justify-between pt-1 text-xs text-slate-400">
              <button
                type="button"
                onClick={() => onChangeView('subtitle')}
                className="inline-flex items-center gap-1 text-[#22C55E] hover:underline"
              >
                <Globe className="h-3.5 w-3.5" /> Open Subtitle Menu
              </button>
              <button type="button" onClick={onClose} className="hover:text-white">
                Close Drawer
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
