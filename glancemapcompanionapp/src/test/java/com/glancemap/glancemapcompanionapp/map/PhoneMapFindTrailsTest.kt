package com.glancemap.glancemapcompanionapp.map

import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.discovery.NearbyTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailEnds
import com.glancemap.glancemapcompanionapp.discovery.TrailSource
import com.glancemap.glancemapcompanionapp.discovery.TrailsMapState
import com.glancemap.glancemapcompanionapp.discovery.starts
import com.glancemap.glancemapcompanionapp.discovery.trailsAt
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.phoneMapGpxEndpointMarkers
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.overlays.findTrailOverlays
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapFindTrailsTest {
    private val west = trail("west", 7.000)
    private val east = trail("east", 7.002)
    private val settings = PhoneMapGpxSettings(directionArrowsEnabled = true)

    @Test
    fun aTapMeansTheClosestLineWithinReachUnlessLinesRunTogether() {
        val onMap = TrailsMapState(listOf(west, east, trail("no line", null)))

        // One thousandth of a degree is about 77 m here.
        assertEquals(listOf("east"), onMap.at(7.0015, 100.0))
        assertEquals(listOf("west"), onMap.at(7.0005, 100.0))
        assertEquals(emptyList<String>(), onMap.at(7.01, 100.0))

        val shared = TrailsMapState(listOf(west, trail("same way", 7.0001), east))
        assertEquals(listOf("west", "same way"), shared.at(7.000, 100.0))
        // Once some are picked, the faded ones no longer get in the way.
        assertEquals(listOf("west"), shared.copy(picked = listOf(west)).at(7.0001, 100.0))
        assertEquals(listOf("east"), shared.copy(picked = listOf(west)).at(7.002, 100.0))
    }

    @Test
    fun aTapOnASignMeansTheTrailsThatStartThere() {
        val crossing = trail("crossing", 7.0)
        val trails = listOf(west.startingAt(46.05), east.startingAt(46.0), crossing)
        val onMap = TrailsMapState(trails, trails.starts(0.0))

        assertEquals(listOf("east"), onMap.at(7.0018, 100.0))
        assertEquals(listOf("west", "crossing"), onMap.at(7.0, 100.0))
    }

    @Test
    fun startsThatWouldHideEachOtherShareOneSign() {
        val a = trail("a", 7.0).startingAt(46.0)
        val b = trail("b", 7.0005).startingAt(46.0)
        val c = trail("c", 7.01).startingAt(46.0)
        val unknown = trail("unknown", 7.0)

        fun signs(meters: Double): List<List<String>> {
            val starts = listOf(c, b, unknown, a).starts(meters)
            return starts.map { sign -> sign.trails.map { it.trail.id } }
        }
        assertEquals(listOf(listOf("a", "b"), listOf("c")), signs(50.0))
        assertEquals(listOf(listOf("a"), listOf("b"), listOf("c")), signs(10.0))
        // At a real start, whatever order the list is in.
        assertEquals(a.ends?.start, listOf(b, a).starts(50.0).single().point)
    }

    @Test
    fun theSearchedAreaIsHalfTheVisibleWidth() {
        val camera = PhoneMapCameraSnapshot(46.0, 7.0, 10.0, groundResolutionMetersPerPixel = 40.0)
        val viewport = IntSize(1000, 600)

        assertEquals(20_000.0, camera.trailMapView(viewport)!!.radiusMeters, 0.1)
        assertTrue(camera.trailMapView(viewport)!!.isTooLarge)
        assertNull(camera.trailMapView(IntSize.Zero))
        assertNull(camera.copy(groundResolutionMetersPerPixel = null).trailMapView(viewport))
        // One zoom step halves the width; "Zoom in" goes far enough for the list to appear.
        val zoomed = camera.trailSearchZoom(viewport)
        assertEquals(11.74, zoomed, 0.01)
    }

    @Test
    fun listedTrailsAreThinOnACasingWithASignAtTheirStart() {
        val trails = listOf(west.startingAt(46.0), east)
        val drawn = findTrailOverlays(TrailsMapState(trails, trails.starts(0.0)), null, settings)

        assertEquals(
            listOf("trail-casing/west", "trail-casing/east", "found-trail/west", "found-trail/east", "trail-signs"),
            drawn.map { it.id },
        )
        assertTrue(drawn.none { it.settings?.directionArrowsEnabled == true })
        // Dashed: nobody knows yet where it starts.
        assertEquals(listOf("found-trail/east"), drawn.filter { it.trailLook!!.dashed }.map { it.id })
        val sign = phoneMapGpxEndpointMarkers(drawn).single()
        assertEquals(PhoneMapPointSelectionMarkerKind.TRAIL_SIGN, sign.kind)
        assertEquals(PhoneMapCoordinate(46.0, 7.0), sign.point)
        assertNull(sign.label)
        assertEquals("2", signsOf(listOf(west.startingAt(46.0), east.startingAt(46.0)), 500.0).single().label)
    }

    @Test
    fun pickedTrailsKeepTheirColourOverTheFadedOnesAndShowWhereTheyEnd() {
        val oneWay = west.startingAt(46.0, finish = GeoPoint(46.1, 7.0))
        val trails = listOf(oneWay, east.startingAt(46.0))
        val picked = listOf(oneWay)
        val drawn = findTrailOverlays(TrailsMapState(trails, picked.starts(0.0), picked), null, settings)

        assertEquals(
            listOf("found-trail/east", "trail-casing/west", "found-trail/west", "trail-signs"),
            drawn.map { it.id },
        )
        assertNotEquals(drawn[0].settings!!.trackColorArgb, drawn[2].settings!!.trackColorArgb)
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.WAYPOINT, PhoneMapPointSelectionMarkerKind.TRAIL_SIGN),
            phoneMapGpxEndpointMarkers(drawn).map { it.kind },
        )
    }

    @Test
    fun theOpenTrailIsDrawnLastWithItsDirectionAndOnlyItHasMarkers() {
        val trails = listOf(west.startingAt(46.0), east.startingAt(46.0))
        val onMap = TrailsMapState(trails, trails.starts(0.0))
        val loading = findTrailOverlays(onMap, west.trail, settings)
        assertEquals(listOf("found-trail/east", "trail-casing/west", "open-trail/west"), loading.map { it.id })
        assertTrue(loading.last().settings!!.trackWidth > loading.first().settings!!.trackWidth)
        assertTrue(loading.last().settings!!.directionArrowsEnabled)
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.TRACK_START),
            phoneMapGpxEndpointMarkers(loading).map { it.kind },
        )

        fun markers(line: List<GeoPoint>): List<PhoneMapPointSelectionMarkerKind> {
            val whole = west.trail.copy(geometry = line.map { TrailPoint(it) }, geometryComplete = true)
            return phoneMapGpxEndpointMarkers(findTrailOverlays(onMap, whole, settings)).map { it.kind }
        }
        val line = west.lines.single()
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.TRACK_START, PhoneMapPointSelectionMarkerKind.TRACK_END),
            markers(line),
        )
        assertEquals(listOf(PhoneMapPointSelectionMarkerKind.TRACK_LOOP), markers(line + line.first()))
    }

    private fun signsOf(
        trails: List<NearbyTrail>,
        meters: Double,
    ) = phoneMapGpxEndpointMarkers(findTrailOverlays(TrailsMapState(trails, trails.starts(meters)), null, settings))

    private fun TrailsMapState.at(
        longitude: Double,
        reachMeters: Double,
    ) = trailsAt(GeoPoint(46.0, longitude), reachMeters).map { it.trail.id }

    private fun NearbyTrail.startingAt(
        latitude: Double,
        finish: GeoPoint? = null,
    ) = copy(
        ends = TrailEnds(GeoPoint(latitude, lines.first().first().longitude), finish, finish?.let { false }),
    )

    /** A north-south line at [longitude]. */
    private fun trail(
        id: String,
        longitude: Double?,
    ) = NearbyTrail(
        trail = PublishedTrail(id, id, TrailSource("Waymarked Trails", "1", "https://example.org", "©", "ODbL")),
        lines = listOfNotNull(longitude?.let { listOf(GeoPoint(45.9, it), GeoPoint(46.1, it)) }),
    )
}
