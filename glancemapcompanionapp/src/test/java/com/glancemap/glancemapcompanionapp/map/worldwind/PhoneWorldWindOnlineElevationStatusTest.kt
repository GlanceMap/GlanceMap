package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneTerrariumTile
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindOnlineElevationNotice.NONE
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindOnlineElevationNotice.NO_DATA
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindOnlineElevationNotice.RETRYING
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWorldWindOnlineElevationStatusTest {
    private var now = 0L
    private val status = PhoneWorldWindOnlineElevationStatus { now }
    private val bounds = PhoneWorldWindBounds(0.1, 0.1, 0.9, 0.9)
    private val dataTile = PhoneTerrariumTile(IntArray(4) { 0xff801400.toInt() }, 2)
    private val emptyTile = PhoneTerrariumTile(IntArray(4), 2)

    private fun grid(
        atMillis: Long,
        tile: PhoneTerrariumTile?,
    ) = runBlocking {
        now = atMillis
        val read = PhoneWorldWindOnlineRead(PhoneOnlineElevationRepository(fetchTile = { tile }), 5)
        phoneWorldWindElevationGrid(bounds, 4 to 4, null, read)
        status.record(read)
        status.notice.value
    }

    @Test
    fun oneRoundOfFailedGridsStaysSilent() {
        repeat(4) { assertEquals(NONE, grid(0L, null)) }
        assertEquals(NONE, grid(PHONE_WORLDWIND_ONLINE_DEM_NOTICE_MS - 1, null))
    }

    @Test
    fun continuedFailuresShowTheNoticeAndOneLoadedGridClearsIt() {
        grid(0L, null)
        assertEquals(RETRYING, grid(PHONE_WORLDWIND_ONLINE_DEM_NOTICE_MS, null))
        assertEquals(NONE, grid(10_001L, dataTile))
        // Clearing also restarts the wait.
        assertEquals(NONE, grid(20_000L, null))
        assertEquals(NONE, grid(29_999L, null))
        assertEquals(RETRYING, grid(30_000L, null))
    }

    @Test
    fun loadingGridsBetweenFailuresKeepTheNoticeHidden() {
        for (second in 0L..60L step 5) {
            assertEquals(NONE, grid(second * 1_000L, null))
            assertEquals(NONE, grid(second * 1_000L + 100L, dataTile))
        }
    }

    @Test
    fun unrelatedFailuresDoNotAddUpAndAShownNoticeExpires() {
        assertEquals(NONE, grid(0L, null))
        assertEquals(NONE, grid(PHONE_WORLDWIND_ONLINE_DEM_STALE_MS, null))
        assertEquals(RETRYING, grid(PHONE_WORLDWIND_ONLINE_DEM_STALE_MS + 10_000L, null))
        now = PHONE_WORLDWIND_ONLINE_DEM_STALE_MS * 2 + 9_999L
        status.expireStale()
        assertEquals(RETRYING, status.notice.value)
        now += 1
        status.expireStale()
        assertEquals(NONE, status.notice.value)
    }

    @Test
    fun emptyTilesReportNoDataOnlyBeforeAnyTerrainLoads() {
        assertEquals(NO_DATA, grid(0L, emptyTile))
        assertEquals(NONE, grid(1L, dataTile))
        assertEquals(NONE, grid(2L, emptyTile))
    }

    @Test
    fun localElevationLeavesOnlineStatusUntouched() {
        val read = PhoneWorldWindOnlineRead(PhoneOnlineElevationRepository(fetchTile = { null }), 5)
        status.record(read)
        assertEquals(NONE, status.notice.value)
        assertFalse(read.failed || read.answered || read.hasData)
    }

    @Test
    fun failedGridKeepsRedrawingPastWorldWindsMinuteThenStops() {
        var redraws = 0
        runBlocking {
            lateinit var redraw: PhoneWorldWindElevationRedraw
            redraw =
                PhoneWorldWindElevationRedraw(this, delayMillis = 1L) {
                    redraws++
                    // A second failure extends the run instead of starting another one.
                    if (redraws == 5) redraw.schedule()
                }
            repeat(3) { redraw.schedule() }
        }
        assertEquals(4 + PHONE_WORLDWIND_DEM_REDRAWS, redraws)
        assertTrue(PHONE_WORLDWIND_DEM_REDRAWS * PHONE_WORLDWIND_DEM_REDRAW_MS > 65_000L)
    }

    @Test
    fun redrawsStartAgainAfterARunHasEnded() {
        var redraws = 0
        runBlocking {
            val redraw = PhoneWorldWindElevationRedraw(this, delayMillis = 1L) { redraws++ }
            redraw.schedule()
            while (redraws < PHONE_WORLDWIND_DEM_REDRAWS) delay(1L)
            redraw.schedule()
        }
        assertEquals(2 * PHONE_WORLDWIND_DEM_REDRAWS, redraws)
    }
}
