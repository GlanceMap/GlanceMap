package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.abs

/** OpenFreeMap's vector style is the only map that extrudes buildings, so tilting is only offered with it. */
internal fun phoneMapHas3dBuildings(
    base: PhoneMapSource,
    baseOnlineSource: PhoneOnlineMapSource,
    comparison: PhoneMapComparisonLayer?,
): Boolean =
    (base == PhoneMapSource.Online && baseOnlineSource == PhoneOnlineMapSource.OPEN_FREE_MAP) ||
        comparison == PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_FREE_MAP)

/**
 * Tilt needs OpenFreeMap on one side, and every selected surface must support the same
 * perspective for comparison maps to align.
 */
internal fun phoneMapSupportsTilt(
    base: PhoneMapSource,
    baseOnlineSource: PhoneOnlineMapSource,
    comparison: PhoneMapComparisonLayer?,
): Boolean =
    base == PhoneMapSource.Online &&
        comparison !is PhoneMapComparisonLayer.Offline &&
        phoneMapHas3dBuildings(base, baseOnlineSource, comparison)

internal fun phoneMapTiltDegrees(
    enabled: Boolean,
    base: PhoneMapSource,
    baseOnlineSource: PhoneOnlineMapSource,
    comparison: PhoneMapComparisonLayer?,
): Double = if (enabled && phoneMapSupportsTilt(base, baseOnlineSource, comparison)) 45.0 else 0.0

internal fun MapLibreMap.applyPhoneMapTilt(tiltDegrees: Double) {
    if (abs(cameraPosition.tilt - tiltDegrees) > 0.01) {
        moveCamera(CameraUpdateFactory.tiltTo(tiltDegrees))
    }
}
