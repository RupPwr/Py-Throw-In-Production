package com.pythrow.arm.utils

import android.content.Context
import android.util.Log
import com.pythrow.arm.core.AppOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistorySnapshot(
    val id: String,
    val timestampMs: Long,
    val formattedTime: String,
    val label: String,
    val lineCount: Int,
    val sizeBytes: Int,
    val content: String
)

object LocalHistoryManager {

    private const val TAG = "LocalHistoryManager"
    private const val MAX_SNAPSHOT_BYTES = 512 * 1024 // 512 KB cap per snapshot

    private fun bucketDir(context: Context, fileKey: String): File {
        val root = File(context.filesDir, "local_history")
        if (!root.exists()) root.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(fileKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        val dir = File(root, digest)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun saveSnapshot(
        context: Context,
        fileKey: String,
        content: String,
        label: String = "Auto-save"
    ) = withContext(Dispatchers.IO) {
        if (content.toByteArray(Charsets.UTF_8).size > MAX_SNAPSHOT_BYTES) return@withContext
        try {
            val dir = bucketDir(context, fileKey)
            val existing = dir.listFiles { f -> f.isFile && f.name.endsWith(".snap") }
                ?.sortedByDescending { it.name }
                ?: emptyList()

            val latest = existing.firstOrNull()
            if (latest != null) {
                val latestText = latest.readText()
                val bodyStart = latestText.indexOf('\n')
                val latestBody = if (bodyStart >= 0) latestText.substring(bodyStart + 1) else latestText
                if (latestBody == content) return@withContext
            }

            val ts = System.currentTimeMillis()
            val safeLabel = label.replace("\n", " ").take(40)
            val file = File(dir, "${ts}.snap")
            file.writeText("$safeLabel\n$content")

            val maxSnapshots = AppOptimizer.detectBudget(context).maxHistorySnapshots
            if (existing.size >= maxSnapshots) {
                existing.drop(maxSnapshots - 1).forEach { old -> old.delete() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving history snapshot: ${e.message}")
        }
    }

    suspend fun loadSnapshots(context: Context, fileKey: String): List<HistorySnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val dir = bucketDir(context, fileKey)
                val fmt = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
                val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".snap") }
                    ?.sortedByDescending { it.name }
                    ?: emptyList()

                files.mapNotNull { f ->
                    val ts = f.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
                    val raw = f.readText()
                    val splitIdx = raw.indexOf('\n')
                    val label = if (splitIdx >= 0) raw.substring(0, splitIdx) else "Snapshot"
                    val body = if (splitIdx >= 0) raw.substring(splitIdx + 1) else raw
                    HistorySnapshot(
                        id = f.nameWithoutExtension,
                        timestampMs = ts,
                        formattedTime = fmt.format(Date(ts)),
                        label = label,
                        lineCount = if (body.isEmpty()) 0 else body.count { it == '\n' } + 1,
                        sizeBytes = body.toByteArray(Charsets.UTF_8).size,
                        content = body
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading snapshots: ${e.message}")
                emptyList()
            }
        }

    fun summarizeLineChanges(previous: String, current: String): Pair<Int, Int> {
        val oldLines = previous.lines().groupingBy { it }.eachCount().toMutableMap()
        val newLines = current.lines()
        var added = 0
        for (line in newLines) {
            val count = oldLines[line] ?: 0
            if (count > 0) {
                oldLines[line] = count - 1
            } else {
                added++
            }
        }
        val removed = oldLines.values.sum()
        return added to removed
    }
}
