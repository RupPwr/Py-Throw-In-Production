package com.pythrow.arm.ui.activities

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pythrow.arm.MainActivity
import com.pythrow.arm.utils.PreferencesManager
import com.pythrow.arm.databinding.ActivityOnboardingDialogBinding

class OnboardingDialogActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOnboardingDialogBinding.inflate(layoutInflater)
        setContentView(binding.root)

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

                val intent = Intent(this, MainActivity::class.java)
                startActivity(intent)
                finishAffinity()
            }
        }
    }

    private fun setupLinks() {
        binding.tvTermsLink.paintFlags = Paint.UNDERLINE_TEXT_FLAG
        binding.tvTermsLink.setOnClickListener {
            openLink("http://pythrowppandtc.blogspot.com/2026/01/pythrowtremsconditions.html")
        }

        binding.tvPrivacyLink.paintFlags = Paint.UNDERLINE_TEXT_FLAG
        binding.tvPrivacyLink.setOnClickListener {
            openLink("http://pythrowppandtc.blogspot.com/2026/01/pythrowprivacypolicy.html")
        }
    }

    private fun openLink(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open link", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPause() {
        try {
            System.gc()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        super.onPause()
    }

    override fun onDestroy() {
        try {
            System.gc()
            Runtime.getRuntime().gc()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        super.onDestroy()
    }
}