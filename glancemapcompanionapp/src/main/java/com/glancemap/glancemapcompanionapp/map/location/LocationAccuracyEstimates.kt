package com.glancemap.glancemapcompanionapp.map.location

import android.location.Location
import android.os.Build

// Android 8 added the speed, bearing and vertical accuracy of a fix. Android 7 fixes are used without them.

internal fun Location.speedAccuracyOrNull(): Float? {
    val known = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasSpeedAccuracy()
    return if (known) speedAccuracyMetersPerSecond else null
}

internal fun Location.bearingAccuracyOrNull(): Float? {
    val known = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasBearingAccuracy()
    return if (known) bearingAccuracyDegrees else null
}

internal fun Location.verticalAccuracyOrNull(): Float? {
    val known = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasVerticalAccuracy()
    return if (known) verticalAccuracyMeters else null
}
