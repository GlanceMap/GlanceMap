package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

/** What a Waymarked Trails detail response becomes: the walk itself, its climb and its time. */
class WaymarkedTrailDataTest {
    private val walk = """{"results":[{"id":7,"type":"relation","name":"Walk"}]}"""
    private val listing = parseWaymarkedListing(walk, "Unnamed").single()

    @Test
    fun aRealTrailGetsItsPublishedLengthAndAPlausibleClimbAndTime() {
        val trail =
            parseWaymarkedDetail(
                resource("waymarked-plan-montenvers.json"),
                parseWaymarkedListing(
                    """{"results":[{"id":5329763,"type":"relation","name":"Plan de l'Aiguille - Montenvers"}]}""",
                    "Unnamed",
                ).single(),
                resource("waymarked-plan-montenvers-elevation.json"),
            )
        val profile = trail.profile!!

        assertTrue(trail.hasReliableClimb)
        assertEquals(6864.0, profile.totalDistanceMeters, 15.0)
        assertEquals(450.0, profile.totalDescentMeters - profile.totalAscentMeters, 1.0)
        assertEquals(265.0, profile.totalAscentMeters, 25.0)
        // Its published description says "Duration 2.15 hours"; without the climb this would be 1.6 hours.
        assertEquals(2.15, profile.estimatedDurationSeconds / 3600.0, 0.1)
        val saved = CompanionGpxRouteParser.parse(ByteArrayInputStream(publishedTrailGpx(trail)))
        assertEquals(trail.geometry, saved.points)
    }

    @Test
    fun onlyOneDirectionAndNoVariantsAreMeasured() {
        val there = linear(way(2, 100, 200))
        val back = linear(way(3, 200, 150, 100))
        val split = """{"route_type":"split","forward":[$there],"backward":[$back]}"""
        val variant = """[{"main":[${linear(way(5, 5000, 6000))}]}]"""
        val main = "${linear(way(1, 0, 100))},$split,${linear(way(4, 200, 300))}"
        val trail = parseWaymarkedDetail(detail(main, variant), listing)

        assertEquals(4, trail.geometry.size)
        assertFalse(trail.geometry.any { it.startsNewSegment })
        assertFalse(trail.hasGaps)
    }

    @Test
    fun aTrailMappedOnlyBackwardsIsStillOpened() {
        val split = """{"route_type":"split","forward":[],"backward":[${linear(way(1, 0, 100))}]}"""

        assertEquals(2, parseWaymarkedDetail(detail(split), listing).geometry.size)
    }

    @Test
    fun ridesAreNamedButNeverWalked() {
        val cableCar = way(2, 1000, 5000, tags = """{"aerialway":"gondola"}""")
        val ways = listOf(way(1, 0, 1000), cableCar, way(3, 5000, 6000)).joinToString(",")
        val heights =
            elevations(
                1 to listOf(0 to 1000, 1000 to 1050),
                2 to listOf(1000 to 1050, 5000 to 2000),
                3 to listOf(5000 to 2000, 6000 to 2030),
            )
        val trail = parseWaymarkedDetail(detail(linear(ways)), listing, heights)
        val walked = parseWaymarkedDetail(detail(linear(way(1, 0, 2000))), listing)

        assertEquals(setOf(TrailTransport.CABLE_CAR), trail.transport)
        assertEquals(walked.distanceMeters!!, trail.distanceMeters!!, 0.5)
        assertEquals(1, trail.geometry.count { it.startsNewSegment })
        assertTrue(trail.hasReliableClimb)
        assertEquals(80.0, trail.profile!!.totalAscentMeters, 0.1)
    }

    @Test
    fun onlyWaysWithoutAPathCountAsRides() {
        fun ride(tags: String): Set<TrailTransport> {
            val ways = "${way(1, 0, 100)},${way(2, 100, 200, tags = tags)}"
            return parseWaymarkedDetail(detail(linear(ways)), listing).transport
        }

        assertEquals(setOf(TrailTransport.FERRY), ride("""{"route":"ferry"}"""))
        assertEquals(setOf(TrailTransport.TRAIN), ride("""{"railway":"narrow_gauge"}"""))
        assertEquals(setOf(TrailTransport.CABLE_CAR), ride("""{"railway":"funicular"}"""))
        assertTrue(ride("""{"railway":"abandoned"}""").isEmpty())
        assertTrue(ride("""{"railway":"tram","highway":"footway"}""").isEmpty())
        assertTrue(ride("{}").isEmpty())
    }

