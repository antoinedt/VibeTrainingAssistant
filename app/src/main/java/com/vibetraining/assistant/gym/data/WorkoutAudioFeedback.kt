package com.vibetraining.assistant.gym.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class WorkoutAudioFeedback(private val context: Context) {

    private var toneGenerator: ToneGenerator? = null

    private fun getToneGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            }.getOrNull()
        }
        return toneGenerator
    }

    fun playCountdownTick() {
        runCatching {
            getToneGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
        }
        vibrate(40L)
    }

    fun playTimerFinished() {
        runCatching {
            getToneGenerator()?.startTone(ToneGenerator.TONE_PROP_ACK, 260)
        }
        vibrate(220L)
    }

    fun playSetCompleted() {
        vibrate(65L)
    }

    private fun vibrate(durationMs: Long) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
