package com.pythrow.arm.utils

import android.util.Log

object SafeCodeExecutor {

    private const val TAG = "SafeCodeExecutor"

    private val dangerousPatterns = listOf(
        DangerousPattern("""(\d+)\s*\*\*\s*(\d{5,})""", "Exponent too large (>= 100,000)", PatternType.CRITICAL),
        DangerousPattern("""pow\(\s*(\d+)\s*,\s*(\d{5,})\s*\)""", "pow() exponent too large (>= 100,000)", PatternType.CRITICAL),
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

    private fun stripComments(code: String): String {
        val sb = StringBuilder(code.length)
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            if (ch == '\\' && i + 1 < code.length && (inSingle || inDouble)) {
                sb.append(ch).append(code[i + 1])
                i += 2
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                sb.append(ch)
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                sb.append(ch)
            } else if (ch == '#' && !inSingle && !inDouble) {
                while (i < code.length && code[i] != '\n') i++
                if (i < code.length) sb.append('\n')
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    fun validateCode(code: String): ValidationResult {
        if (code.isBlank()) {
            return ValidationResult(true, "")
        }

        val sanitized = stripComments(code)
        for (dangerous in dangerousPatterns) {
            try {
                val regex = Regex(dangerous.pattern, RegexOption.IGNORE_CASE)
                val match = regex.find(sanitized) ?: continue

                if (dangerous.pattern.contains("**") || dangerous.pattern.startsWith("pow")) {
                    val exp = match.groupValues.getOrNull(2)?.toLongOrNull() ?: 0L
                    if (exp in 1L..99_999L && !dangerous.pattern.contains("{4,}")) continue
                }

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
