import React, { useState } from 'react';
import { FileCode2, FilePlus2, FolderOpen, X } from 'lucide-react';
import { type PythonFile } from '../types';
import { formatFileSize } from '../utils/fileStorage';

interface WorkspaceExplorerDrawerProps {
  files: PythonFile[];
  activeFileName: string | null;
  linkedImports: string[];
  onSelectFile: (file: PythonFile) => void;
  onCreateFile: (rawName: string) => boolean;
  onOpenFullManager: () => void;
  onClose: () => void;
}

export const WorkspaceExplorerDrawer: React.FC<WorkspaceExplorerDrawerProps> = ({
  files,
  activeFileName,
  linkedImports,
  onSelectFile,
  onCreateFile,
  onOpenFullManager,
  onClose,
}) => {
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState('');

  const handleSubmitNew = (e: React.FormEvent) => {
    e.preventDefault();
    const ok = onCreateFile(newName);
    if (ok) {
      setNewName('');
      setCreating(false);
    }
  };

  return (
    <aside
      aria-label="Project Explorer"
      className="w-full sm:w-64 bg-[#13181E] border-b sm:border-b-0 sm:border-r border-[#27313D] flex flex-col max-h-44 sm:max-h-none shrink-0"
    >
      <div className="h-11 px-3 flex items-center justify-between border-b border-[#27313D] bg-[#171C23] shrink-0">
        <div className="flex items-center gap-2">
          <h2 className="text-xs font-bold text-[#F3F5F7]">Project Files</h2>
          <span className="text-xs text-[#8C98A7] tabular-nums">{files.length}</span>
        </div>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => {
              setCreating((prev) => !prev);
              setNewName('');
            }}
            aria-label="New project file"
            title="New Workspace File"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#66C8FF] hover:bg-[#252D38] cursor-pointer"
          >
            <FilePlus2 className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onOpenFullManager}
            aria-label="Open file manager"
            title="Open Full File Manager"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
          >
            <FolderOpen className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close project explorer"
            className="w-8 h-8 flex items-center justify-center rounded-lg text-[#B7C0CA] hover:bg-[#252D38] hover:text-[#F3F5F7] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      {creating && (
        <form onSubmit={handleSubmitNew} className="p-2 border-b border-[#27313D] flex gap-1.5">
          <input
            type="text"
            autoFocus
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="module_name.py"
            aria-label="New module filename"
            className="flex-1 min-w-0 h-8 px-2.5 rounded-lg bg-[#101418] border border-[#334050] focus:border-[#4D9DFF] text-xs text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none"
          />
          <button
            type="submit"
            className="h-8 px-2.5 rounded-lg bg-[#4D9DFF] hover:bg-[#2E7FE3] text-xs font-semibold text-[#F3F5F7] cursor-pointer shrink-0"
          >
            Add
          </button>
        </form>
      )}

      <div className="flex-1 overflow-y-auto p-1.5 space-y-0.5">
        {files.length === 0 ? (
          <div className="px-3 py-6 text-center space-y-2">
            <p className="text-xs text-[#8C98A7]">
              No saved modules yet. Create files here to import them between scripts.
            </p>
            <button
              type="button"
              onClick={() => setCreating(true)}
              className="px-3 py-1.5 rounded-lg bg-[#252D38] hover:bg-[#334050] text-xs font-semibold text-[#F3F5F7] cursor-pointer"
            >
              Create First File
            </button>
          </div>
        ) : (
          files.map((file) => {
            const isActive = activeFileName === file.name;
            const modName = file.name.endsWith('.py') ? file.name.slice(0, -3) : '';
            const isImported = Boolean(modName && linkedImports.includes(modName));

            return (
              <button
                key={file.id}
                type="button"
                onClick={() => onSelectFile(file)}
                className={`w-full px-2.5 py-2 rounded-lg flex items-center justify-between gap-2 text-left transition-colors cursor-pointer ${
                  isActive
                    ? 'bg-[#193554] text-[#F3F5F7]'
                    : 'hover:bg-[#1E242C] text-[#F3F5F7]'
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <FileCode2
                    className={`w-4 h-4 shrink-0 ${
                      isActive ? 'text-[#66C8FF]' : 'text-[#8C98A7]'
                    }`}
                  />
                  <div className="min-w-0">
                    <div className="text-xs font-mono truncate">{file.name}</div>
                    <div className="text-[11px] text-[#8C98A7] tabular-nums">
                      {formatFileSize(file.sizeBytes)}
                      {isImported ? ' · imported' : ''}
                    </div>
                  </div>
                </div>
              </button>
            );
          })
        )}
      </div>
    </aside>
  );
};
