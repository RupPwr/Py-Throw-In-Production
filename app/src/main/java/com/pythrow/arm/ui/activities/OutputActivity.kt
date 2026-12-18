package com.pythrow.arm.ui.activities

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import android.content.Intent
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pythrow.arm.R
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.databinding.ActivityOutputBinding
import org.json.JSONArray
import com.pythrow.arm.utils.PreferencesManager
import com.pythrow.arm.utils.PythonExecutor
import com.pythrow.arm.utils.SafeCodeExecutor
import com.pythrow.arm.utils.TerminalOutputCallback
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class OutputActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOutputBinding
    private lateinit var terminalView: TerminalView
    private var terminalSession: TerminalSession? = null

    private var terminalTextSize = DEFAULT_TERMINAL_TEXT_SIZE
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    private var code: String = ""
    private var fileName: String = "Unknown"
    private var workspaceDir: String? = null
    private var scriptArgs: String? = null
    private var profileRun: Boolean = false
    private var runtimeMaxQueuedBytes: Int = MAX_QUEUED_BYTES
    private var runtimeMaxAccumulatedChars: Int = MAX_ACCUMULATED_BUFFER_SIZE
    private var currentSessionId: String = ""
    private var latestVariablesJson: String = "[]"
    private var detectedErrorLine: Int? = null
    private var isExecuting = false
    private var isWaitingForInput = false
    private val lineInputBuffer = StringBuilder()

    private var executionJob: Job? = null
    private var timerJob: Job? = null
    private var executionStartTimeMs: Long = 0L

    private val executionTimeoutSeconds = 120
    private val outputLock = Any()
    private val accumulatedOutputBuffer = StringBuilder()

    // 60 FPS Live Output Frame-Budgeted Queue & Dispatcher
    private val mainHandler = Handler(Looper.getMainLooper())
    private val outputQueue = ConcurrentLinkedQueue<ByteArray>()
    private val queuedBytesCount = AtomicInteger(0)
    private val isFrameCallbackScheduled = AtomicBoolean(false)

    private val frameCallback = Choreographer.FrameCallback {
        processQueuedOutputFrame()
    }

    companion object {
        private const val TAG = "OutputActivity"
        private const val ANSI_CLEAR_SCREEN = "\u001b[2J\u001b[H"

        private const val DEFAULT_TERMINAL_TEXT_SIZE = 26f
        private const val MIN_TERMINAL_TEXT_SIZE = 14f
        private const val MAX_TERMINAL_TEXT_SIZE = 60f

        // 60 FPS frame budget: 10ms per frame to process output (leaving headroom for UI rendering & inputs)
        private const val FRAME_BUDGET_NANOS = 10_000_000L // 10ms

        // Bounded memory protection
        private const val MAX_QUEUED_BYTES = 8 * 1024 * 1024 // 8 MB max queue memory
        private const val MAX_ACCUMULATED_BUFFER_SIZE = 5 * 1024 * 1024 // 5 MB max clipboard memory

        // Status Colors & Badges
        private const val COLOR_RUNNING_TEXT = 0xFF66C8FF.toInt()
        private const val COLOR_RUNNING_BG = 0xFF193554.toInt()

        private const val COLOR_SUCCESS_TEXT = 0xFF98D982.toInt()
        private const val COLOR_SUCCESS_BG = 0xFF183D2B.toInt()

        private const val COLOR_WARNING_TEXT = 0xFFFFA657.toInt()
        private const val COLOR_WARNING_BG = 0xFF3E2C14.toInt()

        private const val COLOR_ERROR_TEXT = 0xFFFF7B72.toInt()
        private const val COLOR_ERROR_BG = 0xFF492526.toInt()

        private const val COLOR_IDLE_TEXT = 0xFFB7C0CA.toInt()
        private const val COLOR_IDLE_BG = 0xFF252D38.toInt()
    }

    private val outputCallback = object : TerminalOutputCallback {
        override fun write(text: String) {
            if (!isFinishing && !isDestroyed) {
                writeToTerminal(text)
            }
        }

        override fun onWaitingForInput(prompt: String) {
            if (!isFinishing && !isDestroyed) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && isExecuting) {
                        isWaitingForInput = true
                        synchronized(lineInputBuffer) {
                            lineInputBuffer.setLength(0)
                        }
                        updateStatusBadge("Waiting for input", COLOR_WARNING_TEXT, COLOR_WARNING_BG)
                        showSoftKeyboard()
                    }
                }
            }
        }
    }

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            scheduleFrameProcessing()
        }

        override fun onTitleChanged(changedSession: TerminalSession) {}

        override fun onSessionFinished(finishedSession: TerminalSession) {}

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            copyTextToClipboard(text)
        }

        override fun onPasteTextFromClipboard(session: TerminalSession) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = clipboard?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this@OutputActivity).toString()
                if (isWaitingForInput && isExecuting) {
                    synchronized(lineInputBuffer) {
                        lineInputBuffer.append(text)
                    }
                    writeToTerminal(text)
                }
            }
        }

        override fun onBell(session: TerminalSession) {}

        override fun onColorsChanged(session: TerminalSession) {}

        override fun onTerminalCursorStateChange(state: Boolean) {}

        override fun getTerminalCursorStyle(): Int? = null

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {}

        override fun logDebug(tag: String, message: String) {}

        override fun logVerbose(tag: String, message: String) {}

        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "Stack trace", e)
        }
    }

    private val viewClient = object : TerminalViewClient {
        override fun onScale(scale: Float): Float = scale

        override fun onSingleTapUp(e: MotionEvent) {
            terminalView.requestFocus()
            if (isWaitingForInput && isExecuting) {
                showSoftKeyboard()
            } else {
                terminalView.showContextMenu()
            }
        }

        override fun shouldBackButtonBeMappedToEscape(): Boolean = false

        override fun shouldEnforceCharBasedInput(): Boolean = false

        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

        override fun isTerminalViewSelected(): Boolean = true

        override fun copyModeChanged(copyMode: Boolean) {}

        override fun onKeyDown(keyCode: Int, e: KeyEvent, currentSession: TerminalSession?): Boolean {
            if (isWaitingForInput && isExecuting && e.action == KeyEvent.ACTION_DOWN) {
                when (keyCode) {
                    KeyEvent.KEYCODE_ENTER -> {
                        submitTerminalInput()
                        return true
                    }
                    KeyEvent.KEYCODE_DEL -> {
                        handleTerminalBackspace()
                        return true
                    }
                    else -> {
                        val unicodeChar = e.unicodeChar
                        if (unicodeChar > 0 && unicodeChar != 10 && unicodeChar != 13) {
                            val charStr = unicodeChar.toChar().toString()
                            handleTerminalCharacter(charStr)
                            return true
                        }
                    }
                }
            }
            return false
        }

        override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false

        override fun onLongPress(event: MotionEvent): Boolean = false

        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, currentSession: TerminalSession?): Boolean {
            if (isWaitingForInput && isExecuting) {
                when (codePoint) {
                    10, 13 -> { // Enter
                        submitTerminalInput()
                        return true
                    }
                    8, 127 -> { // Backspace
                        handleTerminalBackspace()
                        return true
                    }
                    else -> {
                        if (codePoint >= 32) {
                            val charStr = String(Character.toChars(codePoint))
                            handleTerminalCharacter(charStr)
                            return true
                        }
                    }
                }
            }
            return false
        }

        override fun readControlKey(): Boolean = false

        override fun readAltKey(): Boolean = false

        override fun readShiftKey(): Boolean = false

        override fun readFnKey(): Boolean = false

        override fun onEmulatorSet() {
            scheduleFrameProcessing()
        }

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {}

        override fun logDebug(tag: String, message: String) {}

        override fun logVerbose(tag: String, message: String) {}

        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "Stack trace", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOutputBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Robust edge-to-edge window insets handling for Pixel and modern devices
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )

            binding.toolbar.setPadding(
                systemInsets.left,
                systemInsets.top,
                systemInsets.right,
                0
            )

            val params = binding.viewBottomInsetSpacer.layoutParams
            params.height = systemInsets.bottom
            binding.viewBottomInsetSpacer.layoutParams = params

            insets
        }

        // Register system back button & gesture handling
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })

        if (!PythonExecutor.isInitialized()) {
            PythonExecutor.initialize(applicationContext)
        }

        val budget = AppOptimizer.detectBudget(this)
        runtimeMaxQueuedBytes = budget.maxQueuedTerminalBytes
        runtimeMaxAccumulatedChars = budget.maxOutputChars

        // Setup File Name header and local workspace module path
        fileName = intent.getStringExtra("file_name")?.takeIf { it.isNotBlank() } ?: "Unknown"
        workspaceDir = intent.getStringExtra("workspace_dir")?.takeIf { it.isNotBlank() }
            ?: File(cacheDir, "workspace_py").takeIf { it.exists() }?.absolutePath
        scriptArgs = intent.getStringExtra("script_args")?.takeIf { it.isNotBlank() }
        profileRun = intent.getBooleanExtra("profile_run", false)
        val headerBase = if (profileRun) "$fileName [Profiler]" else fileName
        binding.tvFileName.text = if (scriptArgs != null) "$headerBase ($scriptArgs)" else headerBase
        binding.tvRuntimeVersion.text = PythonExecutor.getRuntimeVersion()

        val showExecutionTime = PreferencesManager.editorPreferences(applicationContext).getBoolean(
            PreferencesManager.KEY_SHOW_EXECUTION_TIME,
            PreferencesManager.DEFAULT_SHOW_EXECUTION_TIME
        )
        binding.tvExecutionTime.visibility = if (showExecutionTime) View.VISIBLE else View.GONE

        terminalView = binding.terminalView
        terminalView.setTextSize(DEFAULT_TERMINAL_TEXT_SIZE.toInt())
        terminalView.setTerminalViewClient(viewClient)
        setupTerminalZoom()

        initTerminalSession()
        setupListeners()

        code = intent.getStringExtra("code").orEmpty()
        if (code.isNotBlank()) {
            val validationResult = SafeCodeExecutor.validateCode(code)
            if (!validationResult.isValid) {
                writeToTerminal(validationResult.errorMessage + "\r\n")
                updateStatusBadge("Validation Error", COLOR_ERROR_TEXT, COLOR_ERROR_BG)
                updatePlayPauseButton(false)
                showLoading(false)
                return
            }

            executePythonCode()
        } else {
            writeToTerminal("No Python code provided to execute\r\n")
            updateStatusBadge("Idle", COLOR_IDLE_TEXT, COLOR_IDLE_BG)
            updatePlayPauseButton(false)
        }
    }

    private fun setupTerminalZoom() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                if (factor.isNaN() || factor.isInfinite()) return false

                val newSize = (terminalTextSize * factor).coerceIn(MIN_TERMINAL_TEXT_SIZE, MAX_TERMINAL_TEXT_SIZE)
                if (abs(newSize - terminalTextSize) >= 0.5f) {
                    terminalTextSize = newSize
                    terminalView.setTextSize(terminalTextSize.toInt())
                    terminalView.updateSize()
                }
                return true
            }
        })

        terminalView.setOnTouchListener { v, event ->
            scaleGestureDetector.onTouchEvent(event)
            if (event.pointerCount > 1) {
                true
            } else {
                v.onTouchEvent(event)
            }
        }
    }

    private fun initTerminalSession() {
        try {
            val env = arrayOf(
                "TERM=xterm-256color",
                "COLORTERM=truecolor",
                "PATH=/system/bin:/system/xbin:/vendor/bin:/apex/com.android.runtime/bin",
                "HOME=" + filesDir.absolutePath,
                "TMPDIR=" + cacheDir.absolutePath
            )
            val session = TerminalSession(
                "/system/bin/sh",
                filesDir.absolutePath,
                arrayOf("sh", "-c", "while true; do sleep 3600; done"),
                env,
                5000,
                sessionClient
            )
            terminalSession = session
            terminalView.attachSession(session)
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing TerminalSession: ${e.message}", e)
            Toast.makeText(this, "Terminal init error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupListeners() {
        // App Bar Controls
        binding.btnBack.setOnClickListener {
            handleBackNavigation()
        }

        binding.btnCopy.setOnClickListener {
            copyAllOutput()
        }

        binding.btnClear.setOnClickListener {
            clearTerminal()
        }

        binding.btnVariables.setOnClickListener {
            showRuntimeVariablesDialog()
        }

        binding.layoutErrorJump.setOnClickListener {
            val line = detectedErrorLine ?: return@setOnClickListener
            setResult(RESULT_OK, Intent().putExtra("jump_to_line", line))
            handleBackNavigation()
        }

        // Play/Pause / Run/Pause Toggle Button
        binding.btnPlayPause.setOnClickListener {
            if (isExecuting) {
                stopExecution()
            } else {
                if (code.isNotBlank()) {
                    clearTerminal()
                    executePythonCode()
                }
            }
        }
    }

    private fun handleTerminalCharacter(charStr: String) {
        synchronized(lineInputBuffer) {
            lineInputBuffer.append(charStr)
        }
        writeToTerminal(charStr)
    }

    private fun handleTerminalBackspace() {
        synchronized(lineInputBuffer) {
            if (lineInputBuffer.isNotEmpty()) {
                lineInputBuffer.deleteCharAt(lineInputBuffer.length - 1)
                writeToTerminal("\u0008 \u0008")
            }
        }
    }

    private fun submitTerminalInput() {
        val line = synchronized(lineInputBuffer) {
            val content = lineInputBuffer.toString()
            lineInputBuffer.setLength(0)
            content
        }
        writeToTerminal("\r\n")
        isWaitingForInput = false
        updateStatusBadge("Running...", COLOR_RUNNING_TEXT, COLOR_RUNNING_BG)
        PythonExecutor.provideUserInput(line, currentSessionId)
    }

    private fun showSoftKeyboard() {
        terminalView.post {
            terminalView.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(terminalView, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun handleBackNavigation() {
        stopExecution()
        finish()
    }

    private fun executePythonCode() {
        if (isExecuting) return

        currentSessionId = UUID.randomUUID().toString()
        val sessionToRun = currentSessionId

        isExecuting = true
        isWaitingForInput = false
        latestVariablesJson = "[]"
        detectedErrorLine = null
        binding.layoutErrorJump.visibility = View.GONE
        binding.btnVariables.alpha = 0.45f
        synchronized(lineInputBuffer) {
            lineInputBuffer.setLength(0)
        }

        showLoading(true)
        updatePlayPauseButton(true)
        updateStatusBadge("Running...", COLOR_RUNNING_TEXT, COLOR_RUNNING_BG)

        startTimer()

        executionJob?.cancel()
        executionJob = lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    PythonExecutor.executeStatement(
                        code = code,
                        callback = outputCallback,
                        timeout = executionTimeoutSeconds,
                        sessionId = sessionToRun,
                        workspaceDir = workspaceDir,
                        entryFileName = fileName,
                        maxOutputChars = runtimeMaxAccumulatedChars,
                        scriptArgs = scriptArgs,
                        profile = profileRun
                    )
                }

                // Guard against results returning after activity was closed or session changed
                if (currentSessionId != sessionToRun || isFinishing || isDestroyed) {
                    return@launch
                }

                stopTimer()
                latestVariablesJson = withContext(Dispatchers.IO) {
                    PythonExecutor.getLastVariables(sessionToRun)
                }

                val status = result["status"] as? String ?: "completed"
                val error = result["error"] as? String
                val rawOutput = result["output"] as? String ?: synchronized(outputLock) {
                    accumulatedOutputBuffer.toString()
                }

                showLoading(false)
                isExecuting = false
                isWaitingForInput = false
                updatePlayPauseButton(false)
                binding.btnVariables.alpha = 1.0f

                when {
                    status == "timeout" || error == "Timeout" -> {
                        updateStatusBadge("Timed out", COLOR_WARNING_TEXT, COLOR_WARNING_BG)
                    }
                    status == "cancelled" -> {
                        updateStatusBadge("Stopped", COLOR_WARNING_TEXT, COLOR_WARNING_BG)
                    }
                    status == "error" || error != null -> {
                        updateStatusBadge("Error", COLOR_ERROR_TEXT, COLOR_ERROR_BG)
                        showTracebackJumpIfAvailable(rawOutput)
                    }
                    else -> {
                        updateStatusBadge("Completed", COLOR_SUCCESS_TEXT, COLOR_SUCCESS_BG)
                    }
                }
            } catch (e: Exception) {
                if (currentSessionId != sessionToRun || isFinishing || isDestroyed) {
                    return@launch
                }
                stopTimer()
                showLoading(false)
                isExecuting = false
                isWaitingForInput = false
                updatePlayPauseButton(false)
                binding.btnVariables.alpha = 1.0f

                updateStatusBadge("Error", COLOR_ERROR_TEXT, COLOR_ERROR_BG)
                writeToTerminal("\r\nExecution Error: ${e.localizedMessage ?: e.message}\r\n")
                PythonExecutor.cancelSession(sessionToRun)
            }
        }
    }

    private fun showTracebackJumpIfAvailable(outputText: String) {
        val pattern = Regex("""File "([^"]+)", line (\d+)""")
        val matches = pattern.findAll(outputText).toList()
        if (matches.isEmpty()) return

        val baseFile = fileName.substringAfterLast('/')
        val preferred = matches.lastOrNull { m ->
            val f = m.groupValues[1]
            f == "<string>" || f.endsWith("/$baseFile") || f == baseFile || f.endsWith("main.py")
        } ?: matches.last()

        val lineNum = preferred.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return
        detectedErrorLine = lineNum
        binding.tvErrorJumpMsg.text = "Exception at Ln $lineNum ($baseFile)"
        binding.layoutErrorJump.visibility = View.VISIBLE
    }

    private fun showRuntimeVariablesDialog() {
        if (isExecuting) {
            Toast.makeText(this, "Variables inspectable once script finishes", Toast.LENGTH_SHORT).show()
            return
        }

        val jsonStr = latestVariablesJson.ifBlank { PythonExecutor.getLastVariables(currentSessionId) }
        val entries = mutableListOf<Triple<String, String, String>>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "")
                if (name.isEmpty()) continue
                val type = obj.optString("type", "object")
                val preview = obj.optString("preview", "")
                val hasLen = obj.has("length") && !obj.isNull("length")
                val typeTag = if (hasLen) "$type[${obj.optInt("length")}]" else type
                entries.add(Triple(name, typeTag, preview))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing runtime variables JSON: ${e.message}")
        }

        if (entries.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Runtime Variables")
                .setMessage("No user variables recorded in this run.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val labels = entries.map { (name, typeTag, preview) ->
            "$name : $typeTag\n= $preview"
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Runtime Variables (${entries.size})")
            .setItems(labels) { _, which ->
                val chosen = entries.getOrNull(which) ?: return@setItems
                copyTextToClipboard(chosen.third)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun scheduleFrameProcessing() {
        if (isFinishing || isDestroyed) return

        if (isFrameCallbackScheduled.compareAndSet(false, true)) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                try {
                    Choreographer.getInstance().postFrameCallback(frameCallback)
                } catch (e: Exception) {
                    Log.e(TAG, "Error posting frame callback: ${e.message}")
                    isFrameCallbackScheduled.set(false)
                    mainHandler.post { processQueuedOutputFrame() }
                }
            } else {
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        try {
                            Choreographer.getInstance().postFrameCallback(frameCallback)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error posting frame callback: ${e.message}")
                            isFrameCallbackScheduled.set(false)
                            processQueuedOutputFrame()
                        }
                    } else {
                        isFrameCallbackScheduled.set(false)
                    }
                }
            }
        }
    }

    private fun processQueuedOutputFrame() {
        isFrameCallbackScheduled.set(false)
        if (isFinishing || isDestroyed) {
            outputQueue.clear()
            queuedBytesCount.set(0)
            return
        }

        val emulator = terminalSession?.emulator
        if (emulator == null) {
            if (!outputQueue.isEmpty()) {
                scheduleFrameProcessing()
            }
            return
        }

        val frameStartNs = System.nanoTime()
        var bytesAppendedInFrame = 0

        while (!outputQueue.isEmpty()) {
            val chunk = outputQueue.poll() ?: break
            val chunkSize = chunk.size
            queuedBytesCount.addAndGet(-chunkSize)

            try {
                emulator.append(chunk, chunkSize)
                bytesAppendedInFrame += chunkSize
            } catch (e: Throwable) {
                Log.e(TAG, "Error appending chunk to terminal emulator: ${e.message}", e)
            }

            // Enforce frame budget to maintain ~60 FPS
            if (System.nanoTime() - frameStartNs >= FRAME_BUDGET_NANOS) {
                break
            }
        }

        if (bytesAppendedInFrame > 0) {
            safeUpdateTerminalScreen()
        }

        // If data remains in queue, schedule next frame immediately
        if (!outputQueue.isEmpty()) {
            scheduleFrameProcessing()
        }
    }

    private fun safeUpdateTerminalScreen() {
        if (isFinishing || isDestroyed) return
        try {
            terminalView.onScreenUpdated()
        } catch (e: Throwable) {
            Log.w(TAG, "Exception during terminal onScreenUpdated: ${e.message}")
            try {
                terminalView.invalidate()
            } catch (ignored: Throwable) {}
        }
    }

    private fun writeToTerminal(text: String) {
        if (text.isEmpty() || isFinishing || isDestroyed) return

        // 1. Offload newline formatting & UTF-8 encoding to producer thread (background)
        val formatted = text.replace("\r\n", "\n").replace("\n", "\r\n")
        val bytes = formatted.toByteArray(StandardCharsets.UTF_8)

        // 2. Track in accumulated buffer for clipboard copy with adaptive device RAM limit
        synchronized(outputLock) {
            accumulatedOutputBuffer.append(text)
            if (accumulatedOutputBuffer.length > runtimeMaxAccumulatedChars) {
                val trimLength = accumulatedOutputBuffer.length - (runtimeMaxAccumulatedChars / 2)
                accumulatedOutputBuffer.delete(0, trimLength)
            }
        }

        // 3. Backpressure memory bounds check
        while (queuedBytesCount.get() > runtimeMaxQueuedBytes) {
            val discarded = outputQueue.poll() ?: break
            queuedBytesCount.addAndGet(-discarded.size)
        }

        // 4. Enqueue chunk & increment count
        outputQueue.offer(bytes)
        queuedBytesCount.addAndGet(bytes.size)

        // 5. Schedule 60 FPS frame-budgeted execution
        scheduleFrameProcessing()
    }

    private fun clearTerminal() {
        outputQueue.clear()
        queuedBytesCount.set(0)
        synchronized(outputLock) {
            accumulatedOutputBuffer.setLength(0)
            synchronized(lineInputBuffer) {
                lineInputBuffer.setLength(0)
            }
        }

        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                val session = terminalSession
                if (session != null) {
                    try {
                        session.reset()
                        val emulator = session.emulator
                        if (emulator != null) {
                            val clearBytes = ANSI_CLEAR_SCREEN.toByteArray(StandardCharsets.UTF_8)
                            emulator.append(clearBytes, clearBytes.size)
                            safeUpdateTerminalScreen()
                        }
                    } catch (e: Throwable) {
                        Log.w(TAG, "Error clearing terminal: ${e.message}")
                    }
                }
            }
        }
        binding.tvExecutionTime.text = "0.0s"
    }

    private fun stopExecution() {
        val sessId = currentSessionId
        stopTimer()
        executionJob?.cancel()
        executionJob = null
        isExecuting = false
        isWaitingForInput = false
        synchronized(lineInputBuffer) {
            lineInputBuffer.setLength(0)
        }
        showLoading(false)
        updatePlayPauseButton(false)

        updateStatusBadge("Stopped", COLOR_WARNING_TEXT, COLOR_WARNING_BG)

        if (sessId.isNotBlank()) {
            PythonExecutor.cancelSession(sessId)
        } else {
            PythonExecutor.cancelActiveExecution()
        }
    }

    private fun updatePlayPauseButton(running: Boolean) {
        if (running) {
            binding.btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_pause))
            binding.btnPlayPause.contentDescription = "Pause Code"
        } else {
            binding.btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_run))
            binding.btnPlayPause.contentDescription = "Run Code"
        }
    }

    private fun updateStatusBadge(statusText: String, textColor: Int, bgColor: Int) {
        binding.tvTerminalStatus.text = statusText
        binding.tvTerminalStatus.setTextColor(textColor)

        val badgeDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 1.5f * resources.displayMetrics.density
            setColor(bgColor)
        }
        binding.layoutStatusBadge.background = badgeDrawable

        val dotDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(textColor)
        }
        binding.viewStatusDot.background = dotDrawable
    }

    private fun startTimer() {
        executionStartTimeMs = SystemClock.elapsedRealtime()
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            while (isActive && isExecuting) {
                val elapsedMs = SystemClock.elapsedRealtime() - executionStartTimeMs
                val seconds = elapsedMs / 1000.0
                binding.tvExecutionTime.text = String.format(Locale.US, "%.1fs", seconds)
                delay(100)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        if (executionStartTimeMs > 0L) {
            val elapsedMs = SystemClock.elapsedRealtime() - executionStartTimeMs
            val seconds = elapsedMs / 1000.0
            binding.tvExecutionTime.text = String.format(Locale.US, "%.2fs", seconds)
        }
    }

    private fun copyAllOutput() {
        val text = synchronized(outputLock) { accumulatedOutputBuffer.toString() }
        if (text.isNotBlank()) {
            copyTextToClipboard(text)
        } else {
            Toast.makeText(this, "Terminal output is empty", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyTextToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Terminal text", text))
        Toast.makeText(this@OutputActivity, "Copied output to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    override fun onStop() {
        if (!isChangingConfigurations && (isExecuting || isWaitingForInput)) {
            stopExecution()
        }
        super.onStop()
    }

    override fun onDestroy() {
        val sessId = currentSessionId
        stopTimer()
        executionJob?.cancel()
        executionJob = null
        isExecuting = false
        isWaitingForInput = false

        // Cancel pending frame callbacks and clean queue
        try {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
        } catch (ignored: Throwable) {}
        mainHandler.removeCallbacksAndMessages(null)
        outputQueue.clear()
        queuedBytesCount.set(0)

        if (sessId.isNotBlank()) {
            PythonExecutor.cancelSession(sessId)
        } else {
            PythonExecutor.cancelActiveExecution()
        }

        try {
            terminalSession?.finishIfRunning()
        } catch (e: Exception) {
            Log.w(TAG, "Error finishing terminal session: ${e.message}")
        }
        terminalSession = null

        super.onDestroy()
    }
}
