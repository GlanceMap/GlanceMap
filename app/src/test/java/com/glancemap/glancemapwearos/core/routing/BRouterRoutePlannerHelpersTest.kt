package com.glancemap.glancemapwearos.core.routing

import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.testing.TestIdResources
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.routing.BRouterEngine
import com.glancemap.trailcore.routing.BRouterFileLayout
import com.glancemap.trailcore.routing.BRouterRouteRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.model.LatLong

class BRouterRoutePlannerHelpersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val resources = TestIdResources()

    @Test
    fun missingRoutingDataForARouteIsReportedInTheWatchLanguage() {
        val origin = LatLong(42.50, 4.90)
        val destination = LatLong(42.50, 5.10)

        assertEquals(
            "string:${R.string.gpx_missing_routing_data_2}",
            missingSegmentsMessage(origin, destination),
        )

        folder.newFile("E0_N40.rd5")
        assertEquals(
            "string:${R.string.gpx_missing_routing_data}",
            missingSegmentsMessage(origin, destination),
        )

        folder.newFile("E5_N40.rd5")
        requireRoutingSegments(folder.root, listOf(origin, destination), resources)
    }

    @Test
    fun englishMessagesOfTheSharedEngineAreTranslated() {
        folder.newFile("E0_N40.rd5")
        val engine =
            BRouterEngine(
                BRouterFileLayout(
                    segmentsDirectory = folder.root,
                    profilesDirectory = folder.newFolder("profiles"),
                ),
            )
        val withoutProfile =
            assertThrows(IllegalArgumentException::class.java) {
                engine.route(BRouterRouteRequest(origin = GeoPoint(42.50, 1.52), destination = GeoPoint(42.57, 1.73)))
            }

        assertEquals(
            "string:${R.string.gpx_routing_profiles_missing_reopen_route_tools_and_try_again}",
            normalizeRoutingErrorMessage(withoutProfile.message.orEmpty(), resources),
        )
        assertEquals(
            "string:${R.string.gpx_no_route_found}",
            normalizeRoutingErrorMessage("No route found.", resources),
        )
        assertEquals(
            "string:${R.string.gpx_could_not_create_route}",
            normalizeRoutingErrorMessage("Could not create route.", resources),
        )
    }

    private fun missingSegmentsMessage(vararg points: LatLong): String? =
        assertThrows(IllegalArgumentException::class.java) {
            requireRoutingSegments(folder.root, points.toList(), resources)
        }.message

    @Test
    fun andorraAreaMapsToSingleExpectedTile() {
        val tiles =
            requiredRoutingSegmentFileNames(
                origin = LatLong(42.50, 1.52),
                destination = LatLong(42.57, 1.73),
            )

        assertEquals(listOf("E0_N40.rd5"), tiles)
    }

    @Test
    fun routeCrossingFiveDegreeBoundaryIncludesNeighborTiles() {
        val tiles =
            requiredRoutingSegmentFileNames(
                origin = LatLong(42.50, 4.90),
                destination = LatLong(42.50, 5.10),
            )

        assertEquals(
            listOf("E0_N40.rd5", "E5_N40.rd5"),
            tiles,
        )
    }

    @Test
    fun roundTripNearBoundaryIncludesNeighborTiles() {
        val tiles =
            requiredRoundTripSegmentFileNames(
                start = LatLong(42.50, 4.99),
                searchRadiusMeters = 20_000,
            )

        assertEquals(
            listOf("E0_N40.rd5", "E5_N40.rd5"),
            tiles,
        )
    }

    @Test
    fun loopPointCandidatesIncludeBrouterDefaultCircuitCount() {
        val pointCounts = candidateLoopPointCounts(defaultPointCount = 6)

        assertEquals(listOf(6, 5, 4, 3), pointCounts)
    }

    @Test
    fun roundTripSearchRadiusIsSmallerThanRequestedLoopDistance() {
        val radius =
            estimateRoundTripSearchRadiusMeters(
                targetDistanceMeters = 10_000,
                pointCount = 5,
                allowSameWayBack = false,
            )

        assertTrue(radius in 2_400..2_700)
    }

    @Test
    fun sameWayBackLoopUsesAboutHalfTheRequestedDistanceAsRadius() {
        val radius =
            estimateRoundTripSearchRadiusMeters(
                targetDistanceMeters = 10_000,
                pointCount = 3,
                allowSameWayBack = true,
            )

        assertEquals(5_000, radius)
    }

    @Test
    fun shortLoopRequestUsesShortSearchRadius() {
        val radius =
            estimateRoundTripSearchRadiusMeters(
                targetDistanceMeters = 3_000,
                pointCount = 6,
                allowSameWayBack = false,
            )

        assertTrue(radius in 600..900)
    }

    @Test
    fun loopCoverageRadiusUsesSearchRadiusCandidatesNotRequestedDistance() {
        val radius =
            estimateLoopCoverageRadiusMeters(
                targetDistanceMeters = 10_000,
                defaultPointCount = 5,
                allowOutAndBack = false,
            )

        assertTrue(radius in 3_700..3_900)
    }

    @Test
    fun cityLoopRetryDirectionsPreferDiagonalStarts() {
        assertEquals(listOf(45, 135, 225, 315), cityLoopRetryDirections())
    }

    @Test
    fun cityLoopRetryPresetRelaxesNonUrbanFriendlyProfiles() {
        assertEquals(
            RoutePlannerPreset.PREFER_EASIEST,
            cityLoopRetryPreset(RoutePlannerPreset.BALANCED_HIKE),
        )
        assertEquals(
            RoutePlannerPreset.PREFER_EASIEST,
            cityLoopRetryPreset(RoutePlannerPreset.PREFER_TRAILS),
        )
        assertEquals(
            RoutePlannerPreset.PREFER_EASIEST,
            cityLoopRetryPreset(RoutePlannerPreset.PREFER_EASIEST),
        )
    }

    @Test
    fun loopVariantRotationChangesDirectionOrderOnRetry() {
        assertEquals(
            listOf(90, 180, 270, 0),
            rotateLoopVariants(listOf(0, 90, 180, 270), variationIndex = 1),
        )
    }

    @Test
    fun preferredLoopCandidateIndexCyclesAcrossCloseEnoughAlternatives() {
        assertEquals(0, preferredLoopCandidateIndex(candidateCount = 1, variationIndex = 4))
        assertEquals(1, preferredLoopCandidateIndex(candidateCount = 3, variationIndex = 1))
        assertEquals(2, preferredLoopCandidateIndex(candidateCount = 3, variationIndex = 2))
        assertEquals(0, preferredLoopCandidateIndex(candidateCount = 3, variationIndex = 3))
    }
}
