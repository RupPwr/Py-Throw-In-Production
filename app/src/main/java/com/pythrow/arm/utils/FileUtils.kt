package com.pythrow.arm.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Enterprise-grade File Utility for managing Python scripts via Storage Access Framework (SAF).
 * Optimized for performance, memory efficiency, and asynchronous I/O operations.
 */
class FileUtils(private val context: Context) {

    companion object {
        // 2MB Limit to prevent OOM (Out Of Memory) exceptions on large files
        const val MAX_FILE_SIZE_FOR_EDITOR = 2L * 1024 * 1024
        private const val TAG = "FileUtils"
        private const val PREFS_NAME = "FileUtilsPrefs"
        private const val FOLDER_URI_KEY = "python_folder_uri"
        private const val MIME_TYPE_PYTHON = "text/x-python"
        private const val MIME_TYPE_TEXT = "text/plain"
        private const val BUFFER_SIZE = 8192 // 8KB Buffer for optimal disk I/O
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ==========================================
    // Core Configuration & Helpers (DRY Principle)
    // ==========================================

    fun getPythonFolderUri(): Uri? {
        return prefs.getString(FOLDER_URI_KEY, null)?.let { Uri.parse(it) }
    }

    fun savePythonFolderUri(uri: Uri) {
        prefs.edit().putString(FOLDER_URI_KEY, uri.toString()).apply()
    }

    fun isFolderSelected(): Boolean = getPythonFolderUri() != null

    /**
     * Helper method to get the root DocumentFile.
     * Keeps code DRY (Don't Repeat Yourself).
     */
    private fun getRootFolder(): DocumentFile? {
        val uri = getPythonFolderUri() ?: return null
        return DocumentFile.fromTreeUri(context, uri)
    }

    private fun getMimeType(fileName: String): String {
        return if (fileName.endsWith(".py", ignoreCase = true)) MIME_TYPE_PYTHON else MIME_TYPE_TEXT
    }

    // ==========================================
    // File I/O Operations (Asynchronous & Safe)
    // ==========================================

    /**
     * Creates a new file safely on the IO thread.
     * Ensures the file is completely empty (0 bytes).
     */
    suspend fun createNewFile(fileName: String): DocumentFile? = withContext(Dispatchers.IO) {
        try {
            val folderDoc = getRootFolder() ?: return@withContext null
            val existing = folderDoc.findFile(fileName)
            val file = if (existing != null) {
                existing
            } else {
                val mimeType = getMimeType(fileName)
                folderDoc.createFile(mimeType, fileName)
            }
            file?.let {
                context.contentResolver.openOutputStream(it.uri, "wt")?.use { output ->
                    output.bufferedWriter().use { writer ->
                        writer.write("")
                    }
                }
            }
            file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create file: ${e.message}")
            null
        }
    }

    /**
     * Saves text content to a file using BufferedWriter for high performance.
     */
    suspend fun saveFile(fileName: String, content: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val folderDoc = getRootFolder() ?: return@withContext false
            val file = folderDoc.findFile(fileName) ?: folderDoc.createFile(
                getMimeType(fileName),
                fileName
            )

            file?.let {
                context.contentResolver.openOutputStream(it.uri, "wt")?.use { output ->
                    output.bufferedWriter().use { writer ->
                        writer.write(content)
                    }
                }
                true
            } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save file: ${e.message}")
            false
        }
    }

    /**
     * Reads file content. Limits output to avoid OOM.
     */
    suspend fun readFile(fileName: String?): String? = withContext(Dispatchers.IO) {
        if (fileName.isNullOrBlank()) return@withContext null
        try {
            val file = getRootFolder()?.findFile(fileName) ?: return@withContext null
            readFileFromUriWithLimit(file.uri, MAX_FILE_SIZE_FOR_EDITOR)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read file: ${e.message}")
            null
        }
    }

