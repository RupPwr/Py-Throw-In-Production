package com.pythrow.arm.ui.activities

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pythrow.arm.databinding.ActivitySettingsBinding
import com.pythrow.arm.utils.PreferencesManager

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        prefs = PreferencesManager.editorPreferences(applicationContext)

        setupBackPressedDispatcher()
        setupToolbar()
        loadSettings()
        setupListeners()
    }

    private fun setupBackPressedDispatcher() {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        }
        onBackPressedDispatcher.addCallback(this, callback)
    }

    private fun setupToolbar() {
        binding.btnPrivacy.setOnClickListener {
            try {
                startActivity(Intent(this, PrivacyPolicyActivity::class.java))
            } catch (e: Exception) {
                Log.e("SettingsActivity", "Error opening Privacy Policy: ${e.message}")
                Toast.makeText(this, "Error opening Privacy Policy", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnBack.setOnClickListener {
            finish()
        }
    }

    private fun loadSettings() {
        binding.switchSyntax.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_SYNTAX_HIGHLIGHT,
            PreferencesManager.DEFAULT_SYNTAX_HIGHLIGHT
        )
        binding.switchAutoComplete.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_SUGGEST_KEYWORDS,
            PreferencesManager.DEFAULT_SUGGEST_KEYWORDS
        )
        binding.switchLineNumbers.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_LINE_NUMBERS,
            PreferencesManager.DEFAULT_LINE_NUMBERS
        )
        binding.switchAutoIndent.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_AUTO_INDENT,
            PreferencesManager.DEFAULT_AUTO_INDENT
        )
        binding.switchWordWrap.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_WORD_WRAP,
            PreferencesManager.DEFAULT_WORD_WRAP
        )

        val currentFont = prefs.getString(
            PreferencesManager.KEY_FONT_FAMILY,
            PreferencesManager.DEFAULT_FONT_FAMILY
        ) ?: PreferencesManager.DEFAULT_FONT_FAMILY
        binding.textCurrentFont.text = PreferencesManager.getFontDisplayName(currentFont)

        binding.switchFontBold.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_FONT_BOLD,
            PreferencesManager.DEFAULT_FONT_BOLD
        )

        binding.switchShowExecutionTime.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_SHOW_EXECUTION_TIME,
            PreferencesManager.DEFAULT_SHOW_EXECUTION_TIME
        )

        binding.switchShowQuickKeys.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_SHOW_QUICK_KEYS,
            PreferencesManager.DEFAULT_SHOW_QUICK_KEYS
        )

        binding.switchLiveDiagnostics.isChecked = prefs.getBoolean(
            PreferencesManager.KEY_LIVE_DIAGNOSTICS,
            PreferencesManager.DEFAULT_LIVE_DIAGNOSTICS
        )

        val currentFontSize = prefs.getFloat(
            PreferencesManager.KEY_FONT_SIZE,
            PreferencesManager.DEFAULT_FONT_SIZE
        ).toInt()
        binding.textCurrentFontSize.text = "$currentFontSize sp"
    }

    private fun setupListeners() {
        binding.switchSyntax.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_SYNTAX_HIGHLIGHT, isChecked)
        }

        binding.switchAutoComplete.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_SUGGEST_KEYWORDS, isChecked)
        }

        binding.switchLineNumbers.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_LINE_NUMBERS, isChecked)
        }

        binding.switchAutoIndent.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_AUTO_INDENT, isChecked)
        }

        binding.switchWordWrap.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_WORD_WRAP, isChecked)
        }

        binding.cardCodingFont.setOnClickListener {
            showFontSelectionDialog()
        }

        binding.switchFontBold.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_FONT_BOLD, isChecked)
        }

        binding.switchShowExecutionTime.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_SHOW_EXECUTION_TIME, isChecked)
        }

        binding.switchShowQuickKeys.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_SHOW_QUICK_KEYS, isChecked)
        }

        binding.switchLiveDiagnostics.setOnCheckedChangeListener { _, isChecked ->
            saveBooleanSetting(PreferencesManager.KEY_LIVE_DIAGNOSTICS, isChecked)
        }

        binding.cardFontSize.setOnClickListener {
            showFontSizeDialog()
        }

        binding.btnResetSettings.setOnClickListener {
            showResetDialog()
        }

        binding.btnAbout.setOnClickListener {
            showAboutDialog()
        }
    }

    private fun showFontSelectionDialog() {
        val fontKeys = arrayOf(
            PreferencesManager.FONT_MONOSPACE,
            PreferencesManager.FONT_JETBRAINS_MONO,
            PreferencesManager.FONT_SOURCE_CODE_PRO
        )
        val fontDisplayNames = arrayOf(
            "Default Monospace",
            "JetBrains Mono",
            "Source Code Pro"
        )
        val currentFont = prefs.getString(
            PreferencesManager.KEY_FONT_FAMILY,
            PreferencesManager.DEFAULT_FONT_FAMILY
        ) ?: PreferencesManager.DEFAULT_FONT_FAMILY
        val selectedIndex = fontKeys.indexOf(currentFont).takeIf { it >= 0 } ?: 0

        MaterialAlertDialogBuilder(this)
            .setTitle("Select Coding Font")
            .setSingleChoiceItems(fontDisplayNames, selectedIndex) { dialog, which ->
                val selectedKey = fontKeys[which]
                prefs.edit().putString(PreferencesManager.KEY_FONT_FAMILY, selectedKey).apply()
                binding.textCurrentFont.text = fontDisplayNames[which]
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showFontSizeDialog() {
        val sizes = arrayOf(11, 12, 13, 14, 15, 16, 18, 20, 22)
        val labels = sizes.map { "$it sp" }.toTypedArray()
        val current = prefs.getFloat(
            PreferencesManager.KEY_FONT_SIZE,
            PreferencesManager.DEFAULT_FONT_SIZE
        ).toInt()
        val selectedIndex = sizes.indexOf(current).takeIf { it >= 0 } ?: 2

        MaterialAlertDialogBuilder(this)
            .setTitle("Editor Font Size")
            .setSingleChoiceItems(labels, selectedIndex) { dialog, which ->
                val chosen = sizes[which]
                prefs.edit().putFloat(PreferencesManager.KEY_FONT_SIZE, chosen.toFloat()).apply()
                binding.textCurrentFontSize.text = "$chosen sp"
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveBooleanSetting(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    private fun showResetDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset Settings")
            .setMessage("Reset all settings to default?")
            .setPositiveButton("Yes") { _, _ ->
                saveBooleanSetting(
                    PreferencesManager.KEY_SYNTAX_HIGHLIGHT,
                    PreferencesManager.DEFAULT_SYNTAX_HIGHLIGHT
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_SUGGEST_KEYWORDS,
                    PreferencesManager.DEFAULT_SUGGEST_KEYWORDS
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_LINE_NUMBERS,
                    PreferencesManager.DEFAULT_LINE_NUMBERS
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_AUTO_INDENT,
                    PreferencesManager.DEFAULT_AUTO_INDENT
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_WORD_WRAP,
                    PreferencesManager.DEFAULT_WORD_WRAP
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_SHOW_EXECUTION_TIME,
                    PreferencesManager.DEFAULT_SHOW_EXECUTION_TIME
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_SHOW_QUICK_KEYS,
                    PreferencesManager.DEFAULT_SHOW_QUICK_KEYS
                )
                saveBooleanSetting(
                    PreferencesManager.KEY_LIVE_DIAGNOSTICS,
                    PreferencesManager.DEFAULT_LIVE_DIAGNOSTICS
                )
                prefs.edit()
                    .putString(
                        PreferencesManager.KEY_FONT_FAMILY,
                        PreferencesManager.DEFAULT_FONT_FAMILY
                    )
                    .putBoolean(
                        PreferencesManager.KEY_FONT_BOLD,
                        PreferencesManager.DEFAULT_FONT_BOLD
                    )
                    .putFloat(
                        PreferencesManager.KEY_FONT_SIZE,
                        PreferencesManager.DEFAULT_FONT_SIZE
                    )
                    .apply()
                loadSettings()
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun showAboutDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("About Py Throw")
            .setMessage(
                "Py Throw - Python Interpreter\n\n" +
                    "Version: 3.13.1\n" +
                    "Developer: Rup's Laboratory\n\n" +
                    "A simple yet powerful Python interpreter for Android that allows you to write, execute, and learn Python programming directly on your device.\n\n" +
                    "Features:\n" +
                    "> Offline Python execution\n" +
                    "> Syntax highlighting\n" +
                    "> Auto-complete suggestions\n" +
                    "> Ad-free experience\n" +
                    "> No data collection\n\n" +
                    "Learn Python anywhere, anytime!"
            )
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }
}