    @Test
    fun aMissingPieceHidesTheClimbButAMappingJoinDoesNot() {
        fun trail(resumeAt: Int) =
            parseWaymarkedDetail(
                detail(linear("${way(1, 0, 1000)},${way(2, resumeAt, 3000)}")),
                listing,
                elevations(1 to listOf(0 to 1000, 1000 to 1100), 2 to listOf(resumeAt to 1100, 3000 to 1200)),
            )

        assertTrue(trail(resumeAt = 1100).hasGaps)
        assertFalse(trail(resumeAt = 1100).hasReliableClimb)
        assertTrue(trail(resumeAt = 1100).canSave)
        assertFalse(trail(resumeAt = 1010).hasGaps)
        assertTrue(trail(resumeAt = 1010).hasReliableClimb)
    }

    @Test
    fun heightsFollowTheWalkWhicheverWayTheMapperDrewIt() {
        val climbing = elevations(1 to listOf(0 to 1000, 500 to 1030, 1000 to 1100))

        val up = parseWaymarkedDetail(detail(linear(way(1, 0, 500, 1000))), listing, climbing)
        val down = parseWaymarkedDetail(detail(linear(way(1, 1000, 500, 0))), listing, climbing)

        assertEquals(listOf(1000.0, 1031.0, 1100.0), up.geometry.map { it.elevationMeters })
        assertEquals(listOf(1100.0, 1031.0, 1000.0), down.geometry.map { it.elevationMeters })
    }

    @Test
    fun heightsOfALoopFollowTheWalkToo() {
        val corners =
            listOf(0.0 to 0.0, 300.0 to 0.0, 300.0 to 300.0, 0.0 to 300.0, 0.0 to 0.0)
                .map { (x, y) -> MercatorPoint(x, y) }
        val heights = listOf(100.0, 200.0, 300.0, 400.0, 100.0)
        val drawn =
            corners.mapIndexed { index, corner -> WaymarkedElevationSample(corner, index * 300.0, heights[index]) }

        assertEquals(heights, elevationsAlong(corners, drawn))
        assertEquals(heights.reversed(), elevationsAlong(corners.reversed(), drawn))
    }

    @Test
    fun withoutHeightsForEveryWayNoClimbIsClaimed() {
        val ways = linear("${way(1, 0, 1000)},${way(2, 1000, 2000)}")
        val trail = parseWaymarkedDetail(detail(ways), listing, elevations(1 to listOf(0 to 1000, 1000 to 1200)))

        assertTrue(trail.canSave)
        assertTrue(trail.geometry.all { it.elevationMeters == null })
        assertFalse(trail.hasReliableClimb)
        assertTrue(parseWaymarkedDetail(detail(ways), listing, "not json").canSave)
    }

    @Test
    fun smallWavesAreNotCountedAsClimbing() {
        fun climb(vararg heights: Int): List<Int> {
            val points =
                heights.mapIndexed { index, height ->
                    TrailPoint(GeoPoint(46.0, 7.0 + index * 0.1), height.toDouble())
                }
            return withoutElevationNoise(points).map { it.elevationMeters!!.roundToInt() }
        }

        assertEquals(listOf(100, 100, 98, 112, 112, 130), climb(100, 104, 98, 112, 106, 130))
        assertEquals(listOf(100, 150, 120, 170), climb(100, 150, 120, 170))
        assertEquals(listOf(200, 150, 150, 100), climb(200, 150, 157, 100))
    }

    @Test
    fun terrainWobbleAlongALevelPathIsAveragedAway() {
        val wobbling = (0..40).map { TrailPoint(GeoPoint(0.0, it * 0.0002), if (it % 2 == 0) 1000.0 else 1012.0) }

        val heights = withoutElevationNoise(wobbling).map { it.elevationMeters!! }

        assertTrue(heights.zipWithNext { from, to -> to - from }.filter { it > 0 }.sum() < 12.0)
    }

    @Test
    fun aTrailBeyondThePointLimitIsReportedAsTooLong() {
        val coordinates = (0..DISCOVERY_POINT_LIMIT).toList().toIntArray()

        val json = detail(linear(way(1, *coordinates)))
        val failure = runCatching { parseWaymarkedDetail(json, listing) }.exceptionOrNull()

        assertEquals(TrailDiscoveryFailure.RESPONSE_TOO_LARGE, (failure as TrailDiscoveryException).failure)
    }

    @Test
    fun aTrailWithoutANameIsTitledByAllThePlacesItLinks() {
        fun title(record: String): String {
            val json = """{"results":[{"id":7,"type":"relation"$record}]}"""
            return parseWaymarkedListing(json, "Unnamed").single().title
        }

        val places = ""","ref":"12","itinerary":["Grindelwald","Bachsee","First"]"""

        assertEquals("Grindelwald – Bachsee – First", title(places))
        assertEquals("GR 5", title(""","ref":"GR 5","itinerary":[]"""))
        assertEquals("Unnamed", title(""))
    }