    /**
     * Reads an InputStream using an 8KB char buffer instead of slow readLine() appends.
     * Prevents Garbage Collector overload.
     */
    suspend fun readFileFromUriWithLimit(uri: Uri, maxBytes: Long = MAX_FILE_SIZE_FOR_EDITOR): String =
        withContext(Dispatchers.IO) {
            val stringBuilder = StringBuilder()
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val reader = input.bufferedReader()
                    val buffer = CharArray(BUFFER_SIZE)
                    var totalBytesRead = 0L
                    var charsRead: Int

                    while (reader.read(buffer).also { charsRead = it } != -1) {
                        val approxBytes = charsRead * 2L // UTF-16 characters are 2 bytes
                        if (totalBytesRead + approxBytes > maxBytes) {
                            val remainingChars =
                                ((maxBytes - totalBytesRead) / 2).toInt().coerceAtLeast(0)
                            if (remainingChars > 0) {
                                stringBuilder.append(buffer, 0, remainingChars)
                            }
                            stringBuilder.append("\n\n[Warning: File truncated - size limit exceeded]")
                            break
                        }
                        stringBuilder.append(buffer, 0, charsRead)
                        totalBytesRead += approxBytes
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "readFileFromUri error: ${e.message}")
            }
            stringBuilder.toString()
        }

    // ==========================================
    // File Management (Asynchronous)
    // ==========================================

    suspend fun deleteFile(fileName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            getRootFolder()?.findFile(fileName)?.delete() ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete file: ${e.message}")
            false
        }
    }

    suspend fun renameFile(oldName: String, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                getRootFolder()?.findFile(oldName)?.renameTo(newName) ?: false
            } catch (e: Exception) {
                Log.e(TAG, "Failed to rename file: ${e.message}")
                false
            }
        }

    suspend fun deleteAllFiles(): Boolean = withContext(Dispatchers.IO) {
        try {
            getRootFolder()?.listFiles()
                ?.filter { it.isFile && isSupportedExtension(it.name) }
                ?.all { it.delete() } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete all files: ${e.message}")
            false
        }
    }

    // ==========================================
    // Querying & Metrics (Optimized)
    // ==========================================

    suspend fun getAllPythonFiles(): List<DocumentFile> = withContext(Dispatchers.IO) {
        try {
            getRootFolder()?.listFiles()
                ?.filter { it.isFile && isSupportedExtension(it.name) }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error listing files: ${e.message}")
            emptyList()
        }
    }

    suspend fun searchFiles(query: String): List<DocumentFile> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext getAllPythonFiles()
        getAllPythonFiles().filter { file ->
            file.name?.contains(query, ignoreCase = true) == true
        }
    }

    suspend fun getTotalSize(): Long = withContext(Dispatchers.IO) {
        getAllPythonFiles().sumOf { it.length() }
    }

    suspend fun getTotalSizeFormatted(): String {
        val bytes = getTotalSize()
        return when {
            bytes <= 0 -> "0 B"
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> "${bytes / (1024 * 1024)} MB"
        }
    }

    suspend fun getFileCount(): Int = getAllPythonFiles().size

    suspend fun getFileSizeFromUri(uri: Uri): Long = withContext(Dispatchers.IO) {
        try {
            when (uri.scheme) {
                "file" -> File(uri.path ?: return@withContext -1L).takeIf { it.exists() }?.length()
                    ?: -1L

                else -> context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0) cursor.getLong(idx) else -1L
                    } else -1L
                } ?: -1L
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get file size: ${e.message}")
            -1L
        }
    }

    // ==========================================
    // Import Functionality
    // ==========================================

    suspend fun importFile(sourceFilePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(sourceFilePath)
            if (!sourceFile.exists() || !isSupportedExtension(sourceFile.name)) return@withContext false

            val folderDoc = getRootFolder() ?: return@withContext false
            val extension = sourceFile.extension
            var fileName = sourceFile.name

            if (folderDoc.findFile(fileName) != null) {
                val timestamp = System.currentTimeMillis()
                fileName = "${sourceFile.nameWithoutExtension}_$timestamp.$extension"
            }

            val newFile = folderDoc.createFile(MIME_TYPE_TEXT, fileName) ?: return@withContext false

            sourceFile.inputStream().use { input ->
                context.contentResolver.openOutputStream(newFile.uri)?.use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import file: ${e.message}")
            false
        }
    }

    fun getWorkspaceCacheDir(): File {
        val dir = File(context.cacheDir, "workspace_py")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Mirrors user .py files from SAF storage into cacheDir/workspace_py so Chaquopy's
     * Python runtime can resolve `import local_module` cleanly on Android 10+.
     */
    suspend fun syncWorkspaceToCache(
        activeFileName: String? = null,
        activeLiveCode: String? = null
    ): File = withContext(Dispatchers.IO) {
        val wsDir = getWorkspaceCacheDir()
        val keptNames = HashSet<String>()

        try {
            val files = getAllPythonFiles().take(60)
            for (doc in files) {
                val rawName = doc.name ?: continue
                if (!rawName.endsWith(".py", ignoreCase = true)) continue
                val safeName = sanitizeLocalFileName(rawName) ?: continue
                if (doc.length() > MAX_FILE_SIZE_FOR_EDITOR) continue

                keptNames.add(safeName)
                val targetFile = File(wsDir, safeName)
                val docMtime = doc.lastModified()
                if (!targetFile.exists() || targetFile.lastModified() < docMtime) {
                    val content = readFileFromUriWithLimit(doc.uri, MAX_FILE_SIZE_FOR_EDITOR)
                    targetFile.writeText(content)
                    if (docMtime > 0L) {
                        targetFile.setLastModified(docMtime)
                    }
                }
            }

            if (!activeFileName.isNullOrBlank() && activeLiveCode != null) {
                val safeActive = sanitizeLocalFileName(activeFileName)
                if (safeActive != null && safeActive.endsWith(".py", ignoreCase = true)) {
                    keptNames.add(safeActive)
                    File(wsDir, safeActive).writeText(activeLiveCode)
                }
            }

            wsDir.listFiles()?.forEach { child ->
                if (child.isFile && child.name !in keptNames) {
                    child.delete()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing workspace to cache: ${e.message}", e)
        }
        wsDir
    }

    private fun sanitizeLocalFileName(rawName: String): String? {
        val base = rawName.trim().substringAfterLast('/').substringAfterLast('\\')
        if (base.isEmpty() || base == "." || base == ".." || base.contains("..")) return null
        return base.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun isSupportedExtension(fileName: String?): Boolean {
        return fileName?.endsWith(".py", ignoreCase = true) == true ||
                fileName?.endsWith(".txt", ignoreCase = true) == true
    }
}