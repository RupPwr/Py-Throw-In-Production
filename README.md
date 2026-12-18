# Py Throw — Python Interpreter & Code Editor

**Py Throw** is an educational Python interpreter and code editor web application built with React, TypeScript, Tailwind CSS, CodeMirror 6, and an Express + Python 3 execution server.

---

## Features

1. **CodeMirror 6 Python Editor**
   - Custom dark theme matching Py Throw's syntax color palette.
   - Python keyword and built-in auto-completion suggestions.
   - Undo/Redo history stack, character counter, and quick-keys symbol toolbar.
   - Configurable line numbers, auto-indentation, word wrap, and bundled coding fonts (`JetBrains Mono`, `Source Code Pro`, and `Default Monospace`) with bold weight option.

2. **Interactive Python Output Terminal**
   - Real Python 3 code execution streamed live via Server-Sent Events (SSE).
   - Interactive `input()` prompt support directly inside the terminal viewport.
   - Live elapsed execution timer, status indicator, and stop/re-run toggle.
   - Client- and server-side `SafeCodeExecutor` checks to block excessive memory or CPU operations.
   - One-click copy output and clear terminal actions.

3. **Workspace File Manager**
   - Create, open, edit, rename, multi-select, and delete `.py` / `.txt` files stored locally in browser `localStorage`.
   - Import `.py` and `.txt` files from disk (up to 2 MB) with live debounced search and file statistics.

4. **20 Built-in Python Examples**
   - Categorized from Beginner to Advanced with relevance-ranked search and Name/Level sorting.
   - One-click loading directly into the editor.

5. **Onboarding, Settings & Legal Documentation**
   - Splash screen and first-run Terms & Conditions / Privacy Policy acceptance flow.
   - Built-in Privacy Policy, Terms & Conditions, About dialog, and local rating/feedback prompt.

---

## Development

```bash
npm install
npm run dev
```

Runs the Express + Vite server on `http://0.0.0.0:3000`.

### Build & Type Check

```bash
npm run lint
npm run build
```

---

## License & Copyright
© 2026 Rup's Laboratory. All rights reserved.