    @Test
    fun theHardestPartDecidesTheDifficultyAndMostlyUngradedTrailsAreNotCalledEasy() {
        fun difficulty(vararg parts: Pair<Int, String?>): TrailDifficulty? {
            var at = 0
            val ways =
                parts.mapIndexed { index, (meters, scale) ->
                    val tags = scale?.let { """{"highway":"path","sac_scale":"$it"}""" } ?: """{"highway":"path"}"""
                    way(index + 1, at, at + meters, tags = tags).also { at += meters }
                }
            return parseWaymarkedDetail(detail(linear(ways.joinToString(","))), listing).difficulty
        }

        assertEquals(TrailDifficulty.HIKING, difficulty(900 to "hiking", 100 to null))
        assertNull(difficulty(500 to "hiking", 500 to null))
        assertEquals(TrailDifficulty.DEMANDING, difficulty(900 to "hiking", 20 to "demanding_mountain_hiking"))
        assertEquals(TrailDifficulty.ALPINE, difficulty(50 to "alpine_hiking", 950 to null))
        assertNull(difficulty(1000 to null))
    }

    @Test
    fun surfacesAreSharesOfTheWalkAndHiddenWhenMostlyUnknown() {
        fun surfaces(vararg parts: Pair<Int, String>): List<Pair<TrailSurface, Int>> {
            var at = 0
            val ways =
                parts.mapIndexed { index, (meters, surface) ->
                    way(index + 1, at, at + meters, tags = """{"highway":"path","surface":"$surface"}""")
                        .also { at += meters }
                }
            val trail = parseWaymarkedDetail(detail(linear(ways.joinToString(","))), listing)
            return trail.surfaces.map { it.surface to it.percent }
        }

        assertEquals(
            listOf(TrailSurface.NATURAL to 60, TrailSurface.GRAVEL to 30, TrailSurface.UNKNOWN to 10),
            surfaces(300 to "gravel", 100 to "", 400 to "ground", 200 to "rock"),
        )
        assertTrue(surfaces(600 to "", 400 to "asphalt").isEmpty())
    }

    @Test
    fun aWalkBackToItsStartIsALoopUnlessAPartIsMissing() {
        fun trail(ways: String) = parseWaymarkedDetail(detail(linear(ways)), listing)

        assertEquals(true, trail("${way(1, 0, 2000)},${way(2, 2000, 100)}").isLoop)
        assertEquals(false, trail(way(1, 0, 2000)).isLoop)
        assertNull(trail("${way(1, 0, 2000)},${way(2, 1500, 100)}").isLoop)
    }

    @Test
    fun signsShowTheirNumberLettersOrStripes() {
        fun sign(record: String): TrailSign? {
            val json = """{"results":[{"id":7,"type":"relation","name":"Walk",$record}]}"""
            return parseWaymarkedListing(json, "Unnamed").single().sign
        }

        assertEquals(
            TrailSign("RW9", TrailSignColor.YELLOW, TrailSignColor.BLACK),
            sign(""""symbol_id":"osmc_LOC_yellow_005200570039_black""""),
        )
        assertEquals("SG", sign(""""symbol_id":"ref_LOC_00530047"""")?.label)
        assertEquals("TMB", sign(""""ref":"TMB","symbol_id":"osmc_INT_white_yellow-diamond"""")?.label)
        assertEquals(
            listOf(TrailSignColor.YELLOW),
            sign(""""symbol_id":"osmc_LOC_white_yellow-bar"""")?.stripes,
        )
        assertEquals(
            TrailSign("342", TrailSignColor.GREEN),
            sign(""""ref":"342","symbol_id":"swiss_LOC_003300340032""""),
        )
        assertNull(sign(""""symbol_id":"None""""))
        assertNull(sign(""""ref":"""""))
        // Too long for the badge: no number rather than half of one.
        assertNull(sign(""""ref":"138-140""""))
    }

    private fun resource(name: String) = javaClass.getResource("/discovery/$name")!!.readText()

    private fun detail(
        main: String,
        appendices: String = "[]",
    ) = """{"id":7,"type":"relation","route":{"route_type":"route","main":[$main],"appendices":$appendices}}"""

    private fun linear(ways: String) = """{"route_type":"linear","ways":[$ways]}"""

    /** A way running east along the equator through the given positions in metres. */
    private fun way(
        id: Int,
        vararg xs: Int,
        tags: String = """{"highway":"path"}""",
    ): String {
        val line = xs.joinToString(",") { "[$it,0]" }
        return """{"id":$id,"tags":$tags,"geometry":{"type":"LineString","coordinates":[$line]}}"""
    }

    private fun elevations(vararg ways: Pair<Int, List<Pair<Int, Int>>>) =
        ways.joinToString(",", """{"segments":{""", "}}") { (id, heights) ->
            val start = heights.first().first
            val samples = heights.map { (x, height) -> """{"x":$x,"y":0,"pos":${x - start},"ele":$height}""" }
            """"$id":{"elevation":$samples}"""
        }
}
