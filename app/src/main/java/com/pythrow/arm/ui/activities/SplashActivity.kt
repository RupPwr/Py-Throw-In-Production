package com.pythrow.arm.ui.activities

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import androidx.activity.enableEdgeToEdge
import android.os.Looper
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import com.pythrow.arm.MainActivity
import com.pythrow.arm.utils.PreferencesManager
import com.pythrow.arm.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    private val handler = Handler(Looper.getMainLooper())

    private val splashRunnable = Runnable {
        checkFirstTimeUser()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        showSplashAndNavigate()
    }

    private fun showSplashAndNavigate() {
        handler.postDelayed(splashRunnable, 2000)
    }

    private fun checkFirstTimeUser() {
        if (PreferencesManager.isFirstTime(this)) {
            val intent = Intent(this, OnboardingDialogActivity::class.java)
            startActivity(intent)
            finish()
        } else {
            navigateToMain()
        }
    }

    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(splashRunnable)
        super.onDestroy()
    }
}
