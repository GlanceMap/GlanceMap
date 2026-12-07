package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind.TRACK_END
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind.TRACK_START
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapGpxEndpointsTest {
    private fun segment(vararg points: Pair<Double, Double>): PhoneMapRouteSegment {
        val geoPoints = points.map { (lat, lon) -> GeoPoint(lat, lon) }
        return PhoneMapRouteSegment(geoPoints)
    }

    @Test
    fun eachTrackGetsAnSAtItsFirstPointAndAnEAtItsLast() {
        val track =
            PhoneMapGpxOverlay(
                id = "walk",
                displayName = "Walk",
                segments = listOf(segment(45.0 to 6.0, 45.1 to 6.1), segment(45.2 to 6.2, 45.3 to 6.3)),
            )

        assertEquals(
            listOf(
                PhoneMapPointSelectionMarker(TRACK_START, PhoneMapCoordinate(45.0, 6.0)),
                PhoneMapPointSelectionMarker(TRACK_END, PhoneMapCoordinate(45.3, 6.3)),
            ),
            phoneMapGpxEndpointMarkers(listOf(track)),
        )
    }

    @Test
    fun recordingsSkippedOverlaysAndEmptyTracksGetNoMarkers() {
        val points = listOf(segment(45.0 to 6.0, 45.1 to 6.1))
        val recording = PhoneMapGpxOverlay("rec", "Recording", points, renderRevision = 3L)
        val routeTools = PhoneMapGpxOverlay("tools", "Preview", points)
        val empty = PhoneMapGpxOverlay("empty", "Empty", emptyList())

        assertEquals(
            emptyList<PhoneMapPointSelectionMarker>(),
            phoneMapGpxEndpointMarkers(listOf(recording, routeTools, empty), skippedIds = setOf("tools")),
        )
    }
}
