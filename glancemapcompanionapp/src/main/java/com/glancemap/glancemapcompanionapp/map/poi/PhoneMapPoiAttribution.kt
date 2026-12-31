package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.layers.PhoneNamesOverlayState
import com.glancemap.glancemapcompanionapp.map.layers.phoneNamesOverlayAttributions
import com.glancemap.glancemapcompanionapp.map.layers.phoneTileOverlayAttributions
import com.glancemap.glancemapcompanionapp.map.render.OPEN_STREET_MAP_ATTRIBUTION
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview

@Composable
internal fun phonePoiSeaCredits(
    pois: List<PhoneMapPoi>,
    poisVisible: Boolean,
    terrain: PhoneWorldWindPreview?,
): List<String> {
    // The 3D view cannot open over a vector online map, so nothing is drawn there.
    val drawn = terrain?.onlineProvider?.styleUrl == null
    return phoneTileOverlayAttributions(drawn) +
        phoneNamesOverlayAttributions(drawn && PhoneNamesOverlayState.mapsDrawing > 0) +
        phoneMapPoiAttributions(pois, poisVisible)
}

internal fun phoneMapPoiAttributions(
    pois: List<PhoneMapPoi>,
    visible: Boolean,
): List<String> {
    val credited = visible && pois.any { it.details?.source == "openstreetmap" }
    return if (credited) listOf(OPEN_STREET_MAP_ATTRIBUTION) else emptyList()
}
