package com.pythrow.arm.ui.activities

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.pythrow.arm.MainActivity
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.databinding.ActivitySplashBinding
import com.pythrow.arm.editor.SoraEditorManager
import com.pythrow.arm.utils.PreferencesManager
import com.pythrow.arm.utils.PythonExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        prewarmAndNavigate()
    }

    private fun prewarmAndNavigate() {
        val startMs = SystemClock.elapsedRealtime()
        lifecycleScope.launch {
            coroutineScope {
                val pyJob = async(Dispatchers.IO) {
                    if (!PythonExecutor.isInitialized()) {
                        PythonExecutor.initialize(applicationContext)
                    }
                    AppOptimizer.detectBudget(applicationContext)
                }
                val editorJob = async(Dispatchers.IO) {
                    SoraEditorManager.initTextMate(applicationContext)
                }
                pyJob.await()
                editorJob.await()
            }

            val elapsed = SystemClock.elapsedRealtime() - startMs
            val remaining = (MIN_SPLASH_MS - elapsed).coerceAtLeast(0L)
            if (remaining > 0L) {
                delay(remaining)
            }

            if (!isFinishing && !isDestroyed) {
                checkFirstTimeUser()
            }
        }
    }

    private fun checkFirstTimeUser() {
        val nextActivity = if (PreferencesManager.isFirstTime(this)) {
            OnboardingDialogActivity::class.java
        } else {
            MainActivity::class.java
        }
        startActivity(Intent(this, nextActivity))
        finish()
    }

    companion object {
        private const val MIN_SPLASH_MS = 750L
    }
}
