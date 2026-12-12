package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.layer.queue.JobQueue
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.model.MapViewPosition

class PhoneMapsforgeTileWorkloadTest {
    private val displayModel = DisplayModel()
    private val position = MapViewPosition(displayModel)
    private val queue = JobQueue<Job>(position, displayModel)

    @Test
    fun anEmptyQueueIsLeftAlone() {
        assertNull(dropPhoneMapTileJobsOutsideZoom(queue, 12.toByte()))
        assertEquals(0, queue.size())
    }

    @Test
    fun withoutATrimAZoomBackKeepsServingTilesOfThePreviousLevel() {
        val (staleZoomJob, _) = queueTilesAtZoom14ThenReturnToZoom12()

        assertSame(staleZoomJob, queue.get())
    }

    @Test
    fun aTrimAfterTheZoomChangeDropsTilesOfTheLevelLeftBehind() {
        val (_, onScreenJob) = queueTilesAtZoom14ThenReturnToZoom12()

        val trim = dropPhoneMapTileJobsOutsideZoom(queue, 12.toByte())

        assertEquals(PhoneMapTileQueueTrim(droppedJobs = 1, keptJobs = 1), trim)
        assertEquals(1, queue.size())
        assertSame(onScreenJob, queue.get())
    }

    @Test
    fun tilesOfTheCurrentLevelOffScreenStayQueuedAndEveryOtherLevelGoes() {
        position.setMapPosition(MapPosition(CENTER, 8.toByte()), false)
        val farOut = (5..7).map { zoom -> job(zoom) }
        val current = listOf(job(8), job(8, offset = 3))
        (farOut + current).forEach(queue::add)

        val trim = dropPhoneMapTileJobsOutsideZoom(queue, 8.toByte())

        assertEquals(PhoneMapTileQueueTrim(droppedJobs = 3, keptJobs = 2), trim)
        val served = listOf(queue.get(), queue.get())
        assertEquals(current.toSet(), served.toSet())
        assertEquals(0, queue.size())
    }

    @Test
    fun aTileBeingRenderedIsNotTouchedAndCanStillComplete() {
        position.setMapPosition(MapPosition(CENTER, 5.toByte()), false)
        val rendering = job(5)
        val waiting = job(5, offset = 1)
        listOf(rendering, waiting).forEach(queue::add)
        assertSame(rendering, queue.get())
        position.setMapPosition(MapPosition(CENTER, 12.toByte()), false)

        val trim = dropPhoneMapTileJobsOutsideZoom(queue, 12.toByte())

        assertEquals(PhoneMapTileQueueTrim(droppedJobs = 1, keptJobs = 0), trim)
        assertEquals(0, queue.size())
        // The worker still owns its job and releases it as usual.
        queue.remove(rendering)
        queue.add(job(12))
        assertEquals(1, queue.size())
    }

    @Test
    fun theOverdrawStillCoversTheViewDiagonalForRotation() {
        // The frame buffer is squared to hypot(width, height) x overdraw; it must not shrink below it.
        assertTrue(PHONE_MAPSFORGE_OVERDRAW_FACTOR >= 1.0)
    }

    /** Two zoom-14 tiles and one zoom-12 tile queued at zoom 14; one zoom-14 tile then completes. */
    private fun queueTilesAtZoom14ThenReturnToZoom12(): Pair<Job, Job> {
        position.setMapPosition(MapPosition(CENTER, 14.toByte()), false)
        val first = job(14)
        val staleZoom = job(14)
        val onScreen = job(12)
        listOf(first, staleZoom, onScreen).forEach(queue::add)
        assertSame(first, queue.get())
        queue.remove(first)
        position.setMapPosition(MapPosition(CENTER, 12.toByte()), false)
        return staleZoom to onScreen
    }

    private fun job(
        zoom: Int,
        offset: Int? = null,
    ): Job {
        val size = displayModel.tileSize
        val x = MercatorProjection.longitudeToTileX(CENTER.longitude, zoom.toByte())
        val y = MercatorProjection.latitudeToTileY(CENTER.latitude, zoom.toByte())
        // Distinct keys at zoom 14 so both zoom-14 jobs stay queued.
        val column = offset ?: if (zoom == 14) jobsAt14++ else 0
        return Job(Tile(x + column, y, zoom.toByte(), size), false)
    }

    private var jobsAt14 = 0

    private companion object {
        val CENTER = LatLong(47.3769, 8.5417)
    }
}
