package com.pythrow.arm.utils

import android.content.Context
import android.util.Log
import com.chaquo.python.PyException
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

enum class ExecutionLifecycleState {
    IDLE,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,
    TIMEOUT
}

object PythonExecutor {

    private const val TAG = "PythonExecutor"
    private const val DEFAULT_TIMEOUT = 120

    private val stateLock = Any()

    @Volatile
    private var python: Python? = null

    @Volatile
    private var isInitialized = false

    @Volatile
    private var activeSessionId: String? = null

    @Volatile
    private var activeExecutionState: ExecutionLifecycleState = ExecutionLifecycleState.IDLE

    @Volatile
    private var activeExecutionThread: Thread? = null

    @Volatile
    private var activeExecutionTask: FutureTask<*>? = null

    fun initialize(context: Context) {
        synchronized(stateLock) {
            if (isInitialized && python != null) {
                return
            }

            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(context.applicationContext))
                }
                python = Python.getInstance()
                isInitialized = true
            } catch (e: Exception) {
                python = null
                isInitialized = false
                Log.e(TAG, "Failed to initialize Python: ${e.message}", e)
            }
        }
    }

    fun isInitialized(): Boolean = synchronized(stateLock) {
        isInitialized && python != null
    }

    fun getActiveSessionId(): String? = synchronized(stateLock) { activeSessionId }

    fun getActiveExecutionState(): ExecutionLifecycleState = synchronized(stateLock) { activeExecutionState }

    fun executeStatement(
        code: String,
        callback: TerminalOutputCallback? = null,
        timeout: Int = DEFAULT_TIMEOUT,
        sessionId: String? = null,
        workspaceDir: String? = null,
        entryFileName: String? = null,
        maxOutputChars: Int = 500000,
        scriptArgs: String? = null,
        profile: Boolean = false
    ): Map<String, Any?> {
        val py = synchronized(stateLock) { python } ?: return notInitializedResult(callback)

        if (code.isBlank()) {
            return mapOf(
                "output" to "",
                "status" to "idle",
                "error" to null
            )
        }

        val assignedSessionId = sessionId ?: UUID.randomUUID().toString()

        // Cancel any existing execution before starting a new one
        cancelActiveExecution()

        synchronized(stateLock) {
            activeSessionId = assignedSessionId
            activeExecutionState = ExecutionLifecycleState.RUNNING
        }

        // Wrap callback with strict session isolation
        val sessionBoundCallback = if (callback != null) {
            object : TerminalOutputCallback {
                override fun write(text: String) {
                    val isValidSession = synchronized(stateLock) {
                        activeSessionId == assignedSessionId && activeExecutionState == ExecutionLifecycleState.RUNNING
                    }
                    if (isValidSession) {
                        callback.write(text)
                    }
                }

                override fun onWaitingForInput(prompt: String) {
                    val isValidSession = synchronized(stateLock) {
                        activeSessionId == assignedSessionId && activeExecutionState == ExecutionLifecycleState.RUNNING
                    }
                    if (isValidSession) {
                        callback.onWaitingForInput(prompt)
                    }
                }
            }
        } else null

        return try {
            val module = py.getModule("interpreter")
            val result = executeWithTimeout((timeout.toLong() + 5L) * 1000L) {
                module.callAttr(
                    "execute_statement",
                    code,
                    sessionBoundCallback,
                    timeout,
                    maxOutputChars,
                    assignedSessionId,
                    workspaceDir,
                    entryFileName,
                    scriptArgs,
                    profile
                )
            }

            val resultList = result.asList()
            val output = resultList.getOrNull(0)?.toString().orEmpty()
            val statusStr = resultList.getOrNull(1)?.toString() ?: "completed"

            val finalState = when (statusStr.lowercase()) {
                "completed" -> ExecutionLifecycleState.COMPLETED
                "cancelled" -> ExecutionLifecycleState.CANCELLED
                "timeout" -> ExecutionLifecycleState.TIMEOUT
                "error", "failed" -> ExecutionLifecycleState.FAILED
                else -> ExecutionLifecycleState.COMPLETED
            }

            synchronized(stateLock) {
                if (activeSessionId == assignedSessionId) {
                    activeExecutionState = finalState
                    activeSessionId = null
                }
            }

            val isError = finalState == ExecutionLifecycleState.FAILED || (
                output.contains("Traceback (most recent call last)") ||
                output.contains("SyntaxError:")
            )

            mapOf(
                "output" to output,
                "status" to statusStr,
                "error" to if (isError) "Execution error" else null
            )
        } catch (e: TimeoutException) {
            Log.e(TAG, "Execution timeout after ${timeout}s", e)
            cancelSession(assignedSessionId)
            val timeoutMsg = "\r\n[Execution timed out after ${timeout}s]\r\n"
            sessionBoundCallback?.write(timeoutMsg)
            mapOf(
                "output" to timeoutMsg,
                "status" to "timeout",
                "error" to "Timeout"
            )
        } catch (e: PyException) {
            val errorMsg = parsePythonError(e)
            Log.e(TAG, "Python Error: $errorMsg", e)
            sessionBoundCallback?.write("\r\n$errorMsg\r\n")
            synchronized(stateLock) {
                if (activeSessionId == assignedSessionId) {
                    activeExecutionState = ExecutionLifecycleState.FAILED
                    activeSessionId = null
                }
            }
            mapOf(
                "output" to errorMsg,
                "status" to "error",
                "error" to errorMsg
            )
        } catch (e: Exception) {
            val message = e.localizedMessage ?: e.message ?: "Unknown error"
            Log.e(TAG, "Execution Error: $message", e)
            sessionBoundCallback?.write("\r\nExecution Error: $message\r\n")
            synchronized(stateLock) {
                if (activeSessionId == assignedSessionId) {
                    activeExecutionState = ExecutionLifecycleState.FAILED
                    activeSessionId = null
                }
            }
            mapOf(
                "output" to message,
                "status" to "error",
                "error" to message
            )
        }
    }

    fun cancelSession(sessionId: String?) {
        val py = synchronized(stateLock) { python }
        if (py != null) {
            try {
                val module = py.getModule("interpreter")
                if (sessionId != null) {
                    module.callAttr("cancel_execution", sessionId)
                } else {
                    module.callAttr("cancel_execution")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error calling cancel_execution in Python: ${e.message}")
            }
        }

        val taskToCancel: FutureTask<*>?
        val threadToInterrupt: Thread?

        synchronized(stateLock) {
            if (sessionId == null || activeSessionId == sessionId) {
                activeExecutionState = ExecutionLifecycleState.CANCELLED
                activeSessionId = null
                taskToCancel = activeExecutionTask
                threadToInterrupt = activeExecutionThread
                activeExecutionTask = null
                activeExecutionThread = null
            } else {
                taskToCancel = null
                threadToInterrupt = null
            }
        }

        taskToCancel?.cancel(true)
        threadToInterrupt?.interrupt()
    }

    fun cancelActiveExecution() {
        cancelSession(null)
    }

    private fun <T> executeWithTimeout(timeoutMs: Long, block: () -> T): T {
        val future = FutureTask(block)
        val thread = Thread(future, "PyThrowPythonExecution").apply {
            isDaemon = true
        }

        synchronized(stateLock) {
            activeExecutionTask = future
            activeExecutionThread = thread
        }

        thread.start()

        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            thread.interrupt()
            throw TimeoutException("Code execution timeout")
        } finally {
            synchronized(stateLock) {
                if (activeExecutionTask === future) {
                    activeExecutionTask = null
                }
                if (activeExecutionThread === thread) {
                    activeExecutionThread = null
                }
            }
        }
    }

    fun provideUserInput(input: String, sessionId: String? = null) {
        val py = synchronized(stateLock) { python } ?: return
        try {
            val module = py.getModule("interpreter")
            if (sessionId != null) {
                module.callAttr("provide_input", input, sessionId)
            } else {
                module.callAttr("provide_input", input)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error providing input: ${e.message}", e)
        }
    }

    fun resetInterpreter() {
        cancelActiveExecution()
        val py = synchronized(stateLock) { python } ?: return
        try {
            val module = py.getModule("interpreter")
            module.callAttr("reset_interpreter")
        } catch (e: Exception) {
            Log.e(TAG, "Error resetting interpreter: ${e.message}", e)
        }
    }

    fun isWaitingForInput(sessionId: String? = null): Boolean {
        val py = synchronized(stateLock) { python } ?: return false
        return try {
            val module = py.getModule("interpreter")
            val status = if (sessionId != null) {
                module.callAttr("get_waiting_status", sessionId).toString()
            } else {
                module.callAttr("get_waiting_status").toString()
            }
            status == "waiting"
        } catch (e: Exception) {
            false
        }
    }

    fun analyzeCode(source: String): String {
        val py = synchronized(stateLock) { python } ?: return """{"diagnostics":[],"symbols":[]}"""
        return try {
            py.getModule("interpreter").callAttr("analyze_code", source).toString()
        } catch (e: Exception) {
            Log.w(TAG, "AST analyze error: ${e.message}")
            """{"diagnostics":[],"symbols":[]}"""
        }
    }

    fun formatCode(source: String): String {
        val py = synchronized(stateLock) { python } ?: return source
        return try {
            py.getModule("interpreter").callAttr("format_code", source).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Format code error: ${e.message}")
            source
        }
    }

    fun replEval(statement: String, workspaceDir: String? = null, reset: Boolean = false): String {
        val py = synchronized(stateLock) { python }
            ?: return """{"output":"","error":"Python not initialized","incomplete":false}"""
        return try {
            py.getModule("interpreter").callAttr("repl_eval", statement, workspaceDir, reset).toString()
        } catch (e: Exception) {
            Log.w(TAG, "REPL eval error: ${e.message}")
            """{"output":"","error":"${(e.message ?: "REPL error").replace("\"", "'")}","incomplete":false}"""
        }
    }

    fun getDotCompletions(beforeCursor: String, source: String, workspaceDir: String? = null): String {
        val py = synchronized(stateLock) { python } ?: return "[]"
        return try {
            py.getModule("interpreter").callAttr("get_dot_completions", beforeCursor, source, workspaceDir).toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun getLastVariables(sessionId: String? = null): String {
        val py = synchronized(stateLock) { python } ?: return "[]"
        return try {
            val module = py.getModule("interpreter")
            if (sessionId != null) {
                module.callAttr("get_last_variables", sessionId).toString()
            } else {
                module.callAttr("get_last_variables").toString()
            }
        } catch (e: Exception) {
            "[]"
        }
    }

    fun getRuntimeVersion(): String {
        val py = synchronized(stateLock) { python } ?: return "Python 3.14"
        return try {
            py.getModule("interpreter").callAttr("get_runtime_version").toString()
        } catch (e: Exception) {
            "Python 3.14"
        }
    }

    fun renameSymbol(source: String, oldName: String, newName: String): String {
        val py = synchronized(stateLock) { python }
            ?: return """{"ok":false,"count":0,"code":"","error":"Python not initialized"}"""
        return try {
            py.getModule("interpreter").callAttr("rename_symbol", source, oldName, newName).toString()
        } catch (e: Exception) {
            """{"ok":false,"count":0,"code":"","error":"${(e.message ?: "Rename failed").replace("\"", "'")}"}"""
        }
    }

    fun getInstalledModules(workspaceDir: String? = null): String {
        val py = synchronized(stateLock) { python } ?: return "[]"
        return try {
            py.getModule("interpreter").callAttr("get_installed_modules", workspaceDir).toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun getCodeMetrics(source: String): String {
        val py = synchronized(stateLock) { python } ?: return "{}"
        return try {
            py.getModule("interpreter").callAttr("get_code_metrics", source).toString()
        } catch (e: Exception) {
            "{}"
        }
    }

    private fun notInitializedResult(callback: TerminalOutputCallback?): Map<String, Any?> {
        val msg = "Python not initialized\r\n"
        callback?.write(msg)
        return mapOf(
            "output" to msg,
            "status" to "error",
            "error" to "Python not initialized"
        )
    }

    private fun parsePythonError(e: PyException): String {
        val message = e.message ?: "Unknown error"
        return if (message.contains("line")) {
            message.replace("Traceback", "").trim()
        } else {
            message
        }
    }
}
