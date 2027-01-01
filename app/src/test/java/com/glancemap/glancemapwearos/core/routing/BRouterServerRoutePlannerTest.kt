package com.glancemap.glancemapwearos.core.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

class BRouterServerRoutePlannerTest {
    private val start = LatLong(45.92, 6.87)

    @Test
    fun theAddressHoldsThePointsInOrderAndTheRouteOptions() {
        val request =
            RoutePlannerRequest(
                origin = start,
                viaPoints = listOf(LatLong(45.925, 6.875)),
                destination = LatLong(45.93, 6.88),
                preset = RoutePlannerPreset.PREFER_EASIEST,
            )

        val url = brouterServerUrl(request.toSharedRequest(), "Route")

        assertEquals("brouter.de", url.host)
        assertTrue(url.isHttps)
        assertEquals("6.87,45.92|6.875,45.925|6.88,45.93", url.queryParameter("lonlats"))
        assertEquals("hiking-mountain", url.queryParameter("profile"))
        assertEquals("1", url.queryParameter("profile:SAC_scale_limit"))
        assertEquals("0", url.queryParameter("profile:allow_ferries"))
    }

    @Test
    fun aLoopSendsItsStartOnce() {
        val url = brouterServerUrl(RoutePlannerRequest(start, start).toSharedRequest(), "Loop")
        assertEquals("6.87,45.92", url.queryParameter("lonlats"))
    }

    @Test
    fun readsTheTrackPoints() {
        val gpx =
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- track-length = 1316 -->
            <gpx xmlns="http://www.topografix.com/GPX/1/1" version="1.1">
             <trk><name>Route</name><trkseg>
               <trkpt lon="6.869635" lat="45.923754"><ele>1035.25</ele></trkpt>
               <trkpt lon="6.869827" lat="45.923694"></trkpt>
             </trkseg></trk>
            </gpx>
            """.trimIndent()

        val points = parseBRouterTrack(gpx.toByteArray())

        assertEquals(LatLong(45.923754, 6.869635), points.first().latLong)
        assertEquals(listOf(1035.25, null), points.map { it.elevation })
    }

    @Test
    fun anErrorTextIsNoTrack() {
        assertTrue(parseBRouterTrack("target island detected for section 0".toByteArray()).isEmpty())
        assertTrue(parseBRouterTrack(ByteArray(0)).isEmpty())
    }

    @Test
    fun theLoopRadiusFollowsTheLengthOfTheLastLoop() {
        assertEquals(1_200, correctedLoopRadius(radiusMeters = 1_500, actualMeters = 12_500, targetMeters = 10_000))
        assertEquals(3_000, correctedLoopRadius(radiusMeters = 1_500, actualMeters = 1_000, targetMeters = 10_000))
        assertEquals(250, correctedLoopRadius(radiusMeters = 300, actualMeters = 20_000, targetMeters = 2_000))
    }

    @Test
    fun aLoopMayDifferByEighteenPercentOrOneKilometre() {
        assertTrue(isLoopCloseEnough(actualDistanceMeters = 23_600, targetDistanceMeters = 20_000))
        assertFalse(isLoopCloseEnough(actualDistanceMeters = 23_700, targetDistanceMeters = 20_000))
        assertTrue(isLoopCloseEnough(actualDistanceMeters = 4_000, targetDistanceMeters = 3_000))
    }
}
