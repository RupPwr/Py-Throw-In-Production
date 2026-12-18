import React, { useMemo, useState } from 'react';
import { Box, FunctionSquare, Search, Variable, X } from 'lucide-react';
import { type PythonSymbol } from '../types';

interface SymbolOutlineDrawerProps {
  symbols: PythonSymbol[];
  currentLine: number;
  onSelectSymbol: (symbol: PythonSymbol) => void;
  onClose: () => void;
}

export const SymbolOutlineDrawer: React.FC<SymbolOutlineDrawerProps> = ({
  symbols,
  currentLine,
  onSelectSymbol,
  onClose,
}) => {
  const [filter, setFilter] = useState('');

  const filtered = useMemo(() => {
    const q = filter.trim().toLowerCase();
    if (!q) return symbols;
    return symbols.filter(
      (s) =>
        s.name.toLowerCase().includes(q) ||
        (s.parent && s.parent.toLowerCase().includes(q)) ||
        s.kind.includes(q)
    );
  }, [symbols, filter]);

  return (
    <aside
      aria-label="Symbol Outline"
      className="w-full sm:w-72 bg-[#13181E] border-t sm:border-t-0 sm:border-l border-[#27313D] flex flex-col max-h-72 sm:max-h-none shrink-0"
    >
      <div className="h-11 px-3 flex items-center justify-between border-b border-[#27313D] bg-[#171C23] shrink-0">
        <div className="flex items-center gap-2">
          <h2 className="text-xs font-bold text-[#F3F5F7]">Structure Outline</h2>
          <span className="text-xs text-[#8C98A7] tabular-nums">{symbols.length}</span>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close structure outline"
          className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <div className="p-2 border-b border-[#27313D] shrink-0">
        <div className="relative">
          <Search className="w-3.5 h-3.5 text-[#8C98A7] absolute left-2.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
            placeholder="Filter classes, defs, vars..."
            aria-label="Filter symbols"
            className="w-full h-8 pl-8 pr-2.5 rounded-lg bg-[#101418] border border-[#334050] focus:border-[#4D9DFF] text-xs text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
          />
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-1.5 space-y-0.5">
        {filtered.length === 0 ? (
          <div className="px-3 py-6 text-center text-xs text-[#8C98A7]">
            {symbols.length === 0
              ? 'No classes, functions, or top-level variables found.'
              : 'No matching symbols.'}
          </div>
        ) : (
          filtered.map((sym, idx) => {
            const isActive = sym.line === currentLine;
            const indentClass = sym.kind === 'method' ? 'pl-6' : 'pl-2.5';
            const kindColor =
              sym.kind === 'class'
                ? 'text-[#FFA657]'
                : sym.kind === 'variable'
                  ? 'text-[#79C0FF]'
                  : 'text-[#D2A8FF]';

            return (
              <button
                key={`${sym.kind}_${sym.parent || ''}_${sym.name}_${sym.line}_${idx}`}
                type="button"
                onClick={() => onSelectSymbol(sym)}
                className={`w-full pr-2.5 py-2 ${indentClass} rounded-lg flex items-center justify-between gap-2 text-left transition-colors cursor-pointer ${
                  isActive
                    ? 'bg-[#193554] text-[#F3F5F7]'
                    : 'hover:bg-[#1E242C] text-[#F3F5F7]'
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span className={`shrink-0 ${kindColor}`} aria-hidden="true">
                    {sym.kind === 'class' ? (
                      <Box className="w-3.5 h-3.5" />
                    ) : sym.kind === 'variable' ? (
                      <Variable className="w-3.5 h-3.5" />
                    ) : (
                      <FunctionSquare className="w-3.5 h-3.5" />
                    )}
                  </span>
                  <span className="text-xs font-mono truncate">
                    {sym.name}
                    {sym.signature ? (
                      <span className="text-[#8C98A7]">{sym.signature}</span>
                    ) : null}
                  </span>
                </div>
                <span className="text-[11px] font-mono text-[#8C98A7] tabular-nums shrink-0">
                  L{sym.line}
                </span>
              </button>
            );
          })
        )}
      </div>
    </aside>
  );
};
