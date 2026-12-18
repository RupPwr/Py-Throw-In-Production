import React from 'react';
import { AlertCircle, AlertTriangle, CheckCircle2, Info, X } from 'lucide-react';
import { type PythonDiagnostic } from '../types';

interface ProblemsDrawerProps {
  diagnostics: PythonDiagnostic[];
  isAnalyzing: boolean;
  onSelectDiagnostic: (diag: PythonDiagnostic) => void;
  onClose: () => void;
}

export const ProblemsDrawer: React.FC<ProblemsDrawerProps> = ({
  diagnostics,
  isAnalyzing,
  onSelectDiagnostic,
  onClose,
}) => {
  const errorCount = diagnostics.filter((d) => d.severity === 'error').length;
  const warningCount = diagnostics.filter((d) => d.severity === 'warning').length;

  return (
    <section
      aria-label="Problems and Diagnostics"
      className="bg-[#13181E] border-t border-[#27313D] flex flex-col max-h-52 shrink-0"
    >
      <div className="h-9 px-3 flex items-center justify-between border-b border-[#27313D] bg-[#171C23] shrink-0">
        <div className="flex items-center gap-3 text-xs">
          <span className="font-semibold text-[#F3F5F7]">Problems</span>
          <span className="text-[#8C98A7] tabular-nums">
            {errorCount} {errorCount === 1 ? 'Error' : 'Errors'} · {warningCount}{' '}
            {warningCount === 1 ? 'Warning' : 'Warnings'}
          </span>
          {isAnalyzing && <span className="text-[#66C8FF]">Checking...</span>}
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close problems panel"
          className="w-7 h-7 flex items-center justify-center rounded-md text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <div className="flex-1 overflow-y-auto divide-y divide-[#1E242C]">
        {diagnostics.length === 0 ? (
          <div className="px-4 py-4 flex items-center gap-2 text-xs text-[#98D982]">
            <CheckCircle2 className="w-4 h-4 shrink-0" />
            <span>No syntax, lint, or overflow issues detected in this file.</span>
          </div>
        ) : (
          diagnostics.map((diag, index) => {
            const isError = diag.severity === 'error';
            const isWarning = diag.severity === 'warning';
            const severityText = isError ? 'Error' : isWarning ? 'Warning' : 'Info';
            const colorClass = isError
              ? 'text-[#FF7B72]'
              : isWarning
                ? 'text-[#FFA657]'
                : 'text-[#66C8FF]';

            return (
              <button
                key={`${diag.code}_${diag.line}_${diag.col}_${index}`}
                type="button"
                onClick={() => onSelectDiagnostic(diag)}
                className="w-full px-3 py-2 flex items-start gap-2.5 text-left hover:bg-[#1E242C] transition-colors cursor-pointer"
              >
                <span className={`mt-0.5 shrink-0 ${colorClass}`} aria-hidden="true">
                  {isError ? (
                    <AlertCircle className="w-4 h-4" />
                  ) : isWarning ? (
                    <AlertTriangle className="w-4 h-4" />
                  ) : (
                    <Info className="w-4 h-4" />
                  )}
                </span>
                <div className="flex-1 min-w-0">
                  <div className="text-xs text-[#F3F5F7] leading-snug">{diag.message}</div>
                  <div className="text-[11px] text-[#8C98A7] mt-0.5 flex items-center gap-2 tabular-nums">
                    <span className={colorClass}>{severityText}</span>
                    <span aria-hidden="true">·</span>
                    <span>{diag.code}</span>
                    <span aria-hidden="true">·</span>
                    <span>
                      Line {diag.line}, Col {diag.col}
                    </span>
                  </div>
                </div>
              </button>
            );
          })
        )}
      </div>
    </section>
  );
};
