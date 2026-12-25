package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_ROUTE_OVERLAY_PREFIX
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

/** Ids of the Trip tab's day overlays start with this. The tab draws its own start, nights and finish. */
internal const val PHONE_MAP_TRIP_OVERLAY_PREFIX = "trip/"

/**
 * An S marker at each drawn track's first point and an E marker at its last, as on the watch. The live
 * recording is skipped, since its end moves with every fix, and so are overlays listed in [skippedIds]
 * (route tools draw their own A, B and destination markers) and the Trip tab's days. The lines of Find trails
 * bring their own markers, and the weather on a route needs none. While the Trip tab's days are drawn, a saved
 * track gets no marker where one of them starts or ends: the trip's own day files would hide its nights.
 */
internal fun phoneMapGpxEndpointMarkers(
    overlays: List<PhoneMapGpxOverlay>,
    skippedIds: Set<String> = emptySet(),
): List<PhoneMapPointSelectionMarker> {
    val (trails, others) = overlays.partition { it.trailLook != null }
    val (tripDays, tracks) = others.partition { it.id.startsWith(PHONE_MAP_TRIP_OVERLAY_PREFIX) }
    val tripStops = tripDays.flatMap { day -> listOfNotNull(day.firstPoint(), day.lastPoint()) }

    fun GeoPoint.endpoint(kind: PhoneMapPointSelectionMarkerKind): PhoneMapPointSelectionMarker? =
        takeIf { point -> tripStops.none { haversineDistanceMeters(it, point) <= SAME_STOP_METERS } }
            ?.let { PhoneMapPointSelectionMarker(kind, PhoneMapCoordinate(latitude, longitude)) }

    return tracks
        // The tapped track's casing and the weather lie on the track itself, which has its own markers.
        .filter { it.renderRevision == null && it.id !in skippedIds }
        .filterNot { it.id.startsWith(PHONE_MAP_GPX_HIGHLIGHT_PREFIX) }
        .filterNot { it.id.startsWith(WEATHER_MAP_ROUTE_OVERLAY_PREFIX) }
        .flatMap { track ->
            listOfNotNull(
                track.firstPoint()?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_START),
                track.lastPoint()?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_END),
            )
        } + trails.flatMap { it.trailLook?.markers.orEmpty() }
}

private fun PhoneMapGpxOverlay.firstPoint(): GeoPoint? = drawnSegments().firstOrNull()?.points?.first()

private fun PhoneMapGpxOverlay.lastPoint(): GeoPoint? = drawnSegments().lastOrNull()?.points?.last()

private fun PhoneMapGpxOverlay.drawnSegments() = segments.filter { !it.isGap && it.points.isNotEmpty() }

private const val SAME_STOP_METERS = 25.0
