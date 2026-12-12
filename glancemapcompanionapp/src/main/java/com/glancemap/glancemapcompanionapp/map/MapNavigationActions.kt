package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.tools.MapTool

internal data class MapNavigationActions(
    val onOpenSettings: (MapTool) -> Unit = {},
    /** Opens the Map legend quick guide from the legend in the Layers panel. */
    val onOpenLegendGuide: () -> Unit = {},
)
