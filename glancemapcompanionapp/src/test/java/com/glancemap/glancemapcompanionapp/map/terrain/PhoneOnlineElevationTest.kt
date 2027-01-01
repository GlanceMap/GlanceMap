package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.util.concurrent.atomic.AtomicInteger

class PhoneOnlineElevationTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun readingZoomIsTheCoarsestWhosePixelsFitOneScreenPixel() {
        // At 45° a zoom-0 pixel of a 512 px tile spans about 55.3 km.
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, 0.2))
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, 0.5))
        assertEquals(15, phoneOnlineDemReadingZoom(45.0, 2.0))
        assertEquals(14, phoneOnlineDemReadingZoom(45.0, 6.7))
        assertEquals(13, phoneOnlineDemReadingZoom(45.0, 7.0))
        assertEquals(4, phoneOnlineDemReadingZoom(45.0, 5_000.0))
        assertEquals(0, phoneOnlineDemReadingZoom(45.0, 500_000.0))
        listOf(0.5, 2.0, 6.7, 7.0, 300.0, 5_000.0).forEach { screenPixel ->
            val zoom = phoneOnlineDemReadingZoom(45.0, screenPixel)
            val demPixel = 40_075_016.686 * kotlin.math.cos(Math.toRadians(45.0)) / 512 / (1 shl zoom)
            assertTrue(demPixel <= screenPixel || zoom == PHONE_ONLINE_DEM_MAX_ZOOM)
            assertTrue(zoom == 0 || demPixel * 2 > screenPixel)
        }
    }

    @Test
    fun readingZoomKeepsDetailedTilesWithoutAUsableScale() {
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, null))
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, 0.0))
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, -3.0))
        assertEquals(17, phoneOnlineDemReadingZoom(45.0, Double.NaN))
        assertEquals(17, phoneOnlineDemReadingZoom(Double.NaN, 100.0))
    }

    @Test
    fun terrariumDecodesDocumentedValueSeaLevelNegativeAndVoids() {
        assertEquals(2523.265625, phoneTerrariumElevation(0xff89db44.toInt())!!, 0.000001)
        assertEquals(0.0, phoneTerrariumElevation(0xff800000.toInt())!!, 0.0)
        assertEquals(-12.5, phoneTerrariumElevation(0xff7ff380.toInt())!!, 0.0)
        assertNull(phoneTerrariumElevation(0xff000000.toInt()))
        assertNull(phoneTerrariumElevation(0x00800000))
    }

    @Test
    fun interpolationUsesPixelCentersAndIgnoresVoidSamples() {
        val tile =
            PhoneTerrariumTile(
                intArrayOf(0xff800000.toInt(), 0xff800a00.toInt(), 0xff801400.toInt(), 0xff801e00.toInt()),
                2,
            )
        assertEquals(15.0, tile.elevationAt(0.5, 0.5)!!, 0.0)
        assertEquals(0.0, tile.elevationAt(-0.5, -0.5)!!, 0.0)
        val missing = PhoneTerrariumTile(intArrayOf(0, 0xff800a00.toInt(), 0, 0), 2)
        assertEquals(10.0, missing.elevationAt(0.5, 0.5)!!, 0.0)
        assertNull(PhoneTerrariumTile(IntArray(4), 2).elevationAt(0.5, 0.5))
    }

    @Test
    fun tileAddressingUsesXyzAndWrapsAntimeridianWithoutSamplingOtherPolarLocations() {
        assertEquals(PhoneOnlineDemTileId(17, 65536, 65536), phoneOnlineDemPoint(PhoneMapCoordinate(0.0, 0.0))!!.tile)
        assertEquals(17, phoneOnlineDemPoint(PhoneMapCoordinate(0.0, 0.0), 20)!!.tile.zoom)
        val equator = phoneOnlineDemPoint(PhoneMapCoordinate(0.0, 0.0), 14)!!
        assertEquals(PhoneOnlineDemTileId(14, 8192, 8192), equator.tile)
        assertEquals(-0.5, equator.pixelX, 0.000001)
        assertEquals(-0.5, equator.pixelY, 0.000001)
        val north = phoneOnlineDemPoint(PhoneMapCoordinate(45.0, 0.0), 14)!!
        assertEquals(5893, north.tile.y)
        assertEquals(0, phoneOnlineDemPoint(PhoneMapCoordinate(0.0, 180.0), 14)!!.tile.x)
        assertEquals(16383, phoneOnlineDemPoint(PhoneMapCoordinate(0.0, 179.99999), 14)!!.tile.x)
        assertNull(phoneOnlineDemPoint(PhoneMapCoordinate(86.0, 0.0)))
        assertNull(phoneOnlineDemPoint(PhoneMapCoordinate(Double.NaN, 0.0)))
        assertNull(phoneOnlineDemPoint(PhoneMapCoordinate(0.0, Double.POSITIVE_INFINITY)))
    }

    @Test
    fun concurrentReadsReuseTileAndMemoryCacheEvictsLeastRecentlyUsed() =
        runBlocking {
            var loads = 0
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val repository =
                PhoneOnlineElevationRepository(fetchTile = {
                    loads += 1
                    if (loads == 1) {
                        started.complete(Unit)
                        release.await()
                    }
                    constantTile(10)
                })
            val first = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.0)) }
            started.await()
            val second = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.001)) }
            release.complete(Unit)
            assertEquals(10.0, first.await()!!, 0.0)
            assertEquals(10.0, second.await()!!, 0.0)
            assertEquals(1, loads)
            (1..16).forEach { longitude -> repository.elevationAt(PhoneMapCoordinate(0.0, longitude.toDouble())) }
            assertEquals(17, loads)
            repository.elevationAt(PhoneMapCoordinate(0.0, 16.0))
            assertEquals(17, loads)
            repository.elevationAt(PhoneMapCoordinate(0.0, 0.0))
            assertEquals(18, loads)
        }

    @Test
    fun differentTilesLoadTogetherUpToFourAtOnce() =
        runBlocking(Dispatchers.Default) {
            val running = AtomicInteger()
            val peak = AtomicInteger()
            val fourRunning = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val repository =
                PhoneOnlineElevationRepository(fetchTile = {
                    val now = running.incrementAndGet()
                    peak.accumulateAndGet(now, ::maxOf)
                    if (now == 4) fourRunning.complete(Unit)
                    release.await()
                    running.decrementAndGet()
                    constantTile(5)
                })
            val tiles = (0 until 6).map { PhoneOnlineDemTileId(14, 8192 + it, 8192) }
            val preload = async { repository.preload(tiles + tiles.first()) }
            withTimeout(5_000) { fourRunning.await() }
            release.complete(Unit)
            preload.await()
            assertEquals(4, peak.get())
            tiles.forEach { tile ->
                val center = PhoneMapCoordinate(0.0, (tile.x - 8192 + 0.5) * 360.0 / (1 shl 14))
                assertEquals(5.0, repository.elevationAt(center, 14)!!, 0.0)
            }
            assertEquals(0, running.get())
        }

    @Test
    fun waitersForOneTileShareItsLoadWhileAnotherTileLoads() =
        runBlocking(Dispatchers.Default) {
            val calls = mutableMapOf<PhoneOnlineDemTileId, Int>()
            val slowStarted = CompletableDeferred<Unit>()
            val releaseSlow = CompletableDeferred<Unit>()
            val slow = PhoneOnlineDemTileId(17, 65536, 65536)
            val repository =
                PhoneOnlineElevationRepository(fetchTile = { tile ->
                    synchronized(calls) { calls[tile] = (calls[tile] ?: 0) + 1 }
                    if (tile == slow) {
                        slowStarted.complete(Unit)
                        releaseSlow.await()
                    }
                    constantTile(7)
                })
            val first = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.0)) }
            withTimeout(5_000) { slowStarted.await() }
            val second = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.001)) }
            // A different tile is not held up by the pending one.
            assertEquals(7.0, withTimeout(5_000) { repository.elevationAt(PhoneMapCoordinate(0.0, 10.0)) }!!, 0.0)
            releaseSlow.complete(Unit)
            assertEquals(7.0, first.await()!!, 0.0)
            assertEquals(7.0, second.await()!!, 0.0)
            assertEquals(1, calls[slow])
        }

    @Test
    fun earlyFailuresRetryWithinWorldWindsAttemptsThenSlowDown() =
        runBlocking {
            var now = 0L
            var loads = 0
            val repository =
                PhoneOnlineElevationRepository(
                    fetchTile = {
                        loads += 1
                        if (loads <= 4) null else constantTile(20)
                    },
                    clockMillis = { now },
                )
            val point = PhoneMapCoordinate(0.0, 0.0)
            assertNull(repository.elevationAt(point))
            now = 3_999L
            assertNull(repository.elevationAt(point))
            assertEquals(1, loads)
            // WorldWind makes its attempts at least five seconds apart; each reaches the network.
            for (attempt in 1..3) {
                now = attempt * 5_000L
                assertNull(repository.elevationAt(point))
                assertEquals(attempt + 1, loads)
            }
            now = 15_000L + 29_999L
            assertNull(repository.elevationAt(point))
            assertEquals(4, loads)
            now = 15_000L + 30_000L
            assertEquals(20.0, repository.elevationAt(point)!!, 0.0)
            assertEquals(5, loads)
        }

    @Test
    fun waitersForAFailingTileShareItsFailure() =
        runBlocking {
            var loads = 0
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val repository =
                PhoneOnlineElevationRepository(
                    fetchTile = {
                        loads += 1
                        started.complete(Unit)
                        release.await()
                        null
                    },
                    clockMillis = { 0L },
                )
            val first = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.0)) }
            started.await()
            val second = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.001)) }
            yield()
            release.complete(Unit)
            assertNull(first.await())
            assertNull(second.await())
            assertEquals(1, loads)
        }

    @Test
    fun samplingAfterAPreloadReusesItsFailureHoweverOld() =
        runBlocking {
            var now = 0L
            var loads = 0
            val repository =
                PhoneOnlineElevationRepository(
                    fetchTile = {
                        loads += 1
                        null
                    },
                    clockMillis = { now },
                )
            val point = PhoneMapCoordinate(0.0, 0.0)
            repository.preload(listOf(phoneOnlineDemPoint(point)!!.tile))
            now = 600_000L
            assertNull(repository.elevationAt(point, retryFailed = false))
            assertEquals(1, loads)
            assertNull(repository.elevationAt(point))
            assertEquals(2, loads)
        }

    @Test
    fun cancellationReleasesPendingTileAndDoesNotCacheFailure() =
        runBlocking {
            var loads = 0
            val started = CompletableDeferred<Unit>()
            val repository =
                PhoneOnlineElevationRepository(fetchTile = {
                    loads += 1
                    if (loads == 1) {
                        started.complete(Unit)
                        CompletableDeferred<Unit>().await()
                    }
                    constantTile(30)
                })
            val pending = async { repository.elevationAt(PhoneMapCoordinate(0.0, 0.0)) }
            started.await()
            pending.cancelAndJoin()
            assertEquals(30.0, repository.elevationAt(PhoneMapCoordinate(0.0, 0.0))!!, 0.0)
            assertEquals(2, loads)
        }

    @Test
    fun missingTileFallsBackToItsParentAndReadingsUnderItStartCoarser() =
        runBlocking {
            val requested = mutableListOf<PhoneOnlineDemTileId>()
            val repository =
                PhoneOnlineElevationRepository(fetchTile = { id ->
                    requested += id
                    if (id.zoom > 12) throw PhoneOnlineDemTileNotFoundException()
                    constantTile(40)
                })
            val point = PhoneMapCoordinate(45.0, 6.0)
            assertEquals(40.0, repository.elevationAt(point)!!, 0.0)
            assertEquals(listOf(17, 16, 15, 14, 13, 12), requested.map { it.zoom })
            assertFalse(repository.isTileUnavailable(point))

            // Another zoom-17 tile under the same missing zoom-13 tile goes straight to the cached zoom-12 tile.
            val neighbour = PhoneMapCoordinate(45.0, 6.01)
            assertNotEquals(phoneOnlineDemPoint(point)!!.tile, phoneOnlineDemPoint(neighbour)!!.tile)
            assertEquals(phoneOnlineDemPoint(point, 13)!!.tile, phoneOnlineDemPoint(neighbour, 13)!!.tile)
            requested.clear()
            assertEquals(40.0, repository.elevationAt(neighbour)!!, 0.0)
            assertTrue(requested.isEmpty())
            // The 404s are remembered: reading again asks nothing.
            assertEquals(40.0, repository.elevationAt(point)!!, 0.0)
            assertTrue(requested.isEmpty())
        }

    @Test
    fun missingTilesDoNotPushLoadedTilesOutOfTheCache() =
        runBlocking {
            var loads = 0
            val repository =
                PhoneOnlineElevationRepository(fetchTile = { id ->
                    if (id.zoom > 12) throw PhoneOnlineDemTileNotFoundException()
                    loads += 1
                    constantTile(40)
                })
            // Sixteen zoom-12 tiles, each found after five 404s, all stay cached.
            val points = (0 until 16).map { PhoneMapCoordinate(45.0, 6.0 + it * 0.1) }
            points.forEach { repository.elevationAt(it) }
            assertEquals(16, loads)
            points.forEach { repository.elevationAt(it) }
            assertEquals(16, loads)
        }

    @Test
    fun finerDataBesideACoarseAreaIsStillRead() =
        runBlocking {
            val coarse = PhoneMapCoordinate(45.0, 6.0)
            val coarseBranch = phoneOnlineDemPoint(coarse, 13)!!.tile
            val repository =
                PhoneOnlineElevationRepository(fetchTile = { id ->
                    val underCoarse = id.zoom >= 13 && (id.x shr (id.zoom - 13)) == coarseBranch.x
                    if (underCoarse) throw PhoneOnlineDemTileNotFoundException()
                    constantTile(if (id.zoom == 17) 70 else 40)
                })
            assertEquals(40.0, repository.elevationAt(coarse)!!, 0.0)
            // The neighbouring zoom-13 tile of the same zoom-12 area has zoom-17 data, and it is used.
            val fine = PhoneMapCoordinate(45.0, 6.0 + 360.0 / (1 shl 13))
            assertEquals(70.0, repository.elevationAt(fine)!!, 0.0)
        }

    @Test
    fun preloadFollowsTheFallbackAndAFailedParentStillCountsAsUnavailable() =
        runBlocking {
            val requested = mutableListOf<PhoneOnlineDemTileId>()
            val repository =
                PhoneOnlineElevationRepository(fetchTile = { id ->
                    requested += id
                    if (id.zoom == 14) throw PhoneOnlineDemTileNotFoundException()
                    null
                })
            val point = PhoneMapCoordinate(45.0, 6.0)
            repository.preload(listOf(phoneOnlineDemPoint(point, 14)!!.tile))
            assertEquals(listOf(14, 13), requested.map { it.zoom })
            assertNull(repository.elevationAt(point, 14, retryFailed = false))
            assertEquals(2, requested.size)
            assertTrue(repository.isTileUnavailable(point, 14))
        }

    @Test
    fun localDemWinsIncludingSeaLevelAndDisabledFallbackDoesNotFetch() =
        runBlocking {
            val folder = temporaryFolder.newFolder()
            DataOutputStream(folder.resolve("N00E000.hgt").outputStream()).use { output ->
                repeat(4) { output.writeShort(0) }
            }
            var loads = 0
            val online =
                PhoneOnlineElevationRepository(fetchTile = {
                    loads += 1
                    constantTile(99)
                })
            val local = PhoneElevationRepository(listOf(folder))
            assertEquals(0.0, phoneMapElevationAt(PhoneMapCoordinate(0.25, 0.25), local, online)!!, 0.0)
            assertEquals(0, loads)
            assertNull(phoneMapElevationAt(PhoneMapCoordinate(1.25, 0.25), local, null))
            assertEquals(0, loads)
            assertEquals(99.0, phoneMapElevationAt(PhoneMapCoordinate(1.25, 0.25), local, online)!!, 0.0)
            assertEquals(1, loads)
        }

    @Test
    fun liveSampleCannotPublishAfterTargetMovesOrDisappears() {
        val sampled = PhoneMapCoordinate(45.0, 6.0)
        assertTrue(phoneMapElevationTargetIsCurrent(sampled, sampled))
        assertTrue(phoneMapElevationTargetIsCurrent(sampled, PhoneMapCoordinate(45.00001, 6.0)))
        assertFalse(phoneMapElevationTargetIsCurrent(sampled, PhoneMapCoordinate(45.001, 6.0)))
        assertFalse(phoneMapElevationTargetIsCurrent(sampled, null))
    }

    @Test
    fun liveReadingUsesDemFirstAndOnlyNearbyGpsFallback() {
        val target = PhoneMapCoordinate(45.0, 6.0)
        val location = PhoneMapLocation(45.0, 6.0, 5f, 1L, altitudeMeters = 100.0)
        assertEquals(0.0, phoneMapLiveElevation(0.0, target, location)!!, 0.0)
        assertEquals(100.0, phoneMapLiveElevation(null, target, location)!!, 0.0)
        assertEquals(120.0, phoneMapLiveElevation(null, target, location.copy(altitudeMeters = 120.0))!!, 0.0)
        assertNull(phoneMapLiveElevation(null, PhoneMapCoordinate(45.01, 6.0), location))
        assertNull(phoneMapLiveElevation(null, target, null))
    }

    private fun constantTile(height: Int): PhoneTerrariumTile =
        PhoneTerrariumTile(
            pixels = IntArray(4) { 0xff000000.toInt() or ((height + 32768) shl 8) },
            size = 2,
        )
}
