import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Code2,
  FolderOpen,
  MoreVertical,
  Play,
  Plus,
  Redo2,
  Save,
  Settings,
  Share2,
  Trash2,
  Undo2,
} from 'lucide-react';
import { CodeEditorPane, type CodeEditorHandle } from './components/CodeEditorPane';
import { ExamplesScreen } from './components/ExamplesScreen';
import { FileManagerScreen } from './components/FileManagerScreen';
import { LegalScreen } from './components/LegalScreen';
import { OnboardingScreen } from './components/OnboardingScreen';
import { OutputScreen } from './components/OutputScreen';
import { RatingFeedbackModal } from './components/RatingFeedbackModal';
import { SettingsScreen } from './components/SettingsScreen';
import { SplashScreen } from './components/SplashScreen';
import {
  type EditorSettings,
  type Example,
  type PythonFile,
  type ScreenId,
  type ToastMessage,
} from './types';
import {
  createNewPythonFile,
  generateTimestampFilename,
  savePythonFile,
} from './utils/fileStorage';
import {
  DEFAULT_CODE,
  QUICK_KEY_SYMBOLS,
  isFirstTimeUser,
  loadEditorSettings,
  resetEditorSettings,
  saveEditorSettings,
  setFirstTimeComplete,
} from './utils/preferences';
import {
  flushUsageSession,
  markPromptShown,
  shouldShowRatingDialog,
  startUsageSession,
} from './utils/ratingFeedback';

