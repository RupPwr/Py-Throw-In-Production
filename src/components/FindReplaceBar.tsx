import React, { useEffect, useRef } from 'react';
import {
  ChevronDown,
  ChevronRight,
  ChevronUp,
  Replace,
  ReplaceAll,
  X,
} from 'lucide-react';

interface FindReplaceBarProps {
  query: string;
  replaceValue: string;
  showReplace: boolean;
  caseSensitive: boolean;
  wholeWord: boolean;
  regexp: boolean;
  matchCount: number;
  currentMatchIndex: number;
  onQueryChange: (val: string) => void;
  onReplaceChange: (val: string) => void;
  onToggleReplace: () => void;
  onToggleCaseSensitive: () => void;
  onToggleWholeWord: () => void;
  onToggleRegexp: () => void;
  onFindNext: () => void;
  onFindPrev: () => void;
  onReplaceNext: () => void;
  onReplaceAll: () => void;
  onClose: () => void;
}

export const FindReplaceBar: React.FC<FindReplaceBarProps> = ({
  query,
  replaceValue,
  showReplace,
  caseSensitive,
  wholeWord,
  regexp,
  matchCount,
  currentMatchIndex,
  onQueryChange,
  onReplaceChange,
  onToggleReplace,
  onToggleCaseSensitive,
  onToggleWholeWord,
  onToggleRegexp,
  onFindNext,
  onFindPrev,
  onReplaceNext,
  onReplaceAll,
  onClose,
}) => {
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    inputRef.current?.focus();
    inputRef.current?.select();
  }, []);

  const matchLabel = !query
    ? 'Type to find'
    : matchCount === 0
      ? 'No results'
      : `${currentMatchIndex} of ${matchCount}`;

  return (
    <div
      role="region"
      aria-label="Find and Replace"
      className="bg-[#171C23] border-b border-[#27313D] px-3 py-2 space-y-2 shrink-0"
    >
      <div className="flex flex-wrap items-center gap-1.5">
        <button
          type="button"
          onClick={onToggleReplace}
          aria-expanded={showReplace}
          aria-label={showReplace ? 'Hide replace controls' : 'Show replace controls'}
          title={showReplace ? 'Hide Replace' : 'Show Replace'}
          className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] transition-colors cursor-pointer shrink-0"
        >
          {showReplace ? <ChevronDown className="w-4 h-4" /> : <ChevronRight className="w-4 h-4" />}
        </button>

        <input
          ref={inputRef}
          type="text"
          value={query}
          onChange={(e) => onQueryChange(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              if (e.shiftKey) onFindPrev();
              else onFindNext();
            } else if (e.key === 'Escape') {
              e.preventDefault();
              onClose();
            }
          }}
          placeholder="Find in editor..."
          aria-label="Find query"
          className="flex-1 min-w-[140px] h-8 px-2.5 rounded-lg bg-[#101418] border border-[#334050] focus:border-[#4D9DFF] text-xs text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
        />

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={onToggleCaseSensitive}
            aria-pressed={caseSensitive}
            aria-label="Match case"
            title="Match Case"
            className={`h-8 px-2 rounded-lg text-xs font-mono font-semibold border transition-colors cursor-pointer ${
              caseSensitive
                ? 'bg-[#193554] border-[#4D9DFF] text-[#66C8FF]'
                : 'bg-[#101418] border-[#334050] text-[#B7C0CA] hover:text-[#F3F5F7]'
            }`}
          >
            Aa
          </button>
          <button
            type="button"
            onClick={onToggleWholeWord}
            aria-pressed={wholeWord}
            aria-label="Match whole word"
            title="Whole Word"
            className={`h-8 px-2 rounded-lg text-xs font-mono font-semibold border transition-colors cursor-pointer ${
              wholeWord
                ? 'bg-[#193554] border-[#4D9DFF] text-[#66C8FF]'
                : 'bg-[#101418] border-[#334050] text-[#B7C0CA] hover:text-[#F3F5F7]'
            }`}
          >
            W
          </button>
          <button
            type="button"
            onClick={onToggleRegexp}
            aria-pressed={regexp}
            aria-label="Use regular expression"
            title="Regular Expression"
            className={`h-8 px-2 rounded-lg text-xs font-mono font-semibold border transition-colors cursor-pointer ${
              regexp
                ? 'bg-[#193554] border-[#4D9DFF] text-[#66C8FF]'
                : 'bg-[#101418] border-[#334050] text-[#B7C0CA] hover:text-[#F3F5F7]'
            }`}
          >
            .*
          </button>
        </div>

        <span
          data-testid="find-match-count"
          className="text-xs text-[#8C98A7] tabular-nums px-1.5 whitespace-nowrap"
        >
          {matchLabel}
        </span>

        <div className="flex items-center gap-0.5 shrink-0">
          <button
            type="button"
            onClick={onFindPrev}
            disabled={matchCount === 0}
            aria-label="Previous match"
            title="Previous Match (Shift+Enter)"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] disabled:opacity-40 cursor-pointer"
          >
            <ChevronUp className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onFindNext}
            disabled={matchCount === 0}
            aria-label="Next match"
            title="Next Match (Enter)"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] disabled:opacity-40 cursor-pointer"
          >
            <ChevronDown className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close find bar"
            title="Close (Esc)"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      {showReplace && (
        <div className="flex flex-wrap items-center gap-1.5 pl-9">
          <input
            type="text"
            value={replaceValue}
            onChange={(e) => onReplaceChange(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Escape') {
                e.preventDefault();
                onClose();
              }
            }}
            placeholder="Replace with..."
            aria-label="Replace text"
            className="flex-1 min-w-[140px] h-8 px-2.5 rounded-lg bg-[#101418] border border-[#334050] focus:border-[#4D9DFF] text-xs text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
          />
          <button
            type="button"
            onClick={onReplaceNext}
            disabled={matchCount === 0}
            className="h-8 px-3 rounded-lg bg-[#252D38] hover:bg-[#334050] disabled:opacity-40 text-xs font-medium text-[#F3F5F7] flex items-center gap-1.5 cursor-pointer whitespace-nowrap"
          >
            <Replace className="w-3.5 h-3.5" />
            <span>Replace</span>
          </button>
          <button
            type="button"
            onClick={onReplaceAll}
            disabled={matchCount === 0}
            className="h-8 px-3 rounded-lg bg-[#4D9DFF] hover:bg-[#2E7FE3] disabled:opacity-40 text-xs font-semibold text-[#F3F5F7] flex items-center gap-1.5 cursor-pointer whitespace-nowrap"
          >
            <ReplaceAll className="w-3.5 h-3.5" />
            <span>Replace All</span>
          </button>
        </div>
      )}
    </div>
  );
};
