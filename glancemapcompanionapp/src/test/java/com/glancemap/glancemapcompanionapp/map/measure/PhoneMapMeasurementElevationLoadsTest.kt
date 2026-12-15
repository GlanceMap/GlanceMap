package com.glancemap.glancemapcompanionapp.map.measure

import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_TILE_SIZE
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneTerrariumTile
import com.glancemap.glancemapcompanionapp.map.terrain.phoneOnlineDemPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapMeasurementElevationLoadsTest {
    // Terrarium 0x801400 is 20 m.
    private val tile =
        PhoneTerrariumTile(IntArray(PHONE_ONLINE_DEM_TILE_SIZE * PHONE_ONLINE_DEM_TILE_SIZE) { 0xff801400.toInt() })
    private val gate = CompletableDeferred<Unit>()
    private val fetched = mutableListOf<PhoneOnlineDemTileId>()
    private val cancelled = mutableListOf<PhoneOnlineDemTileId>()
    private val repository =
        PhoneOnlineElevationRepository(fetchTile = { id ->
            fetched += id
            try {
                gate.await()
                tile
            } catch (stopped: kotlinx.coroutines.CancellationException) {
                cancelled += id
                throw stopped
            }
        })

    @Test
    fun `both end points load together`() =
        runBlocking {
            val loads = PhoneMapMeasurementElevationLoads(this, repository)
            val a = PhoneMapCoordinate(45.0, 6.0)
            val b = PhoneMapCoordinate(46.0, 7.0)

            loads.keep(listOf(a, b))
            val heights = listOf(async { loads.elevationAt(a) }, async { loads.elevationAt(b) })
            withTimeout(5_000L) { while (fetched.size < 2) yield() }
            gate.complete(Unit)

            assertEquals(2, fetched.size)
            heights.awaitAll().forEach { assertEquals(20.0, it!!, 0.000001) }
        }

    @Test
    fun `dragging within a tile keeps its download and leaving it cancels`() =
        runBlocking {
            val loads = PhoneMapMeasurementElevationLoads(this, repository)
            val start = PhoneMapCoordinate(45.0, 6.0)
            val sameTile = PhoneMapCoordinate(45.0005, 6.0005)
            val far = PhoneMapCoordinate(46.0, 7.0)
            assertEquals(phoneOnlineDemPoint(start)!!.tile, phoneOnlineDemPoint(sameTile)!!.tile)

            loads.keep(listOf(start))
            withTimeout(5_000L) { while (fetched.isEmpty()) yield() }
            loads.keep(listOf(sameTile))
            yield()
            assertEquals(1, fetched.size)
            assertEquals(emptyList<PhoneOnlineDemTileId>(), cancelled)

            loads.keep(listOf(far))
            withTimeout(5_000L) { while (cancelled.isEmpty() || fetched.size < 2) yield() }
            assertEquals(listOf(phoneOnlineDemPoint(start)!!.tile), cancelled)
            coroutineContext.cancelChildren()
        }
}
