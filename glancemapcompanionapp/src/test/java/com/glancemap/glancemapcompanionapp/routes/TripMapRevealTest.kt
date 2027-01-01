package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TripMapRevealTest {
    private val folders =
        TripLibraryFolders(
            routeFolderName = "Tour",
            routeFileCount = 3,
            dayRouteIds = setOf("day-1", "day-2", "day-3"),
            nightsPoiFileName = "Tour nights.poi",
        )

    @Test
    fun `plan on map turns on only the trip's files that are off`() {
        val reveal =
            tripMapReveal(
                folders = folders,
                gpxEnabled = { it == "day-2" },
                poiSources =
                    listOf(
                        PhoneMapPoiSource("Tour nights.poi", isReadable = true, isEnabled = false),
                        PhoneMapPoiSource("Other.poi", isReadable = true, isEnabled = false),
                    ),
            )

        assertEquals(setOf("day-1", "day-3"), reveal.gpxIds)
        // Another hidden POI file stays hidden: turning on is only for this trip.
        assertEquals(setOf("Tour nights.poi"), reveal.poiFileNames)
    }

    @Test
    fun `nothing to turn on when everything shows or the trip has no Library files`() {
        val shown =
            tripMapReveal(
                folders = folders,
                gpxEnabled = { true },
                poiSources = listOf(PhoneMapPoiSource("Tour nights.poi", isReadable = true, isEnabled = true)),
            )
        assertEquals(TripMapReveal(), shown)
        assertEquals(TripMapReveal(), tripMapReveal(null, { false }, emptyList()))
    }

    @Test
    fun `the camera target covers every hiking day of the trip`() {
        val layer =
            TripOverviewMapLayer(
                overlays =
                    listOf(
                        overlay("d1", GeoPoint(45.0, 6.0), GeoPoint(45.1, 6.2)),
                        overlay("d2", GeoPoint(45.1, 6.2), GeoPoint(44.9, 6.5)),
                    ),
                focus = null,
                focusKey = "d1",
            )

        val fitted = layer.withWholeTripFit(TripWholeTripRequest("trip", token = 2))

        assertEquals(PhoneMapRouteBounds(west = 6.0, south = 44.9, east = 6.5, north = 45.1), fitted.fitBounds)
        assertEquals("trip-fit/trip/2", fitted.focusKey)
        // Each tap is a new request, so tapping again fits the trip again.
        val again = layer.withWholeTripFit(TripWholeTripRequest("trip", token = 3))
        assertEquals("trip-fit/trip/3", again.focusKey)
    }

    @Test
    fun `no request or no routed day leaves the layer as it was`() {
        val layer = TripOverviewMapLayer(focusKey = "d1")

        assertSame(layer, layer.withWholeTripFit(null))
        assertSame(layer, layer.withWholeTripFit(TripWholeTripRequest("trip", 1)))
        assertNull(layer.tripBounds())
    }

    private fun overlay(
        id: String,
        vararg points: GeoPoint,
    ) = PhoneMapGpxOverlay(id = "trip/$id", displayName = id, segments = listOf(PhoneMapRouteSegment(points.toList())))
}
