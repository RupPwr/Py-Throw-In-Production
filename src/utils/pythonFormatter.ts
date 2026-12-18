/**
 * Deterministic, fast Python code formatter safe for low-end devices.
 * Normalizes line endings, expands leading tabs, strips trailing whitespace,
 * collapses excessive consecutive blank lines (max 2), and ensures a trailing newline.
 */
export function formatPythonCode(code: string, tabSize: 2 | 4 = 4): string {
  if (!code) return '';

  const normalized = code.replace(/\r\n?/g, '\n');
  const lines = normalized.split('\n');
  const spaceIndent = ' '.repeat(tabSize);

  const formattedLines: string[] = [];
  let blankRun = 0;

  for (const rawLine of lines) {
    const trimmedRight = rawLine.replace(/[ \t]+$/g, '');
    if (trimmedRight === '') {
      blankRun += 1;
      if (blankRun <= 2) {
        formattedLines.push('');
      }
      continue;
    }

    blankRun = 0;
    const expandedIndent = trimmedRight.replace(/^[ \t]+/, (leading) =>
      leading.replace(/\t/g, spaceIndent)
    );
    formattedLines.push(expandedIndent);
  }

  // Trim leading/trailing empty lines before adding a single final newline
  while (formattedLines.length > 0 && formattedLines[formattedLines.length - 1] === '') {
    formattedLines.pop();
  }

  if (formattedLines.length === 0) return '';
  return `${formattedLines.join('\n')}\n`;
}
