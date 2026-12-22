package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxTrackHost
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute

internal data class MapNavigationActions(
    val onOpenSettings: (MapTool) -> Unit = {},
    /** Opens the Map legend quick guide from the legend in the Layers panel. */
    val onOpenLegendGuide: () -> Unit = {},
    /** Opens a found trail, now a Library route, in its own Activity tab, and starts guidance on it if asked. */
    val onHikeTrail: (route: RouteLibraryRoute, start: Boolean) -> Unit = { _, _ -> },
    /** Null when the hiker uses no watch. */
    val onSendRoute: ((routeId: String) -> Unit)? = null,
    /** The Library, watch and Trip tab behind a tapped GPX track's card. */
    val gpxTrack: PhoneMapGpxTrackHost = PhoneMapGpxTrackHost(),
)
