import express, { type Request, type Response } from 'express';
import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = 3000;
const HOST = '0.0.0.0';
const DEFAULT_TIMEOUT_SECONDS = 120;
const MAX_OUTPUT_CHARS = 500_000;

interface DangerousPattern {
  regex: RegExp;
  message: string;
}

const DANGEROUS_PATTERNS: DangerousPattern[] = [
  { regex: /(\d+)\s*\*\*\s*(\d{6,})/i, message: 'Exponent too large (>100000)' },
  { regex: /(\d{4,})\s*\*\*\s*(\d{4,})/i, message: 'Both base and exponent too large' },
  { regex: /\[.*\]\s*\*\s*(\d{8,})/i, message: 'List memory allocation too large' },
  { regex: /".*"\s*\*\s*(\d{8,})/i, message: 'String memory allocation too large' },
  { regex: /\d{10000,}/i, message: 'Number literal too large (>10,000 digits)' },
];

function validatePythonCode(code: string): { isValid: boolean; errorMessage: string } {
  if (!code.trim()) {
    return { isValid: true, errorMessage: '' };
  }
  for (const pattern of DANGEROUS_PATTERNS) {
    if (pattern.regex.test(code)) {
      return {
        isValid: false,
        errorMessage:
          `Code Blocked - Potential Memory / CPU Overflow!\n\n` +
          `Reason: ${pattern.message}\n\n` +
          `This calculation is excessively large and may exhaust device RAM.`,
      };
    }
  }
  return { isValid: true, errorMessage: '' };
}

const PYTHON_RUNNER_SCRIPT = `
import builtins
import sys
import traceback

SENTINEL = "__PYTHROW_INPUT_WAIT__"

def _pythrow_input(prompt=""):
    if prompt:
        sys.stdout.write(str(prompt))
        sys.stdout.flush()
    sys.stderr.write(f"\\n{SENTINEL}\\n")
    sys.stderr.flush()
    line = sys.stdin.readline()
    if line == "":
        raise EOFError("EOF when reading a line")
    return line.rstrip("\\r\\n")

builtins.input = _pythrow_input

code_path = sys.argv[1]
try:
    with open(code_path, "r", encoding="utf-8") as f:
        source = f.read()
    code_obj = compile(source, "<string>", "exec")
    namespace = {
        "__builtins__": __builtins__,
        "__name__": "__main__",
        "__doc__": None,
        "__package__": None,
    }
    exec(code_obj, namespace)
except KeyboardInterrupt:
    sys.stdout.write("\\n[Execution cancelled]\\n")
    sys.stdout.flush()
    sys.exit(130)
except SystemExit as e:
    code_val = e.code if e.code is not None else 0
    if isinstance(code_val, int):
        if code_val != 0:
            sys.stdout.write(f"\\n[Process exited with code {code_val}]\\n")
            sys.stdout.flush()
        sys.exit(code_val)
    else:
        sys.stderr.write(str(code_val) + "\\n")
        sys.stderr.flush()
        sys.exit(1)
except BaseException:
    traceback.print_exc()
    sys.exit(1)
`;

interface ExecutionSession {
  id: string;
  code: string;
  timeoutSeconds: number;
  status: 'pending' | 'running' | 'completed' | 'error' | 'cancelled' | 'timeout';
  process: ChildProcessWithoutNullStreams | null;
  tempCodeFile: string | null;
  tempRunnerFile: string | null;
  timeoutHandle: NodeJS.Timeout | null;
  sseRes: Response | null;
  outputChars: number;
  waitingForInput: boolean;
  cancelled: boolean;
  timedOut: boolean;
}

const sessions = new Map<string, ExecutionSession>();

