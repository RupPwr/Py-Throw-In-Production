package com.pythrow.arm.editor

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import android.view.View
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.core.DeviceTier
import com.pythrow.arm.utils.PreferencesManager
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.TextMateNewlineHandler
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.eclipse.tm4e.core.registry.IThemeSource

object SoraEditorManager {

    private const val TAG = "SoraEditorManager"
    private var isTextMateInitialized = false
    private const val THEME_NAME = "pythrow_dark"
    private val typefaceCache = mutableMapOf<String, Typeface>()

    val PYTHON_KEYWORDS = arrayOf(
        // Python Keywords
        "False", "None", "True", "and", "as", "assert", "async", "await",
        "break", "class", "continue", "def", "del", "elif", "else", "except",
        "finally", "for", "from", "global", "if", "import", "in", "is",
        "lambda", "nonlocal", "not", "or", "pass", "raise", "return",
        "try", "while", "with", "yield",

        // Built-in Functions & Types
        "abs", "all", "any", "ascii", "bin", "bool", "breakpoint", "bytearray",
        "bytes", "callable", "chr", "classmethod", "compile", "complex",
        "delattr", "dict", "dir", "divmod", "enumerate", "eval", "exec",
        "filter", "float", "format", "frozenset", "getattr", "globals",
        "hasattr", "hash", "help", "hex", "id", "input", "int", "isinstance",
        "issubclass", "iter", "len", "list", "locals", "map", "max",
        "memoryview", "min", "next", "object", "oct", "open", "ord", "pow",
        "print", "property", "range", "repr", "reversed", "round", "set",
        "setattr", "slice", "sorted", "staticmethod", "str", "sum", "super",
        "tuple", "type", "vars", "zip", "__import__",

        // Common Identifiers & Dunder Methods
        "self", "cls", "__init__", "__str__", "__repr__", "__name__",
        "__main__", "__doc__", "__file__", "__dict__", "__len__", "__getitem__",
        "__setitem__", "__enter__", "__exit__", "__call__", "__iter__", "__next__",

        // Common Built-in Exceptions
        "BaseException", "Exception", "ArithmeticError", "AssertionError",
        "AttributeError", "BufferError", "EOFError", "FileNotFoundError",
        "FloatingPointError", "GeneratorExit", "ImportError", "IndexError",
        "KeyError", "KeyboardInterrupt", "MemoryError", "NameError",
        "NotImplementedError", "OSError", "OverflowError", "RecursionError",
        "ReferenceError", "RuntimeError", "StopIteration", "SyntaxError",
        "SystemError", "SystemExit", "TabError", "TimeoutError", "TypeError",
        "UnboundLocalError", "UnicodeError", "ValueError", "ZeroDivisionError"
    )

