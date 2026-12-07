package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/**
 * Whether the Layers button shows its dot: a visible relief or comparison layer, or a live tool (elevation,
 * distance, routing, measurement) left on. Night mode and the tilted view are left out; the map already shows them.
 */
internal fun PhoneMapSettings.hasActiveMapLayer(
    offlineBase: Boolean,
    hasElevationData: Boolean,
    comparisonActive: Boolean,
): Boolean =
    comparisonActive ||
        hasActiveLiveTool() ||
        (hillShadingEnabled && (!offlineBase || hasElevationData)) ||
        (offlineBase && hasElevationData && reliefOverlayEnabled && reliefOverlayOpacityPercent > 0)

private fun PhoneMapSettings.hasActiveLiveTool(): Boolean {
    val liveTools = listOf(liveElevationEnabled, liveDistanceEnabled, liveRoutingEnabled, distanceMeasurementEnabled)
    return liveTools.any { it }
}
