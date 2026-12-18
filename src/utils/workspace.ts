import { type PythonFile, type WorkspaceFilePayload } from '../types';

const SAFE_FILENAME_REGEX = /^[A-Za-z0-9_.\- ]+$/;

/**
 * Sanitizes a user-supplied filename to prevent path traversal or hidden system names.
 * Returns null if the filename cannot be made safe.
 */
export function sanitizeWorkspaceFilename(rawName: string): string | null {
  const base = rawName.replace(/\\/g, '/').split('/').pop()?.trim() ?? '';
  if (!base || base === '.' || base === '..' || base.startsWith('.')) {
    return null;
  }
  if (!SAFE_FILENAME_REGEX.test(base)) {
    return null;
  }
  if (!base.endsWith('.py') && !base.endsWith('.txt')) {
    return `${base}.py`;
  }
  return base;
}

/**
 * Builds a deduplicated array of workspace files for multi-file Python execution,
 * ensuring the currently active editor buffer overrides any stale saved copy of the active file.
 */
export function buildWorkspaceExecutionFiles(params: {
  savedFiles: PythonFile[];
  activeFileName: string | null;
  activeCode: string;
}): { entryFileName: string; workspaceFiles: WorkspaceFilePayload[] } {
  const sanitizedActive = params.activeFileName
    ? sanitizeWorkspaceFilename(params.activeFileName)
    : null;
  const entryFileName = sanitizedActive || 'main.py';

  const fileMap = new Map<string, string>();
  for (const file of params.savedFiles) {
    const safeName = sanitizeWorkspaceFilename(file.name);
    if (safeName && fileMap.size < 40) {
      fileMap.set(safeName, file.content);
    }
  }

  // Active editor content always wins for the active entry file
  fileMap.set(entryFileName, params.activeCode);

  const workspaceFiles: WorkspaceFilePayload[] = Array.from(fileMap.entries()).map(
    ([name, content]) => ({ name, content })
  );

  return { entryFileName, workspaceFiles };
}

/**
 * Extracts local module names imported in `code` that match saved workspace `.py` files.
 */
export function detectLocalImports(code: string, savedFiles: PythonFile[]): string[] {
  const availableModules = new Set(
    savedFiles
      .filter((f) => f.name.endsWith('.py'))
      .map((f) => f.name.slice(0, -3))
  );

  const matched = new Set<string>();
  const lines = code.split(/\r?\n/);

  for (const line of lines) {
    const trimmed = line.trim();
    const impMatch = trimmed.match(/^import\s+([A-Za-z0-9_,\s]+)$/);
    if (impMatch) {
      for (const part of impMatch[1].split(',')) {
        const mod = part.trim().split(/\s+as\s+/)[0].trim();
        if (availableModules.has(mod)) matched.add(mod);
      }
      continue;
    }

    const fromMatch = trimmed.match(/^from\s+([A-Za-z0-9_]+)\s+import\s+/);
    if (fromMatch && availableModules.has(fromMatch[1])) {
      matched.add(fromMatch[1]);
    }
  }

  return Array.from(matched);
}
