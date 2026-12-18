import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildWorkspaceExecutionFiles,
  detectLocalImports,
  sanitizeWorkspaceFilename,
} from './workspace';
import { getContextualPythonCompletions } from './pythonCompletion';

test('sanitizeWorkspaceFilename prevents path traversal and ensures safe extensions', () => {
  assert.equal(sanitizeWorkspaceFilename('helpers'), 'helpers.py');
  assert.equal(sanitizeWorkspaceFilename('notes.txt'), 'notes.txt');
  assert.equal(sanitizeWorkspaceFilename('../etc/passwd'), 'passwd.py');
  assert.equal(sanitizeWorkspaceFilename('.hidden'), null);
  assert.equal(sanitizeWorkspaceFilename('..'), null);
  assert.equal(sanitizeWorkspaceFilename('bad;name.py'), null);
});

test('buildWorkspaceExecutionFiles overrides stale saved entry with live editor buffer', () => {
  const { entryFileName, workspaceFiles } = buildWorkspaceExecutionFiles({
    savedFiles: [
      { id: '1', name: 'main.py', content: 'old', lastModified: 1, sizeBytes: 3 },
      { id: '2', name: 'utils.py', content: 'def add(a,b): return a+b', lastModified: 2, sizeBytes: 24 },
    ],
    activeFileName: 'main.py',
    activeCode: 'import utils\nprint(utils.add(2, 3))',
  });

  assert.equal(entryFileName, 'main.py');
  assert.equal(workspaceFiles.length, 2);
  const mainFile = workspaceFiles.find((f) => f.name === 'main.py');
  assert.equal(mainFile?.content, 'import utils\nprint(utils.add(2, 3))');
});

test('detectLocalImports identifies imported workspace python modules', () => {
  const deps = detectLocalImports(
    'import math\nimport utils as u\nfrom models import User\n',
    [
      { id: '1', name: 'utils.py', content: '', lastModified: 1, sizeBytes: 0 },
      { id: '2', name: 'models.py', content: '', lastModified: 2, sizeBytes: 0 },
    ]
  );
  assert.deepEqual(deps, ['utils', 'models']);
});

test('getContextualPythonCompletions resolves stdlib, alias, workspace module, and self. completions', () => {
  const mathDot = getContextualPythonCompletions({
    code: 'import math as m\n',
    beforeCursorLine: 'res = m.',
    workspaceFiles: [],
    baseKeywords: ['print'],
  });
  assert.equal(mathDot.some((c) => c.label === 'sqrt'), true);

  const localModDot = getContextualPythonCompletions({
    code: 'import calc\n',
    beforeCursorLine: 'calc.',
    workspaceFiles: [{ name: 'calc.py', content: 'def multiply(a, b):\n    return a * b\n' }],
    baseKeywords: ['print'],
  });
  assert.equal(localModDot.some((c) => c.label === 'multiply'), true);

  const selfDot = getContextualPythonCompletions({
    code: 'class Box:\n    def area(self):\n        return self.',
    beforeCursorLine: '        return self.',
    workspaceFiles: [],
    baseKeywords: ['print'],
  });
  assert.equal(selfDot.some((c) => c.label === 'area'), true);
});
