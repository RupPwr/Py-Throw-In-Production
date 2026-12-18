import { type PythonFile } from '../types';

const FILES_STORAGE_KEY = 'pythrow_files_v1';
export const MAX_FILE_SIZE_FOR_EDITOR = 2 * 1024 * 1024; // 2 MB guard matching FileUtils.kt

function byteLength(text: string): number {
  return new TextEncoder().encode(text).length;
}

function readStore(): PythonFile[] {
  try {
    const raw = localStorage.getItem(FILES_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as PythonFile[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function writeStore(files: PythonFile[]): void {
  localStorage.setItem(FILES_STORAGE_KEY, JSON.stringify(files));
}

export function getAllPythonFiles(): PythonFile[] {
  return readStore().sort((a, b) => b.lastModified - a.lastModified);
}

export function getFileByName(name: string): PythonFile | undefined {
  return readStore().find((f) => f.name === name);
}

export function savePythonFile(fileName: string, content: string): { ok: boolean; file?: PythonFile; error?: string } {
  const normalized = fileName.trim();
  if (!normalized) return { ok: false, error: 'Filename cannot be empty' };
  const finalName = normalized.endsWith('.py') || normalized.endsWith('.txt') ? normalized : `${normalized}.py`;
  const size = byteLength(content);
  if (size > MAX_FILE_SIZE_FOR_EDITOR) {
    return { ok: false, error: 'File size too large' };
  }

  const files = readStore();
  const existingIdx = files.findIndex((f) => f.name === finalName);
  const now = Date.now();

  if (existingIdx >= 0) {
    const updated: PythonFile = {
      ...files[existingIdx],
      content,
      lastModified: now,
      sizeBytes: size,
    };
    files[existingIdx] = updated;
    writeStore(files);
    return { ok: true, file: updated };
  }

  const created: PythonFile = {
    id: crypto.randomUUID ? crypto.randomUUID() : `file_${now}_${Math.random().toString(36).slice(2)}`,
    name: finalName,
    content,
    lastModified: now,
    sizeBytes: size,
  };
  files.unshift(created);
  writeStore(files);
  return { ok: true, file: created };
}

export function createNewPythonFile(fileName: string): { ok: boolean; file?: PythonFile; error?: string } {
  const normalized = fileName.trim();
  if (!normalized) return { ok: false, error: 'Filename cannot be empty' };
  const fullName = normalized.endsWith('.py') ? normalized : `${normalized}.py`;

  const files = readStore();
  if (files.some((f) => f.name.toLowerCase() === fullName.toLowerCase())) {
    return { ok: false, error: 'File already exists!' };
  }

  return savePythonFile(fullName, '');
}

export function renamePythonFile(oldName: string, newName: string): { ok: boolean; error?: string } {
  const trimmed = newName.trim();
  if (!trimmed) return { ok: false, error: 'Filename cannot be empty' };
  const finalNewName = trimmed.endsWith('.py') ? trimmed : `${trimmed}.py`;

  const files = readStore();
  const idx = files.findIndex((f) => f.name === oldName);
  if (idx < 0) return { ok: false, error: 'File not found' };

  if (files.some((f, i) => i !== idx && f.name.toLowerCase() === finalNewName.toLowerCase())) {
    return { ok: false, error: 'File already exists!' };
  }

  files[idx] = {
    ...files[idx],
    name: finalNewName,
    lastModified: Date.now(),
  };
  writeStore(files);
  return { ok: true };
}

export function deletePythonFile(fileName: string): boolean {
  const files = readStore();
  const next = files.filter((f) => f.name !== fileName);
  if (next.length === files.length) return false;
  writeStore(next);
  return true;
}

export function deleteMultiplePythonFiles(ids: Set<string>): number {
  const files = readStore();
  const next = files.filter((f) => !ids.has(f.id));
  const deleted = files.length - next.length;
  writeStore(next);
  return deleted;
}

export function deleteAllPythonFiles(): boolean {
  writeStore([]);
  return true;
}

export function importExternalFile(fileName: string, content: string): { ok: boolean; file?: PythonFile; error?: string } {
  const ext = fileName.includes('.') ? fileName.split('.').pop()?.toLowerCase() ?? '' : '';
  if (ext !== 'py' && ext !== 'txt') {
    return { ok: false, error: 'Only .txt and .py files allowed' };
  }
  if (byteLength(content) > MAX_FILE_SIZE_FOR_EDITOR) {
    return { ok: false, error: 'File size too large' };
  }

  const files = readStore();
  let finalName = fileName;
  if (files.some((f) => f.name === finalName)) {
    const baseName = fileName.slice(0, fileName.lastIndexOf('.'));
    finalName = `${baseName}_${Date.now()}.${ext}`;
  }
  return savePythonFile(finalName, content);
}

export function formatFileSize(bytes: number): string {
  if (bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(2)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function formatLastModified(timestamp: number): string {
  try {
    const d = new Date(timestamp);
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  } catch {
    return 'Unknown';
  }
}

export function generateTimestampFilename(): string {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `code_${d.getFullYear()}_${pad(d.getMonth() + 1)}_${pad(d.getDate())}_${pad(d.getHours())}_${pad(d.getMinutes())}.py`;
}
