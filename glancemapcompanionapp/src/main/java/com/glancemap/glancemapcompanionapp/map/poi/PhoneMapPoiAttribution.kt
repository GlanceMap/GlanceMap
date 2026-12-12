package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.layers.phoneSeamarkAttributions
import com.glancemap.glancemapcompanionapp.map.render.OPEN_STREET_MAP_ATTRIBUTION

internal const val OPEN_BETA_ATTRIBUTION =
    "<a href=\"https://openbeta.io/\">Climbing data: OpenBeta</a> (CC0)"

@Composable
internal fun phonePoiSeaCredits(
    pois: List<PhoneMapPoi>,
    poisVisible: Boolean,
    seamarksAvailable: Boolean,
): List<String> = phoneSeamarkAttributions(seamarksAvailable) + phoneMapPoiAttributions(pois, poisVisible)

internal fun phoneMapPoiAttributions(
    pois: List<PhoneMapPoi>,
    visible: Boolean,
): List<String> {
    if (!visible) return emptyList()
    val sources = pois.mapNotNull { it.details?.source }.toSet()
    return listOfNotNull(
        OPEN_STREET_MAP_ATTRIBUTION.takeIf { "openstreetmap" in sources },
        OPEN_BETA_ATTRIBUTION.takeIf { "OpenBeta (CC0)" in sources },
    )
}
