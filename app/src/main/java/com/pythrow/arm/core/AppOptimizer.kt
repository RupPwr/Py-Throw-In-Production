package com.pythrow.arm.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

enum class DeviceTier {
    LOW_END,
    BALANCED,
    HIGH_END
}

data class RuntimeBudget(
    val tier: DeviceTier,
    val totalRamMb: Long,
    val cpuCores: Int,
    val isLowRamDevice: Boolean,
    val isPowerConstrained: Boolean,
    val lintDebounceMs: Long,
    val maxOutputChars: Int,
    val maxQueuedTerminalBytes: Int,
    val maxHistorySnapshots: Int,
    val enableLigatures: Boolean,
    val enableHardwareLayer: Boolean
)

object AppOptimizer {
    const val TAG = "AppOptimizer"

    /* ---------------- ENTERPRISE DISPATCHERS ---------------- */
    private val cpuScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val debounceJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    private var cachedBudget: RuntimeBudget? = null

    @Volatile
    private var lastBudgetCheckMs: Long = 0L
    private const val BUDGET_CACHE_TTL_MS = 10_000L

    /* ---------------- HARDWARE & THERMAL PROFILING ---------------- */

    fun detectBudget(context: Context, forceRefresh: Boolean = false): RuntimeBudget {
        val now = SystemClock.elapsedRealtime()
        val existing = cachedBudget
        if (!forceRefresh && existing != null && (now - lastBudgetCheckMs) < BUDGET_CACHE_TTL_MS) {
            return existing
        }

        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val lowRamFlag = am?.isLowRamDevice == true
        val powerConstrained = isPowerOrThermalConstrained(appCtx)

        val tier = when {
            lowRamFlag || totalRamMb < 3200L || cores <= 4 || powerConstrained -> DeviceTier.LOW_END
            totalRamMb >= 6000L && cores >= 8 -> DeviceTier.HIGH_END
            else -> DeviceTier.BALANCED
        }

        val budget = when (tier) {
            DeviceTier.LOW_END -> RuntimeBudget(
                tier = tier,
                totalRamMb = totalRamMb,
                cpuCores = cores,
                isLowRamDevice = lowRamFlag,
                isPowerConstrained = powerConstrained,
                lintDebounceMs = 700L,
                maxOutputChars = 150_000,
                maxQueuedTerminalBytes = 2 * 1024 * 1024,
                maxHistorySnapshots = 10,
                enableLigatures = false,
                enableHardwareLayer = false
            )
            DeviceTier.BALANCED -> RuntimeBudget(
                tier = tier,
                totalRamMb = totalRamMb,
                cpuCores = cores,
                isLowRamDevice = lowRamFlag,
                isPowerConstrained = powerConstrained,
                lintDebounceMs = 400L,
                maxOutputChars = 350_000,
                maxQueuedTerminalBytes = 4 * 1024 * 1024,
                maxHistorySnapshots = 20,
                enableLigatures = false,
                enableHardwareLayer = true
            )
            DeviceTier.HIGH_END -> RuntimeBudget(
                tier = tier,
                totalRamMb = totalRamMb,
                cpuCores = cores,
                isLowRamDevice = lowRamFlag,
                isPowerConstrained = powerConstrained,
                lintDebounceMs = 240L,
                maxOutputChars = 500_000,
                maxQueuedTerminalBytes = 8 * 1024 * 1024,
                maxHistorySnapshots = 30,
                enableLigatures = true,
                enableHardwareLayer = true
            )
        }

        cachedBudget = budget
        lastBudgetCheckMs = now
        return budget
    }

    fun isPowerOrThermalConstrained(context: Context): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        if (pm.isPowerSaveMode) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
                return true
            }
        }
        return false
    }

    /* ---------------- SMART DEBOUNCE & THROTTLE ---------------- */

    fun smartDebounce(
        key: String,
        delayMs: Long = 150L,
        action: () -> Unit
    ) {
        debounceJobs.remove(key)?.cancel()
        debounceJobs[key] = mainScope.launch {
            delay(delayMs)
            try {
                action()
            } catch (e: Exception) {
                Log.e(TAG, "Debounce error in key: $key", e)
            } finally {
                debounceJobs.remove(key)
            }
        }
    }

    /* ---------------- AUTO UI THROTTLE ---------------- */

    fun throttleUI(
        key: String,
        interval: Long = 120L,
        action: () -> Unit
    ) {
        if (debounceJobs.containsKey(key)) return

        debounceJobs[key] = mainScope.launch {
            try {
                action()
            } catch (e: Exception) {
                Log.e(TAG, "Throttle error in key: $key", e)
            }
            delay(interval)
            debounceJobs.remove(key)
        }
    }

    fun cancel(vararg keys: String) {
        keys.forEach { key ->
            debounceJobs.remove(key)?.cancel()
        }
    }

    /* ---------------- BACKGROUND EXECUTION ---------------- */

    fun <T> cpu(task: suspend () -> T, result: (T) -> Unit = {}) {
        cpuScope.launch {
            val res = runCatching { task() }.getOrNull()
            res?.let {
                withContext(Dispatchers.Main) { result(it) }
            }
        }
    }

    fun <T> io(task: suspend () -> T, result: (T) -> Unit = {}) {
        ioScope.launch {
            val res = runCatching { task() }.getOrNull()
            res?.let {
                withContext(Dispatchers.Main) { result(it) }
            }
        }
    }

    /* ---------------- AUTO SAFE ---------------- */

    inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            Log.e(TAG, "Safe block caught exception", e)
        }
    }

    /* ---------------- AUTO TEXT OPTIMIZATION ---------------- */

    fun optimizeEditorCallbacks(
        updateChars: () -> Unit,
        updateLines: () -> Unit,
        suggestions: () -> Unit
    ) {
        smartDebounce("editor_chars", 100) {
            updateChars()
        }

        smartDebounce("editor_lines", 180) {
            updateLines()
        }

        smartDebounce("editor_suggest", 220) {
            suggestions()
        }
    }

    /* ---------------- MEMORY CLEAN ---------------- */

    fun clear() {
        debounceJobs.values.forEach { it.cancel() }
        debounceJobs.clear()
        cachedBudget = null

        cpuScope.coroutineContext.cancelChildren()
        ioScope.coroutineContext.cancelChildren()
        mainScope.coroutineContext.cancelChildren()
    }
}
