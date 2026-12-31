package com.glancemap.trailcore.routing

import btools.expressions.BExpressionContextWay
import btools.router.ProfileCache
import btools.router.RoutingContext
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The routing profiles and tag table bundled with both apps, read by the BRouter engine they use. */
class ViaFerrataProfilesTest {
    private val hikes =
        listOf(
            BRouterRoutePreset.BALANCED_HIKE,
            BRouterRoutePreset.PREFER_TRAILS,
            BRouterRoutePreset.PREFER_EASIEST,
            BRouterRoutePreset.CUSTOM_HIKE,
        )

    private val bikeProfiles =
        mapOf(
            BRouterRoutePreset.BIKE_TOURING to "trekking.brf",
            BRouterRoutePreset.BIKE_ROAD to "fastbike.brf",
            BRouterRoutePreset.BIKE_QUIET_ROAD to "fastbike-verylowtraffic.brf",
            BRouterRoutePreset.BIKE_GRAVEL to "gravel.brf",
            BRouterRoutePreset.BIKE_MTB to "mtb.brf",
        )

    @Test
    fun `every hiking style avoids via ferratas`() {
        hikes.forEach { preset ->
            val ways = waysFor(preset)
            assertForbidden(preset, ways, "highway=via_ferrata")
            assertForbidden(preset, ways, "highway=via_ferrata", "route_hiking_rwn=yes", "foot=yes")
            (0..6).forEach { grade ->
                assertForbidden(preset, ways, "highway=via_ferrata", "via_ferrata_scale=$grade")
                assertForbidden(preset, ways, "highway=path", "via_ferrata_scale=$grade", "sac_scale=hiking")
            }
            assertForbidden(preset, ways, "highway=path", "via_ferrata_scale=B/C")
        }
    }

    @Test
    fun `every bike style avoids via ferratas`() {
        assertEquals(BRouterRoutePreset.entries.toSet(), hikes.toSet() + bikeProfiles.keys)
        bikeProfiles.keys.forEach { preset ->
            val ways = waysFor(preset)
            assertForbidden(preset, ways, "highway=via_ferrata")
            assertForbidden(preset, ways, "highway=via_ferrata", "route_bicycle_ncn=yes", "bicycle=designated")
            assertForbidden(preset, ways, "highway=path", "via_ferrata_scale=1", "bicycle=yes")
            assertTrue("$preset path", ways.costs("highway=path", "bicycle=yes").all { it < FORBIDDEN })
        }
    }

    @Test
    fun `the highest SAC limit does not allow via ferratas`() {
        val anySacGrade =
            BRouterHikeProfileParams(
                hikingRoutesPreference = 0.2f,
                pathPreference = 0f,
                sacScaleLimit = 6,
                sacScalePreferred = 6,
                considerForest = false,
            )
        val ways = waysFor(BRouterRoutePreset.CUSTOM_HIKE, anySacGrade)

        assertForbidden(BRouterRoutePreset.CUSTOM_HIKE, ways, "highway=via_ferrata")
        assertForbidden(BRouterRoutePreset.CUSTOM_HIKE, ways, "highway=path", "via_ferrata_scale=1")
        assertTrue(ways.costs("highway=path", "sac_scale=difficult_alpine_hiking").all { it < FORBIDDEN })
    }

    @Test
    fun `ordinary ways keep their costs`() {
        val ways = waysFor(BRouterRoutePreset.BALANCED_HIKE)

        assertCosts(ways, 1.26f, "highway=path")
        assertCosts(ways, 1.0f, "highway=path", "sac_scale=hiking", "route_hiking_lwn=yes")
        assertCosts(ways, 1.92f, "highway=path", "sac_scale=mountain_hiking")
        assertCosts(ways, 1.2f, "highway=steps")

        val touring = waysFor(BRouterRoutePreset.BIKE_TOURING)
        assertCosts(touring, 1.15f, "highway=residential")
        assertCosts(touring, 1.0f, "highway=cycleway", "route_bicycle_ncn=yes")
    }

    private fun waysFor(
        preset: BRouterRoutePreset,
        custom: BRouterHikeProfileParams? = null,
    ): BExpressionContextWay {
        val point = GeoPoint(latitude = 0.0, longitude = 0.0)
        val request = BRouterRouteRequest(point, point, preset = preset, customHikeParams = custom)
        val context =
            RoutingContext().apply {
                localFunction = File(PROFILES, bikeProfiles[preset] ?: "hiking-mountain.brf").absolutePath
                keyValues = buildBRouterProfileParams(request)
            }
        ProfileCache.parseProfile(context)
        // Releasing it clears the context's own reference.
        return context.expctxWay.also { ProfileCache.releaseProfile(context) }
    }

    private fun assertForbidden(
        preset: BRouterRoutePreset,
        ways: BExpressionContextWay,
        vararg tags: String,
    ) = assertTrue("$preset ${tags.toList()}", ways.costs(*tags).all { it >= FORBIDDEN })

    private fun assertCosts(
        ways: BExpressionContextWay,
        flat: Float,
        vararg tags: String,
    ) = assertArrayEquals(tags.toList().toString(), floatArrayOf(flat, flat, flat), ways.costs(*tags), 0.001f)

    /**
     * Flat, uphill and downhill cost of a way with these OpenStreetMap tags. A profile without its own uphill or
     * downhill cost gives 0, and BRouter then takes the flat one.
     */
    private fun BExpressionContextWay.costs(vararg tags: String): FloatArray {
        val data = createNewLookupData()
        for (tag in tags) addLookupValue(tag.substringBefore('='), tag.substringAfter('='), data)
        evaluate(false, encode(data))
        val flat = costfactor
        return floatArrayOf(flat, uphillCostfactor.ifZero(flat), downhillCostfactor.ifZero(flat))
    }

    private fun Float.ifZero(other: Float): Float = if (this == 0f) other else this

    private companion object {
        val PROFILES = File("../app/src/main/assets/brouter/profiles2")

        /** BRouter never uses a way from this cost on; the hiking profile sets 100,000. */
        const val FORBIDDEN = 10_000f
    }
}
