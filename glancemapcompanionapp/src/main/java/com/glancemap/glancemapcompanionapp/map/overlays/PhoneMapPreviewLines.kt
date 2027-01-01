package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.routetools.rememberPhoneSnapTrailsOverlays

/**
 * Lines drawn on the map for a moment, even while the tracks layer is off: Find trails' lines while its panel is
 * [findTrailsShown], and the Snap to trails preview, drawn last so it is over them.
 */
@Composable
internal fun rememberMapPreviewLines(
    findTrails: FindTrailsViewModel,
    findTrailsShown: Boolean,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val found = rememberFindTrailOverlays(findTrails, findTrailsShown, settings)
    val snap = rememberPhoneSnapTrailsOverlays(settings)
    return remember(found, snap) { found + snap }
}
