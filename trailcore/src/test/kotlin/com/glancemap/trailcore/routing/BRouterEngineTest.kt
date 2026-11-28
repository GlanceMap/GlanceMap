package com.glancemap.trailcore.routing

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BRouterEngineTest {
    @Test
    fun `required tiles cover every coordinate including negative hemispheres`() {
        val tiles =
            requiredRoutingSegmentFileNames(
                listOf(
                    GeoPoint(latitude = 45.1, longitude = 5.1),
                    GeoPoint(latitude = 49.9, longitude = 9.9),
                    GeoPoint(latitude = -0.1, longitude = -0.1),
                ),
            )

        assertTrue(tiles.contains("E5_N45.rd5"))
        assertTrue(tiles.contains("W5_S5.rd5"))
        assertEquals(33, tiles.size)
    }

    @Test
    fun `normalizes common routing failures for both apps`() {
        assertEquals(
            "Routing data is damaged. Refresh the routing packs.",
            normalizeBRouterErrorMessage("top index checksum error"),
        )
        assertEquals("No route found.", normalizeBRouterErrorMessage("No track found"))
    }

    @Test
    fun `profile warm-up leaves the parsed profile cached for the same options`() {
        val profiles = File("../app/src/main/assets/brouter/profiles2")
        val engine = BRouterEngine(BRouterFileLayout(segmentsDirectory = File("build"), profilesDirectory = profiles))
        val point = GeoPoint(latitude = 0.0, longitude = 0.0)
        val hike = BRouterRouteRequest(origin = point, destination = point, preset = BRouterRoutePreset.BALANCED_HIKE)

        assertFalse(engine.warmUpProfile(hike.copy(allowFerries = true)))
        assertFalse(engine.warmUpProfile(hike))
        assertTrue(engine.warmUpProfile(hike))
    }
}
