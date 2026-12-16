package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint

/**
 * Where Activity playback is on the map. The position changes about ten times a second, so the map screen only
 * passes [markerFor]'s state on; the marker layer that draws it is the one place that reads its value.
 */
@Stable
internal class ActivityPlaybackMapState {
    private var openRouteId by mutableStateOf<String?>(null)
    private val marker = mutableStateOf<PhoneMapPointSelectionMarker?>(null)

    /** Playback's marker while it is open for [routeId], else null. It holds no marker across a recording gap. */
    fun markerFor(routeId: String?): State<PhoneMapPointSelectionMarker?>? {
        val isOpen = routeId != null && routeId == openRouteId
        return marker.takeIf { isOpen }
    }

    fun show(
        routeId: String,
        location: GeoPoint?,
    ) {
        openRouteId = routeId
        marker.value =
            location?.let {
                PhoneMapPointSelectionMarker(
                    PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION,
                    PhoneMapCoordinate(it.latitude, it.longitude),
                )
            }
    }

    /** Closing one route's playback leaves another route's, opened in the same frame, alone. */
    fun close(routeId: String) {
        if (openRouteId != routeId) return
        openRouteId = null
        marker.value = null
    }
}
