package com.pythrow.arm.ui.activities

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.pythrow.arm.MainActivity
import com.pythrow.arm.databinding.ActivityOnboardingDialogBinding
import com.pythrow.arm.utils.PreferencesManager

class OnboardingDialogActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOnboardingDialogBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupCheckboxes()
        setupButtons()
        setupLinks()
    }

    private fun setupCheckboxes() {
        binding.cbTermsConditions.setOnCheckedChangeListener { _, _ ->
            updateAgreeButtonState()
        }

        binding.cbPrivacyPolicy.setOnCheckedChangeListener { _, _ ->
            updateAgreeButtonState()
        }
    }

    private fun updateAgreeButtonState() {
        val isTermsChecked = binding.cbTermsConditions.isChecked
        val isPrivacyChecked = binding.cbPrivacyPolicy.isChecked
        binding.btnAgree.isEnabled = isTermsChecked && isPrivacyChecked
    }

    private fun setupButtons() {
        binding.btnExit.setOnClickListener {
            finishAffinity()
        }

        binding.btnAgree.setOnClickListener {
            if (binding.cbTermsConditions.isChecked && binding.cbPrivacyPolicy.isChecked) {
                PreferencesManager.setFirstTimeComplete(this)
                startActivity(Intent(this, MainActivity::class.java))
                finishAffinity()
            }
        }
    }

    private fun setupLinks() {
        binding.tvTermsLink.paintFlags = binding.tvTermsLink.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        binding.tvTermsLink.setOnClickListener {
            openWebsite("https://pythrowppandtc.blogspot.com/2026/01/pythrowtremsconditions.html")
        }

        binding.tvPrivacyLink.paintFlags = binding.tvPrivacyLink.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        binding.tvPrivacyLink.setOnClickListener {
            openWebsite("https://pythrowppandtc.blogspot.com/2026/01/pythrowprivacypolicy.html")
        }
    }

    private fun openWebsite(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "No browser found to open link", Toast.LENGTH_SHORT).show()
        }
    }
}