    /**
     * Retrieves or creates the cached Typeface based on font family and bold weight.
     */
    fun getTypeface(context: Context, fontFamily: String, isBold: Boolean): Typeface {
        val cacheKey = "${fontFamily}_${if (isBold) "bold" else "normal"}"
        return typefaceCache.getOrPut(cacheKey) {
            try {
                when (fontFamily) {
                    PreferencesManager.FONT_JETBRAINS_MONO -> {
                        val assetPath = if (isBold) "fonts/jetbrains_mono_bold.ttf" else "fonts/jetbrains_mono.ttf"
                        Typeface.createFromAsset(context.assets, assetPath)
                    }
                    PreferencesManager.FONT_SOURCE_CODE_PRO -> {
                        val assetPath = if (isBold) "fonts/source_code_pro_bold.ttf" else "fonts/source_code_pro.ttf"
                        Typeface.createFromAsset(context.assets, assetPath)
                    }
                    PreferencesManager.FONT_FIRA_CODE -> {
                        val assetPath = if (isBold) "fonts/fira_code_bold.ttf" else "fonts/fira_code.ttf"
                        Typeface.createFromAsset(context.assets, assetPath)
                    }
                    PreferencesManager.FONT_IBM_PLEX_MONO -> {
                        val assetPath = if (isBold) "fonts/ibm_plex_mono_bold.ttf" else "fonts/ibm_plex_mono.ttf"
                        Typeface.createFromAsset(context.assets, assetPath)
                    }
                    else -> {
                        Typeface.create(Typeface.MONOSPACE, if (isBold) Typeface.BOLD else Typeface.NORMAL)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading typeface for $fontFamily (bold=$isBold): ${e.message}", e)
                Typeface.create(Typeface.MONOSPACE, if (isBold) Typeface.BOLD else Typeface.NORMAL)
            }
        }
    }

    /**
     * Applies the configured font family and weight to the CodeEditor.
     */
    fun applyFont(editor: CodeEditor, context: Context, fontFamily: String, isBold: Boolean) {
        val typeface = getTypeface(context, fontFamily, isBold)
        editor.typefaceText = typeface
        editor.typefaceLineNumber = typeface
    }

    /**
     * Initializes TextMate registry, grammar, and theme once.
     */
    fun initTextMate(context: Context) {
        if (isTextMateInitialized) return

        try {
            val assets = context.applicationContext.assets
            FileProviderRegistry.getInstance().addFileProvider(AssetsFileResolver(assets))

            val themeSource = IThemeSource.fromInputStream(
                assets.open("textmate/theme_dark.json"),
                "theme_dark.json",
                null
            )
            val themeModel = ThemeModel(themeSource, THEME_NAME).apply {
                setDark(true)
            }
            ThemeRegistry.getInstance().loadTheme(themeModel)
            ThemeRegistry.getInstance().setTheme(THEME_NAME)

            GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")
            isTextMateInitialized = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextMate: ${e.message}", e)
        }
    }

    /**
     * Updates auto indentation state on the editor and its active language/newline handlers.
     */
    fun applyAutoIndent(editor: CodeEditor, isEnabled: Boolean) {
        editor.props.autoIndent = isEnabled
        val lang = editor.editorLanguage
        if (lang is TextMateLanguage) {
            lang.newlineHandler?.isEnabled = isEnabled
            lang.newlineHandlers?.filterIsInstance<TextMateNewlineHandler>()?.forEach {
                it.isEnabled = isEnabled
            }
        }
    }

    /**
     * Configures the CodeEditor instance with theme, font, tab width, and properties.
     */
    fun setupEditor(
        editor: CodeEditor,
        context: Context,
        textSizeSp: Float = 13f,
        isAutoIndentEnabled: Boolean = true
    ) {
        initTextMate(context)

        editor.apply {
            typefaceText = Typeface.MONOSPACE
            typefaceLineNumber = Typeface.MONOSPACE
            tabWidth = 4
            setTextSize(textSizeSp)
            isLineNumberEnabled = true
            setPinLineNumber(true)
            isWordwrap = false

            // Configure editor props
            props.autoIndent = isAutoIndentEnabled
            props.symbolPairAutoCompletion = true
            props.deleteMultiSpaces = 4
            props.highlightMatchingDelimiters = false
            props.boldMatchingDelimiters = false

            // Apply theme
            applyTheme(this)

            // Configure AutoCompletion component
            getComponent(EditorAutoCompletion::class.java).apply {
                setCompletionWndPositionMode(EditorAutoCompletion.WINDOW_POS_MODE_AUTO)
                setEnabledAnimation(true)
            }

            applyHardwareProfile(this, context)
        }
    }

    /**
     * Adjusts SoraEditor animation and layer behavior to keep low-RAM and power-constrained
     * Android devices smooth while unlocking full GPU acceleration on higher-tier hardware.
     */
    fun applyHardwareProfile(editor: CodeEditor, context: Context) {
        val budget = AppOptimizer.detectBudget(context)
        val autoCompletion = editor.getComponent(EditorAutoCompletion::class.java)
        autoCompletion.setEnabledAnimation(budget.tier != DeviceTier.LOW_END)

        val desiredLayer = if (budget.enableHardwareLayer) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
        if (editor.layerType != desiredLayer) {
            editor.setLayerType(desiredLayer, null)
        }
    }

    fun toggleComment(editor: CodeEditor): Boolean {
        return try {
            val content = editor.text
            val cursor = editor.cursor
            val startLine = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val endLine = cursor.rightLine.coerceIn(startLine, (content.lineCount - 1).coerceAtLeast(0))

            val lines = (startLine..endLine).map { content.getLineString(it) }
            val nonEmpty = lines.filter { it.isNotBlank() }
            val shouldUncomment = nonEmpty.isNotEmpty() && nonEmpty.all { it.trimStart().startsWith("#") }

            content.beginBatchEdit()
            try {
                for (lineIdx in startLine..endLine) {
                    val lineStr = content.getLineString(lineIdx)
                    if (lineStr.isBlank() && !shouldUncomment) continue
                    if (shouldUncomment) {
                        val trimmedIdx = lineStr.indexOf('#')
                        if (trimmedIdx >= 0) {
                            val deleteLen = if (trimmedIdx + 1 < lineStr.length && lineStr[trimmedIdx + 1] == ' ') 2 else 1
                            content.delete(lineIdx, trimmedIdx, lineIdx, trimmedIdx + deleteLen)
                        }
                    } else {
                        val indentCount = lineStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
                        content.insert(lineIdx, indentCount, "# ")
                    }
                }
            } finally {
                content.endBatchEdit()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Error toggling comment: ${e.message}")
            false
        }
    }

    fun jumpToLine(editor: CodeEditor, lineOneBased: Int, selectFullLine: Boolean = false) {
        val content = editor.text
        if (content.lineCount <= 0) return
        val targetLine = (lineOneBased - 1).coerceIn(0, content.lineCount - 1)
        val lineLength = content.getColumnCount(targetLine)
        if (selectFullLine && lineLength > 0) {
            editor.setSelectionRegion(targetLine, 0, targetLine, lineLength)
        } else {
            editor.setSelection(targetLine, 0)
        }
        editor.requestFocus()
    }

    fun findMatches(
        text: String,
        query: String,
        caseSensitive: Boolean,
        useRegex: Boolean
    ): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        return try {
            val regex = if (useRegex) {
                if (caseSensitive) Regex(query) else Regex(query, RegexOption.IGNORE_CASE)
            } else {
                Regex(Regex.escape(query), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }
            regex.findAll(text).take(1000).map { it.range }.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun updateCompleterKeywords(editor: CodeEditor, extraSymbols: List<String>) {
        val lang = editor.editorLanguage
        if (lang is TextMateLanguage) {
            val merged = (PYTHON_KEYWORDS.toList() + extraSymbols).distinct().toTypedArray()
            lang.setCompleterKeywords(merged)
        }
    }

    fun indentSelection(editor: CodeEditor, spaces: String = "    "): Boolean {
        return try {
            val content = editor.text
            val cursor = editor.cursor
            val startLine = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val endLine = cursor.rightLine.coerceIn(startLine, (content.lineCount - 1).coerceAtLeast(0))

            content.beginBatchEdit()
            try {
                for (lineIdx in startLine..endLine) {
                    content.insert(lineIdx, 0, spaces)
                }
            } finally {
                content.endBatchEdit()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Error indenting lines: ${e.message}")
            false
        }
    }

    fun dedentSelection(editor: CodeEditor, maxSpaces: Int = 4): Boolean {
        return try {
            val content = editor.text
            val cursor = editor.cursor
            val startLine = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val endLine = cursor.rightLine.coerceIn(startLine, (content.lineCount - 1).coerceAtLeast(0))

            content.beginBatchEdit()
            try {
                for (lineIdx in startLine..endLine) {
                    val lineStr = content.getLineString(lineIdx)
                    if (lineStr.startsWith("\t")) {
                        content.delete(lineIdx, 0, lineIdx, 1)
                    } else {
                        var count = 0
                        while (count < maxSpaces && count < lineStr.length && lineStr[count] == ' ') {
                            count++
                        }
                        if (count > 0) {
                            content.delete(lineIdx, 0, lineIdx, count)
                        }
                    }
                }
            } finally {
                content.endBatchEdit()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Error dedenting lines: ${e.message}")
            false
        }
    }

    fun insertTab(editor: CodeEditor) {
        val cursor = editor.cursor
        if (cursor.isSelected && cursor.leftLine != cursor.rightLine) {
            indentSelection(editor)
        } else {
            val tabStr = "    "
            if (cursor.isSelected) {
                editor.text.replace(cursor.leftLine, cursor.leftColumn, cursor.rightLine, cursor.rightColumn, tabStr)
            } else {
                editor.text.insert(cursor.leftLine, cursor.leftColumn, tabStr)
            }
        }
    }

    fun insertIndentedSnippet(editor: CodeEditor, template: String, cursorMarker: String = "__CURSOR__") {
        try {
            val content = editor.text
            val cursor = editor.cursor
            val lineIdx = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val currentLine = content.getLineString(lineIdx)
            val baseIndent = currentLine.takeWhile { it == ' ' || it == '\t' }

            val rawLines = template.replace("\r\n", "\n").split("\n")
            val indented = rawLines.mapIndexed { index, ln ->
                if (index == 0) ln else if (ln.isEmpty()) "" else "$baseIndent$ln"
            }.joinToString("\n")

            val markerOffset = indented.indexOf(cursorMarker)
            val cleanText = indented.replace(cursorMarker, "")

            val insertLine = cursor.leftLine
            val insertCol = cursor.leftColumn

            if (cursor.isSelected) {
                content.replace(cursor.leftLine, cursor.leftColumn, cursor.rightLine, cursor.rightColumn, cleanText)
            } else {
                content.insert(insertLine, insertCol, cleanText)
            }

            if (markerOffset >= 0) {
                val beforeMarker = cleanText.substring(0, markerOffset)
                val addedLines = beforeMarker.count { it == '\n' }
                val targetLine = insertLine + addedLines
                val targetCol = if (addedLines == 0) {
                    insertCol + beforeMarker.length
                } else {
                    beforeMarker.substringAfterLast('\n').length
                }
                editor.setSelection(targetLine, targetCol)
            }
            editor.requestFocus()
        } catch (e: Exception) {
            Log.w(TAG, "Error inserting snippet: ${e.message}")
        }
    }

    fun applyDotCompletion(editor: CodeEditor, label: String, isFunction: Boolean): Boolean {
        return try {
            val content = editor.text
            val cursor = editor.cursor
            val lineIdx = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val lineStr = content.getLineString(lineIdx)
            val col = cursor.leftColumn.coerceIn(0, lineStr.length)

            val beforeOnLine = lineStr.substring(0, col)
            val dotPos = beforeOnLine.lastIndexOf('.')
            if (dotPos < 0) return false

            val replaceStartCol = dotPos + 1
            val afterCursorChar = if (col < lineStr.length) lineStr[col] else '\u0000'
            val appendParens = isFunction && afterCursorChar != '('
            val inserted = if (appendParens) "$label()" else label

            content.replace(lineIdx, replaceStartCol, lineIdx, col, inserted)
            val targetCol = if (appendParens) {
                replaceStartCol + inserted.length - 1
            } else {
                replaceStartCol + inserted.length
            }
            editor.setSelection(lineIdx, targetCol.coerceIn(0, content.getColumnCount(lineIdx)))
            editor.requestFocus()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Error applying dot completion: ${e.message}")
            false
        }
    }

    fun getWordAtCursor(editor: CodeEditor): String? {
        return try {
            val content = editor.text
            val cursor = editor.cursor
            if (cursor.isSelected && cursor.leftLine == cursor.rightLine) {
                val lnStr = content.getLineString(cursor.leftLine)
                val s = cursor.leftColumn.coerceIn(0, lnStr.length)
                val e = cursor.rightColumn.coerceIn(s, lnStr.length)
                val selected = lnStr.substring(s, e).trim()
                if (selected.isNotEmpty() && selected.all { it.isLetterOrDigit() || it == '_' }) {
                    return selected
                }
            }
            val lineIdx = cursor.leftLine.coerceIn(0, (content.lineCount - 1).coerceAtLeast(0))
            val lineStr = content.getLineString(lineIdx)
            if (lineStr.isEmpty()) return null
            var pos = cursor.leftColumn.coerceIn(0, lineStr.length)
            if (pos == lineStr.length && pos > 0) pos--
            if (!lineStr[pos].isLetterOrDigit() && lineStr[pos] != '_') {
                if (pos > 0 && (lineStr[pos - 1].isLetterOrDigit() || lineStr[pos - 1] == '_')) {
                    pos--
                } else {
                    return null
                }
            }
            var start = pos
            while (start > 0 && (lineStr[start - 1].isLetterOrDigit() || lineStr[start - 1] == '_')) {
                start--
            }
            var end = pos + 1
            while (end < lineStr.length && (lineStr[end].isLetterOrDigit() || lineStr[end] == '_')) {
                end++
            }
            lineStr.substring(start, end).takeIf { it.isNotEmpty() && !it[0].isDigit() }
        } catch (_: Exception) {
            null
        }
    }

    private class PyThrowTextMateColorScheme(
        themeRegistry: ThemeRegistry,
        themeModel: ThemeModel
    ) : TextMateColorScheme(themeRegistry, themeModel) {
        override fun applyDefault() {
            super.applyDefault()
            applyPyThrowUiOverrides(this)
        }
    }

    /**
     * Applies the dark color scheme to the editor.
     */
    fun applyTheme(editor: CodeEditor) {
        try {
            if (isTextMateInitialized) {
                val registry = ThemeRegistry.getInstance()
                editor.colorScheme = PyThrowTextMateColorScheme(registry, registry.currentThemeModel)
            } else {
                applyFallbackColorScheme(editor)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to default color scheme: ${e.message}")
            applyFallbackColorScheme(editor)
        }
    }

    private fun applyPyThrowUiOverrides(scheme: EditorColorScheme) {
        scheme.apply {
            setColor(EditorColorScheme.SELECTION_INSERT, 0xFF66C8FF.toInt())
            setColor(EditorColorScheme.SELECTION_HANDLE, 0xFF4D9DFF.toInt())
            setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_FOREGROUND, 0xFFC9D1D9.toInt())
            setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BACKGROUND, 0x00000000)
            setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_UNDERLINE, 0x00000000)
            setColor(EditorColorScheme.TEXT_SELECTED, 0x00000000)
            setColor(EditorColorScheme.UNDERLINE, 0xFF4D9DFF.toInt())
            setColor(EditorColorScheme.COMPLETION_WND_BACKGROUND, 0xFF1E242C.toInt())
            setColor(EditorColorScheme.COMPLETION_WND_CORNER, 0xFF334050.toInt())
            setColor(EditorColorScheme.COMPLETION_WND_ITEM_CURRENT, 0xFF23384F.toInt())
            setColor(EditorColorScheme.COMPLETION_WND_TEXT_PRIMARY, 0xFFF3F5F7.toInt())
            setColor(EditorColorScheme.COMPLETION_WND_TEXT_SECONDARY, 0xFFB7C0CA.toInt())
            setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, 0xFF1E242C.toInt())
            setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, 0xFFF3F5F7.toInt())
            setColor(EditorColorScheme.DIAGNOSTIC_TOOLTIP_BACKGROUND, 0xFF1E242C.toInt())
            setColor(EditorColorScheme.DIAGNOSTIC_TOOLTIP_BRIEF_MSG, 0xFFF3F5F7.toInt())
            setColor(EditorColorScheme.DIAGNOSTIC_TOOLTIP_DETAILED_MSG, 0xFFB7C0CA.toInt())
            setColor(EditorColorScheme.DIAGNOSTIC_TOOLTIP_ACTION, 0xFF4D9DFF.toInt())
        }
    }

    private fun applyFallbackColorScheme(editor: CodeEditor) {
        editor.colorScheme = EditorColorScheme().apply {
            setColor(EditorColorScheme.WHOLE_BACKGROUND, 0xFF171B21.toInt())
            setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, 0xFF171B21.toInt())
            setColor(EditorColorScheme.LINE_NUMBER, 0xFF8C98A7.toInt())
            setColor(EditorColorScheme.LINE_NUMBER_CURRENT, 0xFFF3F5F7.toInt())
            setColor(EditorColorScheme.CURRENT_LINE, 0xFF1E242C.toInt())
            setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, 0xFF23384F.toInt())
            setColor(EditorColorScheme.TEXT_NORMAL, 0xFFF3F5F7.toInt())
            setColor(EditorColorScheme.KEYWORD, 0xFFC47CFF.toInt())
            setColor(EditorColorScheme.COMMENT, 0xFF7C8C9F.toInt())
            setColor(EditorColorScheme.LITERAL, 0xFF8FD38A.toInt())
            applyPyThrowUiOverrides(this)
        }
    }

    /**
     * Dynamically sets language configuration based on file extension and settings.
     */
    fun configureLanguage(
        editor: CodeEditor,
        fileName: String?,
        isSyntaxHighlightEnabled: Boolean,
        isAutoCompleteEnabled: Boolean,
        isAutoIndentEnabled: Boolean = editor.props.autoIndent
    ) {
        val autoCompletion = editor.getComponent(EditorAutoCompletion::class.java)
        autoCompletion.isEnabled = isAutoCompleteEnabled
        if (!isAutoCompleteEnabled) {
            autoCompletion.hide()
        }

        if (!isSyntaxHighlightEnabled || !isTextMateInitialized) {
            editor.setEditorLanguage(EmptyLanguage())
            applyAutoIndent(editor, isAutoIndentEnabled)
            return
        }

        val scopeName = resolveScopeName(fileName)
        try {
            val language = TextMateLanguage.create(scopeName, isAutoCompleteEnabled)
            if (isAutoCompleteEnabled && scopeName == "source.python") {
                language.setCompleterKeywords(PYTHON_KEYWORDS)
            }
            language.newlineHandler?.isEnabled = isAutoIndentEnabled
            language.newlineHandlers?.filterIsInstance<TextMateNewlineHandler>()?.forEach {
                it.isEnabled = isAutoIndentEnabled
            }
            editor.setEditorLanguage(language)
            applyAutoIndent(editor, isAutoIndentEnabled)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating TextMateLanguage for $scopeName: ${e.message}", e)
            editor.setEditorLanguage(EmptyLanguage())
            applyAutoIndent(editor, isAutoIndentEnabled)
        }
    }

    private fun resolveScopeName(fileName: String?): String {
        if (fileName.isNullOrBlank()) return "source.python"

        val lowerName = fileName.lowercase()
        return when {
            lowerName.endsWith(".py") -> "source.python"
            lowerName.endsWith(".java") -> "source.java"
            else -> "source.python"
        }
    }
}
