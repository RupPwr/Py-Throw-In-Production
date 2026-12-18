package com.pythrow.arm.ui.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pythrow.arm.MainActivity
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.databinding.ActivityFileManagerBinding
import com.pythrow.arm.ui.adapters.FileAdapter
import com.pythrow.arm.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FileManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFileManagerBinding
    private lateinit var fileUtils: FileUtils
    private lateinit var fileAdapter: FileAdapter

    private var visibleFiles: List<DocumentFile> = emptyList()
    private var allFiles: List<DocumentFile> = emptyList()
    private var selectedFiles: MutableSet<Uri> = linkedSetOf()
    private var isSelectionMode = false

    private val searchDebounceKey = "file_manager_search"

    private var pendingFolderAction: (() -> Unit)? = null

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let(::importFileFromDevice)
    }

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        val action = pendingFolderAction
        pendingFolderAction = null
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            fileUtils.savePythonFolderUri(uri)
            showMessage("Workspace folder selected")
            loadFiles()
            action?.invoke()
        } catch (e: Exception) {
            showMessage("Folder error: ${e.message}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityFileManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            binding.bottomNavigationBar.setPadding(0, 0, 0, systemBars.bottom)
            insets
        }

        fileUtils = FileUtils(this)

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        loadFiles()
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener { finish() }
    }

    private fun setupRecyclerView() {
        fileAdapter = FileAdapter(
            initialFiles = emptyList(),
            onFileAction = { documentFile, action -> handleFileAction(documentFile, action) },
            onSelectionChanged = { selectedSet -> updateSelectionUI(selectedSet) }
        )

        binding.fileRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@FileManagerActivity)
            adapter = fileAdapter
        }
    }

    private fun ensureWorkspaceFolderSelected(onReady: () -> Unit): Boolean {
        if (fileUtils.isFolderSelected()) return true
        MaterialAlertDialogBuilder(this)
            .setTitle("Select Workspace Folder")
            .setMessage("Choose a folder on your device where Py Throw can store and run your Python files.")
            .setPositiveButton("Select Folder") { _, _ ->
                pendingFolderAction = onReady
                folderPickerLauncher.launch(Uri.EMPTY)
            }
            .setNegativeButton("Cancel", null)
            .show()
        return false
    }

    private fun setupListeners() {
        binding.actionNewFile.setOnClickListener {
            if (ensureWorkspaceFolderSelected { showNewFileDialog() }) {
                showNewFileDialog()
            }
        }
        binding.actionImportFile.setOnClickListener {
            if (ensureWorkspaceFolderSelected { filePickerLauncher.launch("*/*") }) {
                filePickerLauncher.launch("*/*")
            }
        }

        binding.actionRefresh.setOnClickListener {
            AppOptimizer.cancel(searchDebounceKey)
            loadFiles(scrollToTop = true)
            showMessage("Files refreshed")
        }

        binding.actionDelete.setOnClickListener {
            if (isSelectionMode && selectedFiles.isNotEmpty()) {
                showDeleteSelectedConfirmation()
            } else {
                showDeleteAllConfirmation()
            }
        }

        binding.btnClearSearch.visibility = View.INVISIBLE

        binding.searchFiles.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClearSearch.visibility = if (s.isNullOrEmpty()) View.INVISIBLE else View.VISIBLE
                AppOptimizer.smartDebounce(searchDebounceKey, 250L) {
                    filterFiles(s.toString())
                }
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.btnClearSearch.setOnClickListener {
            binding.searchFiles.setText("")
            AppOptimizer.cancel(searchDebounceKey)
            binding.btnClearSearch.visibility = View.INVISIBLE
            filterFiles("")
        }

        binding.btnSelectFolder.setOnClickListener {
            pendingFolderAction = null
            folderPickerLauncher.launch(Uri.EMPTY)
        }
    }

    private fun loadFiles(scrollToTop: Boolean = false) {
        AppOptimizer.cancel(searchDebounceKey)
        lifecycleScope.launch {
            try {
                val files = fileUtils.getAllPythonFiles()
                allFiles = files
                val activeQuery = binding.searchFiles.text?.toString().orEmpty()
                visibleFiles = if (activeQuery.isBlank()) {
                    files
                } else {
                    val normalizedQuery = activeQuery.lowercase().trim()
                    files.filter { file ->
                        file.name?.lowercase()?.contains(normalizedQuery) == true
                    }
                }
                selectedFiles.clear()
                isSelectionMode = false
                binding.labelDelete.text = "Delete All"
                fileAdapter.updateFiles(visibleFiles)
                updateEmptyState()
                updateFileStats()
                if (scrollToTop && visibleFiles.isNotEmpty()) {
                    binding.fileRecyclerView.scrollToPosition(0)
                }
            } catch (e: Exception) {
                showMessage("Error loading files: ${e.message}")
            }
        }
    }

    private fun filterFiles(query: String) {
        lifecycleScope.launch(Dispatchers.Default) {
            val filtered = if (query.isBlank()) {
                allFiles
            } else {
                val normalizedQuery = query.lowercase().trim()
                allFiles.filter { file ->
                    file.name?.lowercase()?.contains(normalizedQuery) == true
                }
            }

            withContext(Dispatchers.Main) {
                visibleFiles = filtered
                fileAdapter.updateFiles(filtered)
                updateEmptyState()
                updateFileStats()
            }
        }
    }

    private fun updateSelectionUI(selectedSet: Set<DocumentFile>) {
        selectedFiles = selectedSet.mapTo(linkedSetOf()) { it.uri }
        isSelectionMode = selectedFiles.isNotEmpty()

        binding.fileCountLabel.text = if (isSelectionMode) {
            "${selectedFiles.size} Selected"
        } else {
            "${visibleFiles.size} Files"
        }

        binding.labelDelete.text = if (isSelectionMode) {
            "Delete (${selectedFiles.size})"
        } else {
            "Delete All"
        }
    }

    private fun updateFileStats() {
        val totalSize = visibleFiles.sumOf { it.length() / 1024 }
        binding.fileCountLabel.text = "${visibleFiles.size} Files"
        binding.fileSizeLabel.text = "$totalSize KB"
    }

    private fun updateEmptyState() {
        val hasFolder = fileUtils.isFolderSelected()
        val isEmpty = visibleFiles.isEmpty()
        binding.emptyStateContainer.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.fileRecyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE

        if (isEmpty) {
            val isSearching = !binding.searchFiles.text.isNullOrBlank()
            when {
                !hasFolder -> {
                    binding.tvEmptyTitle.text = "No Save Folder Selected"
                    binding.tvEmptySubtitle.text = "Select a destination folder on your device to store and manage Python files"
                    binding.btnSelectFolder.visibility = View.VISIBLE
                }
                isSearching && allFiles.isNotEmpty() -> {
                    binding.tvEmptyTitle.text = "No Matching Files"
                    binding.tvEmptySubtitle.text = "Try searching with a different filename"
                    binding.btnSelectFolder.visibility = View.GONE
                }
                else -> {
                    binding.tvEmptyTitle.text = "No Python Files Found"
                    binding.tvEmptySubtitle.text = "Create a new file or import one"
                    binding.btnSelectFolder.visibility = View.GONE
                }
            }
        }
    }

    private fun handleFileAction(docFile: DocumentFile, action: String) {
        when (action) {
            "open" -> openFileInEditor(docFile, isEditing = false)
            "edit" -> openFileInEditor(docFile, isEditing = true)
            "delete" -> showDeleteConfirmation(docFile)
            "rename" -> showRenameDialog(docFile)
        }
    }

    private fun openFileInEditor(docFile: DocumentFile, isEditing: Boolean) {
        if (docFile.length() > FileUtils.MAX_FILE_SIZE_FOR_EDITOR) {
            showMessage("File size too large")
            return
        }

        lifecycleScope.launch {
            try {
                val content = fileUtils.readFile(docFile.name).orEmpty()
                val intent = Intent(this@FileManagerActivity, MainActivity::class.java).apply {
                    putExtra("file_name", docFile.name)
                    putExtra("file_content", content)
                    putExtra("is_editing", isEditing)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                showMessage("Failed to process file: ${e.message}")
            }
        }
    }

    private fun createNewFile(fileName: String) {
        lifecycleScope.launch {
            try {
                val fullFileName = if (fileName.endsWith(".py")) fileName else "$fileName.py"
                val newFile = fileUtils.createNewFile(fullFileName)

                if (newFile != null) {
                    showMessage("File created: $fullFileName")
                    loadFiles()
                    openFileInEditor(newFile, isEditing = true)
                } else {
                    showMessage("Failed to create file")
                }
            } catch (e: Exception) {
                showMessage("Failed to create file: ${e.message}")
            }
        }
    }

    private fun renameFile(docFile: DocumentFile, newName: String) {
        lifecycleScope.launch {
            val newFileName = if (newName.endsWith(".py")) newName else "$newName.py"
            val oldName = docFile.name ?: return@launch

            if (fileUtils.renameFile(oldName, newFileName)) {
                withContext(Dispatchers.IO) { fileUtils.syncWorkspaceToCache() }
                showMessage("File renamed")
                loadFiles()
            } else {
                showMessage("Failed to rename file")
            }
        }
    }

    private fun deleteFile(docFile: DocumentFile) {
        lifecycleScope.launch {
            val fileName = docFile.name ?: return@launch
            if (fileUtils.deleteFile(fileName)) {
                withContext(Dispatchers.IO) { fileUtils.syncWorkspaceToCache() }
                showMessage("File deleted")
                loadFiles()
            } else {
                showMessage("Failed to delete file")
            }
        }
    }

    private fun deleteAllFiles() {
        lifecycleScope.launch {
            if (fileUtils.deleteAllFiles()) {
                withContext(Dispatchers.IO) { fileUtils.syncWorkspaceToCache() }
                allFiles = emptyList()
                visibleFiles = emptyList()
                selectedFiles.clear()
                isSelectionMode = false
                binding.labelDelete.text = "Delete All"
                fileAdapter.updateFiles(emptyList())
                updateEmptyState()
                updateFileStats()
                showMessage("All files deleted")
            } else {
                showMessage("Failed to delete all files")
            }
        }
    }

    private fun deleteSelectedFiles() {
        lifecycleScope.launch {
            val selectedUris = selectedFiles.toList()
            val deletedCount = withContext(Dispatchers.IO) {
                val count = selectedUris.count { uri ->
                    DocumentFile.fromSingleUri(this@FileManagerActivity, uri)?.delete() == true
                }
                if (count > 0) {
                    fileUtils.syncWorkspaceToCache()
                }
                count
            }

            selectedFiles.clear()
            isSelectionMode = false
            loadFiles()
            showMessage("$deletedCount file(s) deleted")
        }
    }

    private fun importFileFromDevice(uri: Uri) {
        lifecycleScope.launch {
            try {
                val size = fileUtils.getFileSizeFromUri(uri)
                if (size > 0 && size > FileUtils.MAX_FILE_SIZE_FOR_EDITOR) {
                    showMessage("File size too large")
                    return@launch
                }

                val fileName = getFileNameFromUri(uri) ?: return@launch
                val extension = fileName.substringAfterLast(".", "")
                if (extension !in listOf("txt", "py")) {
                    showMessage("Only .txt and .py files allowed")
                    return@launch
                }

                val success = withContext(Dispatchers.IO) {
                    val folderUri = fileUtils.getPythonFolderUri() ?: return@withContext false
                    val folderDoc = DocumentFile.fromTreeUri(this@FileManagerActivity, folderUri)
                        ?: return@withContext false

                    var finalFileName = fileName
                    if (folderDoc.findFile(fileName) != null) {
                        val baseName = fileName.substringBeforeLast(".")
                        finalFileName = "${baseName}_${System.currentTimeMillis()}.$extension"
                    }

                    val mime = if (extension == "py") "text/x-python" else "text/plain"
                    val newFile = folderDoc.createFile(mime, finalFileName) ?: return@withContext false

                    try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            contentResolver.openOutputStream(newFile.uri)?.use { output ->
                                input.copyTo(output)
                                true
                            } ?: false
                        } ?: false
                    } catch (_: Exception) {
                        false
                    }
                }

                if (success) {
                    withContext(Dispatchers.IO) { fileUtils.syncWorkspaceToCache() }
                    showMessage("File imported successfully")
                    loadFiles()
                } else {
                    showMessage("Failed to copy file")
                }
            } catch (e: Exception) {
                showMessage("Error importing file: ${e.message}")
            }
        }
    }

    private fun getFileNameFromUri(uri: Uri): String? {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && index >= 0) {
                    cursor.getString(index)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showNewFileDialog() {
        val editText = EditText(this).apply { hint = "Enter filename" }
        MaterialAlertDialogBuilder(this)
            .setTitle("New File")
            .setMessage("Enter filename (without .py)")
            .setView(editText)
            .setPositiveButton("Create") { _, _ ->
                val fileName = editText.text.toString().trim()
                if (fileName.isNotEmpty()) {
                    createNewFile(fileName)
                } else {
                    showMessage("Filename cannot be empty")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRenameDialog(docFile: DocumentFile) {
        val editText = EditText(this).apply {
            setText(docFile.name.orEmpty().substringBeforeLast('.'))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Rename File")
            .setMessage("Enter new name")
            .setView(editText)
            .setPositiveButton("Rename") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotEmpty()) {
                    renameFile(docFile, newName)
                } else {
                    showMessage("Filename cannot be empty")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirmation(docFile: DocumentFile) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete File")
            .setMessage("Delete ${docFile.name}?")
            .setPositiveButton("Delete") { _, _ -> deleteFile(docFile) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteAllConfirmation() {
        if (visibleFiles.isEmpty()) {
            showMessage("No files to delete")
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Delete All")
            .setMessage("Delete all Python files?")
            .setPositiveButton("Delete") { _, _ -> deleteAllFiles() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteSelectedConfirmation() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete Selected Files")
            .setMessage("Delete ${selectedFiles.size} selected file(s)?")
            .setPositiveButton("Delete") { _, _ -> deleteSelectedFiles() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onStop() {
        AppOptimizer.cancel(searchDebounceKey)
        super.onStop()
    }

    override fun onDestroy() {
        visibleFiles = emptyList()
        allFiles = emptyList()
        selectedFiles.clear()
        super.onDestroy()
    }
}
