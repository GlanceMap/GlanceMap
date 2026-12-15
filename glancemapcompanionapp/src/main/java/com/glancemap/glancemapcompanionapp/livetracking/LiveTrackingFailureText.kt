package com.glancemap.glancemapcompanionapp.livetracking

import android.location.Location
import android.os.Build

internal fun Throwable.toLiveTrackingErrorText(): String = toArkluzFailureDetail()

@Suppress("NewApi")
internal fun Location.isMockLocationForDiagnostics(): Boolean? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> isMock
        else -> null
    }
