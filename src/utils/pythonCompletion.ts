import { type WorkspaceFilePayload } from '../types';
import { extractPythonSymbols } from './pythonSymbols';

export interface CompletionCandidate {
  label: string;
  type: 'keyword' | 'function' | 'class' | 'variable' | 'property' | 'method' | 'module';
  detail?: string;
}

const STDLIB_MEMBERS: Record<string, CompletionCandidate[]> = {
  math: [
    { label: 'sqrt', type: 'function', detail: 'math.sqrt(x)' },
    { label: 'pow', type: 'function', detail: 'math.pow(x, y)' },
    { label: 'floor', type: 'function', detail: 'math.floor(x)' },
    { label: 'ceil', type: 'function', detail: 'math.ceil(x)' },
    { label: 'fabs', type: 'function', detail: 'math.fabs(x)' },
    { label: 'sin', type: 'function', detail: 'math.sin(x)' },
    { label: 'cos', type: 'function', detail: 'math.cos(x)' },
    { label: 'tan', type: 'function', detail: 'math.tan(x)' },
    { label: 'log', type: 'function', detail: 'math.log(x)' },
    { label: 'log10', type: 'function', detail: 'math.log10(x)' },
    { label: 'gcd', type: 'function', detail: 'math.gcd(*integers)' },
    { label: 'factorial', type: 'function', detail: 'math.factorial(n)' },
    { label: 'pi', type: 'variable', detail: '3.141592653589793' },
    { label: 'e', type: 'variable', detail: '2.718281828459045' },
  ],
  random: [
    { label: 'randint', type: 'function', detail: 'random.randint(a, b)' },
    { label: 'randrange', type: 'function', detail: 'random.randrange(start, stop)' },
    { label: 'choice', type: 'function', detail: 'random.choice(seq)' },
    { label: 'shuffle', type: 'function', detail: 'random.shuffle(x)' },
    { label: 'sample', type: 'function', detail: 'random.sample(pop, k)' },
    { label: 'random', type: 'function', detail: 'random.random() -> [0.0, 1.0)' },
    { label: 'uniform', type: 'function', detail: 'random.uniform(a, b)' },
    { label: 'seed', type: 'function', detail: 'random.seed(a=None)' },
  ],
  time: [
    { label: 'time', type: 'function', detail: 'time.time() -> float' },
    { label: 'sleep', type: 'function', detail: 'time.sleep(secs)' },
    { label: 'localtime', type: 'function', detail: 'time.localtime()' },
    { label: 'strftime', type: 'function', detail: 'time.strftime(fmt, t)' },
    { label: 'perf_counter', type: 'function', detail: 'time.perf_counter()' },
  ],
  datetime: [
    { label: 'datetime', type: 'class', detail: 'datetime.datetime' },
    { label: 'date', type: 'class', detail: 'datetime.date' },
    { label: 'time', type: 'class', detail: 'datetime.time' },
    { label: 'timedelta', type: 'class', detail: 'datetime.timedelta' },
    { label: 'timezone', type: 'class', detail: 'datetime.timezone' },
  ],
  json: [
    { label: 'dumps', type: 'function', detail: 'json.dumps(obj)' },
    { label: 'loads', type: 'function', detail: 'json.loads(s)' },
    { label: 'dump', type: 'function', detail: 'json.dump(obj, fp)' },
    { label: 'load', type: 'function', detail: 'json.load(fp)' },
  ],
  os: [
    { label: 'getcwd', type: 'function', detail: 'os.getcwd()' },
    { label: 'listdir', type: 'function', detail: 'os.listdir(path=".")' },
    { label: 'path', type: 'module', detail: 'os.path' },
    { label: 'environ', type: 'variable', detail: 'os.environ' },
    { label: 'makedirs', type: 'function', detail: 'os.makedirs(name, exist_ok=False)' },
  ],
  sys: [
    { label: 'argv', type: 'variable', detail: 'sys.argv' },
    { label: 'version', type: 'variable', detail: 'sys.version' },
    { label: 'exit', type: 'function', detail: 'sys.exit(code=0)' },
    { label: 'path', type: 'variable', detail: 'sys.path' },
    { label: 'stdin', type: 'variable', detail: 'sys.stdin' },
    { label: 'stdout', type: 'variable', detail: 'sys.stdout' },
  ],
  collections: [
    { label: 'Counter', type: 'class', detail: 'collections.Counter' },
    { label: 'defaultdict', type: 'class', detail: 'collections.defaultdict' },
    { label: 'deque', type: 'class', detail: 'collections.deque' },
    { label: 'namedtuple', type: 'function', detail: 'collections.namedtuple' },
  ],
  itertools: [
    { label: 'combinations', type: 'function', detail: 'itertools.combinations(p, r)' },
    { label: 'permutations', type: 'function', detail: 'itertools.permutations(p, r)' },
    { label: 'product', type: 'function', detail: 'itertools.product(*iterables)' },
    { label: 'chain', type: 'function', detail: 'itertools.chain(*iterables)' },
    { label: 'accumulate', type: 'function', detail: 'itertools.accumulate(iterable)' },
  ],
};

