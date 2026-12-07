package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint

/**
 * An S marker at each drawn track's first point and an E marker at its last, as on the watch. The live
 * recording is skipped, since its end moves with every fix, and so are overlays listed in [skippedIds]
 * (route tools draw their own A, B and destination markers).
 */
internal fun phoneMapGpxEndpointMarkers(
    overlays: List<PhoneMapGpxOverlay>,
    skippedIds: Set<String> = emptySet(),
): List<PhoneMapPointSelectionMarker> =
    overlays
        .filter { it.renderRevision == null && it.id !in skippedIds }
        .flatMap { overlay ->
            val drawn = overlay.segments.filterNot { it.isGap || it.points.isEmpty() }
            listOfNotNull(
                drawn
                    .firstOrNull()
                    ?.points
                    ?.first()
                    ?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_START),
                drawn
                    .lastOrNull()
                    ?.points
                    ?.last()
                    ?.endpoint(PhoneMapPointSelectionMarkerKind.TRACK_END),
            )
        }

private fun GeoPoint.endpoint(kind: PhoneMapPointSelectionMarkerKind): PhoneMapPointSelectionMarker {
    val point = PhoneMapCoordinate(latitude, longitude)
    return PhoneMapPointSelectionMarker(kind, point)
}
