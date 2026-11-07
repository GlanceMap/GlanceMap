package com.glancemap.glancemapcompanionapp.map

import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.abs

/** All selected surfaces must support the same perspective for comparison maps to align. */
internal fun phoneMapSupportsTilt(
    base: PhoneMapSource,
    comparison: PhoneMapComparisonLayer?,
): Boolean = base == PhoneMapSource.Online && comparison !is PhoneMapComparisonLayer.Offline

internal fun phoneMapTiltDegrees(
    enabled: Boolean,
    base: PhoneMapSource,
    comparison: PhoneMapComparisonLayer?,
): Double = if (enabled && phoneMapSupportsTilt(base, comparison)) 45.0 else 0.0

internal fun MapLibreMap.applyPhoneMapTilt(tiltDegrees: Double) {
    if (abs(cameraPosition.tilt - tiltDegrees) > 0.01) {
        moveCamera(CameraUpdateFactory.tiltTo(tiltDegrees))
    }
}
