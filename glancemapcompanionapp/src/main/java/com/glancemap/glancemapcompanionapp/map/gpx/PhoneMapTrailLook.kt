package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker

/** What sets a line of Find trails apart from a track. Its overlays are drawn in the order they are listed. */
internal data class PhoneMapTrailLook(
    /** The white line under a trail's own line, which it repeats. */
    val isCasing: Boolean = false,
    val dashed: Boolean = false,
    /** Drawn instead of a track's S and E. */
    val markers: List<PhoneMapPointSelectionMarker> = emptyList(),
)

/** A dash and the space after it, in line widths. */
internal val PHONE_MAP_TRAIL_DASHES = listOf(3f, 1.8f)
