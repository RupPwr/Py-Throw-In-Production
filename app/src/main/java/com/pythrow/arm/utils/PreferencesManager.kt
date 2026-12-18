package com.pythrow.arm.utils

import android.content.Context
import android.content.SharedPreferences

object PreferencesManager {

    private const val ONBOARDING_PREFS_NAME = "PyThrow_Preferences"
    private const val EDITOR_PREFS_NAME = "AppSettings"

    const val KEY_FIRST_TIME = "is_first_time_user"
    const val KEY_SYNTAX_HIGHLIGHT = "syntax_highlight"
    const val KEY_SUGGEST_KEYWORDS = "suggest_keywords"
    const val KEY_LINE_NUMBERS = "line_numbers"
    const val KEY_AUTO_INDENT = "auto_indent"
    const val KEY_WORD_WRAP = "word_wrap"
    const val KEY_FONT_FAMILY = "font_family"
    const val KEY_FONT_BOLD = "font_bold"
    const val KEY_SHOW_EXECUTION_TIME = "show_execution_time"
    const val KEY_SHOW_QUICK_KEYS = "show_quick_keys"
    const val KEY_FONT_SIZE = "editor_font_size"
    const val KEY_LIVE_DIAGNOSTICS = "live_diagnostics"

    const val FONT_MONOSPACE = "monospace"
    const val FONT_JETBRAINS_MONO = "jetbrains_mono"
    const val FONT_SOURCE_CODE_PRO = "source_code_pro"
    const val FONT_FIRA_CODE = "fira_code"
    const val FONT_IBM_PLEX_MONO = "ibm_plex_mono"

    const val MIN_FONT_SIZE = 8
    const val MAX_FONT_SIZE = 32

    const val DEFAULT_SYNTAX_HIGHLIGHT = true
    const val DEFAULT_SUGGEST_KEYWORDS = true
    const val DEFAULT_LINE_NUMBERS = true
    const val DEFAULT_AUTO_INDENT = true
    const val DEFAULT_WORD_WRAP = false
    const val DEFAULT_FONT_FAMILY = FONT_MONOSPACE
    const val DEFAULT_FONT_BOLD = false
    const val DEFAULT_SHOW_EXECUTION_TIME = true
    const val DEFAULT_SHOW_QUICK_KEYS = true
    const val DEFAULT_FONT_SIZE = 13f
    const val DEFAULT_LIVE_DIAGNOSTICS = true

    fun getFontDisplayName(fontFamily: String): String {
        return when (fontFamily) {
            FONT_JETBRAINS_MONO -> "JetBrains Mono"
            FONT_SOURCE_CODE_PRO -> "Source Code Pro"
            FONT_FIRA_CODE -> "Fira Code"
            FONT_IBM_PLEX_MONO -> "IBM Plex Mono"
            else -> "Default Monospace"
        }
    }

    private fun onboardingPreferences(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(
            ONBOARDING_PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    fun editorPreferences(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(
            EDITOR_PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    fun isFirstTime(context: Context): Boolean {
        return onboardingPreferences(context).getBoolean(KEY_FIRST_TIME, true)
    }

    fun setFirstTimeComplete(context: Context) {
        onboardingPreferences(context).edit()
            .putBoolean(KEY_FIRST_TIME, false)
            .apply()
    }
}
