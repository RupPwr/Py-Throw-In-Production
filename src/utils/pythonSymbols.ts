import { type PythonSymbol } from '../types';

/**
 * Pure, fast offline extractor for Python code structure (classes, functions, methods, constants).
 * Respects multi-line strings and comments to avoid false positives inside docstrings.
 */
export function extractPythonSymbols(code: string): PythonSymbol[] {
  if (!code || !code.trim()) return [];

  const lines = code.split(/\r?\n/);
  const symbols: PythonSymbol[] = [];

  let inTripleQuote: '"""' | "'''" | null = null;
  let currentClass: { name: string; indent: number } | null = null;

  for (let i = 0; i < lines.length; i++) {
    const rawLine = lines[i];
    const lineNumber = i + 1;

    // Handle multi-line triple-quoted strings / docstrings
    if (inTripleQuote) {
      const closeIdx = rawLine.indexOf(inTripleQuote);
      if (closeIdx !== -1) {
        inTripleQuote = null;
      }
      continue;
    }

    const stripped = rawLine.trim();
    if (!stripped || stripped.startsWith('#')) continue;

    // Track triple quotes opening on this line without closing on the same line
    for (const q of ['"""', "'''"] as const) {
      const first = rawLine.indexOf(q);
      if (first !== -1) {
        const second = rawLine.indexOf(q, first + 3);
        if (second === -1) {
          inTripleQuote = q;
        }
        break;
      }
    }
    if (inTripleQuote) continue;

    const indentMatch = rawLine.match(/^(\s*)/);
    const indent = indentMatch ? indentMatch[1].replace(/\t/g, '    ').length : 0;

    if (currentClass && indent <= currentClass.indent && !stripped.startsWith('@')) {
      currentClass = null;
    }

    const classMatch = rawLine.match(/^(\s*)class\s+([A-Za-z_][A-Za-z0-9_]*)\s*(\([^)]*\))?\s*:/);
    if (classMatch) {
      const name = classMatch[2];
      const signature = classMatch[3] ? classMatch[3].trim() : undefined;
      symbols.push({
        name,
        kind: 'class',
        line: lineNumber,
        signature,
      });
      currentClass = { name, indent };
      continue;
    }

    const defMatch = rawLine.match(
      /^(\s*)(?:async\s+)?def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)?/
    );
    if (defMatch) {
      const name = defMatch[2];
      const params = (defMatch[3] ?? '').trim();
      const isMethod = currentClass !== null && indent > currentClass.indent;
      symbols.push({
        name,
        kind: isMethod ? 'method' : 'function',
        line: lineNumber,
        parent: isMethod ? currentClass?.name : undefined,
        signature: `(${params})`,
      });
      continue;
    }

    // Top-level constants or module-level variables (indent === 0)
    if (indent === 0) {
      const assignMatch = rawLine.match(
        /^([A-Za-z_][A-Za-z0-9_]*)\s*(?::[^=]+)?=\s*(.+)$/
      );
      if (assignMatch) {
        const name = assignMatch[1];
        // Include UPPER_CASE constants or non-underscore top-level bindings (skip __name__ etc.)
        if (!name.startsWith('__')) {
          symbols.push({
            name,
            kind: 'variable',
            line: lineNumber,
          });
        }
      }
    }
  }

  return symbols;
}
