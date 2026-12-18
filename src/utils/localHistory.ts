import { type DiffLine, type EditorDraft, type HistorySnapshot } from '../types';

const HISTORY_STORAGE_KEY = 'pythrow_local_history_v1';
const DRAFT_STORAGE_KEY = 'pythrow_editor_draft_v1';
const MAX_SNAPSHOTS_PER_FILE = 20;
const MAX_TOTAL_SNAPSHOTS = 80;

function hasLocalStorage(): boolean {
  try {
    return typeof localStorage !== 'undefined' && localStorage !== null;
  } catch {
    return false;
  }
}

export function getHistoryFileKey(isEditingFile: boolean, fileName: string | null): string {
  return isEditingFile && fileName ? `file:${fileName}` : 'scratch:Unknown';
}

function readAllSnapshots(): HistorySnapshot[] {
  if (!hasLocalStorage()) return [];
  try {
    const raw = localStorage.getItem(HISTORY_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as HistorySnapshot[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function writeAllSnapshots(items: HistorySnapshot[]): void {
  if (!hasLocalStorage()) return;
  try {
    localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(items.slice(0, MAX_TOTAL_SNAPSHOTS)));
  } catch {
    // Fallback: prune aggressively if storage quota is tight
    try {
      localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(items.slice(0, 15)));
    } catch {
      // ignore
    }
  }
}

export function getSnapshotsForFile(fileKey: string): HistorySnapshot[] {
  return readAllSnapshots()
    .filter((s) => s.fileKey === fileKey)
    .sort((a, b) => b.timestamp - a.timestamp);
}

export function recordHistorySnapshot(params: {
  fileKey: string;
  fileName: string;
  content: string;
  reason: HistorySnapshot['reason'];
}): HistorySnapshot | null {
  if (!params.content.trim()) return null;

  const existing = readAllSnapshots();
  const sameFile = existing
    .filter((s) => s.fileKey === params.fileKey)
    .sort((a, b) => b.timestamp - a.timestamp);

  // Deduplicate if latest snapshot for this file has identical content
  if (sameFile.length > 0 && sameFile[0].content === params.content && params.reason !== 'manual') {
    return null;
  }

  const now = Date.now();
  const id =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : `snap_${now}_${Math.random().toString(36).slice(2, 8)}`;

  const snapshot: HistorySnapshot = {
    id,
    fileKey: params.fileKey,
    fileName: params.fileName || 'Unknown',
    content: params.content,
    timestamp: now,
    reason: params.reason,
    lineCount: params.content.split(/\r?\n/).length,
  };

  const otherFiles = existing.filter((s) => s.fileKey !== params.fileKey);
  const updatedSameFile = [snapshot, ...sameFile].slice(0, MAX_SNAPSHOTS_PER_FILE);
  const merged = [...updatedSameFile, ...otherFiles].sort((a, b) => b.timestamp - a.timestamp);

  writeAllSnapshots(merged);
  return snapshot;
}

export function clearHistoryForFile(fileKey: string): void {
  const remaining = readAllSnapshots().filter((s) => s.fileKey !== fileKey);
  writeAllSnapshots(remaining);
}

export function saveEditorDraft(draft: EditorDraft): void {
  if (!hasLocalStorage()) return;
  try {
    localStorage.setItem(DRAFT_STORAGE_KEY, JSON.stringify(draft));
  } catch {
    // ignore storage errors
  }
}

export function loadEditorDraft(): EditorDraft | null {
  if (!hasLocalStorage()) return null;
  try {
    const raw = localStorage.getItem(DRAFT_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as EditorDraft;
    if (typeof parsed?.code !== 'string') return null;
    return parsed;
  } catch {
    return null;
  }
}

export function clearEditorDraft(): void {
  if (!hasLocalStorage()) return;
  try {
    localStorage.removeItem(DRAFT_STORAGE_KEY);
  } catch {
    // ignore
  }
}

/**
 * Computes a clean line-by-line LCS diff between oldText and newText.
 * Bounds DP size for very large files (>1500 lines) by falling back to prefix/suffix trim.
 */
export function computeLineDiff(oldText: string, newText: string): DiffLine[] {
  const a = oldText === '' ? [] : oldText.replace(/\r\n?/g, '\n').split('\n');
  const b = newText === '' ? [] : newText.replace(/\r\n?/g, '\n').split('\n');

  let prefix = 0;
  while (prefix < a.length && prefix < b.length && a[prefix] === b[prefix]) {
    prefix++;
  }

  let suffix = 0;
  while (
    suffix < a.length - prefix &&
    suffix < b.length - prefix &&
    a[a.length - 1 - suffix] === b[b.length - 1 - suffix]
  ) {
    suffix++;
  }

  const result: DiffLine[] = [];
  for (let i = 0; i < prefix; i++) {
    result.push({ type: 'equal', text: a[i], oldLine: i + 1, newLine: i + 1 });
  }

  const midA = a.slice(prefix, a.length - suffix);
  const midB = b.slice(prefix, b.length - suffix);

  if (midA.length * midB.length <= 250_000) {
    const m = midA.length;
    const n = midB.length;
    const dp: Uint32Array[] = Array.from({ length: m + 1 }, () => new Uint32Array(n + 1));

    for (let i = m - 1; i >= 0; i--) {
      for (let j = n - 1; j >= 0; j--) {
        if (midA[i] === midB[j]) {
          dp[i][j] = dp[i + 1][j + 1] + 1;
        } else {
          dp[i][j] = dp[i + 1][j] >= dp[i][j + 1] ? dp[i + 1][j] : dp[i][j + 1];
        }
      }
    }

    let i = 0;
    let j = 0;
    while (i < m && j < n) {
      if (midA[i] === midB[j]) {
        result.push({
          type: 'equal',
          text: midA[i],
          oldLine: prefix + i + 1,
          newLine: prefix + j + 1,
        });
        i++;
        j++;
      } else if (dp[i + 1][j] >= dp[i][j + 1]) {
        result.push({ type: 'remove', text: midA[i], oldLine: prefix + i + 1 });
        i++;
      } else {
        result.push({ type: 'add', text: midB[j], newLine: prefix + j + 1 });
        j++;
      }
    }
    while (i < m) {
      result.push({ type: 'remove', text: midA[i], oldLine: prefix + i + 1 });
      i++;
    }
    while (j < n) {
      result.push({ type: 'add', text: midB[j], newLine: prefix + j + 1 });
      j++;
    }
  } else {
    for (let i = 0; i < midA.length; i++) {
      result.push({ type: 'remove', text: midA[i], oldLine: prefix + i + 1 });
    }
    for (let j = 0; j < midB.length; j++) {
      result.push({ type: 'add', text: midB[j], newLine: prefix + j + 1 });
    }
  }

  for (let s = 0; s < suffix; s++) {
    const oldIdx = a.length - suffix + s;
    const newIdx = b.length - suffix + s;
    result.push({
      type: 'equal',
      text: a[oldIdx],
      oldLine: oldIdx + 1,
      newLine: newIdx + 1,
    });
  }

  return result;
}

export function summarizeDiff(diff: DiffLine[]): { added: number; removed: number } {
  let added = 0;
  let removed = 0;
  for (const line of diff) {
    if (line.type === 'add') added++;
    else if (line.type === 'remove') removed++;
  }
  return { added, removed };
}

export function formatSnapshotTime(timestamp: number): string {
  const d = new Date(timestamp);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())} · ${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}
