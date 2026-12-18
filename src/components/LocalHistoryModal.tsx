import React, { useMemo, useState } from 'react';
import { BookmarkPlus, History, RotateCcw, Trash2, X } from 'lucide-react';
import { type HistorySnapshot } from '../types';
import {
  computeLineDiff,
  formatSnapshotTime,
  summarizeDiff,
} from '../utils/localHistory';

interface LocalHistoryModalProps {
  fileName: string;
  currentCode: string;
  snapshots: HistorySnapshot[];
  onSaveCheckpoint: () => void;
  onRestoreSnapshot: (snapshot: HistorySnapshot) => void;
  onClearHistory: () => void;
  onClose: () => void;
}

const REASON_LABELS: Record<HistorySnapshot['reason'], string> = {
  manual: 'Checkpoint',
  save: 'Saved',
  run: 'Before Run',
  auto: 'Auto-Save',
  restore: 'Pre-Restore',
};

export const LocalHistoryModal: React.FC<LocalHistoryModalProps> = ({
  fileName,
  currentCode,
  snapshots,
  onSaveCheckpoint,
  onRestoreSnapshot,
  onClearHistory,
  onClose,
}) => {
  const [selectedId, setSelectedId] = useState<string>(snapshots[0]?.id ?? '');

  const selectedSnapshot = useMemo(() => {
    if (snapshots.length === 0) return null;
    return snapshots.find((s) => s.id === selectedId) ?? snapshots[0];
  }, [snapshots, selectedId]);

  const diffLines = useMemo(() => {
    if (!selectedSnapshot) return [];
    // Show diff from selected snapshot -> current code so user sees what changed since that snapshot
    return computeLineDiff(selectedSnapshot.content, currentCode);
  }, [selectedSnapshot, currentCode]);

  const summary = useMemo(() => summarizeDiff(diffLines), [diffLines]);

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Local History and Diff"
      className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-3 sm:p-6"
    >
      <div className="w-full max-w-4xl h-[82vh] bg-[#171B21] border border-[#334050] rounded-2xl flex flex-col overflow-hidden shadow-2xl">
        {/* Header */}
        <div className="px-4 py-3 border-b border-[#27313D] bg-[#101418] flex items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <History className="w-5 h-5 text-[#66C8FF] shrink-0" />
            <div className="min-w-0">
              <h2 className="text-base font-bold text-[#F3F5F7] truncate">
                Local History — {fileName}
              </h2>
              <p className="text-xs text-[#8C98A7]">
                Offline revision timeline · {snapshots.length} saved{' '}
                {snapshots.length === 1 ? 'snapshot' : 'snapshots'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={onSaveCheckpoint}
              className="h-9 px-3 rounded-lg bg-[#252D38] hover:bg-[#334050] text-xs font-semibold text-[#F3F5F7] flex items-center gap-1.5 cursor-pointer whitespace-nowrap"
            >
              <BookmarkPlus className="w-4 h-4 text-[#66C8FF]" />
              <span>Save Checkpoint</span>
            </button>

            {snapshots.length > 0 && (
              <button
                type="button"
                onClick={onClearHistory}
                aria-label="Clear history for this file"
                title="Clear History"
                className="w-9 h-9 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#492526] hover:text-[#FF7B72] cursor-pointer"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            )}

            <button
              type="button"
              onClick={onClose}
              aria-label="Close local history"
              className="w-9 h-9 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#1E242C] hover:text-[#F3F5F7] cursor-pointer"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Body Split */}
        {snapshots.length === 0 ? (
          <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
            <History className="w-10 h-10 text-[#65758B] mb-3" />
            <h3 className="text-base font-bold text-[#F3F5F7] mb-1">No history snapshots yet</h3>
            <p className="text-xs text-[#B7C0CA] max-w-sm mb-4">
              Snapshots are created automatically when you run code, save files, or create manual checkpoints.
            </p>
            <button
              type="button"
              onClick={onSaveCheckpoint}
              className="px-4 py-2 rounded-lg bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] cursor-pointer"
            >
              Create First Checkpoint
            </button>
          </div>
        ) : (
          <div className="flex-1 min-h-0 flex flex-col md:flex-row">
            {/* Timeline list */}
            <div className="w-full md:w-64 max-h-48 md:max-h-none border-b md:border-b-0 md:border-r border-[#27313D] overflow-y-auto bg-[#13181E] p-2 space-y-1 shrink-0">
              {snapshots.map((snap) => {
                const active = selectedSnapshot?.id === snap.id;
                return (
                  <button
                    key={snap.id}
                    type="button"
                    onClick={() => setSelectedId(snap.id)}
                    className={`w-full p-2.5 rounded-xl text-left transition-colors cursor-pointer ${
                      active
                        ? 'bg-[#193554] border border-[#4D9DFF]/60'
                        : 'bg-[#171B21] border border-transparent hover:bg-[#1E242C]'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2 mb-0.5">
                      <span className="text-xs font-bold text-[#F3F5F7]">
                        {REASON_LABELS[snap.reason]}
                      </span>
                      <span className="text-[11px] text-[#8C98A7] tabular-nums">
                        {snap.lineCount} lines
                      </span>
                    </div>
                    <div className="text-[11px] text-[#B7C0CA] font-mono tabular-nums">
                      {formatSnapshotTime(snap.timestamp)}
                    </div>
                  </button>
                );
              })}
            </div>

            {/* Diff & Restore pane */}
            {selectedSnapshot && (
              <div className="flex-1 min-w-0 flex flex-col bg-[#101418]">
                <div className="px-4 py-2.5 border-b border-[#27313D] flex flex-wrap items-center justify-between gap-2 bg-[#171B21] shrink-0">
                  <div className="text-xs text-[#B7C0CA] flex items-center gap-2 tabular-nums">
                    <span>Comparing snapshot vs current code:</span>
                    <span className="text-[#98D982] font-mono">+{summary.added}</span>
                    <span className="text-[#FF7B72] font-mono">-{summary.removed}</span>
                  </div>

                  <button
                    type="button"
                    onClick={() => onRestoreSnapshot(selectedSnapshot)}
                    className="h-8 px-3 rounded-lg bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] flex items-center gap-1.5 cursor-pointer whitespace-nowrap"
                  >
                    <RotateCcw className="w-3.5 h-3.5" />
                    <span>Restore This Version</span>
                  </button>
                </div>

                <div className="flex-1 overflow-auto p-3 font-mono text-xs leading-5">
                  {diffLines.map((line, i) => {
                    const bgClass =
                      line.type === 'add'
                        ? 'bg-[#183D2B]/60 text-[#98D982]'
                        : line.type === 'remove'
                          ? 'bg-[#492526]/70 text-[#FF7B72]'
                          : 'text-[#B7C0CA]';
                    const prefix = line.type === 'add' ? '+' : line.type === 'remove' ? '-' : ' ';
                    const lineLabel = line.type === 'remove' ? line.oldLine : line.newLine;

                    return (
                      <div key={i} className={`flex px-2 py-0.5 rounded-sm ${bgClass}`}>
                        <span className="w-9 shrink-0 text-[#65758B] select-none tabular-nums">
                          {lineLabel ?? ''}
                        </span>
                        <span className="w-4 shrink-0 select-none font-bold">{prefix}</span>
                        <span className="whitespace-pre-wrap break-all flex-1">{line.text}</span>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
