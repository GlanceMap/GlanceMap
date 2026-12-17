package com.glancemap.glancemapcompanionapp.map.guidance

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

// Android 8 replaced the plain vibrate calls with VibrationEffect; Android 7 only has the plain ones.

internal fun Vibrator.vibrateOnce(durationMillis: Long) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(durationMillis, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrate(durationMillis)
    }
}

/** Plays alternating pauses and vibrations once, starting with a pause. */
internal fun Vibrator.vibratePattern(timingsMillis: LongArray) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createWaveform(timingsMillis, NO_REPEAT))
    } else {
        @Suppress("DEPRECATION")
        vibrate(timingsMillis, NO_REPEAT)
    }
}

private const val NO_REPEAT = -1