const BUILTIN_TYPE_METHODS: CompletionCandidate[] = [
  // str methods
  { label: 'strip', type: 'method', detail: 'str.strip()' },
  { label: 'split', type: 'method', detail: 'str.split(sep=None)' },
  { label: 'join', type: 'method', detail: 'str.join(iterable)' },
  { label: 'replace', type: 'method', detail: 'str.replace(old, new)' },
  { label: 'lower', type: 'method', detail: 'str.lower()' },
  { label: 'upper', type: 'method', detail: 'str.upper()' },
  { label: 'startswith', type: 'method', detail: 'str.startswith(prefix)' },
  { label: 'endswith', type: 'method', detail: 'str.endswith(suffix)' },
  { label: 'format', type: 'method', detail: 'str.format(*args)' },
  // list methods
  { label: 'append', type: 'method', detail: 'list.append(x)' },
  { label: 'extend', type: 'method', detail: 'list.extend(iterable)' },
  { label: 'pop', type: 'method', detail: 'list/dict/set.pop()' },
  { label: 'insert', type: 'method', detail: 'list.insert(i, x)' },
  { label: 'remove', type: 'method', detail: 'list/set.remove(x)' },
  { label: 'sort', type: 'method', detail: 'list.sort(key=None, reverse=False)' },
  { label: 'reverse', type: 'method', detail: 'list.reverse()' },
  // dict methods
  { label: 'keys', type: 'method', detail: 'dict.keys()' },
  { label: 'values', type: 'method', detail: 'dict.values()' },
  { label: 'items', type: 'method', detail: 'dict.items()' },
  { label: 'get', type: 'method', detail: 'dict.get(key, default=None)' },
  { label: 'update', type: 'method', detail: 'dict/set.update(other)' },
  { label: 'clear', type: 'method', detail: 'list/dict/set.clear()' },
  { label: 'copy', type: 'method', detail: 'shallow copy' },
];

/**
 * Resolves context-aware Python completions for dot-expressions (e.g. `math.`, `my_mod.`, `self.`)
 * as well as scope identifiers from the current document and workspace `.py` files.
 */
export function getContextualPythonCompletions(params: {
  code: string;
  beforeCursorLine: string;
  workspaceFiles: WorkspaceFilePayload[];
  baseKeywords: string[];
}): CompletionCandidate[] {
  const { code, beforeCursorLine, workspaceFiles, baseKeywords } = params;

  // Check if user just typed `<identifier>.<partial>`
  const dotMatch = beforeCursorLine.match(/([A-Za-z_][A-Za-z0-9_]*)\.[A-Za-z0-9_]*$/);
  const currentSymbols = extractPythonSymbols(code);

  // Detect aliased imports like `import math as m`
  const importAliases = new Map<string, string>();
  for (const line of code.split(/\r?\n/)) {
    const m = line.trim().match(/^import\s+([A-Za-z0-9_]+)(?:\s+as\s+([A-Za-z0-9_]+))?/);
    if (m) {
      importAliases.set(m[2] || m[1], m[1]);
    }
  }

  if (dotMatch) {
    const target = dotMatch[1];
    const resolvedModule = importAliases.get(target) ?? target;

    // 1. Standard library module members
    if (STDLIB_MEMBERS[resolvedModule]) {
      return STDLIB_MEMBERS[resolvedModule];
    }

    // 2. Workspace local `.py` module symbols
    const localFile = workspaceFiles.find(
      (f) => f.name.endsWith('.py') && f.name.slice(0, -3) === resolvedModule
    );
    if (localFile) {
      const modSymbols = extractPythonSymbols(localFile.content);
      return modSymbols
        .filter((s) => s.kind !== 'method')
        .map((s) => ({
          label: s.name,
          type: s.kind === 'class' ? 'class' : s.kind === 'function' ? 'function' : 'variable',
          detail: s.signature ? `${resolvedModule}.${s.name}${s.signature}` : `${resolvedModule}.${s.name}`,
        }));
    }

    // 3. `self.` -> methods of classes in current file
    if (target === 'self') {
      const methods = currentSymbols.filter((s) => s.kind === 'method');
      if (methods.length > 0) {
        return methods.map((m) => ({
          label: m.name,
          type: 'method',
          detail: `${m.parent}.${m.name}${m.signature ?? ''}`,
        }));
      }
    }

    // 4. ClassName. -> class methods
    const classMethods = currentSymbols.filter(
      (s) => s.kind === 'method' && s.parent === target
    );
    if (classMethods.length > 0) {
      return classMethods.map((m) => ({
        label: m.name,
        type: 'method',
        detail: `${target}.${m.name}${m.signature ?? ''}`,
      }));
    }

    // 5. Fallback: common Python built-in object methods
    return BUILTIN_TYPE_METHODS;
  }

  // Non-dot completion: merge current symbols, local workspace module names, and base keywords
  const seen = new Set<string>();
  const results: CompletionCandidate[] = [];

  for (const sym of currentSymbols) {
    if (!seen.has(sym.name)) {
      seen.add(sym.name);
      results.push({
        label: sym.name,
        type: sym.kind,
        detail: sym.parent ? `${sym.parent}.${sym.name}` : sym.signature,
      });
    }
  }

  for (const modName of Object.keys(STDLIB_MEMBERS)) {
    if (!seen.has(modName)) {
      seen.add(modName);
      results.push({ label: modName, type: 'module', detail: 'stdlib module' });
    }
  }

  for (const wf of workspaceFiles) {
    if (wf.name.endsWith('.py')) {
      const mod = wf.name.slice(0, -3);
      if (!seen.has(mod)) {
        seen.add(mod);
        results.push({ label: mod, type: 'module', detail: `workspace: ${wf.name}` });
      }
    }
  }

  for (const kw of baseKeywords) {
    if (!seen.has(kw)) {
      seen.add(kw);
      results.push({
        label: kw,
        type: /^[A-Z]/.test(kw) ? 'class' : kw.startsWith('__') ? 'property' : 'keyword',
      });
    }
  }

  return results;
}
