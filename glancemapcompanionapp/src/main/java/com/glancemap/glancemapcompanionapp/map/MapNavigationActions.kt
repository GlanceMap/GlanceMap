package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxTrackHost
import com.glancemap.glancemapcompanionapp.map.tools.MapTool

internal data class MapNavigationActions(
    val onOpenSettings: (MapTool) -> Unit = {},
    /** Opens the Map legend quick guide from the legend in the Layers panel. */
    val onOpenLegendGuide: () -> Unit = {},
    /** The Library, watch and Trip tab behind a tapped GPX track's card. */
    val gpxTrack: PhoneMapGpxTrackHost = PhoneMapGpxTrackHost(),
)
