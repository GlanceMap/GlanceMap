package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxTrackHost
import com.glancemap.glancemapcompanionapp.map.tools.MapTool

internal data class MapNavigationActions(
    val onOpenSettings: (MapTool) -> Unit = {},
    /** Opens the Map legend quick guide from the legend in the Layers panel. */
    val onOpenLegendGuide: () -> Unit = {},
    /** Opens a Library route in its own Activity tab, leaving Today as it is; false when it is not there. */
    val onOpenRoute: (routeId: String) -> Boolean = { false },
    /** Null when the hiker uses no watch. */
    val onSendRoute: ((routeId: String) -> Unit)? = null,
    /** The Library, watch and Trip tab behind a tapped GPX track's card. */
    val gpxTrack: PhoneMapGpxTrackHost = PhoneMapGpxTrackHost(),
)
