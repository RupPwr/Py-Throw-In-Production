import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  Bug,
  Play,
  RotateCcw,
  Square,
  StepForward,
  Terminal,
  Trash2,
  X,
} from 'lucide-react';
import {
  type BottomDrawerTab,
  type DebugFrame,
  type DebugStateStatus,
  type DebugVariable,
  type ReplEntry,
} from '../types';

interface BottomIdeDrawerProps {
  activeTab: BottomDrawerTab;
  onSelectTab: (tab: BottomDrawerTab) => void;
  onClose: () => void;
  // REPL props
  replEntries: ReplEntry[];
  replPrompt: string;
  replBusy: boolean;
  onSubmitRepl: (command: string) => void;
  onResetRepl: () => void;
  onClearRepl: () => void;
  // Debugger props
  debugStatus: DebugStateStatus;
  debugLine: number | null;
  debugFile: string | null;
  debugLocals: DebugVariable[];
  debugGlobals: DebugVariable[];
  debugStack: DebugFrame[];
  debugOutput: string;
  debugTraceLines: number[];
  breakpoints: number[];
  onStartDebug: () => void;
  onDebugCommand: (cmd: 'continue' | 'step_over' | 'step_into' | 'step_out' | 'stop') => void;
  onClearBreakpoints: () => void;
}

