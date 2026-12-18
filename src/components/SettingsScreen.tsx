import React, { useState } from 'react';
import { ArrowLeft, ChevronRight } from 'lucide-react';
import { type EditorSettings, type FontFamilyKey } from '../types';
import { getFontDisplayName } from '../utils/preferences';

interface SettingsScreenProps {
  settings: EditorSettings;
  onUpdateSetting: <K extends keyof EditorSettings>(key: K, value: EditorSettings[K]) => void;
  onResetSettings: () => void;
  onOpenPrivacyPolicy: () => void;
  onBack: () => void;
}

interface ToggleRowProps {
  title: string;
  description: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
}

const ToggleRow: React.FC<ToggleRowProps> = ({ title, description, checked, onChange }) => (
  <div className="flex items-center justify-between gap-4 bg-[#171B21] border border-[#334050] rounded-xl p-4">
    <div className="flex-1 min-w-0">
      <div className="text-sm font-bold text-[#F3F5F7] mb-0.5">{title}</div>
      <div className="text-xs text-[#B7C0CA]">{description}</div>
    </div>
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors cursor-pointer ${
        checked
          ? 'bg-[#4D9DFF] border-[#4D9DFF]'
          : 'bg-[#252D38] border-[#334050]'
      }`}
    >
      <span
        className={`inline-block h-5 w-5 transform rounded-full bg-[#F3F5F7] transition-transform ${
          checked ? 'translate-x-6' : 'translate-x-1'
        }`}
      />
    </button>
  </div>
);

const FONT_OPTIONS: Array<{ key: FontFamilyKey; label: string }> = [
  { key: 'monospace', label: 'Default Monospace' },
  { key: 'jetbrains_mono', label: 'JetBrains Mono' },
  { key: 'source_code_pro', label: 'Source Code Pro' },
];

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  settings,
  onUpdateSetting,
  onResetSettings,
  onOpenPrivacyPolicy,
  onBack,
}) => {
  const [showFontDialog, setShowFontDialog] = useState(false);
  const [showResetDialog, setShowResetDialog] = useState(false);
  const [showAboutDialog, setShowAboutDialog] = useState(false);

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
        <h1 className="text-lg font-bold text-[#F3F5F7]">Settings</h1>
      </header>

      <div className="flex-1 min-h-0 overflow-y-auto">
        <div className="max-w-3xl mx-auto px-3 sm:px-6 py-4 pb-16 space-y-6">
          {/* Appearance Section */}
          <section className="space-y-2.5">
            <h2 className="text-base font-bold text-[#F3F5F7] px-1">Appearance</h2>
            <ToggleRow
              title="Syntax Highlighting"
              description="Colorize keywords and strings"
              checked={settings.syntaxHighlight}
              onChange={(val) => onUpdateSetting('syntaxHighlight', val)}
            />
            <ToggleRow
              title="Suggest Keywords"
              description="Show keyword suggestions while typing"
              checked={settings.suggestKeywords}
              onChange={(val) => onUpdateSetting('suggestKeywords', val)}
            />
          </section>

          {/* Editor Settings Section */}
          <section className="space-y-2.5">
            <h2 className="text-base font-bold text-[#F3F5F7] px-1">Editor Settings</h2>
            <ToggleRow
              title="Line Numbers"
              description="Show line numbers in editor"
              checked={settings.lineNumbers}
              onChange={(val) => onUpdateSetting('lineNumbers', val)}
            />
            <ToggleRow
              title="Auto Indent"
              description="Auto-indent code blocks"
              checked={settings.autoIndent}
              onChange={(val) => onUpdateSetting('autoIndent', val)}
            />
            <ToggleRow
              title="Enable Word Wrap"
              description="Wrap long lines to fit on screen"
              checked={settings.wordWrap}
              onChange={(val) => onUpdateSetting('wordWrap', val)}
            />

            {/* Coding Font Selector */}
            <button
              type="button"
              onClick={() => setShowFontDialog(true)}
              className="w-full flex items-center justify-between gap-4 bg-[#171B21] border border-[#334050] hover:border-[#4D9DFF]/60 rounded-xl p-4 text-left transition-colors cursor-pointer"
            >
              <div>
                <div className="text-sm font-bold text-[#F3F5F7] mb-0.5">Coding Font</div>
                <div className="text-xs text-[#B7C0CA]">
                  {getFontDisplayName(settings.fontFamily)}
                </div>
              </div>
              <ChevronRight className="w-5 h-5 text-[#B7C0CA] shrink-0" />
            </button>

            <ToggleRow
              title="Monospace Font Bold"
              description="Make editor code text bolder for enhanced readability"
              checked={settings.fontBold}
              onChange={(val) => onUpdateSetting('fontBold', val)}
            />
            <ToggleRow
              title="Show Execution Time"
              description="Display program execution duration on output screen"
              checked={settings.showExecutionTime}
              onChange={(val) => onUpdateSetting('showExecutionTime', val)}
            />
            <ToggleRow
              title="Show Quick Keys Toolbar"
              description="Display coding symbols toolbar in the editor"
              checked={settings.showQuickKeys}
              onChange={(val) => onUpdateSetting('showQuickKeys', val)}
            />
          </section>

          {/* Other Section */}
          <section className="space-y-3">
            <h2 className="text-base font-bold text-[#F3F5F7] px-1">Other</h2>
            <button
              type="button"
              onClick={() => setShowResetDialog(true)}
              className="w-full h-14 rounded-xl border border-[#8C98A7]/60 bg-transparent hover:bg-[#171B21] text-sm font-medium text-[#F3F5F7] transition-colors cursor-pointer"
            >
              Reset to Default
            </button>
            <button
              type="button"
              onClick={() => setShowAboutDialog(true)}
              className="w-full h-14 rounded-xl border border-[#8C98A7]/60 bg-transparent hover:bg-[#171B21] text-sm font-medium text-[#F3F5F7] transition-colors cursor-pointer"
            >
              About App
            </button>
            <button
              type="button"
              onClick={onOpenPrivacyPolicy}
              className="w-full h-14 rounded-xl border border-[#8C98A7]/60 bg-transparent hover:bg-[#171B21] text-sm font-medium text-[#F3F5F7] transition-colors cursor-pointer"
            >
              Privacy Policy/TC
            </button>
          </section>
        </div>
      </div>

      {/* Coding Font Selection Modal */}
      {showFontDialog && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h3 className="text-lg font-bold text-[#F3F5F7] mb-4">Select Coding Font</h3>
            <div className="space-y-2 mb-5">
              {FONT_OPTIONS.map((opt) => {
                const selected = settings.fontFamily === opt.key;
                return (
                  <button
                    key={opt.key}
                    type="button"
                    onClick={() => {
                      onUpdateSetting('fontFamily', opt.key);
                      setShowFontDialog(false);
                    }}
                    className={`w-full flex items-center justify-between px-4 py-3 rounded-xl border text-sm transition-colors cursor-pointer ${
                      selected
                        ? 'bg-[#23384F] border-[#4D9DFF] text-[#F3F5F7] font-semibold'
                        : 'bg-[#171B21] border-[#334050] text-[#B7C0CA] hover:bg-[#252D38]'
                    }`}
                  >
                    <span>{opt.label}</span>
                    <span
                      className={`w-4 h-4 rounded-full border-2 flex items-center justify-center ${
                        selected ? 'border-[#4D9DFF]' : 'border-[#8C98A7]'
                      }`}
                    >
                      {selected && <span className="w-2 h-2 rounded-full bg-[#4D9DFF]" />}
                    </span>
                  </button>
                );
              })}
            </div>
            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => setShowFontDialog(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] cursor-pointer"
              >
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Reset Settings Confirmation Modal */}
      {showResetDialog && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h3 className="text-lg font-bold text-[#F3F5F7] mb-2">Reset Settings</h3>
            <p className="text-sm text-[#B7C0CA] mb-5">Reset all settings to default?</p>
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowResetDialog(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] cursor-pointer"
              >
                No
              </button>
              <button
                type="button"
                onClick={() => {
                  onResetSettings();
                  setShowResetDialog(false);
                }}
                className="px-4 py-2 text-sm font-semibold bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Yes
              </button>
            </div>
          </div>
        </div>
      )}

      {/* About Py Throw Modal */}
      {showAboutDialog && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-md bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h3 className="text-lg font-bold text-[#F3F5F7] mb-3">About Py Throw</h3>
            <div className="text-sm text-[#B7C0CA] whitespace-pre-line leading-relaxed mb-5">
              {`Py Throw - Python Interpreter

Version: 3.13.1
Developer: Rup's Laboratory

A simple yet powerful Python interpreter that allows you to write, execute, and learn Python programming directly on your device.

Features:
> Real Python code execution
> Syntax highlighting
> Auto-complete suggestions
> Ad-free experience
> No data collection

Learn Python anywhere, anytime!`}
            </div>
            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => setShowAboutDialog(false)}
                className="px-4 py-2 text-sm font-semibold bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                OK
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
