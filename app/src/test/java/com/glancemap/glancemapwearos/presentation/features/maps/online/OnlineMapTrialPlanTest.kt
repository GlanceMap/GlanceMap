package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.util.LatLongUtils

class OnlineMapTrialPlanTest {
    @Test
    fun loadingReportLeavesOutViewsThatNeverFinished() {
        val report =
            loadingReport(
                connection = "Bluetooth",
                views = listOf(ViewLoad(500, 2_000), ViewLoad(900, 4_000), ViewLoad(700, null)),
                storedViews = listOf(ViewLoad(100, 300)),
                tiles = listOf(tile(totalMs = 800, bytes = 30_000), tile(totalMs = 0, bytes = 0, error = "timeout")),
            )

        assertEquals("Bluetooth: 2 of 3 views complete", report[0])
        assertEquals("Full view: 4.0 s typical, 4.0 s slowest", report[1])
        assertEquals("First tile: 0.7 s typical", report[2])
        assertEquals("Full view from stored tiles: 0.3 s typical", report[3])
        assertEquals("1 tiles, 30 KB, 1 failed", report[5])
    }

    @Test
    fun reportWithoutAnyTileHasNoTimes() {
        val report = loadingReport("Wi-Fi", listOf(ViewLoad(null, null)), emptyList(), emptyList())

        assertEquals("Full view: – typical, – slowest", report[1])
    }

    @Test
    fun batteryUseComesFromTheCounterAndFromTheCurrent() {
        val hour = 3_600_000L
        val readings = listOf(BatteryReading(0, -60_000, 400_000), BatteryReading(hour, -80_000, 332_000))

        assertEquals(68.0, usedByCounter(readings)!!, 0.001)
        assertEquals(70.0, usedByCurrent(readings)!!, 0.001)
    }

    @Test
    fun watchesThatReportMilliampsAreUnderstood() {
        val readings = listOf(BatteryReading(0, 60, null), BatteryReading(3_600_000, 80, null))

        assertEquals(70.0, usedByCurrent(readings)!!, 0.001)
        assertNull(usedByCounter(readings))
    }

    @Test
    fun batteryPathIsAboutFifteenKilometresInSmallSteps() {
        val points = BATTERY_TEST_PATH.map { LatLong(it.latitude, it.longitude) }
        val steps = points.zipWithNext { a, b -> LatLongUtils.sphericalDistance(a, b) }

        assertTrue("${steps.sum()}", steps.sum() in 14_000.0..16_000.0)
        assertTrue("${steps.max()}", steps.max() < 140.0)
    }

    private fun tile(
        totalMs: Long,
        bytes: Int,
        error: String? = null,
    ) = OnlineTileLoad(15, false, totalMs / 2, totalMs, bytes, "HIT", error)
}
