import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Copy,
  Pause,
  Play,
  Terminal,
  Trash2,
} from 'lucide-react';
import { type ExecutionStatus } from '../types';
import { validateCode } from '../utils/safeCodeExecutor';

interface OutputScreenProps {
  code: string;
  fileName: string;
  showExecutionTime: boolean;
  onBack: () => void;
  onToast: (message: string) => void;
}

const STATUS_STYLES: Record<
  ExecutionStatus,
  { label: string; textColor: string; bgColor: string }
> = {
  idle: { label: 'Idle', textColor: '#B7C0CA', bgColor: '#252D38' },
  running: { label: 'Running...', textColor: '#66C8FF', bgColor: '#193554' },
  waiting_input: { label: 'Waiting for input', textColor: '#FFA657', bgColor: '#3E2C14' },
  completed: { label: 'Completed', textColor: '#98D982', bgColor: '#183D2B' },
  stopped: { label: 'Stopped', textColor: '#FFA657', bgColor: '#3E2C14' },
  timeout: { label: 'Timed out', textColor: '#FFA657', bgColor: '#3E2C14' },
  error: { label: 'Error', textColor: '#FF7B72', bgColor: '#492526' },
  validation_error: { label: 'Validation Error', textColor: '#FF7B72', bgColor: '#492526' },
};

