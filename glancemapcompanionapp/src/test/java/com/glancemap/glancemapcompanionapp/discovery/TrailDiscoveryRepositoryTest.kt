package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TrailDiscoveryRepositoryTest {
    private val query = TrailDiscoveryQuery(GeoPoint(46.0, 7.0))
    private val provider = FakeTrailProvider()
    private var now = 0L

    @Test
    fun aRecentSearchIsReusedForFiveMinutes() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.found = listOf(FoundTrail(testTrail("a")))
            repository.discover(query)
            now += 299_000
            repository.discover(query)
            assertEquals(1, provider.searches.size)

            now += 2_000
            repository.discover(query)
            assertEquals(2, provider.searches.size)
        }

    @Test
    fun aSilentServiceEndsInATimeout() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDiscover = { awaitCancellation() }

            val failure = runCatching { repository.discover(query) }.exceptionOrNull()

            assertEquals(TrailDiscoveryFailure.TIMED_OUT, (failure as TrailDiscoveryException).failure)
        }

    @Test
    fun openingATrailAlsoFillsItsRowAndARowNeverAsksForHeights() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            assertTrue(repository.detail(testTrail("a")).canSave)
            assertTrue(repository.summary(testTrail("a"))!!.distanceMeters!! > 0.0)
            assertEquals(listOf("a" to true), provider.details)

            repository.summary(testTrail("b"))
            repository.summary(testTrail("b"))
            assertEquals(listOf("a" to true, "b" to false), provider.details)
        }

    @Test
    fun aRowReadWithoutHeightsIsAskedAgainWhenTheClimbIsNeeded() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDetail = { it.copy(geometry = flatLine(null), geometryComplete = true) }
            assertNull(repository.summary(testTrail("a"))!!.climb)

            provider.onDetail = { it.copy(geometry = flatLine(500.0), geometryComplete = true) }
            assertTrue(repository.summary(testTrail("a"), heights = true)!!.climb!!.seconds > 0.0)
            repository.summary(testTrail("a"), heights = true)
            assertEquals(listOf("a" to false, "a" to true), provider.details)
        }

    @Test
    fun aTrailWithoutHeightsIsAskedForAgain() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDetail = { it.copy(geometry = flatLine(null), geometryComplete = true) }
            repository.detail(testTrail("a"))
            repository.detail(testTrail("a"))

            assertEquals(2, provider.details.size)
        }

    @Test
    fun aRowThatCannotBeReadStaysShortButAHugeTrailIsRemembered() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDetail = { throw IOException("fixture") }
            assertNull(repository.summary(testTrail("a")))

            provider.onDetail = { throw TrailDiscoveryException(TrailDiscoveryFailure.RESPONSE_TOO_LARGE) }
            assertTrue(repository.summary(testTrail("b"))!!.tooLong)
            repository.summary(testTrail("b"))
            assertEquals(2, provider.details.size)
        }

    @Test
    fun aReplyThatCannotBeReadFailsLikeALostConnection() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDetail = { trail ->
                parseWaymarkedDetail("""{"type":"way","id":7}""", trail)
            }

            assertNull(repository.summary(testTrail("a")))
            assertNull(repository.summary(testTrail("a"), heights = true))
            assertTrue(runCatching { repository.detail(testTrail("a")) }.exceptionOrNull() is IOException)

            provider.onDetail = { trail -> parseWaymarkedDetail("<html>busy</html>", trail) }
            assertNull(repository.summary(testTrail("b")))

            // The row is read again later, so a passing problem does not stay.
            provider.onDetail = { it.copy(geometry = flatLine(500.0), geometryComplete = true) }
            assertTrue(repository.summary(testTrail("a")) != null)
        }

    @Test
    fun cancellingARowStillCancelsIt() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            provider.onDetail = { throw CancellationException("closed") }

            val failure = runCatching { repository.summary(testTrail("a")) }.exceptionOrNull()

            assertTrue(failure is CancellationException)
        }

    private fun repository(io: CoroutineDispatcher) = TrailDiscoveryRepository(provider, io) { now }
}

internal class FakeTrailProvider : PublishedTrailProvider {
    val searches = mutableListOf<TrailDiscoveryQuery>()
    val details = mutableListOf<Pair<String, Boolean>>()
    var found = emptyList<FoundTrail>()
    var complete = true
    var failed = emptySet<TrailOrigin>()
    var onDiscover: suspend () -> Unit = {}
    var onDetail: suspend (PublishedTrail) -> PublishedTrail = {
        it.copy(geometry = flatLine(500.0), geometryComplete = true)
    }

    override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
        searches += query
        onDiscover()
        return TrailSearchResult(found, complete, failed)
    }

    override suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail {
        details += trail.id to heights
        return onDetail(trail)
    }
}

internal fun testTrail(id: String): PublishedTrail {
    val source = TrailSource("Waymarked Trails", "1", "https://example.org", "©", "ODbL")
    return PublishedTrail(id, "Trail $id", source)
}

internal fun flatLine(height: Double?): List<TrailPoint> {
    val line = listOf(GeoPoint(46.0, 7.0), GeoPoint(46.01, 7.0))
    return line.map { TrailPoint(it, height) }
}
