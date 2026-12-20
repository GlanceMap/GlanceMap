package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_MAP_FOUND_TRAIL_OVERLAY_PREFIX
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

/** Ids of the Trip tab's day overlays start with this. The tab draws its own start, nights and finish. */
internal const val PHONE_MAP_TRIP_OVERLAY_PREFIX = "trip/"

/**
 * An S marker at each drawn track's first point and an E marker at its last, as on the watch. The live
 * recording is skipped, since its end moves with every fix, and so are overlays listed in [skippedIds]
 * (route tools draw their own A, B and destination markers), the Trip tab's days and the lines of listed
 * trails. While the Trip tab's days are drawn, a saved track gets no marker where one of them starts or ends: the
 * trip's own day files would hide its nights.
 */
internal fun phoneMapGpxEndpointMarkers(
    overlays: List<PhoneMapGpxOverlay>,
    skippedIds: Set<String> = emptySet(),
): List<PhoneMapPointSelectionMarker> {
    val (tripDays, tracks) = overlays.partition { it.id.startsWith(PHONE_MAP_TRIP_OVERLAY_PREFIX) }
    val tripStops = tripDays.flatMap { day -> listOfNotNull(day.firstPoint(), day.lastPoint()) }

    fun GeoPoint.endpoint(kind: PhoneMapPointSelectionMarkerKind): PhoneMapPointSelectionMarker? =
        takeIf { point -> tripStops.none { haversineDistanceMeters(it, point) <= SAME_STOP_METERS } }
            ?.let { PhoneMapPointSelectionMarker(kind, PhoneMapCoordinate(latitude, longitude)) }

    return tracks
        // The tapped track's casing lies under the track itself, which has its own markers.
        .filter { it.renderRevision == null && it.id !in skippedIds }
        .filterNot { it.id.startsWith(PHONE_MAP_FOUND_TRAIL_OVERLAY_PREFIX) }
        .filterNot { it.id.startsWith(PHONE_MAP_GPX_HIGHLIGHT_PREFIX) }
        .flatMap { track ->
            listOfNotNull(
                track.firstPoint()?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_START),
                track.lastPoint()?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_END),
            )
        }
}

private fun PhoneMapGpxOverlay.firstPoint(): GeoPoint? = drawnSegments().firstOrNull()?.points?.first()

private fun PhoneMapGpxOverlay.lastPoint(): GeoPoint? = drawnSegments().lastOrNull()?.points?.last()

private fun PhoneMapGpxOverlay.drawnSegments() = segments.filter { !it.isGap && it.points.isNotEmpty() }

private const val SAME_STOP_METERS = 25.0
