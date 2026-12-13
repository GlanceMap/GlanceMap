package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.requestedZoom
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapStartCenteringTest {
    @Test
    fun staleFixBeforeSessionIsIgnoredButRetainedAfterAcceptance() {
        val stale = location(fixElapsedMillis = 1_000L)

        assertFalse(shouldShowPhoneMapStartupLocation(stale, false, NOW_MS, FOLLOW_INTERVAL_MS))
        assertTrue(shouldShowPhoneMapStartupLocation(stale, true, NOW_MS, FOLLOW_INTERVAL_MS))
        assertTrue(shouldShowPhoneMapStartupLocation(location(NOW_MS - 2_000L), false, NOW_MS, FOLLOW_INTERVAL_MS))
    }

    @Test
    fun gpxCenterIsBoundingBoxCenter() {
        assertEquals(PhoneMapCoordinate(45.5, 6.5), phoneMapGpxStartCenter(listOf(track("a"))))
        assertEquals(null, phoneMapGpxStartCenter(emptyList()))
    }

    @Test
    fun contextKeyIgnoresGpxOrder() {
        assertEquals("gpx=a|b", phoneMapStartCenterContextKey(listOf("b", "a")))
        assertEquals("gpx=", phoneMapStartCenterContextKey(emptyList()))
    }

    @Test
    fun gpsOffCentersOncePerContextAndAgainWhenGpxChanges() {
        val (applied, first) = PhoneMapStartCenterMemory().resolve("gpx=a", hasGpx = true, gpxCenter = GPX_CENTER)
        assertEquals(PhoneMapStartCenterAction.Center(GPX_CENTER), first)

        val (_, repeated) = applied.resolve("gpx=a", hasGpx = true, gpxCenter = GPX_CENTER)
        assertEquals(PhoneMapStartCenterAction.None, repeated)

        val otherCenter = PhoneMapCoordinate(46.0, 7.0)
        val (_, changed) = applied.resolve("gpx=a|b", hasGpx = true, gpxCenter = otherCenter)
        assertEquals(PhoneMapStartCenterAction.Center(otherCenter), changed)
    }

    @Test
    fun reenteringGpsOffRestoresSavedViewportOfSameContext() {
        val panned = PhoneMapCoordinate(45.9, 6.9)
        val memory =
            PhoneMapStartCenterMemory()
                .resolve("gpx=a", hasGpx = true, gpxCenter = GPX_CENTER)
                .first
                .saveViewport("gpx=a", panned)
                .reset()

        val (_, action) = memory.resolve("gpx=a", hasGpx = true, gpxCenter = GPX_CENTER)

        assertEquals(PhoneMapStartCenterAction.Center(panned), action)
    }

    @Test
    fun viewportIsNotSavedForAContextThatWasNotCentered() {
        val memory =
            PhoneMapStartCenterMemory()
                .resolve("gpx=a", hasGpx = true, gpxCenter = GPX_CENTER)
                .first
                .saveViewport("gpx=a|b", PhoneMapCoordinate(10.0, 10.0))

        assertEquals(null, memory.savedViewportContextKey)
    }

    @Test
    fun sameContextKeepsTheCurrentViewportInsteadOfTheGpxCenter() {
        val current = PhoneMapCoordinate(45.9, 6.9)
        val contextKey = phoneMapStartCenterContextKey(listOf("a"))
        val centered =
            PhoneMapStartCenterMemory()
                .resolve(contextKey, hasGpx = true, gpxCenter = GPX_CENTER)
                .first
                .saveViewport(contextKey, current)

        val (_, action) = centered.resolve(contextKey, hasGpx = true, gpxCenter = GPX_CENTER)

        assertEquals(PhoneMapStartCenterAction.Center(current), action)
    }

    @Test
    fun selectedMapFiltersTracksAndFallsBackToMapCenter() {
        val bounds = PhoneMapRouteBounds(west = 5.0, south = 44.0, east = 7.0, north = 46.0)
        val outside =
            PhoneMapGpxOverlay(
                id = "outside",
                displayName = "outside",
                segments = listOf(PhoneMapRouteSegment(listOf(GeoPoint(50.0, 10.0), GeoPoint(51.0, 11.0)))),
            )
        assertEquals(GPX_CENTER, phoneMapGpxStartCenter(listOf(track("a"), outside), bounds))
        assertEquals(PhoneMapCoordinate(45.0, 6.0), phoneMapGpxStartCenter(listOf(outside), bounds))
    }

    @Test
    fun pointOnlyMapCenterDoesNotExcludeTracks() {
        val center = PhoneMapRouteBounds(west = 7.0, south = 46.0, east = 7.0, north = 46.0)
        assertEquals(GPX_CENTER, phoneMapGpxStartCenter(listOf(track("a")), center))
        assertEquals(PhoneMapCoordinate(46.0, 7.0), phoneMapGpxStartCenter(emptyList(), center))
    }

    @Test
    fun selectedMapChangesTheViewportContext() {
        assertFalse(
            phoneMapStartCenterContextKey(
                listOf("a"),
                "map-a",
            ) == phoneMapStartCenterContextKey(listOf("a"), "map-b"),
        )
    }

    @Test
    fun returningToGpsOffRestoresSavedZoom() {
        val memory =
            PhoneMapStartCenterMemory()
                .resolve("gpx=a", true, GPX_CENTER)
                .first
                .saveViewport("gpx=a", GPX_CENTER, 12.5)
                .reset()
        val action = memory.resolve("gpx=a", true, GPX_CENTER).second as PhoneMapStartCenterAction.Center
        assertEquals(12.5, requireNotNull(action.zoom), 0.0)
        val command = requireNotNull(PhoneMapUiState().requestStartCenter(action.target, action.zoom).cameraCommand)
        assertEquals(12.5, command.requestedZoom(9.0, 1_080.0, 512.0), 0.0)
    }

    @Test
    fun startCenterCommandKeepsZoomAndFollowMode() {
        val state = PhoneMapUiState().requestStartCenter(GPX_CENTER)

        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, state.mapMode.follow)
        val zoom = requireNotNull(state.cameraCommand).requestedZoom(12.0, 1_080.0, 512.0)
        assertEquals(12.0, zoom, 0.0)
    }

    private fun location(fixElapsedMillis: Long) =
        PhoneMapLocation(
            latitude = 45.0,
            longitude = 6.0,
            accuracyMeters = 8f,
            fixElapsedRealtimeMillis = fixElapsedMillis,
        )

    private fun track(id: String) =
        PhoneMapGpxOverlay(
            id = id,
            displayName = id,
            segments = listOf(PhoneMapRouteSegment(listOf(GeoPoint(45.0, 6.0), GeoPoint(46.0, 7.0)))),
        )

    private companion object {
        const val NOW_MS = 600_000L
        const val FOLLOW_INTERVAL_MS = 2_000L
        val GPX_CENTER = PhoneMapCoordinate(45.5, 6.5)
    }
}