function sendSseEvent(res: Response | null, event: string, data: unknown): void {
  if (!res || res.writableEnded) return;
  try {
    res.write(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`);
  } catch {
    // Ignore closed socket writes
  }
}

function cleanupSessionFiles(session: ExecutionSession): void {
  if (session.timeoutHandle) {
    clearTimeout(session.timeoutHandle);
    session.timeoutHandle = null;
  }
  for (const filePath of [session.tempCodeFile, session.tempRunnerFile]) {
    if (filePath) {
      fs.promises.unlink(filePath).catch(() => {});
    }
  }
  session.tempCodeFile = null;
  session.tempRunnerFile = null;
}

function terminateSession(session: ExecutionSession, reason: 'cancelled' | 'timeout'): void {
  if (reason === 'cancelled') {
    session.cancelled = true;
    session.status = 'cancelled';
  } else {
    session.timedOut = true;
    session.status = 'timeout';
  }
  session.waitingForInput = false;

  const child = session.process;
  if (child && !child.killed) {
    try {
      child.kill('SIGINT');
    } catch {
      // ignore
    }
    setTimeout(() => {
      if (!child.killed) {
        try {
          child.kill('SIGKILL');
        } catch {
          // ignore
        }
      }
    }, 150);
  }
}

function startSessionProcess(session: ExecutionSession): void {
  if (session.status !== 'pending') return;
  session.status = 'running';

  const tmpDir = os.tmpdir();
  const codeFile = path.join(tmpDir, `pythrow_code_${session.id}.py`);
  const runnerFile = path.join(tmpDir, `pythrow_runner_${session.id}.py`);
  session.tempCodeFile = codeFile;
  session.tempRunnerFile = runnerFile;

  try {
    fs.writeFileSync(codeFile, session.code, 'utf-8');
    fs.writeFileSync(runnerFile, PYTHON_RUNNER_SCRIPT, 'utf-8');
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Failed to prepare execution files';
    sendSseEvent(session.sseRes, 'output', { text: `\nExecution Error: ${message}\n` });
    sendSseEvent(session.sseRes, 'done', { status: 'error', error: message });
    session.sseRes?.end();
    cleanupSessionFiles(session);
    sessions.delete(session.id);
    return;
  }

  const child = spawn('python3', ['-u', runnerFile, codeFile], {
    stdio: ['pipe', 'pipe', 'pipe'],
    env: {
      ...process.env,
      PYTHONIOENCODING: 'utf-8',
      PYTHONUNBUFFERED: '1',
    },
  });

  session.process = child;
  let hadErrorOutput = false;
  let stderrRemainder = '';

  session.timeoutHandle = setTimeout(() => {
    if (session.status === 'running') {
      sendSseEvent(session.sseRes, 'output', {
        text: `\n\n[TIMEOUT: Execution exceeded ${session.timeoutSeconds}s]\n`,
      });
      terminateSession(session, 'timeout');
    }
  }, session.timeoutSeconds * 1000);

  const emitOutput = (chunkText: string) => {
    if (!chunkText || session.cancelled) return;
    if (session.outputChars >= MAX_OUTPUT_CHARS) return;

    const remaining = MAX_OUTPUT_CHARS - session.outputChars;
    const bounded = chunkText.length > remaining ? chunkText.slice(0, remaining) : chunkText;
    session.outputChars += bounded.length;

    sendSseEvent(session.sseRes, 'output', { text: bounded });
    if (session.outputChars >= MAX_OUTPUT_CHARS) {
      sendSseEvent(session.sseRes, 'output', {
        text: '\n[Output truncated: 500,000 character limit reached]\n',
      });
      terminateSession(session, 'cancelled');
    }
  };

  child.stdout.on('data', (data: Buffer) => {
    emitOutput(data.toString('utf-8'));
  });

  child.stderr.on('data', (data: Buffer) => {
    const text = stderrRemainder + data.toString('utf-8');
    const sentinel = '__PYTHROW_INPUT_WAIT__';

    if (text.includes(sentinel)) {
      const parts = text.split(sentinel);
      const lastPart = parts.pop() ?? '';
      for (const part of parts) {
        const cleaned = part.replace(/^\r?\n|\r?\n$/g, '');
        if (cleaned) {
          hadErrorOutput = true;
          emitOutput(cleaned + '\n');
        }
      }
      session.waitingForInput = true;
      sendSseEvent(session.sseRes, 'waiting_input', { prompt: '' });
      stderrRemainder = lastPart.replace(/^\r?\n/, '');
      if (stderrRemainder) {
        hadErrorOutput = true;
        emitOutput(stderrRemainder);
        stderrRemainder = '';
      }
    } else if (sentinel.startsWith(text.trim()) && text.trim().length > 0) {
      stderrRemainder = text;
    } else {
      stderrRemainder = '';
      if (text) {
        hadErrorOutput = true;
        emitOutput(text);
      }
    }
  });

  child.on('error', (err) => {
    const message = err.message || 'Failed to start Python 3 runtime';
    sendSseEvent(session.sseRes, 'output', { text: `\nExecution Error: ${message}\n` });
    session.status = 'error';
    sendSseEvent(session.sseRes, 'done', { status: 'error', error: message });
    session.sseRes?.end();
    cleanupSessionFiles(session);
    sessions.delete(session.id);
  });

  child.on('close', (exitCode) => {
    if (stderrRemainder.trim() && stderrRemainder.trim() !== '__PYTHROW_INPUT_WAIT__') {
      hadErrorOutput = true;
      emitOutput(stderrRemainder);
    }

    let finalStatus: ExecutionSession['status'] = 'completed';
    if (session.timedOut) {
      finalStatus = 'timeout';
    } else if (session.cancelled) {
      finalStatus = 'cancelled';
    } else if (exitCode !== 0 || hadErrorOutput) {
      finalStatus = 'error';
    }

    session.status = finalStatus;
    session.waitingForInput = false;

    sendSseEvent(session.sseRes, 'done', {
      status: finalStatus,
      error: finalStatus === 'error' ? 'Execution error' : finalStatus === 'timeout' ? 'Timeout' : null,
    });
    session.sseRes?.end();
    cleanupSessionFiles(session);
    sessions.delete(session.id);
  });
}

async function bootstrap(): Promise<void> {
  const app = express();
  app.use(express.json({ limit: '3mb' }));

  app.get('/api/health', (_req: Request, res: Response) => {
    res.json({ ok: true, runtime: 'Python 3' });
  });

  app.post('/api/execute', (req: Request, res: Response) => {
    const code = typeof req.body?.code === 'string' ? req.body.code : '';
    const timeoutSeconds =
      typeof req.body?.timeoutSeconds === 'number' && req.body.timeoutSeconds > 0
        ? Math.min(req.body.timeoutSeconds, 300)
        : DEFAULT_TIMEOUT_SECONDS;

    if (!code.trim()) {
      res.status(400).json({ error: 'No Python code provided to execute' });
      return;
    }

    const validation = validatePythonCode(code);
    if (!validation.isValid) {
      res.status(400).json({ error: validation.errorMessage, validationError: true });
      return;
    }

    const sessionId = crypto.randomUUID();
    const session: ExecutionSession = {
      id: sessionId,
      code,
      timeoutSeconds,
      status: 'pending',
      process: null,
      tempCodeFile: null,
      tempRunnerFile: null,
      timeoutHandle: null,
      sseRes: null,
      outputChars: 0,
      waitingForInput: false,
      cancelled: false,
      timedOut: false,
    };

    sessions.set(sessionId, session);
    res.json({ sessionId });
  });

  app.get('/api/stream/:sessionId', (req: Request, res: Response) => {
    const sessionId = String(req.params.sessionId || '');
    const session = sessions.get(sessionId);

    if (!session) {
      res.status(404).json({ error: 'Execution session not found' });
      return;
    }

    res.setHeader('Content-Type', 'text/event-stream');
    res.setHeader('Cache-Control', 'no-cache, no-transform');
    res.setHeader('Connection', 'keep-alive');
    res.flushHeaders?.();

    session.sseRes = res;

    req.on('close', () => {
      if (session.status === 'running') {
        terminateSession(session, 'cancelled');
      }
    });

    startSessionProcess(session);
  });

  app.post('/api/input', (req: Request, res: Response) => {
    const sessionId = typeof req.body?.sessionId === 'string' ? req.body.sessionId : '';
    const input = typeof req.body?.input === 'string' ? req.body.input : '';

    const session = sessions.get(sessionId);
    if (!session || !session.process || session.cancelled) {
      res.status(404).json({ error: 'Active session not found' });
      return;
    }

    session.waitingForInput = false;
    try {
      session.process.stdin.write(`${input}\n`);
      res.json({ ok: true });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to send input';
      res.status(500).json({ error: msg });
    }
  });

  app.post('/api/cancel', (req: Request, res: Response) => {
    const sessionId = typeof req.body?.sessionId === 'string' ? req.body.sessionId : '';
    const session = sessions.get(sessionId);

    if (session) {
      if (session.status === 'running') {
        sendSseEvent(session.sseRes, 'output', { text: '\n[Execution cancelled]\n' });
      }
      terminateSession(session, 'cancelled');
    }
    res.json({ ok: true });
  });

  const isProd = process.env.NODE_ENV === 'production';

  if (!isProd) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req: Request, res: Response) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, HOST, () => {
    console.log(`Py Throw server running on http://${HOST}:${PORT}`);
  });
}

bootstrap().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
