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
        val rainOnTheWay = PhoneMapGpxOverlay("weather/rain", "Walk", points)

        assertEquals(
            emptyList<PhoneMapPointSelectionMarker>(),
            phoneMapGpxEndpointMarkers(listOf(recording, routeTools, empty, rainOnTheWay), setOf("tools")),
        )
    }

    @Test
    fun anOpenTripDrawsItsOwnStopsSoItsDaysAndTheirLibraryFilesGetNone() {
        val firstDay = listOf(segment(45.0 to 6.0, 45.1 to 6.1))
        val secondDay = listOf(segment(45.1 to 6.1, 45.2 to 6.2))
        val trip = listOf(PhoneMapGpxOverlay("trip/d1", "1", firstDay), PhoneMapGpxOverlay("trip/d2", "2", secondDay))
        val files = listOf(PhoneMapGpxOverlay("f1", "Day 1", firstDay), PhoneMapGpxOverlay("f2", "Day 2", secondDay))
        val other = PhoneMapGpxOverlay("other", "Other", listOf(segment(46.0 to 7.0, 46.1 to 7.1)))

        assertEquals(
            listOf(PhoneMapCoordinate(46.0, 7.0), PhoneMapCoordinate(46.1, 7.1)),
            phoneMapGpxEndpointMarkers(files + other + trip).map { it.point },
        )
        // Without the trip view the same files show their S and E again.
        assertEquals(6, phoneMapGpxEndpointMarkers(files + other).size)
    }
}
