package com.pythrow.arm.utils

import androidx.annotation.Keep

@Keep
interface TerminalOutputCallback {
    fun write(text: String)
    fun onWaitingForInput(prompt: String)
}
