import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  CheckSquare,
  FileCode2,
  FolderOpen,
  MoreVertical,
  Plus,
  RefreshCw,
  Search,
  Square,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { type PythonFile } from '../types';
import {
  MAX_FILE_SIZE_FOR_EDITOR,
  createNewPythonFile,
  deleteAllPythonFiles,
  deleteMultiplePythonFiles,
  deletePythonFile,
  formatFileSize,
  formatLastModified,
  getAllPythonFiles,
  importExternalFile,
  renamePythonFile,
} from '../utils/fileStorage';

interface FileManagerScreenProps {
  onBack: () => void;
  onOpenFile: (file: PythonFile) => void;
  onToast: (message: string) => void;
}

export const FileManagerScreen: React.FC<FileManagerScreenProps> = ({
  onBack,
  onOpenFile,
  onToast,
}) => {
  const [allFiles, setAllFiles] = useState<PythonFile[]>([]);
  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());
  const [openMenuId, setOpenMenuId] = useState<string | null>(null);

  const [showNewDialog, setShowNewDialog] = useState(false);
  const [newFileName, setNewFileName] = useState('');

  const [renameTarget, setRenameTarget] = useState<PythonFile | null>(null);
  const [renameValue, setRenameValue] = useState('');

  const [deleteTarget, setDeleteTarget] = useState<PythonFile | null>(null);
  const [showDeleteSelectedConfirm, setShowDeleteSelectedConfirm] = useState(false);
  const [showDeleteAllConfirm, setShowDeleteAllConfirm] = useState(false);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const longPressTimerRef = useRef<number | null>(null);

  const refreshFiles = () => {
    const loaded = getAllPythonFiles();
    setAllFiles(loaded);
    setSelectedIds(new Set());
  };

  useEffect(() => {
    refreshFiles();
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    if (!openMenuId) return;
    const handleOutside = () => setOpenMenuId(null);
    window.addEventListener('click', handleOutside);
    return () => window.removeEventListener('click', handleOutside);
  }, [openMenuId]);

  const visibleFiles = useMemo(() => {
    const q = debouncedQuery.trim().toLowerCase();
    if (!q) return allFiles;
    return allFiles.filter((f) => f.name.toLowerCase().includes(q));
  }, [allFiles, debouncedQuery]);

  const isSelectionMode = selectedIds.size > 0;

  const totalSizeKb = useMemo(() => {
    return visibleFiles.reduce((acc, f) => acc + Math.floor(f.sizeBytes / 1024), 0);
  }, [visibleFiles]);

  const toggleSelection = (id: string) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  };

  const handleOpen = (file: PythonFile) => {
    if (file.sizeBytes > MAX_FILE_SIZE_FOR_EDITOR) {
      onToast('File size too large');
      return;
    }
    onOpenFile(file);
  };

  const handleCreateFile = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newFileName.trim();
    if (!trimmed) {
      onToast('Filename cannot be empty');
      return;
    }
    const res = createNewPythonFile(trimmed);
    if (res.ok && res.file) {
      setShowNewDialog(false);
      setNewFileName('');
      onToast(`File created: ${res.file.name}`);
      refreshFiles();
      onOpenFile(res.file);
    } else {
      onToast(res.error || 'Failed to create file');
    }
  };

  const handleRenameSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!renameTarget) return;
    const trimmed = renameValue.trim();
    if (!trimmed) {
      onToast('Filename cannot be empty');
      return;
    }
    const res = renamePythonFile(renameTarget.name, trimmed);
    if (res.ok) {
      onToast('File renamed');
      setRenameTarget(null);
      setRenameValue('');
      refreshFiles();
    } else {
      onToast(res.error || 'Failed to rename file');
    }
  };

  const handleDeleteSingle = () => {
    if (!deleteTarget) return;
    if (deletePythonFile(deleteTarget.name)) {
      onToast('File deleted');
      setDeleteTarget(null);
      refreshFiles();
    } else {
      onToast('Failed to delete file');
    }
  };

  const handleDeleteSelected = () => {
    const count = deleteMultiplePythonFiles(selectedIds);
    setShowDeleteSelectedConfirm(false);
    refreshFiles();
    onToast(`${count} file(s) deleted`);
  };

  const handleDeleteAll = () => {
    deleteAllPythonFiles();
    setShowDeleteAllConfirm(false);
    refreshFiles();
    onToast('All files deleted');
  };

  const handleFileImportChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    if (file.size > MAX_FILE_SIZE_FOR_EDITOR) {
      onToast('File size too large');
      return;
    }

    try {
      const text = await file.text();
      const res = importExternalFile(file.name, text);
      if (res.ok) {
        onToast('File imported successfully');
        refreshFiles();
      } else {
        onToast(res.error || 'Failed to import file');
      }
    } catch {
      onToast('Error importing file');
    }
  };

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
        <h1 className="text-lg font-bold text-[#B7C0CA] truncate">File Manager</h1>
      </header>

      {/* Main Content Container */}
      <div className="flex-1 min-h-0 flex flex-col max-w-4xl w-full mx-auto px-3 sm:px-6 pt-3">
        {/* Search Bar */}
        <div className="flex items-center bg-[#171B21] border border-[#334050] rounded-xl px-3 h-12 shrink-0">
          <Search className="w-5 h-5 text-[#8C98A7] mr-2.5 shrink-0" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Search files..."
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

        {/* File Stats Row */}
        <div className="grid grid-cols-2 gap-3 my-3 shrink-0">
          <div className="bg-[#171B21] border border-[#27313D] rounded-xl py-2.5 px-3 text-center">
            <div className="text-xs font-bold text-[#8C98A7] mb-0.5">Files</div>
            <div className="text-sm font-bold text-[#F3F5F7] tabular-nums">
              {isSelectionMode ? `${selectedIds.size} Selected` : `${visibleFiles.length} Files`}
            </div>
          </div>
          <div className="bg-[#171B21] border border-[#27313D] rounded-xl py-2.5 px-3 text-center">
            <div className="text-xs font-bold text-[#8C98A7] mb-0.5">Size</div>
            <div className="text-sm font-bold text-[#F3F5F7] tabular-nums">{totalSizeKb} KB</div>
          </div>
        </div>

        {/* File List / Empty State */}
        <div className="flex-1 min-h-0 overflow-y-auto pb-4">
          {visibleFiles.length === 0 ? (
            <div className="h-full flex flex-col items-center justify-center text-center py-12 px-4">
              <div className="w-16 h-16 rounded-2xl bg-[#171B21] border border-[#27313D] flex items-center justify-center mb-4">
                <FolderOpen className="w-8 h-8 text-[#4D9DFF]" />
              </div>
              <p className="text-base font-bold text-[#F3F5F7] mb-1.5">No Python Files Found</p>
              <p className="text-sm text-[#8C98A7]">Create a new file or import one</p>
            </div>
          ) : (
            <div className="space-y-2.5">
              {visibleFiles.map((file) => {
                const isSelected = selectedIds.has(file.id);
                return (
                  <div
                    key={file.id}
                    onMouseDown={() => {
                      longPressTimerRef.current = window.setTimeout(() => {
                        toggleSelection(file.id);
                      }, 450);
                    }}
                    onMouseUp={() => {
                      if (longPressTimerRef.current) {
                        clearTimeout(longPressTimerRef.current);
                        longPressTimerRef.current = null;
                      }
                    }}
                    onMouseLeave={() => {
                      if (longPressTimerRef.current) {
                        clearTimeout(longPressTimerRef.current);
                        longPressTimerRef.current = null;
                      }
                    }}
                    className={`relative flex items-center gap-3 p-4 rounded-xl border transition-colors ${
                      isSelected
                        ? 'bg-[#23384F] border-[#4D9DFF]'
                        : 'bg-[#171B21] border-[#334050] hover:border-[#4D9DFF]/50'
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => toggleSelection(file.id)}
                      className="w-8 h-8 flex items-center justify-center rounded-md text-[#8C98A7] hover:text-[#F3F5F7] shrink-0 cursor-pointer"
                      aria-label={isSelected ? 'Deselect file' : 'Select file'}
                    >
                      {isSelected ? (
                        <CheckSquare className="w-5 h-5 text-[#4D9DFF]" />
                      ) : (
                        <Square className="w-5 h-5" />
                      )}
                    </button>

                    <div
                      onClick={() => (isSelectionMode ? toggleSelection(file.id) : handleOpen(file))}
                      className="flex-1 min-w-0 cursor-pointer"
                    >
                      <div className="flex items-center gap-2 mb-1">
                        <FileCode2 className="w-4 h-4 text-[#4D9DFF] shrink-0" />
                        <span className="text-sm font-bold text-[#F3F5F7] truncate">
                          {file.name}
                        </span>
                      </div>
                      <div className="text-xs text-[#8C98A7] tabular-nums truncate">
                        {formatFileSize(file.sizeBytes)} · {formatLastModified(file.lastModified)}
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => (isSelectionMode ? toggleSelection(file.id) : handleOpen(file))}
                      className="px-3.5 h-9 rounded-md bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      Open
                    </button>

                    <div className="relative">
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          if (isSelectionMode) {
                            toggleSelection(file.id);
                          } else {
                            setOpenMenuId(openMenuId === file.id ? null : file.id);
                          }
                        }}
                        className="w-9 h-9 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] transition-colors cursor-pointer"
                        aria-label="More options"
                      >
                        <MoreVertical className="w-4 h-4" />
                      </button>

                      {openMenuId === file.id && (
                        <div
                          onClick={(e) => e.stopPropagation()}
                          className="absolute right-0 top-10 z-30 w-36 bg-[#1E242C] border border-[#334050] rounded-xl shadow-lg py-1"
                        >
                          <button
                            type="button"
                            onClick={() => {
                              setOpenMenuId(null);
                              handleOpen(file);
                            }}
                            className="w-full text-left px-3.5 py-2 text-xs text-[#F3F5F7] hover:bg-[#252D38] cursor-pointer"
                          >
                            Open
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setOpenMenuId(null);
                              handleOpen(file);
                            }}
                            className="w-full text-left px-3.5 py-2 text-xs text-[#F3F5F7] hover:bg-[#252D38] cursor-pointer"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setOpenMenuId(null);
                              setRenameTarget(file);
                              setRenameValue(file.name.replace(/\.py$/i, ''));
                            }}
                            className="w-full text-left px-3.5 py-2 text-xs text-[#F3F5F7] hover:bg-[#252D38] cursor-pointer"
                          >
                            Rename
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setOpenMenuId(null);
                              setDeleteTarget(file);
                            }}
                            className="w-full text-left px-3.5 py-2 text-xs text-[#E06767] hover:bg-[#252D38] cursor-pointer"
                          >
                            Delete
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Bottom Navigation Bar */}
      <input
        ref={fileInputRef}
        type="file"
        accept=".py,.txt,text/plain,text/x-python"
        onChange={handleFileImportChange}
        className="hidden"
      />
      <footer className="bg-[#1E242C] border-t border-[#27313D] shrink-0">
        <div className="max-w-4xl mx-auto grid grid-cols-4 h-14">
          <button
            type="button"
            onClick={() => {
              setNewFileName('');
              setShowNewDialog(true);
            }}
            className="flex flex-col items-center justify-center gap-0.5 hover:bg-[#252D38] transition-colors cursor-pointer"
          >
            <Plus className="w-5 h-5 text-[#4D9DFF]" />
            <span className="text-[11px] font-bold text-[#F3F5F7] whitespace-nowrap">New File</span>
          </button>

          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="flex flex-col items-center justify-center gap-0.5 hover:bg-[#252D38] transition-colors cursor-pointer"
          >
            <Upload className="w-5 h-5 text-[#B7C0CA]" />
            <span className="text-[11px] font-bold text-[#B7C0CA] whitespace-nowrap">Import</span>
          </button>

          <button
            type="button"
            onClick={() => {
              refreshFiles();
              onToast('Files refreshed');
            }}
            className="flex flex-col items-center justify-center gap-0.5 hover:bg-[#252D38] transition-colors cursor-pointer"
          >
            <RefreshCw className="w-5 h-5 text-[#B7C0CA]" />
            <span className="text-[11px] font-bold text-[#B7C0CA] whitespace-nowrap">Refresh</span>
          </button>

          <button
            type="button"
            onClick={() => {
              if (isSelectionMode) {
                setShowDeleteSelectedConfirm(true);
              } else if (visibleFiles.length === 0) {
                onToast('No files to delete');
              } else {
                setShowDeleteAllConfirm(true);
              }
            }}
            className="flex flex-col items-center justify-center gap-0.5 hover:bg-[#252D38] transition-colors cursor-pointer"
          >
            <Trash2 className="w-5 h-5 text-[#E06767]" />
            <span className="text-[11px] font-bold text-[#E06767] whitespace-nowrap">
              {isSelectionMode ? `Delete (${selectedIds.size})` : 'Delete All'}
            </span>
          </button>
        </div>
      </footer>

      {/* New File Modal */}
      {showNewDialog && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <form
            onSubmit={handleCreateFile}
            className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6"
          >
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-1">New File</h2>
            <p className="text-sm text-[#B7C0CA] mb-4">Enter filename (without .py)</p>
            <input
              type="text"
              autoFocus
              value={newFileName}
              onChange={(e) => setNewFileName(e.target.value)}
              placeholder="Enter filename"
              className="w-full h-11 px-3 rounded-lg bg-[#171B21] border border-[#334050] text-sm text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none focus:border-[#4D9DFF] mb-5"
            />
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowNewDialog(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] rounded-lg cursor-pointer"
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

      {/* Rename Modal */}
      {renameTarget && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <form
            onSubmit={handleRenameSubmit}
            className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6"
          >
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-1">Rename File</h2>
            <p className="text-sm text-[#B7C0CA] mb-4">Enter new name</p>
            <input
              type="text"
              autoFocus
              value={renameValue}
              onChange={(e) => setRenameValue(e.target.value)}
              placeholder="filename"
              className="w-full h-11 px-3 rounded-lg bg-[#171B21] border border-[#334050] text-sm text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none focus:border-[#4D9DFF] mb-5"
            />
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setRenameTarget(null)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="px-4 py-2 text-sm font-semibold bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Rename
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Delete Single Confirmation */}
      {deleteTarget && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-2">Delete File</h2>
            <p className="text-sm text-[#B7C0CA] mb-5">Delete {deleteTarget.name}?</p>
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDeleteSingle}
                className="px-4 py-2 text-sm font-semibold bg-[#E06767] hover:bg-[#c85555] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Delete
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Delete Selected Confirmation */}
      {showDeleteSelectedConfirm && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-2">Delete Selected Files</h2>
            <p className="text-sm text-[#B7C0CA] mb-5">
              Delete {selectedIds.size} selected file(s)?
            </p>
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowDeleteSelectedConfirm(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDeleteSelected}
                className="px-4 py-2 text-sm font-semibold bg-[#E06767] hover:bg-[#c85555] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Delete
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Delete All Confirmation */}
      {showDeleteAllConfirm && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-2xl p-6">
            <h2 className="text-lg font-bold text-[#F3F5F7] mb-2">Delete All</h2>
            <p className="text-sm text-[#B7C0CA] mb-5">Delete all Python files?</p>
            <div className="flex justify-end gap-3">
              <button
                type="button"
                onClick={() => setShowDeleteAllConfirm(false)}
                className="px-4 py-2 text-sm font-medium text-[#B7C0CA] hover:text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDeleteAll}
                className="px-4 py-2 text-sm font-semibold bg-[#E06767] hover:bg-[#c85555] text-[#F3F5F7] rounded-lg cursor-pointer"
              >
                Delete
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
