package com.luma.remote

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** Drives the vibration motor directly, because many phones ignore the light system haptic. */
class MotorHaptics(context:Context):HapticFeedback {
    @Suppress("DEPRECATION")
    private val vibrator=context.getSystemService(Vibrator::class.java)
    override fun performHapticFeedback(hapticFeedbackType:HapticFeedbackType) {
        runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(35,VibrationEffect.DEFAULT_AMPLITUDE)) }
    }
}
