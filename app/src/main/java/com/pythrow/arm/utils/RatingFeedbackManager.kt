package com.pythrow.arm.utils

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pythrow.arm.R
import org.json.JSONArray
import org.json.JSONObject

object RatingFeedbackManager {

    private const val PREFS_NAME = "pythrow_rating_feedback"
    private const val KEY_ACCUMULATED_USAGE_TIME_MS = "accumulated_usage_time_ms"
    private const val KEY_HAS_RATED_OR_SUBMITTED = "has_rated_or_submitted"
    private const val KEY_LAST_PROMPT_TIME_MS = "last_prompt_time_ms"
    private const val KEY_LOCAL_FEEDBACK_LIST = "local_feedback_list"

    // 15 minutes threshold = 15 * 60 * 1000L = 900,000 ms
    const val USAGE_THRESHOLD_MS = 15 * 60 * 1000L
    // Cooldown if postponed = 15 minutes
    const val COOLDOWN_THRESHOLD_MS = 15 * 60 * 1000L

    private var sessionStartTimeMs: Long = 0L

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun onActivityResumed(@Suppress("UNUSED_PARAMETER") context: Context? = null) {
        sessionStartTimeMs = System.currentTimeMillis()
    }

    fun onActivityPaused(context: Context) {
        if (sessionStartTimeMs > 0L) {
            val sessionDuration = System.currentTimeMillis() - sessionStartTimeMs
            if (sessionDuration > 0L) {
                val prefs = getPrefs(context)
                val current = prefs.getLong(KEY_ACCUMULATED_USAGE_TIME_MS, 0L)
                prefs.edit().putLong(KEY_ACCUMULATED_USAGE_TIME_MS, current + sessionDuration).apply()
            }
            sessionStartTimeMs = 0L
        }
    }

    fun getAccumulatedUsageTimeMs(context: Context): Long {
        val prefs = getPrefs(context)
        var total = prefs.getLong(KEY_ACCUMULATED_USAGE_TIME_MS, 0L)
        if (sessionStartTimeMs > 0L) {
            total += (System.currentTimeMillis() - sessionStartTimeMs)
        }
        return total
    }

    fun shouldShowRatingDialog(context: Context): Boolean {
        val prefs = getPrefs(context)
        if (prefs.getBoolean(KEY_HAS_RATED_OR_SUBMITTED, false)) {
            return false
        }

        val totalTime = getAccumulatedUsageTimeMs(context)
        if (totalTime < USAGE_THRESHOLD_MS) {
            return false
        }

        val lastPromptTime = prefs.getLong(KEY_LAST_PROMPT_TIME_MS, 0L)
        if (lastPromptTime > 0L && (System.currentTimeMillis() - lastPromptTime) < COOLDOWN_THRESHOLD_MS) {
            return false
        }

        return true
    }

    fun checkAndPromptIfNeeded(activity: Activity) {
        if (!activity.isFinishing && !activity.isDestroyed && shouldShowRatingDialog(activity)) {
            showRatingDialog(activity)
        }
    }

    fun showRatingDialog(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        val prefs = getPrefs(activity)
        prefs.edit().putLong(KEY_LAST_PROMPT_TIME_MS, System.currentTimeMillis()).apply()

        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_rating_feedback, null)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setView(view)
            .setCancelable(true)
            .create()

        val stars = arrayOf(
            view.findViewById<ImageView>(R.id.star_1),
            view.findViewById<ImageView>(R.id.star_2),
            view.findViewById<ImageView>(R.id.star_3),
            view.findViewById<ImageView>(R.id.star_4),
            view.findViewById<ImageView>(R.id.star_5)
        )

        val tvScoreLabel = view.findViewById<TextView>(R.id.tv_rating_score_label)
        val etFeedback = view.findViewById<EditText>(R.id.et_feedback_comment)
        val btnRatePlayStore = view.findViewById<MaterialButton>(R.id.btn_rate_play_store)
        val btnSubmitFeedback = view.findViewById<MaterialButton>(R.id.btn_submit_feedback)
        val btnMaybeLater = view.findViewById<TextView>(R.id.btn_maybe_later)

        var selectedRating = 5

        fun updateStars(rating: Int) {
            selectedRating = rating
            for (i in stars.indices) {
                if (i < rating) {
                    stars[i].setImageResource(R.drawable.ic_star_filled)
                } else {
                    stars[i].setImageResource(R.drawable.ic_star_outline)
                }
            }
            tvScoreLabel.text = when (rating) {
                1 -> "1 Star - Needs Improvement"
                2 -> "2 Stars - Fair"
                3 -> "3 Stars - Good"
                4 -> "4 Stars - Very Good"
                5 -> "5 Stars - Excellent!"
                else -> "Tap a star to rate"
            }
        }

        updateStars(5)

        for (i in stars.indices) {
            stars[i].setOnClickListener {
                updateStars(i + 1)
            }
        }

        btnRatePlayStore.setOnClickListener {
            dialog.dismiss()
            openPlayStore(activity)
        }

        btnSubmitFeedback.setOnClickListener {
            val comment = etFeedback.text?.toString()?.trim().orEmpty()
            saveFeedbackLocally(activity, selectedRating, comment)
            dialog.dismiss()
            Toast.makeText(activity, "Thank you for your feedback!", Toast.LENGTH_SHORT).show()
        }

        btnMaybeLater.setOnClickListener {
            dialog.dismiss()
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    fun openPlayStore(context: Context) {
        val packageName = context.packageName
        try {
            val marketUri = Uri.parse("market://details?id=$packageName")
            val intent = Intent(Intent.ACTION_VIEW, marketUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            try {
                val webUri = Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                val intent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "Unable to open Google Play Store", Toast.LENGTH_SHORT).show()
                return
            }
        }

        getPrefs(context).edit().putBoolean(KEY_HAS_RATED_OR_SUBMITTED, true).apply()
    }

    fun saveFeedbackLocally(context: Context, rating: Int, comment: String) {
        try {
            val prefs = getPrefs(context)
            val existingJson = prefs.getString(KEY_LOCAL_FEEDBACK_LIST, "[]") ?: "[]"
            val array = JSONArray(existingJson)

            val entry = JSONObject().apply {
                put("rating", rating)
                put("comment", comment)
                put("timestamp", System.currentTimeMillis())
            }
            array.put(entry)

            prefs.edit()
                .putString(KEY_LOCAL_FEEDBACK_LIST, array.toString())
                .putBoolean(KEY_HAS_RATED_OR_SUBMITTED, true)
                .apply()
        } catch (_: Exception) {}
    }
}
