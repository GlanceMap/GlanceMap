package com.glancemap.glancemapcompanionapp.map.layers

/** The overlays to show, how many the user hid, and whether the row is open as a grid. */
internal data class LayerOverlayRowState(
    val specs: List<LayerOverlaySpec>,
    val hiddenCount: Int = 0,
    val expanded: Boolean = false,
) {
    /** Tiles beyond the ones that fit the panel's width. */
    val moreCount: Int get() = (specs.size - LAYER_SHORTCUT_COLUMNS).coerceAtLeast(0)

    /** Overlays drawn on the map whose tile is among [moreCount]. */
    val moreActiveCount: Int get() = specs.drop(LAYER_SHORTCUT_COLUMNS).count { it.active }

    /** With tiles that all fit there is nothing to open, so the saved choice waits until there is. */
    val showsGrid: Boolean get() = expanded && moreCount > 0
}