export const OutputScreen: React.FC<OutputScreenProps> = ({
  code,
  fileName,
  showExecutionTime,
  onBack,
  onToast,
}) => {
  const [outputText, setOutputText] = useState('');
  const [status, setStatus] = useState<ExecutionStatus>('idle');
  const [isExecuting, setIsExecuting] = useState(false);
  const [isWaitingForInput, setIsWaitingForInput] = useState(false);
  const [inputValue, setInputValue] = useState('');
  const [elapsedText, setElapsedText] = useState('0.0s');

  const sessionIdRef = useRef<string | null>(null);
  const eventSourceRef = useRef<EventSource | null>(null);
  const timerIntervalRef = useRef<number | null>(null);
  const startTimeRef = useRef<number>(0);
  const terminalEndRef = useRef<HTMLDivElement | null>(null);
  const inputFieldRef = useRef<HTMLInputElement | null>(null);

  const stopTimer = useCallback((finalDecimals = true) => {
    if (timerIntervalRef.current !== null) {
      window.clearInterval(timerIntervalRef.current);
      timerIntervalRef.current = null;
    }
    if (startTimeRef.current > 0) {
      const sec = (performance.now() - startTimeRef.current) / 1000;
      setElapsedText(finalDecimals ? `${sec.toFixed(2)}s` : `${sec.toFixed(1)}s`);
    }
  }, []);

  const startTimer = useCallback(() => {
    if (timerIntervalRef.current !== null) {
      window.clearInterval(timerIntervalRef.current);
    }
    startTimeRef.current = performance.now();
    setElapsedText('0.0s');
    timerIntervalRef.current = window.setInterval(() => {
      const sec = (performance.now() - startTimeRef.current) / 1000;
      setElapsedText(`${sec.toFixed(1)}s`);
    }, 100);
  }, []);

  const cleanupStream = useCallback(() => {
    if (eventSourceRef.current) {
      eventSourceRef.current.close();
      eventSourceRef.current = null;
    }
  }, []);

  const stopExecution = useCallback(async () => {
    const activeId = sessionIdRef.current;
    sessionIdRef.current = null;
    cleanupStream();
    stopTimer(true);
    setIsExecuting(false);
    setIsWaitingForInput(false);
    setStatus('stopped');

    if (activeId) {
      try {
        await fetch('/api/cancel', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ sessionId: activeId }),
        });
      } catch {
        // ignore network errors on cancel
      }
    }
  }, [cleanupStream, stopTimer]);

  const executeCode = useCallback(async () => {
    if (!code.trim()) {
      setOutputText('No Python code provided to execute\n');
      setStatus('idle');
      setIsExecuting(false);
      return;
    }

    const validation = validateCode(code);
    if (!validation.isValid) {
      setOutputText(validation.errorMessage + '\n');
      setStatus('validation_error');
      setIsExecuting(false);
      return;
    }

    cleanupStream();
    setIsExecuting(true);
    setIsWaitingForInput(false);
    setInputValue('');
    setStatus('running');
    startTimer();

    try {
      const res = await fetch('/api/execute', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ code, timeoutSeconds: 120 }),
      });

      if (!res.ok) {
        const errData = (await res.json().catch(() => ({}))) as {
          error?: string;
          validationError?: boolean;
        };
        stopTimer(true);
        setIsExecuting(false);
        setStatus(errData.validationError ? 'validation_error' : 'error');
        setOutputText((prev) => prev + (errData.error || 'Execution Error') + '\n');
        return;
      }

      const { sessionId } = (await res.json()) as { sessionId: string };
      sessionIdRef.current = sessionId;

      const es = new EventSource(`/api/stream/${encodeURIComponent(sessionId)}`);
      eventSourceRef.current = es;

      es.addEventListener('output', (event) => {
        if (sessionIdRef.current !== sessionId) return;
        const payload = JSON.parse((event as MessageEvent).data) as { text: string };
        if (payload.text) {
          setOutputText((prev) => {
            const next = prev + payload.text;
            return next.length > 500_000 ? next.slice(-250_000) : next;
          });
        }
      });

      es.addEventListener('waiting_input', () => {
        if (sessionIdRef.current !== sessionId) return;
        setIsWaitingForInput(true);
        setStatus('waiting_input');
        window.setTimeout(() => {
          inputFieldRef.current?.focus();
        }, 40);
      });

      es.addEventListener('done', (event) => {
        if (sessionIdRef.current !== sessionId) return;
        const payload = JSON.parse((event as MessageEvent).data) as {
          status: string;
          error?: string | null;
        };
        sessionIdRef.current = null;
        cleanupStream();
        stopTimer(true);
        setIsExecuting(false);
        setIsWaitingForInput(false);

        if (payload.status === 'timeout') {
          setStatus('timeout');
        } else if (payload.status === 'cancelled') {
          setStatus('stopped');
        } else if (payload.status === 'error' || payload.error) {
          setStatus('error');
        } else {
          setStatus('completed');
        }
      });

      es.onerror = () => {
        if (sessionIdRef.current !== sessionId) return;
        sessionIdRef.current = null;
        cleanupStream();
        stopTimer(true);
        setIsExecuting(false);
        setIsWaitingForInput(false);
        setStatus('error');
      };
    } catch (err) {
      stopTimer(true);
      setIsExecuting(false);
      setStatus('error');
      const msg = err instanceof Error ? err.message : 'Execution Error';
      setOutputText((prev) => prev + `\nExecution Error: ${msg}\n`);
    }
  }, [cleanupStream, code, startTimer, stopTimer]);

  useEffect(() => {
    void executeCode();
    return () => {
      const activeId = sessionIdRef.current;
      sessionIdRef.current = null;
      cleanupStream();
      if (timerIntervalRef.current !== null) {
        window.clearInterval(timerIntervalRef.current);
      }
      if (activeId) {
        fetch('/api/cancel', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ sessionId: activeId }),
        }).catch(() => {});
      }
    };
    // Run once when OutputScreen mounts with the submitted code
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    terminalEndRef.current?.scrollIntoView({ behavior: 'auto' });
  }, [outputText, isWaitingForInput]);

  const handleSubmitInput = async (e: React.FormEvent) => {
    e.preventDefault();
    const activeId = sessionIdRef.current;
    if (!activeId || !isWaitingForInput) return;

    const line = inputValue;
    setInputValue('');
    setIsWaitingForInput(false);
    setStatus('running');
    setOutputText((prev) => prev + line + '\n');

    try {
      await fetch('/api/input', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sessionId: activeId, input: line }),
      });
    } catch {
      onToast('Failed to send input');
    }
  };

  const handleCopyOutput = async () => {
    if (!outputText.trim()) {
      onToast('Terminal output is empty');
      return;
    }
    try {
      await navigator.clipboard.writeText(outputText);
      onToast('Copied output to clipboard');
    } catch {
      onToast('Failed to copy output');
    }
  };

  const handleClearTerminal = () => {
    setOutputText('');
    if (!isExecuting) {
      setElapsedText('0.0s');
    }
  };

  const handleBack = () => {
    if (isExecuting) {
      void stopExecution();
    }
    onBack();
  };

  const statusMeta = STATUS_STYLES[status];

  return (
    <div className="flex flex-col h-full bg-[#101418] text-[#F3F5F7]">
      {/* Top App Bar */}
      <header className="h-14 px-2 flex items-center justify-between gap-3 bg-[#101418] shrink-0">
        <div className="flex items-center gap-2 min-w-0">
          <button
            type="button"
            onClick={handleBack}
            className="w-11 h-11 flex items-center justify-center rounded-lg text-[#F3F5F7] hover:bg-[#1E242C] transition-colors shrink-0 cursor-pointer"
            aria-label="Back"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div className="min-w-0">
            <h1 className="text-lg font-bold text-[#B7C0CA] leading-tight truncate">Output</h1>
            <p className="text-xs text-[#8C98A7] truncate">{fileName || 'Unknown'}</p>
          </div>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={handleCopyOutput}
            className="w-11 h-11 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#1E242C] hover:text-[#F3F5F7] transition-colors cursor-pointer"
            aria-label="Copy Output"
            title="Copy Output"
          >
            <Copy className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={handleClearTerminal}
            className="w-11 h-11 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#1E242C] hover:text-[#F3F5F7] transition-colors cursor-pointer"
            aria-label="Clear Output"
            title="Clear Output"
          >
            <Trash2 className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => {
              if (isExecuting) {
                void stopExecution();
              } else if (code.trim()) {
                setOutputText('');
                void executeCode();
              }
            }}
            className="w-11 h-11 flex items-center justify-center rounded-lg text-[#4D9DFF] hover:bg-[#193554]/60 transition-colors cursor-pointer"
            aria-label={isExecuting ? 'Pause Code' : 'Run Code'}
            title={isExecuting ? 'Stop Execution' : 'Re-run Code'}
          >
            {isExecuting ? (
              <Pause className="w-5 h-5" />
            ) : (
              <Play className="w-5 h-5 fill-current" />
            )}
          </button>
        </div>
      </header>

      {/* Indeterminate Progress Bar */}
      <div className="h-[3px] w-full bg-[#171B21] overflow-hidden shrink-0">
        {isExecuting && (
          <div className="h-full w-1/3 bg-[#4D9DFF] animate-[pulse_1s_ease-in-out_infinite] rounded-full" />
        )}
      </div>

      {/* Execution Meta & Status Strip */}
      <div className="px-4 py-2.5 flex items-center justify-between gap-4 bg-[#101418] border-b border-[#27313D] shrink-0">
        <div
          className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-xs font-bold"
          style={{ color: statusMeta.textColor, backgroundColor: statusMeta.bgColor }}
        >
          {status === 'completed' ? (
            <CheckCircle2 className="w-3.5 h-3.5" />
          ) : status === 'error' || status === 'validation_error' ? (
            <AlertCircle className="w-3.5 h-3.5" />
          ) : status === 'waiting_input' || status === 'timeout' || status === 'stopped' ? (
            <Clock className="w-3.5 h-3.5" />
          ) : (
            <Terminal className="w-3.5 h-3.5" />
          )}
          <span>{statusMeta.label}</span>
        </div>

        <div className="flex items-center gap-3 text-xs text-[#8C98A7]">
          {showExecutionTime && (
            <span className="font-mono tabular-nums text-[#B7C0CA]">{elapsedText}</span>
          )}
          <span className="opacity-80">Python 3.13</span>
        </div>
      </div>

      {/* Terminal Output Viewport */}
      <div
        onClick={() => {
          if (isWaitingForInput) {
            inputFieldRef.current?.focus();
          }
        }}
        className="flex-1 min-h-0 bg-[#171B21] overflow-y-auto px-4 py-3 font-mono text-sm leading-relaxed text-[#F3F5F7]"
        aria-label="Console output area showing execution results"
      >
        <pre className="whitespace-pre-wrap break-words font-mono text-[13.5px] leading-6">
          {outputText}
        </pre>

        {isWaitingForInput && (
          <form onSubmit={handleSubmitInput} className="mt-1 flex items-center gap-2">
            <span className="text-[#66C8FF] font-mono text-sm select-none">&gt;</span>
            <input
              ref={inputFieldRef}
              type="text"
              autoFocus
              value={inputValue}
              onChange={(e) => setInputValue(e.target.value)}
              placeholder="Type input and press Enter..."
              className="flex-1 bg-[#1E242C] border border-[#334050] focus:border-[#66C8FF] rounded-md px-2.5 py-1.5 text-sm font-mono text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
            />
            <button
              type="submit"
              className="px-3 py-1.5 rounded-md bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] cursor-pointer"
            >
              Send
            </button>
          </form>
        )}

        <div ref={terminalEndRef} />
      </div>
    </div>
  );
};
