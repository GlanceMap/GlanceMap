package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxTrackHost
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute

internal data class MapNavigationActions(
    val onOpenSettings: (MapTool) -> Unit = {},
    /** Opens the Map legend quick guide from the legend in the Layers panel. */
    val onOpenLegendGuide: () -> Unit = {},
    val onOpenLiveTracking: () -> Unit = {},
    /** Opens a found trail, now a Library route, in its own Activity tab, or creates the trip planned from it. */
    val onHikeTrail: (route: RouteLibraryRoute, trip: PhoneHikeTripRequest?) -> Unit = { _, _ -> },
    /** Null when the hiker uses no watch. */
    val onSendRoute: ((routeId: String) -> Unit)? = null,
    /** The Library, watch and Trip tab behind a tapped GPX track's card. */
    val gpxTrack: PhoneMapGpxTrackHost = PhoneMapGpxTrackHost(),
    /** Importing a GPX or opening one from the Library, for New > Route. */
    val newRoute: PhoneMapNewRouteHost? = null,
)
