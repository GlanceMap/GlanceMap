package com.glancemap.glancemapcompanionapp.map.guidance

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.guidance.TrailGuidanceCommand
import java.util.Locale

/**
 * The phone's guidance voice and vibration for the recording service: the text-to-speech engine and the vibration
 * patterns for turns, off-route, back on route and arrival. When to give feedback stays with the caller.
 */
internal class PhoneGuidanceFeedbackOutput(
    context: Context,
) : ContextWrapper(context) {
    val vibrator by lazy { getSystemService(Vibrator::class.java) }
    var guidanceSpeech: TextToSpeech? = null
        private set

    @Volatile var guidanceSpeechReady = false
        private set

    fun initSpeech() {
        guidanceSpeech =
            TextToSpeech(this) { status ->
                guidanceSpeechReady = status == TextToSpeech.SUCCESS
                if (guidanceSpeechReady) guidanceSpeech?.language = Locale.getDefault()
            }
    }

    fun shutdownSpeech() {
        guidanceSpeech?.stop()
        guidanceSpeech?.shutdown()
    }

    fun vibrateForGuidanceRecovery() {
        vibrator?.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun vibrateForGuidanceOffRoute() {
        vibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0L, 100L, 70L, 100L, 70L, 100L, 70L, 100L, 70L, 220L), -1),
        )
    }

    fun vibrateForGuidanceArrival() {
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 90L, 70L, 90L, 70L, 180L), -1))
    }

    fun speakGuidanceFeedback(resource: Int) {
        if (!guidanceSpeechReady) return
        guidanceSpeech?.speak(getString(resource), TextToSpeech.QUEUE_FLUSH, null, "phone-guidance-feedback")
    }

    fun vibrateForGuidanceTurn() {
        val activeVibrator = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeVibrator.vibrate(VibrationEffect.createOneShot(85L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            activeVibrator.vibrate(85L)
        }
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun speakGuidanceTurn(command: TrailGuidanceCommand): Int? {
        if (!guidanceSpeechReady) return null
        val speech = guidanceSpeech ?: return null
        val resource =
            when (command) {
                TrailGuidanceCommand.SLIGHT_LEFT -> R.string.phone_guidance_speech_slight_left
                TrailGuidanceCommand.LEFT -> R.string.phone_guidance_speech_left
                TrailGuidanceCommand.SHARP_LEFT -> R.string.phone_guidance_speech_sharp_left
                TrailGuidanceCommand.SLIGHT_RIGHT -> R.string.phone_guidance_speech_slight_right
                TrailGuidanceCommand.RIGHT -> R.string.phone_guidance_speech_right
                TrailGuidanceCommand.SHARP_RIGHT -> R.string.phone_guidance_speech_sharp_right
                else -> R.string.phone_guidance_speech_continue
            }
        return speech.speak(getString(resource), TextToSpeech.QUEUE_FLUSH, null, "phone-guidance-turn")
    }
}
