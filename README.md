# Py Throw - Offline Python Learning Platform for Android

**Py Throw** is an educational, fully offline Python interpreter and code editor application for Android. It is engineered with high performance, memory efficiency, and privacy at its core.

---

## Educational Purpose & Responsible Use

- **Core Mission**: Py Throw is built solely for educational and learning purposes. It provides students, beginners, and developers with a local sandbox environment to practice writing, understanding, and executing Python code.
- **Lawful & Responsible Use**: Users are required to use the application exclusively for lawful, constructive purposes. The application is never intended, designed, or authorized to cause disruption, harm, unauthorized access, or damage to any system, network, device, or individual.
- **Privacy by Design**: Py Throw is 100% offline. It does not declare or request the `INTERNET` permission, collects zero personal telemetry, and processes all code locally in-process.

---

## Key Features

1. **Integrated Sora Code Editor & Smart Tooling:**
   - TextMate grammar syntax highlighting, customizable coding fonts (Monospace, JetBrains Mono, Source Code Pro), and quick symbol bar.
   - Live AST diagnostics, dot-completion suggestions, code snippets, PEP 8 formatting, and symbol rename.
   - Find & Replace bar, Go-To Line, Structure Outline, Code Metrics, and Offline Packages Explorer.
   - Auto-saved active workspace session across app restarts plus Local History snapshots.

2. **Termux Native Terminal, REPL & Profiler:**
   - Embedded `TerminalView` with ANSI escape sequence support, interactive `input()`, and interactive Python REPL.
   - Real-time execution status badge, runtime elapsed timer, Run with CLI Arguments, and Play/Pause execution control.
   - Runtime Variable Explorer and cProfile / memory profiler output inspection.

3. **Chaquopy Python Runtime & Thread Control:**
   - Powered by Chaquopy with Python 3.14 offline runtime.
   - Thread-level asynchronous cancellation using `ctypes.pythonapi.PyThreadState_SetAsyncExc`.
   - Multiplexed output stream registry with UUID session tracking to prevent output mixing between runs.
   - Safety checks via `SafeCodeExecutor` for preventing runaway CPU and memory allocations.

4. **Storage & File Management:**
   - Secure directory selection using Android Storage Access Framework (SAF), with a direct empty-state folder picker prompt.
   - Asynchronous, buffered file I/O operations on Kotlin Coroutines `Dispatchers.IO`.
   - 2MB file size guard to protect against memory exhaustion.
   - File search, sorting, creation, rename, duplicate, multi-select delete, and import support.

5. **20+ Built-in Python Learning Examples:**
   - Categorized from Beginner to Advanced with tag-based relevance search.
   - Direct loading into the editor.

6. **100% Privacy & Security:**
   - Zero internet permissions required (`android.permission.INTERNET` is not declared).
   - No tracking, telemetry, or third-party ad SDKs.
   - All code is executed locally in-process on the user's device.

---

## Technical Specifications

- **Min SDK:** 24 (Android 7.0 Nougat)
- **Target / Compile SDK:** 36 (Android 15 / 16)
- **Architecture ABIs:** `arm64-v8a`, `x86_64` (16 KB Page Alignment compliant)
- **Languages:** Kotlin, Java 17, Python 3.14
- **Primary Dependencies:**
  - `io.github.Rosemoe.sora-editor:editor:0.23.6`
  - `com.github.Termux.termux-app:terminal-view:v0.118.0`
  - `com.chaquo.python:target:17.0.0`
  - `com.google.android.material:material:1.13.0-alpha06`
  - `androidx.core:core-ktx:1.13.1`

---

## Building the Project

### Debug Build
```bash
./gradlew assembleDebug
```

### Release Build
```bash
./gradlew assembleRelease
```

### Running Unit Tests
```bash
./gradlew testDebugUnitTest
```

---

## License & Copyright
© 2026 Rup's Laboratory. All rights reserved.
