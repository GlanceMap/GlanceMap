package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_TILE_SIZE
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneTerrariumTile
import com.glancemap.glancemapcompanionapp.map.terrain.phoneOnlineDemPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PhoneMapLiveOnlineElevationReadsTest {
    // Terrarium 0x801400 is 20 m.
    private val tile =
        PhoneTerrariumTile(IntArray(PHONE_ONLINE_DEM_TILE_SIZE * PHONE_ONLINE_DEM_TILE_SIZE) { 0xff801400.toInt() })
    private val gate = CompletableDeferred<Unit>()
    private val fetched = mutableListOf<PhoneOnlineDemTileId>()
    private val repository =
        PhoneOnlineElevationRepository(fetchTile = { id ->
            fetched += id
            gate.await()
            tile
        })
    private val results = mutableListOf<Double?>()

    @Test
    fun `a zoomed-out map moving within one coarse tile finishes one download for both readings`() =
        runBlocking {
            val first = PhoneMapCoordinate(45.0, 6.0)
            val second = PhoneMapCoordinate(45.03, 6.03)
            // About 4 km apart: two different detailed tiles, one tile at a zoomed-out scale.
            assertNotEquals(phoneOnlineDemPoint(first)!!.tile, phoneOnlineDemPoint(second)!!.tile)
            val reads = PhoneMapLiveOnlineElevationReads(this, repository)

            reads.read(first, ZOOMED_OUT_METERS_PER_PIXEL) { results += it }
            yield()
            reads.moveTo(second, ZOOMED_OUT_METERS_PER_PIXEL)
            reads.read(second, ZOOMED_OUT_METERS_PER_PIXEL) { results += it }
            yield()
            gate.complete(Unit)
            withTimeout(5_000L) { while (results.size < 2) yield() }

            assertEquals(1, fetched.size)
            // A 512 px tile pixel is half the size, so the same scale reads one zoom coarser than 256 px tiles did.
            assertEquals(4, fetched.single().zoom)
            assertEquals(2, results.size)
            results.forEach { assertEquals(20.0, it!!, 0.000001) }
        }

    @Test
    fun `moving to another tile cancels the reading in flight`() =
        runBlocking {
            val reads = PhoneMapLiveOnlineElevationReads(this, repository)
            val first = PhoneMapCoordinate(45.0, 6.0)
            val far = PhoneMapCoordinate(46.0, 7.0)

            reads.read(first, HIKING_METERS_PER_PIXEL) { results += it }
            yield()
            reads.moveTo(far, HIKING_METERS_PER_PIXEL)
            reads.read(far, HIKING_METERS_PER_PIXEL) { results += it }
            yield()
            gate.complete(Unit)
            withTimeout(5_000L) { while (results.isEmpty()) yield() }
            repeat(10) { yield() }

            assertEquals(listOf(15, 15), fetched.map { it.zoom })
            assertEquals(20.0, results.single()!!, 0.000001)
        }

    @Test
    fun `hiking scales still read the detailed tiles`() =
        runBlocking {
            gate.complete(Unit)
            val reads = PhoneMapLiveOnlineElevationReads(this, repository)

            reads.read(PhoneMapCoordinate(45.0, 6.0), HIKING_METERS_PER_PIXEL) { results += it }
            withTimeout(5_000L) { while (results.isEmpty()) yield() }

            // 2 m screen pixels read zoom 15 (1.7 m DEM pixels at 45°), no longer capped at zoom 14.
            assertEquals(15, fetched.single().zoom)
        }

    private companion object {
        const val HIKING_METERS_PER_PIXEL = 2.0
        const val ZOOMED_OUT_METERS_PER_PIXEL = 5_000.0
    }
}
