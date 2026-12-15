package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments

/** Checked routes persist in memory even when the temporary details preview closes. */
internal fun discoveryMapOverlays(
    selected: List<PublishedTrail>,
    preview: PhoneMapGpxOverlay?,
): List<PhoneMapGpxOverlay> {
    val overlays =
        selected.map { trail ->
            PhoneMapGpxOverlay(
                id = "discovery/${trail.id}",
                displayName = trail.title,
                segments = PhoneMapGpxTrack(trail.id, trail.geometry).toRouteSegments(),
            )
        }
    return overlays + listOfNotNull(preview?.takeUnless { candidate -> overlays.any { it.id == candidate.id } })
}
