package com.pythrow.arm.core

import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import java.io.File
import java.util.ArrayDeque

object BatteryOptimizer {

    private const val TAG = "BatteryOptimizer"
    private const val NORMAL_CLEAR_INTERVAL = 45_000L
    private const val POWER_SAVE_CLEAR_INTERVAL = 120_000L

    private val PRESERVED_CACHE_DIRS = setOf("workspace_py", "chaquopy")

    private val handler = Handler(Looper.getMainLooper())
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var clearRunnable: Runnable? = null

    fun initialize(context: Context) {
        scheduleClearMemory(context.applicationContext)
    }

    private fun scheduleClearMemory(context: Context) {
        stopScheduledCleanup()

        val interval = if (AppOptimizer.isPowerOrThermalConstrained(context)) {
            POWER_SAVE_CLEAR_INTERVAL
        } else {
            NORMAL_CLEAR_INTERVAL
        }

        clearRunnable = Runnable {
            clearMemory(context)
            val nextInterval = if (AppOptimizer.isPowerOrThermalConstrained(context)) {
                POWER_SAVE_CLEAR_INTERVAL
            } else {
                NORMAL_CLEAR_INTERVAL
            }
            clearRunnable?.let { runnable ->
                handler.postDelayed(runnable, nextInterval)
            }
        }.also { runnable ->
            handler.postDelayed(runnable, interval)
        }
    }

    fun clearMemory(context: Context) {
        cleanupScope.launch {
            try {
                clearDirectoryContents(context.cacheDir, deleteRoot = false)
                clearDirectoryContents(File(context.cacheDir, "temp"), deleteRoot = true)
            } catch (e: Exception) {
                Log.e(TAG, "Error clearing memory: ${e.message}", e)
            }
        }
    }

    fun trimOnLowMemory(context: Context, level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            clearMemory(context.applicationContext)
            AppOptimizer.detectBudget(context, forceRefresh = true)
        }
    }

    private fun clearDirectoryContents(root: File, deleteRoot: Boolean): Boolean {
        if (!root.exists()) return true

        val stack = ArrayDeque<File>()
        val visitedDirectories = ArrayDeque<File>()
        stack.add(root)

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (current != root && current.isDirectory && current.name in PRESERVED_CACHE_DIRS) {
                continue
            }
            if (current.isDirectory) {
                visitedDirectories.addLast(current)
                current.listFiles()?.forEach { child ->
                    stack.addLast(child)
                }
            } else if (!current.delete()) {
                Log.w(TAG, "Failed to delete file: ${current.absolutePath}")
            }
        }

        while (visitedDirectories.isNotEmpty()) {
            val directory = visitedDirectories.removeLast()
            if (directory == root && !deleteRoot) {
                continue
            }
            if (directory.exists() && directory.listFiles()?.isEmpty() == true && !directory.delete()) {
                Log.w(TAG, "Failed to delete directory: ${directory.absolutePath}")
            }
        }

        return !root.exists() || !deleteRoot || root.isDirectory
    }

    fun stopScheduledCleanup() {
        clearRunnable?.let(handler::removeCallbacks)
        clearRunnable = null
        cleanupScope.coroutineContext.cancelChildren()
    }
}