export const BottomIdeDrawer: React.FC<BottomIdeDrawerProps> = ({
  activeTab,
  onSelectTab,
  onClose,
  replEntries,
  replPrompt,
  replBusy,
  onSubmitRepl,
  onResetRepl,
  onClearRepl,
  debugStatus,
  debugLine,
  debugFile,
  debugLocals,
  debugGlobals,
  debugStack,
  debugOutput,
  debugTraceLines,
  breakpoints,
  onStartDebug,
  onDebugCommand,
  onClearBreakpoints,
}) => {
  const [replInput, setReplInput] = useState('');
  const [cmdHistory, setCmdHistory] = useState<string[]>([]);
  const [historyIdx, setHistoryIdx] = useState<number>(-1);
  const [varScopeTab, setVarScopeTab] = useState<'locals' | 'globals'>('locals');

  const replEndRef = useRef<HTMLDivElement | null>(null);
  const replInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    replEndRef.current?.scrollIntoView({ behavior: 'auto' });
  }, [replEntries]);

  useEffect(() => {
    if (activeTab === 'repl') {
      replInputRef.current?.focus();
    }
  }, [activeTab]);

  const handleReplSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (replBusy) return;
    const cmd = replInput;
    if (cmd.trim()) {
      setCmdHistory((prev) => [cmd, ...prev.slice(0, 49)]);
    }
    setHistoryIdx(-1);
    setReplInput('');
    onSubmitRepl(cmd);
  };

  const handleReplKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowUp') {
      if (cmdHistory.length === 0) return;
      e.preventDefault();
      const nextIdx = Math.min(cmdHistory.length - 1, historyIdx + 1);
      setHistoryIdx(nextIdx);
      setReplInput(cmdHistory[nextIdx]);
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      if (historyIdx <= 0) {
        setHistoryIdx(-1);
        setReplInput('');
      } else {
        const nextIdx = historyIdx - 1;
        setHistoryIdx(nextIdx);
        setReplInput(cmdHistory[nextIdx]);
      }
    }
  };

  const isDebugActive = debugStatus === 'running' || debugStatus === 'paused';
  const isDebugPaused = debugStatus === 'paused';
  const shownVars = varScopeTab === 'locals' ? debugLocals : debugGlobals;

  return (
    <section
      aria-label="Interactive Console and Debugger"
      className="h-72 bg-[#13181E] border-t border-[#27313D] flex flex-col shrink-0"
    >
      {/* Header Tabs & Controls */}
      <div className="h-10 px-3 flex items-center justify-between gap-2 bg-[#171C23] border-b border-[#27313D] shrink-0">
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => onSelectTab('repl')}
            className={`h-7 px-3 rounded-md text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer whitespace-nowrap ${
              activeTab === 'repl'
                ? 'bg-[#193554] text-[#66C8FF]'
                : 'text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7]'
            }`}
          >
            <Terminal className="w-3.5 h-3.5" />
            <span>Python REPL</span>
          </button>

          <button
            type="button"
            onClick={() => onSelectTab('debug')}
            className={`h-7 px-3 rounded-md text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer whitespace-nowrap ${
              activeTab === 'debug'
                ? 'bg-[#193554] text-[#66C8FF]'
                : 'text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7]'
            }`}
          >
            <Bug className="w-3.5 h-3.5" />
            <span>Debugger</span>
            {isDebugPaused && debugLine !== null && (
              <span className="text-[#FFA657] font-mono tabular-nums">· L{debugLine}</span>
            )}
          </button>
        </div>

        {/* Tab-specific action controls */}
        <div className="flex items-center gap-1 shrink-0">
          {activeTab === 'repl' ? (
            <>
              <button
                type="button"
                onClick={onClearRepl}
                aria-label="Clear REPL output"
                title="Clear Console"
                className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
              >
                <Trash2 className="w-3.5 h-3.5" />
              </button>
              <button
                type="button"
                onClick={onResetRepl}
                aria-label="Reset REPL session"
                title="Restart REPL"
                className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" />
              </button>
            </>
          ) : (
            <div className="flex items-center gap-1">
              {!isDebugActive ? (
                <button
                  type="button"
                  onClick={onStartDebug}
                  className="h-7 px-2.5 rounded-md bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] flex items-center gap-1 cursor-pointer whitespace-nowrap"
                >
                  <Play className="w-3 h-3 fill-current" />
                  <span>Start Debug</span>
                </button>
              ) : (
                <>
                  <button
                    type="button"
                    disabled={!isDebugPaused}
                    onClick={() => onDebugCommand('continue')}
                    aria-label="Continue"
                    title="Continue"
                    className="w-8 h-7 flex items-center justify-center rounded-md bg-[#193554] text-[#66C8FF] hover:bg-[#234872] disabled:opacity-40 cursor-pointer"
                  >
                    <Play className="w-3.5 h-3.5 fill-current" />
                  </button>
                  <button
                    type="button"
                    disabled={!isDebugPaused}
                    onClick={() => onDebugCommand('step_over')}
                    aria-label="Step Over"
                    title="Step Over"
                    className="w-8 h-7 flex items-center justify-center rounded-md bg-[#252D38] text-[#F3F5F7] hover:bg-[#334050] disabled:opacity-40 cursor-pointer"
                  >
                    <StepForward className="w-3.5 h-3.5" />
                  </button>
                  <button
                    type="button"
                    disabled={!isDebugPaused}
                    onClick={() => onDebugCommand('step_into')}
                    aria-label="Step Into"
                    title="Step Into"
                    className="w-8 h-7 flex items-center justify-center rounded-md bg-[#252D38] text-[#F3F5F7] hover:bg-[#334050] disabled:opacity-40 cursor-pointer"
                  >
                    <ArrowDownToLine className="w-3.5 h-3.5" />
                  </button>
                  <button
                    type="button"
                    disabled={!isDebugPaused}
                    onClick={() => onDebugCommand('step_out')}
                    aria-label="Step Out"
                    title="Step Out"
                    className="w-8 h-7 flex items-center justify-center rounded-md bg-[#252D38] text-[#F3F5F7] hover:bg-[#334050] disabled:opacity-40 cursor-pointer"
                  >
                    <ArrowUpFromLine className="w-3.5 h-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onDebugCommand('stop')}
                    aria-label="Stop Debugger"
                    title="Stop Debugger"
                    className="w-8 h-7 flex items-center justify-center rounded-md bg-[#492526] text-[#FF7B72] hover:bg-[#5e2e30] cursor-pointer"
                  >
                    <Square className="w-3.5 h-3.5 fill-current" />
                  </button>
                </>
              )}
            </div>
          )}

          <button
            type="button"
            onClick={onClose}
            aria-label="Close bottom console"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Body */}
      {activeTab === 'repl' ? (
        <div
          onClick={() => replInputRef.current?.focus()}
          className="flex-1 min-h-0 flex flex-col bg-[#101418] overflow-y-auto p-3 font-mono text-xs"
        >
          <div className="text-[#8C98A7] mb-2">
            Python 3 Interactive REPL · Workspace modules ready to import
          </div>

          <div className="space-y-1.5 flex-1">
            {replEntries.map((entry) => (
              <div key={entry.id} className="space-y-0.5">
                <div className="text-[#F3F5F7] whitespace-pre-wrap break-words">
                  <span className="text-[#66C8FF] select-none mr-1.5">&gt;&gt;&gt;</span>
                  {entry.command}
                </div>
                {entry.output && (
                  <pre className="text-[#98D982] whitespace-pre-wrap break-words pl-5">
                    {entry.output}
                  </pre>
                )}
                {entry.error && (
                  <pre className="text-[#FF7B72] whitespace-pre-wrap break-words pl-5">
                    {entry.error}
                  </pre>
                )}
              </div>
            ))}
            <div ref={replEndRef} />
          </div>

          <form onSubmit={handleReplSubmit} className="mt-2 flex items-center gap-2 pt-2 border-t border-[#1E242C]">
            <span className="text-[#66C8FF] font-bold select-none">{replPrompt}</span>
            <input
              ref={replInputRef}
              type="text"
              value={replInput}
              onChange={(e) => setReplInput(e.target.value)}
              onKeyDown={handleReplKeyDown}
              placeholder="Enter Python statement or expression (e.g. 2 + 2)..."
              aria-label="Python REPL input"
              className="flex-1 bg-transparent text-[#F3F5F7] placeholder-[#65758B] focus:outline-none font-mono text-xs"
            />
            <button
              type="submit"
              disabled={replBusy}
              className="px-2.5 py-1 rounded bg-[#252D38] hover:bg-[#334050] disabled:opacity-40 text-[11px] font-semibold text-[#F3F5F7] cursor-pointer"
            >
              {replBusy ? '...' : 'Run'}
            </button>
          </form>
        </div>
      ) : (
        <div className="flex-1 min-h-0 flex flex-col sm:flex-row bg-[#101418] overflow-hidden">
          {/* Left: Variables & Call Stack */}
          <div className="flex-1 min-w-0 border-b sm:border-b-0 sm:border-r border-[#27313D] flex flex-col overflow-hidden">
            <div className="px-3 py-1.5 bg-[#13181E] border-b border-[#27313D] flex items-center justify-between gap-2 shrink-0">
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={() => setVarScopeTab('locals')}
                  className={`px-2 py-0.5 rounded text-[11px] font-semibold cursor-pointer ${
                    varScopeTab === 'locals'
                      ? 'bg-[#252D38] text-[#F3F5F7]'
                      : 'text-[#8C98A7] hover:text-[#F3F5F7]'
                  }`}
                >
                  Locals ({debugLocals.length})
                </button>
                <button
                  type="button"
                  onClick={() => setVarScopeTab('globals')}
                  className={`px-2 py-0.5 rounded text-[11px] font-semibold cursor-pointer ${
                    varScopeTab === 'globals'
                      ? 'bg-[#252D38] text-[#F3F5F7]'
                      : 'text-[#8C98A7] hover:text-[#F3F5F7]'
                  }`}
                >
                  Globals ({debugGlobals.length})
                </button>
              </div>

              <div className="text-[11px] text-[#8C98A7] tabular-nums flex items-center gap-2">
                <span>{breakpoints.length} BP</span>
                {breakpoints.length > 0 && (
                  <button
                    type="button"
                    onClick={onClearBreakpoints}
                    className="text-[#66C8FF] hover:underline cursor-pointer"
                  >
                    Clear
                  </button>
                )}
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-2">
              {shownVars.length === 0 ? (
                <div className="text-xs text-[#8C98A7] py-4 text-center">
                  {debugStatus === 'idle'
                    ? 'Click Start Debug or tap gutter lines to set breakpoints.'
                    : 'No variables in current frame.'}
                </div>
              ) : (
                <table className="w-full text-left font-mono text-xs border-collapse">
                  <thead>
                    <tr className="text-[11px] text-[#8C98A7] border-b border-[#27313D]">
                      <th className="py-1 pr-2 font-medium">Name</th>
                      <th className="py-1 pr-2 font-medium">Type</th>
                      <th className="py-1 font-medium">Value</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#1E242C]">
                    {shownVars.map((v) => (
                      <tr key={v.name}>
                        <td className="py-1 pr-2 text-[#66C8FF] align-top">{v.name}</td>
                        <td className="py-1 pr-2 text-[#FFA657] align-top">{v.type}</td>
                        <td className="py-1 text-[#F3F5F7] break-all align-top">{v.value}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>

          {/* Right: Call Stack, Execution Trace & Console */}
          <div className="flex-1 min-w-0 flex flex-col overflow-hidden">
            <div className="px-3 py-1.5 bg-[#13181E] border-b border-[#27313D] flex items-center justify-between gap-2 text-[11px] shrink-0">
              <span className="font-semibold text-[#F3F5F7]">
                {debugStatus === 'paused'
                  ? `Paused: ${debugFile ?? 'main.py'} L${debugLine ?? '?'}`
                  : debugStatus === 'running'
                    ? 'Debugging...'
                    : debugStatus === 'completed'
                      ? 'Debug Completed'
                      : debugStatus === 'stopped'
                        ? 'Debug Stopped'
                        : debugStatus === 'error'
                          ? 'Debug Error'
                          : 'Ready to Debug'}
              </span>
              {debugTraceLines.length > 0 && (
                <span className="text-[#8C98A7] font-mono truncate max-w-[55%] tabular-nums">
                  Trace: {debugTraceLines.slice(-8).map((l) => `L${l}`).join(' → ')}
                </span>
              )}
            </div>

            {debugStack.length > 0 && (
              <div className="px-3 py-1.5 border-b border-[#27313D] bg-[#13181E]/50 flex flex-wrap gap-2 text-[11px] font-mono shrink-0">
                <span className="text-[#8C98A7]">Stack:</span>
                {debugStack.map((frame, i) => (
                  <span key={i} className="text-[#D2A8FF] tabular-nums">
                    {frame.func}:{frame.line}
                  </span>
                ))}
              </div>
            )}

            <pre className="flex-1 overflow-y-auto p-3 font-mono text-xs text-[#F3F5F7] whitespace-pre-wrap break-words">
              {debugOutput || 'Debug console output will appear here during execution.'}
            </pre>
          </div>
        </div>
      )}
    </section>
  );
};
