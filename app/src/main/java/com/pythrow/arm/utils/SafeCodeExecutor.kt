package com.pythrow.arm.utils

import android.util.Log

object SafeCodeExecutor {

    private const val TAG = "SafeCodeExecutor"

    private val dangerousPatterns = listOf(
        DangerousPattern("""(\d+)\s*\*\*\s*(\d{6,})""", "Exponent too large (>100000)", PatternType.CRITICAL),
        DangerousPattern("""(\d{4,})\s*\*\*\s*(\d{4,})""", "Both base and exponent too large", PatternType.CRITICAL),
        DangerousPattern("""\[.*\]\s*\*\s*(\d{8,})""", "List memory allocation too large", PatternType.CRITICAL),
        DangerousPattern("\".*\"\\s*\\*\\s*(\\d{8,})", "String memory allocation too large", PatternType.CRITICAL),
        DangerousPattern("""\d{10000,}""", "Number literal too large (>10,000 digits)", PatternType.CRITICAL)
    )

    private enum class PatternType {
        CRITICAL,
        WARNING
    }

    private data class DangerousPattern(
        val pattern: String,
        val message: String,
        val type: PatternType
    )

    fun validateCode(code: String): ValidationResult {
        if (code.isBlank()) {
            return ValidationResult(true, "")
        }

        for (dangerous in dangerousPatterns) {
            try {
                val regex = Regex(dangerous.pattern, RegexOption.IGNORE_CASE)
                if (!regex.containsMatchIn(code)) continue

                Log.w(TAG, "Dangerous pattern detected: ${dangerous.message}")
                if (dangerous.type == PatternType.CRITICAL) {
                    return ValidationResult(
                        false,
                        "Code Blocked - Potential Memory / CPU Overflow!\n\n" +
                            "Reason: ${dangerous.message}\n\n" +
                            "This calculation is excessively large and may exhaust device RAM."
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error checking pattern: ${e.message}", e)
            }
        }

        return ValidationResult(true, "")
    }

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String
    )
}
