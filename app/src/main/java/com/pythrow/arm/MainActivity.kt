package com.pythrow.arm

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.core.BatteryOptimizer
import com.pythrow.arm.databinding.ActivityMainBinding
import com.pythrow.arm.editor.SoraEditorManager
import com.pythrow.arm.ui.activities.ExamplesActivity
import com.pythrow.arm.ui.activities.FileManagerActivity
import com.pythrow.arm.ui.activities.OutputActivity
import com.pythrow.arm.ui.activities.SettingsActivity
import com.pythrow.arm.utils.FileUtils
import com.pythrow.arm.utils.LocalHistoryManager
import com.pythrow.arm.utils.PreferencesManager
import com.pythrow.arm.utils.PythonExecutor
import com.pythrow.arm.utils.RatingFeedbackManager
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private data class DiagnosticItem(
        val line: Int,
        val col: Int,
        val severity: String,
        val code: String,
        val message: String
    )

    private data class SymbolItem(
        val name: String,
        val kind: String,
        val line: Int
    )

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: SharedPreferences
    private lateinit var fileUtils: FileUtils

    private var currentTextSize = PreferencesManager.DEFAULT_FONT_SIZE

    private var isEditingFile = false
    private var editingFileName: String? = null
    private var previewTitle: String? = null
    private var hasUnsavedChanges = false
    private var lastSavedContent = ""

    private val charCountDebounceKey = "main_char_count"
    private val lintDebounceKey = "main_ast_lint"
    private val cursorDebounceKey = "main_cursor_pos"
    private val dotCompletionDebounceKey = "main_dot_complete"
    private val sessionSaveDebounceKey = "main_session_save"
    private var isRestoringSession = false
    private var isKeyboardVisible = false
    private var lastInlineDiagLine = 1

    private var liveDiagnosticsEnabled = PreferencesManager.DEFAULT_LIVE_DIAGNOSTICS
    private var latestDiagnostics: List<DiagnosticItem> = emptyList()
    private var latestSymbols: List<SymbolItem> = emptyList()

    private var findMatchesList: List<IntRange> = emptyList()
    private var currentMatchIndex = -1
    private var findCaseSensitive = false
    private var findUseRegex = false

    private val quickKeySymbols = listOf(
        "+", "-", "*", "/", "%", "=", "==", "!=", "<", ">", "<=", ">=",
        "&", "|", "^", "~", ":", ",", ".", ";", "(", ")", "[", "]",
        "{", "}", "#", "_", "\\", "\"", "'", "@"
    )

    private val outputLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val line = result.data?.getIntExtra("jump_to_line", -1) ?: -1
            if (line > 0) {
                SoraEditorManager.jumpToLine(binding.editor, line, selectFullLine = true)
            }
        }
    }

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult

        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            fileUtils.savePythonFolderUri(uri)
            Toast.makeText(this, "Folder selected successfully", Toast.LENGTH_SHORT).show()
            saveCode()
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)

        setContentView(binding.root)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val isImeVisible = insets.isVisible(WindowInsetsCompat.Type.ime()) || imeInsets.bottom > 0

            binding.toolbar.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                0
            )
            binding.layoutSidebar.setPadding(
                0,
                0,
                systemBars.right,
                systemBars.bottom
            )
            val density = resources.displayMetrics.density
            val hPadPx = (10 * density).toInt()
            val vPadPx = (14 * density).toInt()
            binding.layoutSidebarTopActions.setPadding(
                hPadPx,
                systemBars.top + vPadPx,
                hPadPx,
                vPadPx
            )
            val bottomInset = if (imeInsets.bottom > 0) imeInsets.bottom else systemBars.bottom
            val params = binding.viewBottomInsetSpacer.layoutParams
            params.height = bottomInset
            binding.viewBottomInsetSpacer.layoutParams = params

            updateQuickKeysVisibility(isImeVisible)
            insets
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.END)
                    return
                }
                if (binding.layoutFindReplace.visibility == View.VISIBLE) {
                    closeFindReplaceBar()
                    return
                }
                if (hasUnsavedChanges) {
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("Unsaved Changes")
                        .setMessage("Save your changes before closing the editor?")
                        .setPositiveButton("Save & Exit") { _, _ ->
                            saveCode(finishAfterSave = true)
                        }
                        .setNegativeButton("Discard") { _, _ ->
                            val restored = lastSavedContent
                            isRestoringSession = true
                            binding.editor.setText(restored)
                            isRestoringSession = false
                            hasUnsavedChanges = false
                            persistActiveSessionSync()
                            isEnabled = false
                            finish()
                        }
                        .setNeutralButton("Cancel", null)
                        .show()
                    return
                }
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        })

        prefs = PreferencesManager.editorPreferences(applicationContext)
        fileUtils = FileUtils(this)

        if (!PythonExecutor.isInitialized()) {
            PythonExecutor.initialize(applicationContext)
        }

        BatteryOptimizer.initialize(applicationContext)

        setupEditor()
        setupQuickKeysToolbar()
        setupListeners()
        loadSettings()
        handleIntentData(savedInstanceState == null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentData(false)
    }

    override fun onResume() {
        super.onResume()
        loadSettings()
        RatingFeedbackManager.onActivityResumed(this)
        RatingFeedbackManager.checkAndPromptIfNeeded(this)
    }

    override fun onPause() {
        super.onPause()
        RatingFeedbackManager.onActivityPaused(this)
        AppOptimizer.cancel(sessionSaveDebounceKey)
        persistActiveSessionSync()
        val content = binding.editor.text.toString()
        if (hasUnsavedChanges && content.isNotBlank()) {
            val key = currentHistoryKey()
            lifecycleScope.launch(Dispatchers.IO) {
                LocalHistoryManager.saveSnapshot(applicationContext, key, content, "Auto-pause")
            }
        }
    }

    override fun onStop() {
        AppOptimizer.cancel(sessionSaveDebounceKey)
        persistActiveSessionSync()
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        BatteryOptimizer.trimOnLowMemory(applicationContext, level)
    }

    private fun setupEditor() {
        val autoIndentEnabled = prefs.getBoolean(
            PreferencesManager.KEY_AUTO_INDENT,
            PreferencesManager.DEFAULT_AUTO_INDENT
        )
        currentTextSize = prefs.getFloat(
            PreferencesManager.KEY_FONT_SIZE,
            PreferencesManager.DEFAULT_FONT_SIZE
        ).coerceIn(
            PreferencesManager.MIN_FONT_SIZE.toFloat(),
            PreferencesManager.MAX_FONT_SIZE.toFloat()
        )

        SoraEditorManager.setupEditor(
            editor = binding.editor,
            context = this,
            textSizeSp = currentTextSize,
            isAutoIndentEnabled = autoIndentEnabled
        )

        binding.editor.subscribeAlways(ContentChangeEvent::class.java) {
            AppOptimizer.smartDebounce(charCountDebounceKey, 150) {
                updateCharCount()
            }
            val lintDelay = AppOptimizer.detectBudget(this).lintDebounceMs
            AppOptimizer.smartDebounce(lintDebounceKey, lintDelay) {
                runOfflineAnalysis()
            }
            AppOptimizer.smartDebounce(dotCompletionDebounceKey, 120L) {
                triggerDotCompletions()
            }
            if (binding.layoutFindReplace.visibility == View.VISIBLE) {
                AppOptimizer.smartDebounce("main_find_refresh", 120) {
                    refreshFindMatches(jumpToFirst = false, selectMatch = false)
                }
            }
            val currentContent = binding.editor.text.toString()
            updateDirtyState(currentContent)
            updateUndoRedoButtons()
            if (!isRestoringSession) {
                scheduleSessionPersist()
            }
        }

        binding.editor.subscribeAlways(SelectionChangeEvent::class.java) {
            AppOptimizer.smartDebounce(cursorDebounceKey, 60) {
                updateCursorPosition()
            }
            AppOptimizer.smartDebounce(dotCompletionDebounceKey, 120L) {
                triggerDotCompletions()
            }
        }

        updateUndoRedoButtons()
        updateCursorPosition()
    }

    private fun setupQuickKeysToolbar() {
        binding.quickKeysContainer.removeAllViews()
        val density = resources.displayMetrics.density
        val minWidthPx = (38 * density).toInt()
        val actionMinWidthPx = (44 * density).toInt()
        val padHPx = (10 * density).toInt()
        val padVPx = (6 * density).toInt()
        val marginPx = (3 * density).toInt()

        fun addQuickKey(
            label: String,
            textColorRes: Int = R.color.text_smooth_white,
            customMinWidth: Int = minWidthPx,
            bold: Boolean = false,
            onClick: () -> Unit
        ) {
            val keyView = TextView(this).apply {
                text = label
                textSize = if (label.length > 1) 13f else 16f
                typeface = if (bold) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.MONOSPACE
                setTextColor(ContextCompat.getColor(this@MainActivity, textColorRes))
                gravity = Gravity.CENTER
                minWidth = customMinWidth
                setPadding(padHPx, padVPx, padHPx, padVPx)
                isFocusable = false
                isFocusableInTouchMode = false
                setBackgroundResource(R.drawable.bg_quick_key_item)
                setOnClickListener { onClick() }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = marginPx
                marginEnd = marginPx
            }
            binding.quickKeysContainer.addView(keyView, lp)
        }

        addQuickKey("TAB", R.color.app_cursor_sky_blue, actionMinWidthPx, bold = true) {
            SoraEditorManager.insertTab(binding.editor)
            updateUndoRedoButtons()
        }
        addQuickKey(">>", R.color.app_accent, minWidthPx, bold = true) {
            SoraEditorManager.indentSelection(binding.editor)
            updateUndoRedoButtons()
        }
        addQuickKey("<<", R.color.app_accent, minWidthPx, bold = true) {
            SoraEditorManager.dedentSelection(binding.editor)
            updateUndoRedoButtons()
        }
        addQuickKey("SNIP", R.color.app_warning, actionMinWidthPx, bold = true) {
            showSnippetsDialog()
        }

        for (symbol in quickKeySymbols) {
            addQuickKey(symbol) {
                insertSymbolToEditor(symbol)
            }
        }
    }

    private fun insertSymbolToEditor(symbol: String) {
        try {
            binding.editor.insertText(symbol, symbol.length)
        } catch (e: Exception) {
            Log.e("MainActivity", "Error inserting symbol: ${e.message}", e)
            val cursor = binding.editor.cursor
            if (cursor.isSelected) {
                binding.editor.text.replace(
                    cursor.leftLine, cursor.leftColumn,
                    cursor.rightLine, cursor.rightColumn,
                    symbol
                )
            } else {
                binding.editor.text.insert(cursor.leftLine, cursor.leftColumn, symbol)
            }
        }
    }

    private fun updateQuickKeysVisibility(isImeVisible: Boolean = isKeyboardVisible) {
        isKeyboardVisible = isImeVisible
        val isQuickKeysEnabled = prefs.getBoolean(
            PreferencesManager.KEY_SHOW_QUICK_KEYS,
            PreferencesManager.DEFAULT_SHOW_QUICK_KEYS
        )
        binding.layoutQuickKeys.visibility = if (isQuickKeysEnabled && isImeVisible) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun setupListeners() {
        // Quick Find toggle on Top Bar
        binding.btnFind.setOnClickListener {
            if (binding.layoutFindReplace.visibility == View.VISIBLE) {
                closeFindReplaceBar()
            } else {
                openFindReplaceBar()
            }
        }

        // Run Button on Top Bar
        binding.btnRun.setOnClickListener {
            launchPythonExecution(scriptArgs = null)
        }

        binding.textCursorPos.setOnClickListener {
            showGoToLineDialog()
        }

        binding.toolbarFileName.setOnClickListener {
            showQuickWorkspaceSwitcher()
        }

        binding.btnUndo.setOnClickListener {
            if (binding.editor.canUndo()) {
                binding.editor.undo()
                updateUndoRedoButtons()
            } else {
                Toast.makeText(this, "Nothing to undo", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRedo.setOnClickListener {
            if (binding.editor.canRedo()) {
                binding.editor.redo()
                updateUndoRedoButtons()
            } else {
                Toast.makeText(this, "Nothing to redo", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnComment.setOnClickListener {
            if (SoraEditorManager.toggleComment(binding.editor)) {
                updateUndoRedoButtons()
            }
        }

        binding.btnDiagnostics.setOnClickListener {
            showDiagnosticsDialog()
        }

        binding.layoutInlineDiagnostic.setOnClickListener {
            val activeLine = binding.editor.cursor.leftLine + 1
            if (activeLine == lastInlineDiagLine) {
                showDiagnosticsDialog()
            } else {
                SoraEditorManager.jumpToLine(binding.editor, lastInlineDiagLine, selectFullLine = false)
            }
        }

        binding.btnRepl.setOnClickListener {
            showInteractiveRepl()
        }

        binding.btnMenu.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.END)
        }

        setupSidebarMenu()
        setupFindReplaceListeners()
    }

    private fun setupFindReplaceListeners() {
        binding.btnCloseFind.setOnClickListener {
            closeFindReplaceBar()
        }

        binding.btnFindCase.setOnClickListener {
            findCaseSensitive = !findCaseSensitive
            updateFindToggleVisuals()
            refreshFindMatches(jumpToFirst = true, selectMatch = false)
        }

        binding.btnFindRegex.setOnClickListener {
            findUseRegex = !findUseRegex
            updateFindToggleVisuals()
            refreshFindMatches(jumpToFirst = true, selectMatch = false)
        }

        binding.btnFindNext.setOnClickListener {
            AppOptimizer.cancel("find_typing")
            if (findMatchesList.isEmpty() && !binding.etFindQuery.text.isNullOrEmpty()) {
                refreshFindMatches(jumpToFirst = false, selectMatch = false)
            }
            navigateFindMatch(step = 1, focusEditor = true)
        }

        binding.btnFindPrev.setOnClickListener {
            AppOptimizer.cancel("find_typing")
            if (findMatchesList.isEmpty() && !binding.etFindQuery.text.isNullOrEmpty()) {
                refreshFindMatches(jumpToFirst = false, selectMatch = false)
            }
            navigateFindMatch(step = -1, focusEditor = true)
        }

        binding.btnReplaceOne.setOnClickListener {
            replaceCurrentMatch()
        }

        binding.btnReplaceAll.setOnClickListener {
            replaceAllMatches()
        }

        binding.etFindQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                AppOptimizer.smartDebounce("find_typing", 90) {
                    refreshFindMatches(jumpToFirst = true, selectMatch = false)
                }
            }
        })

        binding.etFindQuery.setOnEditorActionListener { _, actionId, event ->
            val isSearchOrEnter = actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_NEXT ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isSearchOrEnter) {
                AppOptimizer.cancel("find_typing")
                refreshFindMatches(jumpToFirst = currentMatchIndex < 0, selectMatch = false)
                if (findMatchesList.isNotEmpty()) {
                    navigateFindMatch(step = 1, focusEditor = true)
                } else {
                    Toast.makeText(this, "No matches found", Toast.LENGTH_SHORT).show()
                }
                true
            } else {
                false
            }
        }
    }

    private fun openFindReplaceBar() {
        binding.layoutFindReplace.visibility = View.VISIBLE
        val cursor = binding.editor.cursor
        if (cursor.isSelected && cursor.leftLine == cursor.rightLine) {
            val lineText = binding.editor.text.getLineString(cursor.leftLine)
            val startCol = cursor.leftColumn.coerceIn(0, lineText.length)
            val endCol = cursor.rightColumn.coerceIn(startCol, lineText.length)
            val selected = lineText.substring(startCol, endCol)
            if (selected.isNotEmpty() && selected.length <= 64) {
                binding.etFindQuery.setText(selected)
                binding.etFindQuery.setSelection(selected.length)
            }
        }
        updateFindToggleVisuals()
        refreshFindMatches(jumpToFirst = true, selectMatch = false)
        binding.etFindQuery.post {
            binding.etFindQuery.requestFocus()
            binding.etFindQuery.setSelection(binding.etFindQuery.text?.length ?: 0)
        }
    }

    private fun closeFindReplaceBar() {
        AppOptimizer.cancel("find_typing")
        AppOptimizer.cancel("main_find_refresh")
        binding.layoutFindReplace.visibility = View.GONE
        findMatchesList = emptyList()
        currentMatchIndex = -1
        binding.tvFindCount.text = "0/0"
        binding.editor.requestFocus()
    }

    private fun updateFindToggleVisuals() {
        val activeColor = ContextCompat.getColor(this, R.color.app_accent)
        val inactiveColor = ContextCompat.getColor(this, R.color.app_text_secondary)
        binding.btnFindCase.setTextColor(if (findCaseSensitive) activeColor else inactiveColor)
        binding.btnFindRegex.setTextColor(if (findUseRegex) activeColor else inactiveColor)
    }

    private fun refreshFindMatches(jumpToFirst: Boolean, selectMatch: Boolean = true) {
        val query = binding.etFindQuery.text?.toString().orEmpty()
        val text = binding.editor.text.toString()
        findMatchesList = SoraEditorManager.findMatches(
            text = text,
            query = query,
            caseSensitive = findCaseSensitive,
            useRegex = findUseRegex
        )

        if (findMatchesList.isEmpty()) {
            currentMatchIndex = -1
            binding.tvFindCount.text = "0/0"
            return
        }

        if (!selectMatch) {
            if (jumpToFirst || currentMatchIndex !in findMatchesList.indices) {
                currentMatchIndex = -1
                binding.tvFindCount.text = "0/${findMatchesList.size}"
            } else {
                binding.tvFindCount.text = "${currentMatchIndex + 1}/${findMatchesList.size}"
            }
            return
        }

        if (jumpToFirst || currentMatchIndex !in findMatchesList.indices) {
            currentMatchIndex = 0
        }
        selectCurrentFindMatch(text, focusEditor = false)
    }

    private fun navigateFindMatch(step: Int, focusEditor: Boolean = false) {
        if (findMatchesList.isEmpty()) {
            refreshFindMatches(jumpToFirst = true, selectMatch = true)
            if (focusEditor && findMatchesList.isNotEmpty()) {
                binding.editor.requestFocus()
            }
            return
        }
        val size = findMatchesList.size
        currentMatchIndex = if (currentMatchIndex < 0) {
            if (step >= 0) 0 else size - 1
        } else {
            ((currentMatchIndex + step) % size + size) % size
        }
        selectCurrentFindMatch(binding.editor.text.toString(), focusEditor = focusEditor)
    }

    private fun selectCurrentFindMatch(text: String, focusEditor: Boolean = false) {
        val idx = currentMatchIndex
        if (idx !in findMatchesList.indices) return
        val range = findMatchesList[idx]
        binding.tvFindCount.text = "${idx + 1}/${findMatchesList.size}"
        val startPos = offsetToLineCol(text, range.first)
        val endPos = offsetToLineCol(text, range.last + 1)
        binding.editor.setSelectionRegion(startPos.first, startPos.second, endPos.first, endPos.second)
        if (focusEditor) {
            binding.editor.requestFocus()
        }
    }

    private fun replaceCurrentMatch() {
        val query = binding.etFindQuery.text?.toString().orEmpty()
        if (query.isEmpty()) return
        if (findMatchesList.isEmpty() || currentMatchIndex !in findMatchesList.indices) {
            refreshFindMatches(jumpToFirst = true, selectMatch = true)
            return
        }
        val idx = currentMatchIndex.coerceIn(0, findMatchesList.lastIndex)
        val range = findMatchesList[idx]
        val replacement = binding.etReplaceQuery.text?.toString().orEmpty()
        val text = binding.editor.text.toString()
        if (range.first > range.last || range.last >= text.length) {
            refreshFindMatches(jumpToFirst = true, selectMatch = true)
            return
        }
        val startPos = offsetToLineCol(text, range.first)
        val endPos = offsetToLineCol(text, range.last + 1)
        binding.editor.text.replace(startPos.first, startPos.second, endPos.first, endPos.second, replacement)
        refreshFindMatches(jumpToFirst = false, selectMatch = true)
    }

    private fun replaceAllMatches() {
        val query = binding.etFindQuery.text?.toString().orEmpty()
        if (query.isEmpty() || findMatchesList.isEmpty()) {
            Toast.makeText(this, "No matches to replace", Toast.LENGTH_SHORT).show()
            return
        }
        val replacement = binding.etReplaceQuery.text?.toString().orEmpty()
        val content = binding.editor.text
        val original = content.toString()
        val regex = try {
            if (findUseRegex) {
                if (findCaseSensitive) Regex(query) else Regex(query, RegexOption.IGNORE_CASE)
            } else {
                Regex(Regex.escape(query), if (findCaseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Invalid regex: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        }

        val count = findMatchesList.size
        val updated = if (findUseRegex) {
            regex.replace(original, replacement)
        } else {
            regex.replace(original) { replacement }
        }

        replaceEditorDocumentPreservingUndo(updated)
        refreshFindMatches(jumpToFirst = false)
        Toast.makeText(this, "Replaced $count occurrence(s)", Toast.LENGTH_SHORT).show()
    }

    private fun replaceEditorDocumentPreservingUndo(newText: String) {
        val content = binding.editor.text
        val lastLine = (content.lineCount - 1).coerceAtLeast(0)
        val lastCol = content.getColumnCount(lastLine)
        content.replace(0, 0, lastLine, lastCol, newText)
    }

    private fun offsetToLineCol(text: String, offset: Int): Pair<Int, Int> {
        val safeOffset = offset.coerceIn(0, text.length)
        var line = 0
        var col = 0
        for (i in 0 until safeOffset) {
            val ch = text[i]
            if (ch == '\n') {
                line++
                col = 0
            } else if (ch != '\r') {
                col++
            }
        }
        return line to col
    }

    private fun loadSettings() {
        loadLanguageSettings()
        loadLineNumbersSettings()
        loadAutoIndentSettings()
        loadWordWrapSettings()
        loadFontSettings()
        loadDiagnosticsSettings()
        updateQuickKeysVisibility()
        SoraEditorManager.applyHardwareProfile(binding.editor, this)
    }

    private fun loadLanguageSettings() {
        val syntaxEnabled = prefs.getBoolean(
            PreferencesManager.KEY_SYNTAX_HIGHLIGHT,
            PreferencesManager.DEFAULT_SYNTAX_HIGHLIGHT
        )
        val autoCompleteEnabled = prefs.getBoolean(
            PreferencesManager.KEY_SUGGEST_KEYWORDS,
            PreferencesManager.DEFAULT_SUGGEST_KEYWORDS
        )
        val autoIndentEnabled = prefs.getBoolean(
            PreferencesManager.KEY_AUTO_INDENT,
            PreferencesManager.DEFAULT_AUTO_INDENT
        )

        SoraEditorManager.configureLanguage(
            editor = binding.editor,
            fileName = editingFileName,
            isSyntaxHighlightEnabled = syntaxEnabled,
            isAutoCompleteEnabled = autoCompleteEnabled,
            isAutoIndentEnabled = autoIndentEnabled
        )
    }

    private fun loadLineNumbersSettings() {
        val enabled = prefs.getBoolean(
            PreferencesManager.KEY_LINE_NUMBERS,
            PreferencesManager.DEFAULT_LINE_NUMBERS
        )
        binding.editor.isLineNumberEnabled = enabled
    }

    private fun loadAutoIndentSettings() {
        val enabled = prefs.getBoolean(
            PreferencesManager.KEY_AUTO_INDENT,
            PreferencesManager.DEFAULT_AUTO_INDENT
        )
        SoraEditorManager.applyAutoIndent(binding.editor, enabled)
    }

    private fun loadWordWrapSettings() {
        val enabled = prefs.getBoolean(
            PreferencesManager.KEY_WORD_WRAP,
            PreferencesManager.DEFAULT_WORD_WRAP
        )
        binding.editor.isWordwrap = enabled
    }

    private fun loadFontSettings() {
        val fontFamily = prefs.getString(
            PreferencesManager.KEY_FONT_FAMILY,
            PreferencesManager.DEFAULT_FONT_FAMILY
        ) ?: PreferencesManager.DEFAULT_FONT_FAMILY
        val isBold = prefs.getBoolean(
            PreferencesManager.KEY_FONT_BOLD,
            PreferencesManager.DEFAULT_FONT_BOLD
        )
        currentTextSize = prefs.getFloat(
            PreferencesManager.KEY_FONT_SIZE,
            PreferencesManager.DEFAULT_FONT_SIZE
        ).coerceIn(
            PreferencesManager.MIN_FONT_SIZE.toFloat(),
            PreferencesManager.MAX_FONT_SIZE.toFloat()
        )

        binding.editor.setTextSize(currentTextSize)
        SoraEditorManager.applyFont(binding.editor, this, fontFamily, isBold)
    }

    private fun loadDiagnosticsSettings() {
        liveDiagnosticsEnabled = prefs.getBoolean(
            PreferencesManager.KEY_LIVE_DIAGNOSTICS,
            PreferencesManager.DEFAULT_LIVE_DIAGNOSTICS
        )
        if (liveDiagnosticsEnabled) {
            runOfflineAnalysis()
        } else {
            latestDiagnostics = emptyList()
            binding.btnDiagnostics.text = "Lint off"
            binding.btnDiagnostics.setTextColor(ContextCompat.getColor(this, R.color.app_text_muted))
            updateInlineDiagnosticBanner()
        }
    }

    private fun runOfflineAnalysis() {
        if (!PythonExecutor.isInitialized()) return
        val source = binding.editor.text.toString()

        lifecycleScope.launch {
            val rawJson = withContext(Dispatchers.IO) {
                PythonExecutor.analyzeCode(source)
            }
            if (isFinishing || isDestroyed) return@launch
            parseAnalysisResult(rawJson)
        }
    }

    private fun parseAnalysisResult(rawJson: String) {
        try {
            val root = JSONObject(rawJson)
            val diagArr = root.optJSONArray("diagnostics")
            val symArr = root.optJSONArray("symbols")

            val parsedDiags = mutableListOf<DiagnosticItem>()
            if (diagArr != null) {
                for (i in 0 until diagArr.length()) {
                    val obj = diagArr.optJSONObject(i) ?: continue
                    parsedDiags.add(
                        DiagnosticItem(
                            line = obj.optInt("line", 1),
                            col = obj.optInt("col", 1),
                            severity = obj.optString("severity", "warning"),
                            code = obj.optString("code", ""),
                            message = obj.optString("message", "")
                        )
                    )
                }
            }

            val parsedSyms = mutableListOf<SymbolItem>()
            if (symArr != null) {
                for (i in 0 until symArr.length()) {
                    val obj = symArr.optJSONObject(i) ?: continue
                    parsedSyms.add(
                        SymbolItem(
                            name = obj.optString("name", ""),
                            kind = obj.optString("kind", "function"),
                            line = obj.optInt("line", 1)
                        )
                    )
                }
            }

            latestDiagnostics = parsedDiags
            latestSymbols = parsedSyms

            val autoCompleteEnabled = prefs.getBoolean(
                PreferencesManager.KEY_SUGGEST_KEYWORDS,
                PreferencesManager.DEFAULT_SUGGEST_KEYWORDS
            )
            if (autoCompleteEnabled && parsedSyms.isNotEmpty()) {
                val extra = parsedSyms.map { it.name.substringAfterLast('.') }.filter { it.isNotBlank() }
                SoraEditorManager.updateCompleterKeywords(binding.editor, extra)
            }

            if (!liveDiagnosticsEnabled) {
                binding.btnDiagnostics.text = "Lint off"
                binding.btnDiagnostics.setTextColor(ContextCompat.getColor(this, R.color.app_text_muted))
                updateInlineDiagnosticBanner()
                return
            }

            val errorCount = parsedDiags.count { it.severity == "error" }
            val warnCount = parsedDiags.count { it.severity != "error" }

            when {
                errorCount > 0 -> {
                    val label = if (warnCount > 0) "$errorCount Err · $warnCount Warn" else "$errorCount Err"
                    binding.btnDiagnostics.text = label
                    binding.btnDiagnostics.setTextColor(ContextCompat.getColor(this, R.color.app_error))
                }
                warnCount > 0 -> {
                    binding.btnDiagnostics.text = "$warnCount Warn"
                    binding.btnDiagnostics.setTextColor(ContextCompat.getColor(this, R.color.app_warning))
                }
                else -> {
                    binding.btnDiagnostics.text = "0 issues"
                    binding.btnDiagnostics.setTextColor(ContextCompat.getColor(this, R.color.app_success))
                }
            }
            updateInlineDiagnosticBanner()
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed parsing AST analysis JSON: ${e.message}")
        }
    }

    private fun showDiagnosticsDialog() {
        if (!liveDiagnosticsEnabled) {
            runOfflineAnalysis()
        }

        if (latestDiagnostics.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Code Inspector")
                .setMessage(
                    "No syntax errors or warnings detected.\n" +
                        "Indexed symbols in file: ${latestSymbols.size}"
                )
                .setPositiveButton("Open Outline") { _, _ -> showStructureOutline() }
                .setNegativeButton("Close", null)
                .show()
            return
        }

        val labels = latestDiagnostics.map { d ->
            val tag = if (d.severity == "error") "ERROR" else "WARN"
            "[$tag ${d.code}] Ln ${d.line}: ${d.message}"
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Diagnostics (${latestDiagnostics.size})")
            .setItems(labels) { _, which ->
                val target = latestDiagnostics.getOrNull(which) ?: return@setItems
                SoraEditorManager.jumpToLine(binding.editor, target.line, selectFullLine = true)
            }
            .setNeutralButton("Outline") { _, _ -> showStructureOutline() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showStructureOutline() {
        if (latestSymbols.isEmpty() && binding.editor.text.length > 0 && PythonExecutor.isInitialized()) {
            lifecycleScope.launch {
                val raw = withContext(Dispatchers.IO) {
                    PythonExecutor.analyzeCode(binding.editor.text.toString())
                }
                parseAnalysisResult(raw)
                displayStructureOutlineDialog()
            }
        } else {
            displayStructureOutlineDialog()
        }
    }

    private fun displayStructureOutlineDialog() {
        if (latestSymbols.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Structure Outline")
                .setMessage("No classes, functions, or constants found in this script.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val labels = latestSymbols.map { sym ->
            val icon = when (sym.kind) {
                "class" -> "[C]"
                "method" -> "[M]"
                "constant" -> "[K]"
                else -> "[f]"
            }
            "$icon ${sym.name}   (Ln ${sym.line})"
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Structure Outline (${latestSymbols.size})")
            .setItems(labels) { _, which ->
                val target = latestSymbols.getOrNull(which) ?: return@setItems
                SoraEditorManager.jumpToLine(binding.editor, target.line, selectFullLine = false)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun formatCurrentCode() {
        val original = binding.editor.text.toString()
        if (original.isBlank()) {
            Toast.makeText(this, "Editor is empty", Toast.LENGTH_SHORT).show()
            return
        }
        val key = currentHistoryKey()
        lifecycleScope.launch {
            val formatted = withContext(Dispatchers.IO) {
                LocalHistoryManager.saveSnapshot(applicationContext, key, original, "Before format")
                PythonExecutor.formatCode(original)
            }
            if (formatted == original) {
                Toast.makeText(this@MainActivity, "Code already clean", Toast.LENGTH_SHORT).show()
            } else {
                replaceEditorDocumentPreservingUndo(formatted)
                Toast.makeText(this@MainActivity, "Formatted (PEP 8 spacing)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun currentHistoryKey(): String {
        return editingFileName?.takeIf { isEditingFile && it.isNotBlank() } ?: "scratch_editor"
    }

    private fun showLocalHistory() {
        val key = currentHistoryKey()
        val currentCode = binding.editor.text.toString()
        lifecycleScope.launch {
            val snapshots = LocalHistoryManager.loadSnapshots(applicationContext, key)
            if (snapshots.isEmpty()) {
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("Local History ($key)")
                    .setMessage("No snapshots recorded yet. Snapshots are saved automatically when you save, run, format, or leave the editor.")
                    .setPositiveButton("Save Snapshot Now") { _, _ ->
                        lifecycleScope.launch {
                            LocalHistoryManager.saveSnapshot(applicationContext, key, currentCode, "Manual")
                            Toast.makeText(this@MainActivity, "Snapshot saved", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Close", null)
                    .show()
                return@launch
            }

            val labels = snapshots.map { snap ->
                val (added, removed) = LocalHistoryManager.summarizeLineChanges(snap.content, currentCode)
                val diffText = if (added == 0 && removed == 0) "matches current" else "+$added / -$removed vs now"
                "${snap.formattedTime} · ${snap.label}\n${snap.lineCount} lines ($diffText)"
            }.toTypedArray()

            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle("Local History (${snapshots.size})")
                .setItems(labels) { _, which ->
                    val chosen = snapshots.getOrNull(which) ?: return@setItems
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("Restore ${chosen.formattedTime}?")
                        .setMessage("Label: ${chosen.label}\nLines: ${chosen.lineCount}\nYour current code will also be backed up first.")
                        .setPositiveButton("Restore") { _, _ ->
                            lifecycleScope.launch {
                                LocalHistoryManager.saveSnapshot(applicationContext, key, currentCode, "Before restore")
                                replaceEditorDocumentPreservingUndo(chosen.content)
                                Toast.makeText(this@MainActivity, "Snapshot restored", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
                .setNeutralButton("Save Now") { _, _ ->
                    lifecycleScope.launch {
                        LocalHistoryManager.saveSnapshot(applicationContext, key, currentCode, "Manual")
                        Toast.makeText(this@MainActivity, "Snapshot saved", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun showInteractiveRepl() {
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val smallPad = (8 * density).toInt()

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, smallPad, pad, smallPad)
        }

        val transcriptText = TextView(this).apply {
            text = "Python 3 Offline REPL (local files importable)\n"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setTextIsSelectable(true)
        }

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.app_background))
            setPadding(smallPad, smallPad, smallPad, smallPad)
            addView(transcriptText)
        }
        val scrollLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (230 * density).toInt()
        )
        rootLayout.addView(scrollView, scrollLp)

        val promptInput = EditText(this).apply {
            hint = ">>> Enter Python command (e.g. 2 ** 10)"
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_muted))
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.app_surface_elevated))
            setPadding(smallPad, smallPad, smallPad, smallPad)
            minLines = 2
            maxLines = 5
        }
        val inputLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = smallPad
        }
        rootLayout.addView(promptInput, inputLp)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cornerPx = (3f * density).toInt().coerceAtLeast(1)
        val btnReset = MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.borderlessButtonStyle
        ).apply {
            text = "Reset"
            cornerRadius = cornerPx
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_secondary))
        }
        val btnEval = MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.borderlessButtonStyle
        ).apply {
            text = "Run >>>"
            cornerRadius = cornerPx
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_accent))
        }
        btnRow.addView(btnReset)
        btnRow.addView(btnEval)
        rootLayout.addView(btnRow)

        val pendingBlock = StringBuilder()

        fun appendToTranscript(chunk: String) {
            transcriptText.append(chunk)
            scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
        }

        btnReset.setOnClickListener {
            pendingBlock.setLength(0)
            promptInput.hint = ">>> Enter Python command"
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    PythonExecutor.replEval("", workspaceDir = null, reset = true)
                }
                transcriptText.text = "[REPL namespace reset]\n"
            }
        }

        btnEval.setOnClickListener {
            val line = promptInput.text?.toString().orEmpty()
            if (line.isBlank() && pendingBlock.isEmpty()) return@setOnClickListener

            val prefix = if (pendingBlock.isEmpty()) ">>> " else "... "
            appendToTranscript("$prefix$line\n")
            if (pendingBlock.isNotEmpty()) pendingBlock.append('\n')
            pendingBlock.append(line)
            val statement = pendingBlock.toString()
            promptInput.setText("")

            btnEval.isEnabled = false
            lifecycleScope.launch {
                val raw = withContext(Dispatchers.IO) {
                    val ws = if (fileUtils.isFolderSelected()) {
                        fileUtils.syncWorkspaceToCache(
                            editingFileName,
                            binding.editor.text.toString()
                        ).absolutePath
                    } else {
                        fileUtils.getWorkspaceCacheDir().absolutePath
                    }
                    PythonExecutor.replEval(statement, workspaceDir = ws, reset = false)
                }
                btnEval.isEnabled = true

                try {
                    val json = JSONObject(raw)
                    val incomplete = json.optBoolean("incomplete", false)
                    val output = json.optString("output", "")
                    val error = json.optString("error", "")

                    if (incomplete) {
                        promptInput.hint = "... Continue block (blank line to run)"
                    } else {
                        pendingBlock.setLength(0)
                        promptInput.hint = ">>> Enter Python command"
                        if (output.isNotEmpty()) appendToTranscript(output)
                        if (error.isNotEmpty()) appendToTranscript(error)
                    }
                } catch (e: Exception) {
                    pendingBlock.setLength(0)
                    appendToTranscript("REPL parse error: ${e.message}\n")
                }
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Python Interactive REPL")
            .setView(rootLayout)
            .setNegativeButton("Close", null)
            .show()
    }

    private fun updateSaveButtonState() {
        // Save action is located in the top-right overflow menu
    }

    private fun updateUndoRedoButtons() {
        val canUndo = binding.editor.canUndo()
        val canRedo = binding.editor.canRedo()
        binding.btnUndo.isEnabled = canUndo
        binding.btnUndo.alpha = if (canUndo) 1.0f else 0.4f
        binding.btnRedo.isEnabled = canRedo
        binding.btnRedo.alpha = if (canRedo) 1.0f else 0.4f
    }

    private fun updateInlineDiagnosticBanner() {
        if (!liveDiagnosticsEnabled || latestDiagnostics.isEmpty()) {
            binding.layoutInlineDiagnostic.visibility = View.GONE
            return
        }

        val activeLine = binding.editor.cursor.leftLine + 1
        val lineDiag = latestDiagnostics.firstOrNull { it.line == activeLine && it.severity == "error" }
            ?: latestDiagnostics.firstOrNull { it.line == activeLine }
        val fallbackError = latestDiagnostics.firstOrNull { it.severity == "error" }

        val targetDiag = lineDiag ?: fallbackError
        if (targetDiag == null) {
            binding.layoutInlineDiagnostic.visibility = View.GONE
            return
        }

        lastInlineDiagLine = targetDiag.line
        val isError = targetDiag.severity == "error"
        binding.tvInlineDiagBadge.text = if (isError) "ERR ${targetDiag.code}" else "WARN ${targetDiag.code}"
        binding.tvInlineDiagBadge.setTextColor(
            ContextCompat.getColor(this, if (isError) R.color.app_error else R.color.app_warning)
        )
        val prefix = if (targetDiag.line == activeLine) "Ln ${targetDiag.line}" else "Ln ${targetDiag.line} (jump)"
        binding.tvInlineDiagMsg.text = "$prefix: ${targetDiag.message}"
        binding.tvInlineDiagAction.text = if (targetDiag.line == activeLine) "Inspect" else "Go Ln ${targetDiag.line}"
        binding.layoutInlineDiagnostic.visibility = View.VISIBLE
    }

    private fun triggerDotCompletions() {
        val suggestEnabled = prefs.getBoolean(
            PreferencesManager.KEY_SUGGEST_KEYWORDS,
            PreferencesManager.DEFAULT_SUGGEST_KEYWORDS
        )
        if (!suggestEnabled || !PythonExecutor.isInitialized()) {
            binding.layoutDotCompletions.visibility = View.GONE
            return
        }

        val content = binding.editor.text
        val cursor = binding.editor.cursor
        if (cursor.isSelected || content.lineCount == 0) {
            binding.layoutDotCompletions.visibility = View.GONE
            return
        }

        val lineIdx = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
        val lineStr = content.getLineString(lineIdx)
        val col = cursor.leftColumn.coerceIn(0, lineStr.length)
        val beforeOnLine = lineStr.substring(0, col)
        val dotPos = beforeOnLine.lastIndexOf('.')

        if (dotPos <= 0) {
            binding.layoutDotCompletions.visibility = View.GONE
            return
        }

        val afterDot = beforeOnLine.substring(dotPos + 1)
        val charBeforeDot = beforeOnLine[dotPos - 1]
        val validTargetChar = charBeforeDot.isLetterOrDigit() || charBeforeDot == '_' ||
            charBeforeDot == '\'' || charBeforeDot == '"' || charBeforeDot == ']' || charBeforeDot == '}'
        val validPrefix = afterDot.all { it.isLetterOrDigit() || it == '_' }
        if (!validTargetChar || !validPrefix) {
            binding.layoutDotCompletions.visibility = View.GONE
            return
        }

        val fullSource = content.toString()
        val expectedLine = lineIdx
        val expectedBefore = beforeOnLine

        lifecycleScope.launch {
            val rawJson = withContext(Dispatchers.IO) {
                val wsDir = fileUtils.getWorkspaceCacheDir().absolutePath
                PythonExecutor.getDotCompletions(expectedBefore, fullSource, wsDir)
            }
            if (isFinishing || isDestroyed) return@launch

            val curNow = binding.editor.cursor
            val lineNow = curNow.leftLine.coerceIn(0, (binding.editor.text.lineCount - 1).coerceAtLeast(0))
            val strNow = binding.editor.text.getLineString(lineNow)
            val colNow = curNow.leftColumn.coerceIn(0, strNow.length)
            if (lineNow != expectedLine || strNow.substring(0, colNow) != expectedBefore) {
                return@launch
            }

            renderDotCompletionChips(rawJson)
        }
    }

    private fun renderDotCompletionChips(rawJson: String) {
        try {
            val arr = JSONArray(rawJson)
            if (arr.length() == 0) {
                binding.layoutDotCompletions.visibility = View.GONE
                return
            }

            binding.dotCompletionsContainer.removeAllViews()
            val density = resources.displayMetrics.density
            val padHPx = (10 * density).toInt()
            val padVPx = (5 * density).toInt()
            val marginPx = (3 * density).toInt()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val label = obj.optString("label", "")
                if (label.isEmpty()) continue
                val kind = obj.optString("kind", "attr")
                val isFunc = kind == "function"

                val chip = TextView(this).apply {
                    text = if (isFunc) "$label()" else label
                    textSize = 12.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(
                        ContextCompat.getColor(
                            this@MainActivity,
                            if (isFunc) R.color.app_cursor_sky_blue else R.color.app_text_primary
                        )
                    )
                    gravity = Gravity.CENTER
                    setPadding(padHPx, padVPx, padHPx, padVPx)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setBackgroundResource(R.drawable.bg_quick_key_item)
                    setOnClickListener {
                        if (SoraEditorManager.applyDotCompletion(binding.editor, label, isFunc)) {
                            binding.layoutDotCompletions.visibility = View.GONE
                            updateUndoRedoButtons()
                        }
                    }
                }

                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = marginPx
                    marginEnd = marginPx
                }
                binding.dotCompletionsContainer.addView(chip, lp)
            }

            binding.layoutDotCompletions.scrollTo(0, 0)
            binding.layoutDotCompletions.visibility = View.VISIBLE
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed rendering dot completions: ${e.message}")
            binding.layoutDotCompletions.visibility = View.GONE
        }
    }

    private fun showSnippetsDialog() {
        val snippets = listOf(
            "def function_name():" to "def __CURSOR__():\n    pass",
            "class ClassName:" to "class __CURSOR__:\n    def __init__(self):\n        pass",
            "if __name__ == \"__main__\":" to "if __name__ == \"__main__\":\n    __CURSOR__",
            "for item in items:" to "for item in __CURSOR__:\n    pass",
            "while condition:" to "while __CURSOR__:\n    pass",
            "try / except Exception as e:" to "try:\n    __CURSOR__\nexcept Exception as e:\n    print(e)",
            "with open(...) as f:" to "with open(\"__CURSOR__\", \"r\", encoding=\"utf-8\") as f:\n    data = f.read()",
            "List comprehension" to "[x for x in __CURSOR__]"
        )
        val titles = snippets.map { it.first }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Insert Python Snippet")
            .setItems(titles) { _, which ->
                SoraEditorManager.insertIndentedSnippet(binding.editor, snippets[which].second)
                updateUndoRedoButtons()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchPythonExecution(scriptArgs: String?, profileRun: Boolean = false) {
        val code = binding.editor.text.toString().trim()
        if (code.isEmpty()) {
            Toast.makeText(this, "Enter Python code first!", Toast.LENGTH_SHORT).show()
            return
        }

        val currentName = when {
            isEditingFile && !editingFileName.isNullOrEmpty() -> editingFileName!!
            !previewTitle.isNullOrBlank() -> previewTitle!!
            else -> "Unknown"
        }
        val fullCode = binding.editor.text.toString()
        val historyKey = currentHistoryKey()

        binding.btnRun.isEnabled = false
        lifecycleScope.launch {
            val wsDir = withContext(Dispatchers.IO) {
                LocalHistoryManager.saveSnapshot(applicationContext, historyKey, fullCode, "Before run")
                if (fileUtils.isFolderSelected()) {
                    fileUtils.syncWorkspaceToCache(currentName, fullCode).absolutePath
                } else {
                    val cacheWs = fileUtils.getWorkspaceCacheDir()
                    if (currentName.endsWith(".py", ignoreCase = true)) {
                        java.io.File(cacheWs, currentName).writeText(fullCode)
                    }
                    cacheWs.absolutePath
                }
            }
            binding.btnRun.isEnabled = true

            outputLauncher.launch(
                Intent(this@MainActivity, OutputActivity::class.java).apply {
                    putExtra("code", code)
                    putExtra("file_name", currentName)
                    putExtra("workspace_dir", wsDir)
                    putExtra("profile_run", profileRun)
                    if (!scriptArgs.isNullOrBlank()) {
                        putExtra("script_args", scriptArgs)
                    }
                }
            )
        }
    }

    private fun showRunWithArgsDialog() {
        val code = binding.editor.text.toString().trim()
        if (code.isEmpty()) {
            Toast.makeText(this, "Enter Python code first!", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            hint = "e.g. --mode fast input.txt \"hello world\""
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_muted))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Run with CLI Arguments (sys.argv)")
            .setMessage("Arguments passed after script name:")
            .setView(input)
            .setPositiveButton("Run") { _, _ ->
                launchPythonExecution(input.text?.toString()?.trim())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showGoToLineDialog() {
        val totalLines = binding.editor.text.lineCount.coerceAtLeast(1)
        val input = EditText(this).apply {
            hint = "Line number (1 - $totalLines)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_muted))
        }
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle("Go to Line (1 - $totalLines)")
            .setView(input)
            .setPositiveButton("Go") { _, _ ->
                val target = input.text?.toString()?.trim()?.toIntOrNull()
                if (target != null && target in 1..totalLines) {
                    SoraEditorManager.jumpToLine(binding.editor, target, selectFullLine = false)
                } else {
                    Toast.makeText(this, "Enter a line between 1 and $totalLines", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)

        if (latestSymbols.isNotEmpty()) {
            builder.setNeutralButton("Symbols (${latestSymbols.size})") { _, _ ->
                displayStructureOutlineDialog()
            }
        }
        builder.show()
    }

    private fun showQuickWorkspaceSwitcher() {
        if (!fileUtils.isFolderSelected()) {
            openFileManager()
            return
        }
        lifecycleScope.launch {
            val files = fileUtils.getAllPythonFiles()
            if (files.isEmpty()) {
                Toast.makeText(this@MainActivity, "No files in workspace yet", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val names = files.mapNotNull { it.name }.toTypedArray()
            if (names.isEmpty()) return@launch

            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle("Switch Workspace File (${names.size})")
                .setItems(names) { _, which ->
                    val chosenName = names[which]
                    if (isEditingFile && chosenName == editingFileName) return@setItems
                    val loadChosen = {
                        lifecycleScope.launch {
                            val loaded = fileUtils.readFile(chosenName).orEmpty()
                            isEditingFile = true
                            editingFileName = chosenName
                            previewTitle = null
                            isRestoringSession = true
                            binding.editor.setText(loaded)
                            isRestoringSession = false
                            lastSavedContent = loaded
                            hasUnsavedChanges = false
                            persistActiveSessionSync()
                            updateToolbarFileName()
                            updateCharCount()
                            updateCursorPosition()
                            loadLanguageSettings()
                            updateUndoRedoButtons()
                            runOfflineAnalysis()
                        }
                    }
                    if (hasUnsavedChanges) {
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("Unsaved Changes")
                            .setMessage("Discard unsaved edits and open $chosenName?")
                            .setPositiveButton("Open") { _, _ -> loadChosen() }
                            .setNegativeButton("Cancel", null)
                            .show()
                    } else {
                        loadChosen()
                    }
                }
                .setNeutralButton("File Manager") { _, _ -> openFileManager() }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun showRenameSymbolDialog() {
        val source = binding.editor.text.toString()
        if (source.isBlank()) {
            Toast.makeText(this, "Editor is empty", Toast.LENGTH_SHORT).show()
            return
        }

        val detectedWord = SoraEditorManager.getWordAtCursor(binding.editor).orEmpty()
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etOld = EditText(this).apply {
            hint = "Symbol to rename (e.g. my_var)"
            setText(detectedWord)
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_muted))
        }
        val etNew = EditText(this).apply {
            hint = "New identifier name"
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_muted))
        }
        container.addView(etOld)
        container.addView(etNew)

        MaterialAlertDialogBuilder(this)
            .setTitle("Rename Python Symbol")
            .setMessage("Safely renames matching Python identifiers (ignores strings & comments):")
            .setView(container)
            .setPositiveButton("Rename") { _, _ ->
                val oldName = etOld.text?.toString()?.trim().orEmpty()
                val newName = etNew.text?.toString()?.trim().orEmpty()
                val key = currentHistoryKey()
                lifecycleScope.launch {
                    val raw = withContext(Dispatchers.IO) {
                        LocalHistoryManager.saveSnapshot(applicationContext, key, source, "Before rename")
                        PythonExecutor.renameSymbol(source, oldName, newName)
                    }
                    try {
                        val obj = JSONObject(raw)
                        if (!obj.optBoolean("ok", false)) {
                            Toast.makeText(
                                this@MainActivity,
                                obj.optString("error", "Rename failed"),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@launch
                        }
                        val count = obj.optInt("count", 0)
                        val updated = obj.optString("code", source)
                        if (count == 0 || updated == source) {
                            Toast.makeText(this@MainActivity, "No occurrences changed", Toast.LENGTH_SHORT).show()
                        } else {
                            replaceEditorDocumentPreservingUndo(updated)
                            updateUndoRedoButtons()
                            Toast.makeText(this@MainActivity, "Renamed $count occurrence(s)", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(this@MainActivity, "Rename error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPackagesExplorer() {
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                val wsDir = if (fileUtils.isFolderSelected()) {
                    fileUtils.syncWorkspaceToCache().absolutePath
                } else {
                    fileUtils.getWorkspaceCacheDir().absolutePath
                }
                PythonExecutor.getInstalledModules(wsDir)
            }
            val items = mutableListOf<Pair<String, String>>()
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "")
                    val cat = obj.optString("category", "stdlib")
                    if (name.isNotEmpty()) items.add(name to cat)
                }
            } catch (_: Exception) {}

            if (items.isEmpty()) {
                Toast.makeText(this@MainActivity, "No offline modules indexed", Toast.LENGTH_SHORT).show()
                return@launch
            }

            fun openFilteredList(filterText: String) {
                val q = filterText.trim().lowercase()
                val shown = if (q.isEmpty()) items else items.filter { it.first.lowercase().contains(q) }
                if (shown.isEmpty()) {
                    Toast.makeText(this@MainActivity, "No module matches '$filterText'", Toast.LENGTH_SHORT).show()
                    return
                }
                val labels = shown.map { (modName, cat) ->
                    val badge = when (cat) {
                        "workspace" -> "[local]"
                        "installed" -> "[pkg]"
                        else -> "[stdlib]"
                    }
                    "$badge $modName"
                }.toTypedArray()

                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("Modules (${shown.size}) · Tap to import")
                    .setItems(labels) { _, which ->
                        val chosenMod = shown[which].first
                        val importStmt = "import $chosenMod\n"
                        binding.editor.text.insert(0, 0, importStmt)
                        updateUndoRedoButtons()
                        Toast.makeText(this@MainActivity, "Added: import $chosenMod", Toast.LENGTH_SHORT).show()
                    }
                    .setNeutralButton("Filter") { _, _ ->
                        val filterEt = EditText(this@MainActivity).apply {
                            hint = "Module name (e.g. json, math)"
                            setText(filterText)
                            setSingleLine(true)
                        }
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("Filter Modules")
                            .setView(filterEt)
                            .setPositiveButton("Show") { _, _ -> openFilteredList(filterEt.text?.toString().orEmpty()) }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }

            openFilteredList("")
        }
    }

    private fun showCodeMetricsDialog() {
        val source = binding.editor.text.toString()
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                PythonExecutor.getCodeMetrics(source)
            }
            try {
                val obj = JSONObject(raw)
                val summary = buildString {
                    appendLine("Total Lines: ${obj.optInt("total_lines", 0)}")
                    appendLine("Code Lines: ${obj.optInt("code_lines", 0)}")
                    appendLine("Comment Lines: ${obj.optInt("comment_lines", 0)}")
                    appendLine("Blank Lines: ${obj.optInt("blank_lines", 0)}")
                    appendLine("Functions: ${obj.optInt("functions", 0)}")
                    appendLine("Classes: ${obj.optInt("classes", 0)}")
                    appendLine("Imports: ${obj.optInt("imports", 0)}")
                    append("Characters: ${obj.optInt("characters", 0)}")
                }
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("Code Metrics")
                    .setMessage(summary)
                    .setPositiveButton("OK", null)
                    .show()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Metrics error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupSidebarMenu() {
        fun bindSideAction(view: View, action: () -> Unit) {
            view.setOnClickListener {
                binding.drawerLayout.closeDrawer(GravityCompat.END)
                action()
            }
        }

        fun bindExpandableGroup(header: View, arrow: View, children: View) {
            header.setOnClickListener {
                val expand = children.visibility != View.VISIBLE
                children.visibility = if (expand) View.VISIBLE else View.GONE
                arrow.animate().rotation(if (expand) 180f else 0f).setDuration(150).start()
            }
        }

        // Top 4 constant main buttons
        bindSideAction(binding.btnSideNew) { createNewFile() }
        bindSideAction(binding.btnSideSave) { saveCode() }
        bindSideAction(binding.btnSideFiles) { openFileManager() }
        bindSideAction(binding.btnSideSettings) { openSettings() }

        // Expandable combined groups
        bindExpandableGroup(binding.groupCodeEdit, binding.ivArrowCodeEdit, binding.childrenCodeEdit)
        bindExpandableGroup(binding.groupInspectNav, binding.ivArrowInspectNav, binding.childrenInspectNav)
        bindExpandableGroup(binding.groupRunConsole, binding.ivArrowRunConsole, binding.childrenRunConsole)
        bindExpandableGroup(binding.groupAboutUs, binding.ivArrowAboutUs, binding.childrenAboutUs)
        bindExpandableGroup(binding.groupLegal, binding.ivArrowLegal, binding.childrenLegal)

        // Code & Edit
        bindSideAction(binding.sideFind) { openFindReplaceBar() }
        bindSideAction(binding.sideFormat) { formatCurrentCode() }
        bindSideAction(binding.sideSnippets) { showSnippetsDialog() }
        bindSideAction(binding.sideRenameSymbol) { showRenameSymbolDialog() }

        // Inspect & Navigate
        bindSideAction(binding.sideGoto) { showGoToLineDialog() }
        bindSideAction(binding.sideOutline) { showStructureOutline() }
        bindSideAction(binding.sideCodeMetrics) { showCodeMetricsDialog() }
        bindSideAction(binding.sidePackages) { showPackagesExplorer() }

        // Run & Console
        bindSideAction(binding.sideRunArgs) { showRunWithArgsDialog() }
        bindSideAction(binding.sideProfileRun) { launchPythonExecution(scriptArgs = null, profileRun = true) }
        bindSideAction(binding.sideRepl) { showInteractiveRepl() }

        // Direct options
        bindSideAction(binding.sideHistory) { showLocalHistory() }
        bindSideAction(binding.sideExamples) { openExamples() }
        bindSideAction(binding.sideShare) { shareCode() }
        bindSideAction(binding.sideClear) { clearEditor() }
        bindSideAction(binding.sideAboutApp) { showAboutAppDialog() }

        // About Us submenu
        bindSideAction(binding.sideAboutContact) { openContactSupport() }
        bindSideAction(binding.sideAboutRate) { RatingFeedbackManager.openPlayStore(this) }
        bindSideAction(binding.sideAboutShareApp) { shareAppWithFriends() }

        // Privacy & Terms submenu (opens website directly)
        bindSideAction(binding.sidePrivacyPolicy) {
            openExternalWebsite("https://pythrowppandtc.blogspot.com/2026/01/pythrowprivacypolicy.html")
        }
        bindSideAction(binding.sideTermsConditions) {
            openExternalWebsite("https://pythrowppandtc.blogspot.com/2026/01/pythrowtremsconditions.html")
        }
    }

    private fun openExternalWebsite(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "No browser found to open link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAboutAppDialog() {
        val versionName = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "3.14.0"
        } catch (_: Exception) {
            "3.14.0"
        }
        val runtimeVer = if (PythonExecutor.isInitialized()) {
            PythonExecutor.getRuntimeVersion()
        } else {
            "Python 3.14 (Offline)"
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("About Py Throw")
            .setMessage(
                "Py Throw - Python IDE\n\n" +
                    "App Version: $versionName\n" +
                    "Runtime: $runtimeVer\n" +
                    "Developer: Rup's Laboratory\n\n" +
                    "A fast, offline Python IDE for Android designed to write, inspect, profile, and run Python directly on your device.\n\n" +
                    "Highlights & Features:\n" +
                    "> 100% offline Python execution, Termux terminal & interactive REPL\n" +
                    "> Auto-saved workspace session, local history snapshots & SAF file manager\n" +
                    "> Live AST diagnostics, dot-completion, snippets & symbol rename\n" +
                    "> Find & Replace, PEP 8 formatting, go-to line & outline view\n" +
                    "> Runtime variable explorer, cProfile & memory profiler, CLI args\n" +
                    "> Quick symbol toolbar, customizable coding fonts & 20+ examples\n" +
                    "> Ad-free, private, zero tracking\n\n" +
                    "Learn Python anywhere, anytime!"
            )
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }

    private fun openContactSupport() {
        val supportEmail = "pythrowsprt@gmail.com"
        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$supportEmail")
            putExtra(Intent.EXTRA_SUBJECT, "Py Throw App Support")
        }
        try {
            startActivity(Intent.createChooser(emailIntent, "Contact Support"))
        } catch (_: ActivityNotFoundException) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Contact With Us")
                .setMessage("Developer: Rup's Laboratory\nSupport Email: $supportEmail")
                .setPositiveButton("Copy Email") { _, _ ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Support Email", supportEmail))
                    Toast.makeText(this, "Email copied: $supportEmail", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun shareAppWithFriends() {
        val shareText = "Check out Py Throw - Offline Python IDE for Android!\nhttps://play.google.com/store/apps/details?id=$packageName"
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Py Throw - Python IDE")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                },
                "Share App with Friends"
            )
        )
    }

    private fun createNewFile() {
        if (!fileUtils.isFolderSelected()) {
            Toast.makeText(this, "Please select a folder first by saving a file", Toast.LENGTH_SHORT).show()
            return
        }

        val editText = EditText(this).apply { hint = "Enter filename" }
        MaterialAlertDialogBuilder(this)
            .setTitle("New File")
            .setMessage("Enter filename (without .py)")
            .setView(editText)
            .setPositiveButton("Create") { _, _ ->
                val fileName = editText.text.toString().trim()
                if (fileName.isEmpty()) {
                    Toast.makeText(this, "Filename cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val fullFileName = if (fileName.endsWith(".py")) fileName else "$fileName.py"
                lifecycleScope.launch {
                    try {
                        val newFile = fileUtils.createNewFile(fullFileName)
                        if (newFile != null) {
                            isEditingFile = true
                            editingFileName = fullFileName
                            previewTitle = null
                            isRestoringSession = true
                            binding.editor.setText("")
                            isRestoringSession = false
                            lastSavedContent = ""
                            hasUnsavedChanges = false
                            persistActiveSessionSync()
                            updateSaveButtonState()
                            updateToolbarFileName()
                            updateCharCount()
                            updateCursorPosition()
                            loadLanguageSettings()
                            updateUndoRedoButtons()
                            Toast.makeText(this@MainActivity, "File created", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@MainActivity, "Failed to create file", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun shareCode() {
        val code = binding.editor.text.toString()
        if (code.isEmpty()) {
            Toast.makeText(this, "No code to share!", Toast.LENGTH_SHORT).show()
            return
        }

        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, code)
                    putExtra(Intent.EXTRA_SUBJECT, "Python Code from Py Throw")
                },
                "Share Code"
            )
        )
    }

    private fun openFileManager() {
        startActivity(Intent(this, FileManagerActivity::class.java))
    }

    private fun saveCode(finishAfterSave: Boolean = false) {
        val code = binding.editor.text.toString()
        if (code.isEmpty()) {
            Toast.makeText(this, "No code to save!", Toast.LENGTH_SHORT).show()
            return
        }

        if (!fileUtils.isFolderSelected()) {
            folderPickerLauncher.launch(Uri.EMPTY)
            return
        }

        editingFileName?.takeIf { isEditingFile }?.let { fileName ->
            performSaveCode(fileName = fileName, code = code, overwrite = true, finishAfterSave = finishAfterSave)
            return
        }

        val timestamp = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.getDefault()).format(Date())
        performSaveCode(fileName = "code_$timestamp.py", code = code, overwrite = false, finishAfterSave = finishAfterSave)
    }

    private fun performSaveCode(
        fileName: String,
        code: String,
        overwrite: Boolean,
        finishAfterSave: Boolean = false
    ) {
        lifecycleScope.launch {
            try {
                val isSaved = withContext(Dispatchers.IO) {
                    val saved = fileUtils.saveFile(fileName, code)
                    if (saved) {
                        LocalHistoryManager.saveSnapshot(applicationContext, fileName, code, "Saved")
                        fileUtils.syncWorkspaceToCache(fileName, code)
                    }
                    saved
                }

                if (isSaved) {
                    val message = if (isEditingFile && overwrite) {
                        "File updated: $fileName"
                    } else {
                        "Code saved: $fileName"
                    }
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()

                    isEditingFile = true
                    editingFileName = fileName
                    previewTitle = null
                    lastSavedContent = code
                    hasUnsavedChanges = false
                    persistActiveSessionSync()
                    updateSaveButtonState()
                    updateToolbarFileName()
                    loadLanguageSettings()
                    if (finishAfterSave) {
                        finish()
                    }
                } else {
                    Toast.makeText(this@MainActivity, "Failed to save code", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openExamples() {
        startActivity(Intent(this, ExamplesActivity::class.java))
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    fun clearEditor() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Clear Editor?")
            .setMessage("Are you sure you want to clear all code?")
            .setPositiveButton("Yes") { _, _ ->
                val current = binding.editor.text.toString()
                if (current.isNotBlank()) {
                    val key = currentHistoryKey()
                    lifecycleScope.launch(Dispatchers.IO) {
                        LocalHistoryManager.saveSnapshot(applicationContext, key, current, "Before clear")
                    }
                }
                isRestoringSession = true
                binding.editor.setText("")
                isRestoringSession = false
                lastSavedContent = ""
                hasUnsavedChanges = false
                persistActiveSessionSync()
                updateSaveButtonState()
                updateCharCount()
                updateCursorPosition()
                updateUndoRedoButtons()
                Toast.makeText(this, "Editor cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun handleIntentData(isFreshLaunch: Boolean = false) {
        val intentAction = intent.action
        val intentUri = intent.data

        if (intentAction == Intent.ACTION_VIEW && intentUri != null) {
            openFileFromUri(intentUri)
            return
        }

        if (intentAction == Intent.ACTION_SEND) {
            val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (uri != null) {
                openFileFromUri(uri)
                return
            }
        }

        val exampleCode = intent.getStringExtra("example_code")
        val exampleTitle = intent.getStringExtra("example_title")
        val fileContent = intent.getStringExtra("file_content")
        val fileName = intent.getStringExtra("file_name")

        if (!fileName.isNullOrEmpty()) {
            isEditingFile = true
            editingFileName = fileName
            previewTitle = null
        }

        when {
            !exampleCode.isNullOrEmpty() -> {
                isEditingFile = false
                editingFileName = null
                previewTitle = exampleTitle?.takeIf { it.isNotBlank() }
                isRestoringSession = true
                binding.editor.setText(exampleCode)
                isRestoringSession = false
                lastSavedContent = exampleCode
                hasUnsavedChanges = false
                persistActiveSessionSync()
            }

            fileContent != null -> {
                previewTitle = null
                isRestoringSession = true
                binding.editor.setText(fileContent)
                isRestoringSession = false
                lastSavedContent = fileContent
                hasUnsavedChanges = false
                persistActiveSessionSync()
                if (fileContent.isNotEmpty()) {
                    Toast.makeText(this, "File loaded", Toast.LENGTH_SHORT).show()
                }
            }

            !fileName.isNullOrEmpty() -> {
                lifecycleScope.launch {
                    val content = fileUtils.readFile(fileName).orEmpty()
                    isRestoringSession = true
                    binding.editor.setText(content)
                    isRestoringSession = false
                    lastSavedContent = content
                    hasUnsavedChanges = false
                    persistActiveSessionSync()
                    updateSaveButtonState()
                    updateToolbarFileName()
                    updateCharCount()
                    updateCursorPosition()
                    loadLanguageSettings()
                    updateUndoRedoButtons()
                    runOfflineAnalysis()
                }
            }

            else -> {
                if (!restoreSavedSession() && isFreshLaunch) {
                    isEditingFile = false
                    editingFileName = null
                    previewTitle = null
                    isRestoringSession = true
                    binding.editor.setText(DEFAULT_CODE)
                    isRestoringSession = false
                    lastSavedContent = DEFAULT_CODE
                    hasUnsavedChanges = false
                    persistActiveSessionSync()
                }
            }
        }

        updateSaveButtonState()
        updateToolbarFileName()
        updateCharCount()
        updateCursorPosition()
        loadLanguageSettings()
        updateUndoRedoButtons()
        runOfflineAnalysis()
    }

    private fun openFileFromUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                val size = withContext(Dispatchers.IO) { fileUtils.getFileSizeFromUri(uri) }
                if (size > 0 && size > FileUtils.MAX_FILE_SIZE_FOR_EDITOR) {
                    Toast.makeText(this@MainActivity, "File size too large", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val fileName = withContext(Dispatchers.IO) { getFileNameFromUri(uri) }
                val content = withContext(Dispatchers.IO) { readContentFromUri(uri) }

                if (fileName != null && content != null) {
                    isRestoringSession = true
                    binding.editor.setText(content)
                    isRestoringSession = false
                    isEditingFile = true
                    editingFileName = fileName
                    previewTitle = null
                    lastSavedContent = content
                    hasUnsavedChanges = false
                    persistActiveSessionSync()
                    updateSaveButtonState()
                    updateToolbarFileName()
                    updateCharCount()
                    updateCursorPosition()
                    loadLanguageSettings()
                    updateUndoRedoButtons()
                    runOfflineAnalysis()
                    Toast.makeText(this@MainActivity, "File opened: $fileName", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Failed to read file", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun getFileNameFromUri(uri: Uri): String? {
        return try {
            when (uri.scheme) {
                "file" -> uri.lastPathSegment
                "content" -> {
                    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && index >= 0) {
                            cursor.getString(index)
                        } else {
                            uri.lastPathSegment
                        }
                    }
                }

                else -> uri.lastPathSegment
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun readContentFromUri(uri: Uri): String? {
        return try {
            fileUtils.readFileFromUriWithLimit(uri, FileUtils.MAX_FILE_SIZE_FOR_EDITOR)
                .takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun updateCharCount() {
        val count = binding.editor.text.length
        binding.textCharCount.text = "$count chars"
    }

    private fun updateCursorPosition() {
        val cursor = binding.editor.cursor
        binding.textCursorPos.text = "Ln ${cursor.leftLine + 1}, Col ${cursor.leftColumn + 1}"
        updateInlineDiagnosticBanner()
    }

    private fun updateToolbarFileName() {
        val baseTitle = when {
            isEditingFile && !editingFileName.isNullOrEmpty() -> editingFileName
            !previewTitle.isNullOrBlank() -> previewTitle
            else -> "Unknown"
        }
        binding.toolbarFileName.text = if (hasUnsavedChanges) "• $baseTitle" else baseTitle
    }

    private fun updateDirtyState(currentContent: String) {
        val dirtyNow = currentContent != lastSavedContent
        if (dirtyNow != hasUnsavedChanges) {
            hasUnsavedChanges = dirtyNow
            updateToolbarFileName()
        } else {
            hasUnsavedChanges = dirtyNow
        }
        updateSaveButtonState()
    }

    private fun sessionDir(): File {
        return File(applicationContext.filesDir, "active_session").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun sessionPrefs(): SharedPreferences {
        return applicationContext.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun scheduleSessionPersist() {
        AppOptimizer.smartDebounce(sessionSaveDebounceKey, 250) {
            if (isFinishing || isDestroyed) return@smartDebounce
            val contentSnapshot = binding.editor.text.toString()
            if (contentSnapshot.length > FileUtils.MAX_FILE_SIZE_FOR_EDITOR) return@smartDebounce
            val savedSnapshot = lastSavedContent
            val editingFlag = isEditingFile
            val fileNameSnapshot = editingFileName
            val previewSnapshot = previewTitle
            val cursorLine = binding.editor.cursor.leftLine
            val cursorCol = binding.editor.cursor.leftColumn
            lifecycleScope.launch(Dispatchers.IO) {
                writeSessionToDisk(
                    content = contentSnapshot,
                    savedContent = savedSnapshot,
                    editing = editingFlag,
                    fileName = fileNameSnapshot,
                    preview = previewSnapshot,
                    cursorLine = cursorLine,
                    cursorCol = cursorCol
                )
            }
        }
    }

    private fun persistActiveSessionSync() {
        try {
            val contentSnapshot = binding.editor.text.toString()
            if (contentSnapshot.length > FileUtils.MAX_FILE_SIZE_FOR_EDITOR) return
            writeSessionToDisk(
                content = contentSnapshot,
                savedContent = lastSavedContent,
                editing = isEditingFile,
                fileName = editingFileName,
                preview = previewTitle,
                cursorLine = binding.editor.cursor.leftLine,
                cursorCol = binding.editor.cursor.leftColumn
            )
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed saving active session: ${e.message}")
        }
    }

    private fun writeSessionToDisk(
        content: String,
        savedContent: String,
        editing: Boolean,
        fileName: String?,
        preview: String?,
        cursorLine: Int,
        cursorCol: Int
    ) {
        try {
            val dir = sessionDir()
            File(dir, SESSION_DRAFT_FILE).writeText(content, Charsets.UTF_8)
            File(dir, SESSION_SAVED_FILE).writeText(savedContent, Charsets.UTF_8)
            sessionPrefs().edit()
                .putBoolean(KEY_HAS_SESSION, true)
                .putBoolean(KEY_IS_EDITING_FILE, editing)
                .putString(KEY_EDITING_FILE_NAME, fileName)
                .putString(KEY_PREVIEW_TITLE, preview)
                .putInt(KEY_CURSOR_LINE, cursorLine)
                .putInt(KEY_CURSOR_COL, cursorCol)
                .commit()
        } catch (e: Exception) {
            Log.w("MainActivity", "Error writing active session: ${e.message}")
        }
    }

    private fun restoreSavedSession(): Boolean {
        return try {
            val sp = sessionPrefs()
            if (!sp.getBoolean(KEY_HAS_SESSION, false)) return false
            val dir = sessionDir()
            val draftFile = File(dir, SESSION_DRAFT_FILE)
            if (!draftFile.exists()) return false

            val draftContent = draftFile.readText(Charsets.UTF_8)
            val savedFile = File(dir, SESSION_SAVED_FILE)
            val savedContent = if (savedFile.exists()) savedFile.readText(Charsets.UTF_8) else draftContent

            isEditingFile = sp.getBoolean(KEY_IS_EDITING_FILE, false)
            editingFileName = sp.getString(KEY_EDITING_FILE_NAME, null)
            previewTitle = sp.getString(KEY_PREVIEW_TITLE, null)

            isRestoringSession = true
            binding.editor.setText(draftContent)
            isRestoringSession = false

            lastSavedContent = savedContent
            hasUnsavedChanges = draftContent != savedContent

            val totalLines = binding.editor.text.lineCount.coerceAtLeast(1)
            val targetLine = sp.getInt(KEY_CURSOR_LINE, 0).coerceIn(0, totalLines - 1)
            val maxCol = binding.editor.text.getColumnCount(targetLine).coerceAtLeast(0)
            val targetCol = sp.getInt(KEY_CURSOR_COL, 0).coerceIn(0, maxCol)
            binding.editor.setSelection(targetLine, targetCol)
            true
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed restoring active session: ${e.message}")
            false
        }
    }

    override fun onDestroy() {
        AppOptimizer.cancel(
            charCountDebounceKey,
            lintDebounceKey,
            cursorDebounceKey,
            dotCompletionDebounceKey,
            sessionSaveDebounceKey,
            "find_typing",
            "main_find_refresh"
        )
        binding.editor.release()
        BatteryOptimizer.stopScheduledCleanup()
        super.onDestroy()
    }

    companion object {
        private const val SESSION_PREFS_NAME = "ActiveEditorSession"
        private const val SESSION_DRAFT_FILE = "draft.py"
        private const val SESSION_SAVED_FILE = "saved.py"
        private const val KEY_HAS_SESSION = "has_session"
        private const val KEY_IS_EDITING_FILE = "is_editing_file"
        private const val KEY_EDITING_FILE_NAME = "editing_file_name"
        private const val KEY_PREVIEW_TITLE = "preview_title"
        private const val KEY_CURSOR_LINE = "cursor_line"
        private const val KEY_CURSOR_COL = "cursor_col"

        private const val DEFAULT_CODE = """# Welcome to PyThrow!

name = "Python"
print(f"Hello, {name}!")
"""
    }
}
