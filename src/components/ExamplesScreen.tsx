import React, { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, Search, X } from 'lucide-react';
import { type Example } from '../types';
import { EXAMPLES_DATA, searchExamples } from '../data/examplesData';

type SortMode = 'relevance' | 'name' | 'level';

const LEVEL_ORDER: Record<Example['level'], number> = {
  Beginner: 0,
  Intermediate: 1,
  Advanced: 2,
};

const LEVEL_COLOR: Record<Example['level'], string> = {
  Beginner: 'text-[#98D982]',
  Intermediate: 'text-[#FFA657]',
  Advanced: 'text-[#FF7B72]',
};

interface ExamplesScreenProps {
  onBack: () => void;
  onLoadExample: (example: Example) => void;
}

export const ExamplesScreen: React.FC<ExamplesScreenProps> = ({
  onBack,
  onLoadExample,
}) => {
  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [sortMode, setSortMode] = useState<SortMode>('relevance');

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput);
      if (searchInput.trim()) {
        setSortMode('relevance');
      }
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const visibleExamples = useMemo(() => {
    const filtered = debouncedQuery.trim()
      ? searchExamples(debouncedQuery)
      : [...EXAMPLES_DATA];

    if (sortMode === 'name') {
      return [...filtered].sort((a, b) =>
        a.title.toLowerCase().localeCompare(b.title.toLowerCase())
      );
    }
    if (sortMode === 'level') {
      return [...filtered].sort((a, b) => {
        const diff = LEVEL_ORDER[a.level] - LEVEL_ORDER[b.level];
        if (diff !== 0) return diff;
        return a.title.toLowerCase().localeCompare(b.title.toLowerCase());
      });
    }
    return filtered;
  }, [debouncedQuery, sortMode]);

  return (
    <div className="flex flex-col h-full bg-[#101418] text-[#F3F5F7]">
      {/* Top Bar */}
      <header className="h-14 px-2 flex items-center gap-2 bg-[#101418] border-b border-[#27313D] shrink-0">
        <button
          type="button"
          onClick={onBack}
          className="w-11 h-11 flex items-center justify-center rounded-lg text-[#F3F5F7] hover:bg-[#1E242C] transition-colors cursor-pointer"
          aria-label="Back"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>
        <h1 className="text-lg font-bold text-[#B7C0CA] truncate">Examples</h1>
      </header>

      <div className="flex-1 min-h-0 flex flex-col max-w-5xl w-full mx-auto px-3 sm:px-6 pt-3">
        {/* Search Bar */}
        <div className="flex items-center bg-[#171B21] border border-[#334050] rounded-xl px-3 h-12 shrink-0">
          <Search className="w-5 h-5 text-[#8C98A7] mr-2.5 shrink-0" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Search examples..."
            className="flex-1 bg-transparent text-sm text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
          />
          {searchInput && (
            <button
              type="button"
              onClick={() => setSearchInput('')}
              className="w-9 h-9 flex items-center justify-center rounded-lg text-[#8C98A7] hover:text-[#F3F5F7] hover:bg-[#1E242C] transition-colors cursor-pointer"
              aria-label="Clear search"
            >
              <X className="w-4 h-4" />
            </button>
          )}
        </div>

        {/* Sort & Refresh Controls */}
        <div className="grid grid-cols-3 gap-2 my-3 shrink-0">
          <button
            type="button"
            onClick={() => setSortMode('name')}
            className={`h-11 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
              sortMode === 'name'
                ? 'bg-[#23384F] border-[#4D9DFF] text-[#F3F5F7]'
                : 'bg-transparent border-[#334050] text-[#B7C0CA] hover:bg-[#1E242C]'
            }`}
          >
            Name
          </button>
          <button
            type="button"
            onClick={() => setSortMode('level')}
            className={`h-11 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
              sortMode === 'level'
                ? 'bg-[#23384F] border-[#4D9DFF] text-[#F3F5F7]'
                : 'bg-transparent border-[#334050] text-[#B7C0CA] hover:bg-[#1E242C]'
            }`}
          >
            Level
          </button>
          <button
            type="button"
            onClick={() => {
              setSearchInput('');
              setDebouncedQuery('');
              setSortMode('relevance');
            }}
            className="h-11 rounded-lg border border-[#334050] bg-transparent text-xs font-medium text-[#B7C0CA] hover:bg-[#1E242C] transition-colors whitespace-nowrap cursor-pointer"
          >
            Refresh
          </button>
        </div>

        {/* Examples List / Empty State */}
        <div className="flex-1 min-h-0 overflow-y-auto pb-8">
          {visibleExamples.length === 0 ? (
            <div className="h-full flex flex-col items-center justify-center text-center py-16 px-4">
              <h2 className="text-xl font-bold text-[#F3F5F7] mb-2">No Examples Found</h2>
              <p className="text-sm text-[#8C98A7]">Try searching with different keywords</p>
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
              {visibleExamples.map((example) => {
                const previewLines = example.code.split('\n').slice(0, 2).join('\n');
                const preview =
                  previewLines.length > 100
                    ? `${previewLines.slice(0, 100)}...`
                    : previewLines;

                return (
                  <article
                    key={example.id}
                    onClick={() => onLoadExample(example)}
                    className="flex flex-col justify-between bg-[#171B21] border border-[#334050] hover:border-[#4D9DFF]/60 rounded-xl p-4 transition-colors cursor-pointer"
                  >
                    <div>
                      <div className="flex items-center gap-2 text-xs mb-1.5">
                        <span className="text-[#8C98A7] font-medium">{example.category}</span>
                        <span className="text-[#334050]" aria-hidden="true">·</span>
                        <span className={`font-semibold ${LEVEL_COLOR[example.level]}`}>
                          {example.level}
                        </span>
                      </div>

                      <h2 className="text-base font-bold text-[#F3F5F7] mb-1.5">
                        {example.title}
                      </h2>

                      <p className="text-xs text-[#B7C0CA] leading-relaxed mb-2.5">
                        {example.description}
                      </p>

                      <p className="text-[11px] text-[#8C98A7] mb-2.5">
                        Tags: {example.tags.slice(0, 3).join(', ')}
                      </p>

                      <pre className="bg-[#252D38] rounded-md p-2.5 text-[11px] font-mono text-[#B7C0CA] overflow-hidden whitespace-pre-wrap break-words mb-3 leading-snug">
                        {preview}
                      </pre>
                    </div>

                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onLoadExample(example);
                      }}
                      className="w-full h-10 rounded-md bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] transition-colors cursor-pointer"
                    >
                      Load Example
                    </button>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