export const App: React.FC = () => {
  const [screen, setScreen] = useState<ScreenId>('splash');
  const [legalReturnScreen, setLegalReturnScreen] = useState<ScreenId>('settings');
  const [termsReturnScreen, setTermsReturnScreen] = useState<ScreenId>('privacy');

  const [settings, setSettings] = useState<EditorSettings>(() => loadEditorSettings());
  const [code, setCode] = useState<string>(DEFAULT_CODE);
  const [debouncedCharCount, setDebouncedCharCount] = useState<number>(DEFAULT_CODE.length);

  const [isEditingFile, setIsEditingFile] = useState<boolean>(false);
  const [editingFileName, setEditingFileName] = useState<string | null>(null);
  const [lastSavedContent, setLastSavedContent] = useState<string>(DEFAULT_CODE);
  const hasUnsavedChanges = code !== lastSavedContent;

  const [canUndo, setCanUndo] = useState<boolean>(false);
  const [canRedo, setCanRedo] = useState<boolean>(false);

  const [menuOpen, setMenuOpen] = useState<boolean>(false);
  const [showNewFileModal, setShowNewFileModal] = useState<boolean>(false);
  const [newFileInput, setNewFileInput] = useState<string>('');
  const [showClearModal, setShowClearModal] = useState<boolean>(false);
  const [showRatingModal, setShowRatingModal] = useState<boolean>(false);

  const [toast, setToast] = useState<ToastMessage | null>(null);

  const editorRef = useRef<CodeEditorHandle | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((text: string) => {
    if (toastTimerRef.current !== null) {
      window.clearTimeout(toastTimerRef.current);
    }
    const next: ToastMessage = { id: Date.now(), text };
    setToast(next);
    toastTimerRef.current = window.setTimeout(() => {
      setToast((current) => (current?.id === next.id ? null : current));
    }, 2600);
  }, []);

  // Debounce character count (150ms matching MainActivity.kt)
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedCharCount(code.length);
    }, 150);
    return () => window.clearTimeout(timer);
  }, [code]);

  // Usage time tracking for RatingFeedbackManager
  useEffect(() => {
    startUsageSession();
    const handleVisibility = () => {
      if (document.hidden) {
        flushUsageSession();
      } else {
        startUsageSession();
      }
    };
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
      flushUsageSession();
    };
  }, []);

  useEffect(() => {
    if (screen === 'editor' && shouldShowRatingDialog()) {
      markPromptShown();
      setShowRatingModal(true);
    }
  }, [screen]);

  // Close overflow menu on outside click
  useEffect(() => {
    if (!menuOpen) return;
    const handleClickOutside = () => setMenuOpen(false);
    window.addEventListener('click', handleClickOutside);
    return () => window.removeEventListener('click', handleClickOutside);
  }, [menuOpen]);

  const handleSplashComplete = useCallback(() => {
    if (isFirstTimeUser()) {
      setScreen('onboarding');
    } else {
      setScreen('editor');
    }
  }, []);

  const handleAcceptOnboarding = () => {
    setFirstTimeComplete();
    setScreen('editor');
  };

  const handleUpdateSetting = <K extends keyof EditorSettings>(
    key: K,
    value: EditorSettings[K]
  ) => {
    setSettings((prev) => {
      const next = { ...prev, [key]: value };
      saveEditorSettings(next);
      return next;
    });
  };

  const handleResetSettings = () => {
    const defaults = resetEditorSettings();
    setSettings(defaults);
    showToast('Settings reset to default');
  };

  const handleRunCode = () => {
    if (!code.trim()) {
      showToast('Enter Python code first!');
      return;
    }
    setScreen('output');
  };

  const handleSaveCode = () => {
    if (!code) {
      showToast('No code to save!');
      return;
    }

    if (isEditingFile && editingFileName) {
      const res = savePythonFile(editingFileName, code);
      if (res.ok && res.file) {
        setLastSavedContent(code);
        showToast(`File updated: ${res.file.name}`);
      } else {
        showToast(res.error || 'Failed to save code');
      }
      return;
    }

    const generatedName = generateTimestampFilename();
    const res = savePythonFile(generatedName, code);
    if (res.ok && res.file) {
      setIsEditingFile(true);
      setEditingFileName(res.file.name);
      setLastSavedContent(code);
      showToast(`Code saved: ${res.file.name}`);
    } else {
      showToast(res.error || 'Failed to save code');
    }
  };

  const handleCreateNewFile = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newFileInput.trim();
    if (!trimmed) {
      showToast('Filename cannot be empty');
      return;
    }
    const res = createNewPythonFile(trimmed);
    if (res.ok && res.file) {
      setIsEditingFile(true);
      setEditingFileName(res.file.name);
      setCode('');
      setLastSavedContent('');
      setShowNewFileModal(false);
      setNewFileInput('');
      showToast('File created');
    } else {
      showToast(res.error || 'Failed to create file');
    }
  };

  const handleShareCode = async () => {
    if (!code) {
      showToast('No code to share!');
      return;
    }

    if (navigator.share) {
      try {
        await navigator.share({
          title: 'Python Code from Py Throw',
          text: code,
        });
        return;
      } catch (err) {
        if (err instanceof Error && err.name === 'AbortError') return;
      }
    }

    try {
      await navigator.clipboard.writeText(code);
      showToast('Code copied to clipboard for sharing');
    } catch {
      showToast('Unable to share code');
    }
  };

  const handleClearEditorConfirm = () => {
    setCode('');
    setLastSavedContent('');
    setShowClearModal(false);
    showToast('Editor cleared');
  };

  const handleOpenFileFromManager = (file: PythonFile) => {
    setIsEditingFile(true);
    setEditingFileName(file.name);
    setCode(file.content);
    setLastSavedContent(file.content);
    setScreen('editor');
    if (file.content.length > 0) {
      showToast('File loaded');
    }
  };

  const handleLoadExample = (example: Example) => {
    setIsEditingFile(false);
    setEditingFileName(null);
    setCode(example.code);
    setLastSavedContent(example.code);
    setScreen('editor');
  };

  const displayFileName =
    isEditingFile && editingFileName
      ? `${editingFileName}${hasUnsavedChanges ? ' *' : ''}`
      : `Unknown${hasUnsavedChanges ? ' *' : ''}`;

  return (
    <div className="h-screen w-screen overflow-hidden bg-[#101418] text-[#F3F5F7] flex flex-col">
      {screen === 'splash' && <SplashScreen onComplete={handleSplashComplete} />}

      {screen === 'onboarding' && (
        <OnboardingScreen
          onAccept={handleAcceptOnboarding}
          onViewTerms={() => {
            setTermsReturnScreen('onboarding');
            setScreen('terms');
          }}
          onViewPrivacy={() => {
            setLegalReturnScreen('onboarding');
            setScreen('privacy');
          }}
        />
      )}

      {screen === 'editor' && (
        <div className="flex flex-col h-full w-full">
          {/* Top App Bar */}
          <header className="h-14 px-4 flex items-center justify-between gap-4 bg-[#101418] border-b border-[#27313D] shrink-0">
            <div className="text-xl font-bold text-[#B7C0CA] whitespace-nowrap shrink-0">
              Py Throw
            </div>

            <div className="flex-1 min-w-0 text-center px-2">
              <span className="text-[13px] text-[#B7C0CA]/80 truncate block">
                {displayFileName}
              </span>
            </div>

            <div className="flex items-center gap-1 shrink-0 relative">
              <button
                type="button"
                onClick={handleRunCode}
                className="w-11 h-11 flex items-center justify-center rounded-lg text-[#4D9DFF] hover:bg-[#193554]/60 transition-colors cursor-pointer"
                aria-label="Run Code"
                title="Run Code"
              >
                <Play className="w-5 h-5 fill-current" />
              </button>

              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  setMenuOpen((prev) => !prev);
                }}
                className="w-11 h-11 flex items-center justify-center rounded-lg text-[#F3F5F7] hover:bg-[#1E242C] transition-colors cursor-pointer"
                aria-label="More options"
                title="More options"
              >
                <MoreVertical className="w-5 h-5" />
              </button>

              {menuOpen && (
                <div
                  onClick={(e) => e.stopPropagation()}
                  className="absolute right-0 top-12 z-40 w-48 bg-[#1E242C] border border-[#334050] rounded-xl shadow-xl py-1.5"
                >
                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      setNewFileInput('');
                      setShowNewFileModal(true);
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Plus className="w-4 h-4 text-[#B7C0CA]" />
                    <span>New File</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      handleSaveCode();
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Save className="w-4 h-4 text-[#B7C0CA]" />
                    <span>Save Code</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      setShowClearModal(true);
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Trash2 className="w-4 h-4 text-[#B7C0CA]" />
                    <span>Clear Code</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      void handleShareCode();
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Share2 className="w-4 h-4 text-[#B7C0CA]" />
                    <span>Share Code</span>
                  </button>

                  <div className="my-1 border-t border-[#27313D]" />

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      setScreen('files');
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <FolderOpen className="w-4 h-4 text-[#B7C0CA]" />
                    <span>All Files</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      setScreen('examples');
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Code2 className="w-4 h-4 text-[#B7C0CA]" />
                    <span>Examples</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setMenuOpen(false);
                      setScreen('settings');
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2.5 text-sm text-[#F3F5F7] hover:bg-[#252D38] transition-colors cursor-pointer"
                  >
                    <Settings className="w-4 h-4 text-[#B7C0CA]" />
                    <span>Setting</span>
                  </button>
                </div>
              )}
            </div>
          </header>

          {/* Code Editor Surface */}
          <CodeEditorPane
            ref={editorRef}
            value={code}
            settings={settings}
            onChange={setCode}
            onHistoryChange={(u, r) => {
              setCanUndo(u);
              setCanRedo(r);
            }}
          />

          {/* Quick Keys Toolbar */}
          {settings.showQuickKeys && (
            <div className="h-11 bg-[#171C23] border-t border-[#27313D] flex items-center overflow-x-auto px-2 gap-1.5 shrink-0">
              {QUICK_KEY_SYMBOLS.map((symbol) => (
                <button
                  key={symbol}
                  type="button"
                  onMouseDown={(e) => e.preventDefault()}
                  onClick={() => editorRef.current?.insertSymbol(symbol)}
                  className="min-w-[38px] h-8 px-2.5 rounded-lg bg-[#212833] border border-[#2F3846] hover:bg-[#2a3342] active:bg-[#23384F] font-mono text-sm text-[#B7C0CA] hover:text-[#F3F5F7] flex items-center justify-center shrink-0 transition-colors cursor-pointer"
                >
                  {symbol}
                </button>
              ))}
            </div>
          )}

          {/* Bottom Status & Undo/Redo Bar */}
          <footer className="h-12 px-4 bg-[#171B21] border-t border-[#27313D] flex items-center justify-between shrink-0">
            <span className="text-xs text-[#B7C0CA] tabular-nums">
              {debouncedCharCount} characters
            </span>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => {
                  if (!canUndo) {
                    showToast('Nothing to undo');
                  } else {
                    editorRef.current?.undo();
                  }
                }}
                className={`w-11 h-11 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#1E242C] transition-opacity cursor-pointer ${
                  canUndo ? 'opacity-100' : 'opacity-40'
                }`}
                aria-label="Undo"
                title="Undo"
              >
                <Undo2 className="w-5 h-5" />
              </button>

              <button
                type="button"
                onClick={() => {
                  if (!canRedo) {
                    showToast('Nothing to redo');
                  } else {
                    editorRef.current?.redo();
                  }
                }}
                className={`w-11 h-11 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#1E242C] transition-opacity cursor-pointer ${
                  canRedo ? 'opacity-100' : 'opacity-40'
                }`}
                aria-label="Redo"
                title="Redo"
              >
                <Redo2 className="w-5 h-5" />
              </button>
            </div>
          </footer>
        </div>
      )}

      {screen === 'output' && (
        <OutputScreen
          code={code}
          fileName={editingFileName || 'Unknown'}
          showExecutionTime={settings.showExecutionTime}
          onBack={() => setScreen('editor')}
          onToast={showToast}
        />
      )}

      {screen === 'files' && (
        <FileManagerScreen
          onBack={() => setScreen('editor')}
          onOpenFile={handleOpenFileFromManager}
          onToast={showToast}
        />
      )}

      {screen === 'examples' && (
        <ExamplesScreen
          onBack={() => setScreen('editor')}
          onLoadExample={handleLoadExample}
        />
      )}

      {screen === 'settings' && (
        <SettingsScreen
          settings={settings}
          onUpdateSetting={handleUpdateSetting}
          onResetSettings={handleResetSettings}
          onOpenPrivacyPolicy={() => {
            setLegalReturnScreen('settings');
            setScreen('privacy');
          }}
          onBack={() => setScreen('editor')}
        />
      )}

      {screen === 'privacy' && (
        <LegalScreen
          mode="privacy"
          onBack={() => setScreen(legalReturnScreen)}
          onViewTerms={() => {
            setTermsReturnScreen('privacy');
            setScreen('terms');
          }}
        />
      )}

      {screen === 'terms' && (
        <LegalScreen mode="terms" onBack={() => setScreen(termsReturnScreen)} />
      )}

      {/* New File Modal from Editor Menu */}
      {showNewFileModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <form
            onSubmit={handleCreateNewFile}
            className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6"
          >
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-1">New File</h2>
            <p className="text-sm text-[#B7C0CA] mb-4">Enter filename (without .py)</p>
            <input
              type="text"
              autoFocus
              value={newFileInput}
              onChange={(e) => setNewFileInput(e.target.value)}
              placeholder="Enter filename"
              className="w-full h-11 px-3 rounded-lg bg-[#171B21] border border-[#334050] text-sm text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none focus:border-[#4D9DFF] mb-5"
            />
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowNewFileModal(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="px-4 py-2 text-sm font-semibold bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Create
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Clear Editor Confirmation Modal */}
      {showClearModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-2">Clear Editor?</h2>
            <p className="text-sm text-[#B7C0CA] mb-5">
              Are you sure you want to clear all code?
            </p>
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowClearModal(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] cursor-pointer"
              >
                No
              </button>
              <button
                type="button"
                onClick={handleClearEditorConfirm}
                className="px-4 py-2 text-sm font-semibold bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Yes
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Rating & Feedback Modal (after 15 min usage) */}
      {showRatingModal && (
        <RatingFeedbackModal
          onClose={() => setShowRatingModal(false)}
          onToast={showToast}
        />
      )}

      {/* Toast Notification */}
      {toast && (
        <div
          key={toast.id}
          role="status"
          aria-live="polite"
          className="fixed bottom-16 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-xl bg-[#1E242C] border border-[#334050] text-xs font-medium text-[#F3F5F7] shadow-xl whitespace-nowrap"
        >
          {toast.text}
        </div>
      )}
    </div>
  );
};

export default App;
