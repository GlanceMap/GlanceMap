package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.layers.PhoneNamesOverlayState
import com.glancemap.glancemapcompanionapp.map.layers.phoneNamesOverlayAttributions
import com.glancemap.glancemapcompanionapp.map.layers.phoneTileOverlayAttributions
import com.glancemap.glancemapcompanionapp.map.render.OPEN_STREET_MAP_ATTRIBUTION

@Composable
internal fun phonePoiSeaCredits(
    pois: List<PhoneMapPoi>,
    poisVisible: Boolean,
    tileOverlaysAvailable: Boolean,
): List<String> =
    phoneTileOverlayAttributions(tileOverlaysAvailable) +
        phoneNamesOverlayAttributions(tileOverlaysAvailable && PhoneNamesOverlayState.mapsDrawing > 0) +
        phoneMapPoiAttributions(pois, poisVisible)

internal fun phoneMapPoiAttributions(
    pois: List<PhoneMapPoi>,
    visible: Boolean,
): List<String> {
    val credited = visible && pois.any { it.details?.source == "openstreetmap" }
    return if (credited) listOf(OPEN_STREET_MAP_ATTRIBUTION) else emptyList()
}
