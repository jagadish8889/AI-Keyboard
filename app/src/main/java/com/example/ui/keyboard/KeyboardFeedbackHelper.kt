package com.example.ui.keyboard

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

enum class KeySoundType {
    STANDARD,
    DELETE,
    SPACE,
    RETURN
}

object KeyboardFeedbackHelper {

    fun triggerKeyFeedback(
        context: Context,
        view: View?,
        hapticEnabled: Boolean,
        vibrationIntensity: Float,
        soundEnabled: Boolean,
        soundVolume: Float,
        soundType: KeySoundType = KeySoundType.STANDARD
    ) {
        if (soundEnabled && soundVolume > 0.02f) {
            playKeySound(context, soundVolume, soundType)
        }
        if (hapticEnabled && vibrationIntensity > 0.02f) {
            triggerVibration(context, view, vibrationIntensity)
        }
    }

    private fun playKeySound(context: Context, volume: Float, soundType: KeySoundType) {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val effect = when (soundType) {
                KeySoundType.STANDARD -> AudioManager.FX_KEYPRESS_STANDARD
                KeySoundType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                KeySoundType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeySoundType.RETURN -> AudioManager.FX_KEYPRESS_RETURN
            }
            val clamped = volume.coerceIn(0.05f, 1.0f)
            audioManager.playSoundEffect(effect, clamped)
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration(context: Context, view: View?, intensity: Float) {
        val clamped = intensity.coerceIn(0.05f, 1.0f)
        val vibrated = runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator != null && vibrator.hasVibrator()) {
                val durationMs = (10L + (clamped * 32L)).toLong() // 11ms .. 42ms
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amplitude = (clamped * 255f).toInt().coerceIn(1, 255)
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                } else {
                    vibrator.vibrate(durationMs)
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!vibrated) {
            view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}
