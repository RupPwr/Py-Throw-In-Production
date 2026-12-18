# Py Throw - Offline Python Learning Platform for Android

**Py Throw** is an educational, fully offline Python interpreter and code editor application for Android. It is engineered with high performance, memory efficiency, and privacy at its core.

---

## Educational Purpose & Responsible Use

- **Core Mission**: Py Throw is built solely for educational and learning purposes. It provides students, beginners, and developers with a local sandbox environment to practice writing, understanding, and executing Python code.
- **Lawful & Responsible Use**: Users are required to use the application exclusively for lawful, constructive purposes. The application is never intended, designed, or authorized to cause disruption, harm, unauthorized access, or damage to any system, network, device, or individual.
- **Privacy by Design**: Py Throw is 100% offline. It does not declare or request the `INTERNET` permission, collects zero personal telemetry, and processes all code locally in-process.

---

## Key Features

1. **Integrated Sora Code Editor:**
   - TextMate grammar syntax highlighting for Python.
   - Intelligent auto-completion suggestions.
   - Undo/Redo history stack with toolbar controls.
   - Configurable line numbers and auto-indentation.
   - Character count and dirty state tracking.

2. **Termux Native Terminal Integration:**
   - Embedded `TerminalView` with ANSI escape sequence support and true dark mode terminal aesthetics.
   - Direct native keyboard input support for Python `input()` and interactive programs.
   - Real-time execution status badge and runtime elapsed timer.
   - Play/Pause toolbar toggle (`ic_run` / `ic_pause`) for re-executing or halting execution.
   - One-click copy output to system clipboard.
   - Automatic keyboard focus when waiting for user input.

3. **Chaquopy Python Runtime & Thread Control:**
   - Powered by Chaquopy 17.0.0 with Python 3.13 runtime.
   - Thread-level asynchronous cancellation using `ctypes.pythonapi.PyThreadState_SetAsyncExc`.
   - Multiplexed output stream registry with UUID session tracking to prevent output mixing between runs.
   - Safety checks via `SafeCodeExecutor` for preventing runaway CPU and memory allocations.

4. **Storage & File Management:**
   - Secure directory selection using Android Storage Access Framework (SAF).
   - Asynchronous, buffered file I/O operations on Kotlin Coroutines `Dispatchers.IO`.
   - 2MB file size guard to protect against memory exhaustion.
   - File search, sorting, creation, rename, duplicate, delete, and import support.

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
- **NDK Version:** 28.0.12433566
- **Architecture ABIs:** `arm64-v8a`, `x86_64` (16 KB Page Alignment compliant)
- **Languages:** Kotlin 1.9.24, Java 17, Python 3.13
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
