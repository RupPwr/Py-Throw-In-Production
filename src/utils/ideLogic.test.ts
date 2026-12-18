import test from 'node:test';
import assert from 'node:assert/strict';
import { extractPythonSymbols } from './pythonSymbols';
import { formatPythonCode } from './pythonFormatter';
import { computeLineDiff, summarizeDiff } from './localHistory';
import { validateCode, findSafetyDiagnostics } from './safeCodeExecutor';
import { clampFontSize, MIN_FONT_SIZE, MAX_FONT_SIZE } from './preferences';

test('extractPythonSymbols parses classes, methods, functions, and top-level constants while ignoring docstrings', () => {
  const sample = `
MAX_RETRIES = 3

class Calculator(Base):
    """
    def fake_inside_docstring():
        pass
    """
    def add(self, a, b):
        return a + b

    async def fetch(self):
        return 1

def helper_fn(x: int):
    # def commented_out():
    return x * 2
`;

  const symbols = extractPythonSymbols(sample);
  assert.deepEqual(
    symbols.map((s) => ({ name: s.name, kind: s.kind, parent: s.parent, line: s.line })),
    [
      { name: 'MAX_RETRIES', kind: 'variable', parent: undefined, line: 2 },
      { name: 'Calculator', kind: 'class', parent: undefined, line: 4 },
      { name: 'add', kind: 'method', parent: 'Calculator', line: 9 },
      { name: 'fetch', kind: 'method', parent: 'Calculator', line: 12 },
      { name: 'helper_fn', kind: 'function', parent: undefined, line: 15 },
    ]
  );
});

test('formatPythonCode normalizes tabs, trailing spaces, and excessive blank lines', () => {
  const messy = 'def greet():   \r\n\tprint("hi")\t \r\n\r\n\r\n\r\nprint(1)  ';
  const formatted = formatPythonCode(messy, 4);
  assert.equal(formatted, 'def greet():\n    print("hi")\n\n\nprint(1)\n');
});

test('computeLineDiff and summarizeDiff accurately track additions, removals, and unchanged lines', () => {
  const oldCode = 'a = 1\nb = 2\nc = 3';
  const newCode = 'a = 1\nb = 20\nc = 3\nd = 4';
  const diff = computeLineDiff(oldCode, newCode);
  const summary = summarizeDiff(diff);

  assert.equal(summary.added, 2);
  assert.equal(summary.removed, 1);
  assert.equal(diff.some((l) => l.type === 'remove' && l.text === 'b = 2'), true);
  assert.equal(diff.some((l) => l.type === 'add' && l.text === 'b = 20'), true);
  assert.equal(diff.some((l) => l.type === 'add' && l.text === 'd = 4'), true);
});

test('SafeCodeExecutor 2.0 allows normal Python and blocks overflow expressions including pow() and comments-safe', () => {
  assert.equal(validateCode('x = 2 ** 16\nprint(pow(2, 10))').isValid, true);
  assert.equal(validateCode('# 10 ** 9999999 is just a comment\nprint("ok")').isValid, true);

  const powBlocked = validateCode('x = pow(10, 500000)');
  assert.equal(powBlocked.isValid, false);
  assert.equal(powBlocked.line, 1);

  const nestedExpBlocked = findSafetyDiagnostics('a = 1\nb = 10 ** (10 ** 5)');
  assert.equal(nestedExpBlocked.length, 1);
  assert.equal(nestedExpBlocked[0].line, 2);
  assert.equal(nestedExpBlocked[0].code, 'SAFE001');

  const listBlocked = validateCode('arr = [0] * (10 ** 8)');
  assert.equal(listBlocked.isValid, false);
});

test('clampFontSize bounds editor font size safely', () => {
  assert.equal(clampFontSize(5), MIN_FONT_SIZE);
  assert.equal(clampFontSize(99), MAX_FONT_SIZE);
  assert.equal(clampFontSize(16.4), 16);
  assert.equal(clampFontSize(Number.NaN), 14);
});
