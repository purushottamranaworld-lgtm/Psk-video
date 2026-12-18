import React, {useEffect, useState} from 'react';
import {
  CheckCircle2,
  ChevronRight,
  Film,
  FolderOpen,
  HardDrive,
  ShieldCheck,
  Sparkles,
  X,
} from 'lucide-react';

interface OnboardingModalProps {
  open: boolean;
  videoCount: number;
  folderCount: number;
  onComplete: () => void;
  onPickFiles: () => void;
  onPickFolder: () => void;
}

const STEPS = [
  'Welcome',
  'Media Access',
  'Pick Folders',
  'Library Scan',
  'Ready',
] as const;

export const OnboardingModal: React.FC<OnboardingModalProps> = ({
  open,
  videoCount,
  folderCount,
  onComplete,
  onPickFiles,
  onPickFolder,
}) => {
  const [step, setStep] = useState(0);
  const [scanProgress, setScanProgress] = useState(0);
  const [scanning, setScanning] = useState(false);

  // Reset wizard to Welcome step whenever reopened (e.g., via Replay Setup Wizard)
  useEffect(() => {
    if (open) {
      setStep(0);
      setScanProgress(0);
      setScanning(false);
    }
  }, [open]);

  useEffect(() => {
    if (!open || step !== 3 || !scanning) return;
    if (scanProgress >= 100) {
      setScanning(false);
      return;
    }
    const timer = window.setTimeout(() => {
      setScanProgress((p) => Math.min(100, p + 25));
    }, 180);
    return () => window.clearTimeout(timer);
  }, [open, step, scanning, scanProgress]);

  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="PSK Video Player setup wizard"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-md"
    >
      <div className="w-full max-w-xl overflow-hidden rounded-3xl border border-white/10 bg-[#0D131F] text-slate-100 shadow-2xl">
        {/* Progress bar & skip */}
        <div className="flex items-center justify-between border-b border-white/[0.08] px-6 py-4">
          <div className="flex items-center gap-2">
            {STEPS.map((label, idx) => (
              <button
                key={label}
                type="button"
                aria-label={`Go to step ${idx + 1}: ${label}`}
                onClick={() => {
                  setStep(idx);
                  if (idx === 3) {
                    setScanProgress(0);
                    setScanning(true);
                  }
                }}
                className={`h-2 rounded-full transition-all ${
                  idx <= step ? 'w-7 bg-cyan-400' : 'w-4 bg-white/15 hover:bg-white/30'
                }`}
                title={label}
              />
            ))}
            <span className="ml-2 text-xs font-medium text-slate-400 tabular-nums">
              {step + 1} / {STEPS.length} · {STEPS[step]}
            </span>
          </div>
          <button
            type="button"
            onClick={onComplete}
            aria-label="Skip setup"
            className="inline-flex min-h-[36px] items-center gap-1 rounded-xl px-2.5 text-xs font-medium text-slate-400 hover:bg-white/10 hover:text-white"
          >
            Skip <X className="h-3.5 w-3.5" />
          </button>
        </div>

        <div className="p-6 sm:p-8 space-y-6">
          {step === 0 && (
            <div className="space-y-4">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                <Sparkles className="h-6 w-6" />
              </div>
              <h2 className="text-2xl font-bold tracking-tight text-white">
                Welcome to PSK Video Player
              </h2>
              <p className="text-sm leading-relaxed text-slate-300">
                An all-in-one cinema player built for local files, folder libraries, HLS/WebDAV streams,
                pro subtitles (.srt, .vtt, .ass, .ttml), and 5-band audio DSP. 100% free with zero ads,
                zero subscriptions, and no mandatory accounts.
              </p>
              <div className="grid grid-cols-3 gap-4 border-t border-white/[0.08] pt-4 text-xs">
                <div>
                  <div className="font-semibold text-white">Gestures</div>
                  <div className="mt-1 text-slate-400">Brightness, volume, seek &amp; 2x hold</div>
                </div>
                <div>
                  <div className="font-semibold text-white">Subtitles</div>
                  <div className="mt-1 text-slate-400">Multi-script sync, font &amp; export</div>
                </div>
                <div>
                  <div className="font-semibold text-white">Private Vault</div>
                  <div className="mt-1 text-slate-400">SHA-256 PIN &amp; AES-GCM lock</div>
                </div>
              </div>
            </div>
          )}

          {step === 1 && (
            <div className="space-y-4">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                <ShieldCheck className="h-6 w-6" />
              </div>
              <h2 className="text-xl font-bold text-white">On-Device Video Access</h2>
              <p className="text-sm leading-relaxed text-slate-300">
                Your videos never leave your device. In the PWA/Web app, local videos are read via
                browser File System permissions; on Native Android, SAF &amp; MediaStore scan your chosen
                directories with zero cloud uploads.
              </p>
              <button
                type="button"
                onClick={() => {
                  onPickFiles();
                  setStep(2);
                }}
                className="inline-flex min-h-[44px] items-center gap-2 rounded-xl border border-cyan-500/40 bg-cyan-500/10 px-4 py-2.5 text-sm font-medium text-cyan-300 hover:bg-cyan-500/20"
              >
                <Film className="h-4 w-4" /> Select Video Files Now (Optional)
              </button>
            </div>
          )}

          {step === 2 && (
            <div className="space-y-4">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                <FolderOpen className="h-6 w-6" />
              </div>
              <h2 className="text-xl font-bold text-white">Select Video Folders</h2>
              <p className="text-sm leading-relaxed text-slate-300">
                Grant folder access to automatically group episodes, match sidecar subtitle files
                (.srt/.vtt/.ass/.ttml), and organize collections cleanly.
              </p>
              <button
                type="button"
                onClick={() => {
                  onPickFolder();
                  setStep(3);
                  setScanProgress(0);
                  setScanning(true);
                }}
                className="inline-flex min-h-[44px] items-center gap-2 rounded-xl border border-cyan-500/40 bg-cyan-500/10 px-4 py-2.5 text-sm font-medium text-cyan-300 hover:bg-cyan-500/20"
              >
                <FolderOpen className="h-4 w-4" /> Choose Folder to Scan
              </button>
            </div>
          )}

          {step === 3 && (
            <div className="space-y-4">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                <HardDrive className="h-6 w-6" />
              </div>
              <h2 className="text-xl font-bold text-white">Initial Library Scan</h2>
              <p className="text-sm text-slate-300">
                Indexing offline calibration reels, folder groupings, and saved cues.
              </p>
              <div className="space-y-2 rounded-2xl border border-white/[0.08] bg-white/[0.03] p-4">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-slate-300">
                    {scanProgress === 100 ? 'Scan Complete' : scanning ? 'Indexing metadata & cues...' : 'Ready to index'}
                  </span>
                  <span className="font-mono text-cyan-300 tabular-nums">{scanProgress}%</span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-white/10">
                  <div
                    className="h-full bg-cyan-400 transition-all duration-200"
                    style={{width: `${scanProgress}%`}}
                  />
                </div>
                <div className="flex items-center gap-3 pt-2 text-xs text-slate-400 tabular-nums">
                  <span>{videoCount} videos indexed</span>
                  <span aria-hidden="true">·</span>
                  <span>{folderCount} folders mapped</span>
                </div>
                {scanning && (
                  <button
                    type="button"
                    onClick={() => {
                      setScanning(false);
                      setScanProgress(100);
                    }}
                    className="mt-2 text-xs font-medium text-amber-300 hover:underline"
                  >
                    Finish Scan Early
                  </button>
                )}
              </div>
            </div>
          )}

          {step === 4 && (
            <div className="space-y-4">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400">
                <CheckCircle2 className="h-6 w-6" />
              </div>
              <h2 className="text-2xl font-bold text-white">You&apos;re Ready for Cinema Playback</h2>
              <p className="text-sm leading-relaxed text-slate-300">
                Everything is configured cleanly. Start with the included HDR Calibration Reels or open
                your own videos at any time. You can switch between AMOLED Black, Dark Cinema, and
                Light Daylight themes in Settings.
              </p>
            </div>
          )}

          {/* Footer actions */}
          <div className="flex items-center justify-between pt-2">
            <button
              type="button"
              disabled={step === 0}
              onClick={() => setStep((s) => Math.max(0, s - 1))}
              className="min-h-[42px] rounded-xl border border-white/15 px-4 text-xs font-medium text-slate-300 hover:bg-white/10 disabled:opacity-30"
            >
              Back
            </button>

            {step < STEPS.length - 1 ? (
              <button
                type="button"
                onClick={() => {
                  const next = step + 1;
                  setStep(next);
                  if (next === 3) {
                    setScanProgress(0);
                    setScanning(true);
                  }
                }}
                className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-cyan-400 px-5 text-sm font-semibold text-slate-950 hover:bg-cyan-300"
              >
                Continue <ChevronRight className="h-4 w-4" />
              </button>
            ) : (
              <button
                type="button"
                onClick={onComplete}
                className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-cyan-400 px-6 text-sm font-semibold text-slate-950 hover:bg-cyan-300"
              >
                Start Watching
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
