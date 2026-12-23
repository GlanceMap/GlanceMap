package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CombinedTrailProviderTest {
    private val osm = FakeTrailProvider()
    private val swiss = FakeTrailProvider()
    private val both = setOf(TrailOrigin.OPEN_STREET_MAP, TrailOrigin.SWITZERLAND)
    private val query = TrailDiscoveryQuery(GeoPoint(46.65, 7.95), radiusMeters = 8000, origins = both)

    @Test
    fun oneFailingSourceIsNamedAndDoesNotHideTheOther() =
        runTest {
            osm.found = listOf(walk("osm", null, WALK))
            swiss.onDiscover = { throw IOException("fixture") }
            val result = combined().discover(query)

            assertEquals(listOf("osm"), result.ids())
            assertEquals(setOf(TrailOrigin.SWITZERLAND), result.failed)

            osm.onDiscover = { throw IOException("fixture") }
            val nothing = runCatching { combined().discover(query) }
            assertTrue(nothing.exceptionOrNull() is IOException)
        }

    @Test
    fun aSlowSourceIsLeftBehindBeforeTheWholeSearchRunsOut() =
        runTest {
            osm.found = listOf(walk("osm", null, WALK))
            swiss.onDiscover = { delay(60_000) }
            assertEquals(setOf(TrailOrigin.SWITZERLAND), combined().discover(query).failed)
            assertTrue(currentTime < 25_000)
        }

    @Test
    fun switchingASourceOffAsksNobodyAndSwitchingItOnAsksOnlyIt() =
        runTest {
            val provider = combined()
            provider.discover(query.copy(origins = setOf(TrailOrigin.OPEN_STREET_MAP)))
            assertEquals(0, swiss.searches.size)
            provider.discover(query)
            provider.discover(query.copy(origins = setOf(TrailOrigin.SWITZERLAND)))
            assertEquals(1, osm.searches.size)
            assertEquals(1, swiss.searches.size)
        }

    @Test
    fun theSameWalkIsShownOnceFromTheSourceThatTellsMore() {
        val osmWalk = walk("osm", "345", WALK)
        val beside = WALK.map { GeoPoint(it.latitude + 0.0002, it.longitude) }
        val swissWalk = walk("ch", "345", beside, TrailOrigin.SWITZERLAND)
        assertEquals(listOf("osm"), shownOnce(osmWalk, swissWalk))

        // In pieces it has no start, length or climb.
        val pieces = osmWalk.copy(lines = listOf(WALK.take(2), WALK.drop(1)))
        assertEquals(listOf("ch"), shownOnce(pieces, swissWalk))
        // Walked the other way it is the same walk.
        assertEquals(listOf("osm"), shownOnce(osmWalk, swissWalk.copy(lines = listOf(beside.reversed()))))
    }

    @Test
    fun bothAreKeptWhenItIsNotCertain() {
        val osmWalk = walk("osm", "345", WALK)

        fun swissWalk(
            number: String? = "345",
            line: List<GeoPoint> = WALK,
        ) = walk("ch", number, line, TrailOrigin.SWITZERLAND)

        val two = listOf("osm", "ch")
        assertEquals(two, shownOnce(osmWalk, swissWalk(number = "346")))
        assertEquals(two, shownOnce(walk("osm", null, WALK), swissWalk(number = null)))
        // The same number elsewhere, and a walk that shares only its first half.
        assertEquals(two, shownOnce(osmWalk, swissWalk(line = WALK.map { GeoPoint(it.latitude + 0.02, it.longitude) })))
        assertEquals(two, shownOnce(osmWalk, swissWalk(line = WALK.take(2))))
        // Hardly any of it lies in the searched area.
        val edge = query.copy(center = GeoPoint(46.65, 7.795), radiusMeters = 8000)
        assertEquals(2, trailsShownOnce(listOf(listOf(osmWalk), listOf(swissWalk())), edge).size)
    }

    @Test
    fun aNameTellsTheSameWalkWhereNumbersDoNotDisagree() {
        fun named(
            id: String,
            title: String,
            number: String? = null,
            origin: TrailOrigin = TrailOrigin.OPEN_STREET_MAP,
        ) = walk(id, number, WALK, origin).let { it.copy(trail = it.trail.copy(title = title)) }

        fun bavarian(
            title: String,
            number: String? = null,
        ) = named("by", title, number, TrailOrigin.BAVARIA)

        val osmWalk = named("osm", "König Ludwig Weg")
        val two = listOf("osm", "by")
        assertEquals(listOf("osm"), shownOnce(osmWalk, bavarian("König-Ludwig-Weg")))
        assertEquals(listOf("osm"), shownOnce(osmWalk, bavarian("König-Ludwig-Weg", "7")))
        assertEquals(two, shownOnce(named("osm", "König Ludwig Weg", "8"), bavarian("König-Ludwig-Weg", "7")))
        assertEquals(two, shownOnce(osmWalk, bavarian("Seeweg am Ostufer")))
        assertEquals(listOf("osm"), shownOnce(named("osm", "Achrunde", "W 2"), bavarian("Achrundweg", "W2")))
        // Its name says nothing when it has none.
        val nameless = osmWalk.copy(trail = osmWalk.trail.copy(title = "Unnamed", named = false))
        assertEquals(two, shownOnce(nameless, bavarian("Unnamed")))
    }

    @Test
    fun aStageIsOnlyTheSameWalkWhenItAlsoStartsAndEndsThere() {
        val swissWalk = walk("ch", "38", WALK, TrailOrigin.SWITZERLAND)
        val stage = swissWalk.copy(trail = swissWalk.trail.copy(isStage = true))
        val same = walk("osm", "38", WALK)
        assertEquals(listOf("osm"), shownOnce(same, stage))
        // Cut at the edge of the area, it may as well be the whole route.
        assertEquals(listOf("osm", "ch"), shownOnce(same.copy(ends = null), stage))
        val whole = same.copy(trail = same.trail.copy(longDistance = true))
        assertEquals(listOf("osm", "ch"), shownOnce(whole, stage))
    }

    private fun TestScope.combined() =
        CombinedTrailProvider(
            mapOf(TrailOrigin.OPEN_STREET_MAP to osm, TrailOrigin.SWITZERLAND to swiss),
            nowMillis = { currentTime },
        )

    private fun shownOnce(
        first: FoundTrail,
        second: FoundTrail,
    ) = trailsShownOnce(listOf(listOf(first), listOf(second)), query).map { it.trail.id }

    private fun TrailSearchResult.ids() = trails.map { it.trail.id }

    private fun walk(
        id: String,
        number: String?,
        line: List<GeoPoint>,
        origin: TrailOrigin = TrailOrigin.OPEN_STREET_MAP,
    ): FoundTrail {
        val trail = testTrail(id)
        return FoundTrail(
            trail.copy(sign = number?.let { TrailSign(it) }, source = trail.source.copy(origin = origin)),
            listOf(line),
            TrailEnds(line.first(), line.last(), isLoop = false),
        )
    }

    private companion object {
        val WALK = listOf(GeoPoint(46.64, 7.90), GeoPoint(46.65, 7.93), GeoPoint(46.65, 7.96), GeoPoint(46.66, 7.99))
    }
}
