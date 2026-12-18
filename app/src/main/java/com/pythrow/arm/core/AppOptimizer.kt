package com.pythrow.arm.core

import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

object AppOptimizer {
    const val TAG = "AppOptimizer"

    /* ---------------- ENTERPRISE DISPATCHERS ---------------- */
    // Custom Thread pools memory waste karte hain. Android ke default optimized dispatchers use karna best practice hai.
    // SupervisorJob ensure karta hai ki agar ek task fail ho, toh baki tasks cancel na hon.

    private val cpuScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    /* ---------------- SMART DEBOUNCE & THROTTLE ---------------- */
    // Handler/Runnable ki jagah hum Coroutine Job use kar rahe hain (High performance)

    private val debounceJobs = ConcurrentHashMap<String, Job>()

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
            // Enterprise standard: Never swallow exceptions completely, always log them
            Log.e(TAG, "Safe block caught exception", e)
        }
    }

    /* ---------------- AUTO TEXT OPTIMIZATION ---------------- */

    /**
     * Heavy editor-related calls ko internally merge karta hai
     * bina Activity change ke
     */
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

        // Architect Rule: Singleton object mein scope cancel nahi karte,
        // sirf uske andar chal rahe jobs (children) cancel karte hain, taaki baad mein dobara use ho sake.
        cpuScope.coroutineContext.cancelChildren()
        ioScope.coroutineContext.cancelChildren()
        mainScope.coroutineContext.cancelChildren()
    }
}
