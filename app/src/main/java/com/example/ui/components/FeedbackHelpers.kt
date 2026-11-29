package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

const val MASKED_AMOUNT_TEXT = "•••••"

fun maskedAmount(isMasked: Boolean, formattedText: String): String =
    if (isMasked) MASKED_AMOUNT_TEXT else formattedText

class LedgerHaptics(private val view: View) {
    fun confirm() {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(flag)
    }

    fun tick() {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.TEXT_HANDLE_MOVE
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(flag)
    }
}

@Composable
fun rememberLedgerHaptics(): LedgerHaptics {
    val view = LocalView.current
    return remember(view) { LedgerHaptics(view) }
}
