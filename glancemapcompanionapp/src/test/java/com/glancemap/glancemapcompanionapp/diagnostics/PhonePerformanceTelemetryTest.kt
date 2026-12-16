package com.glancemap.glancemapcompanionapp.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePerformanceTelemetryTest {
    @Test
    fun frameStatsCountSlowAndFrozenFramesAgainstTheBudget() {
        val stats = PhoneFrameStats(budgetMs = 16.7)
        repeat(8) { stats.add(10.0) }
        stats.add(30.0)
        stats.add(800.0)

        assertEquals("frames=10 slow=2 frozen=1 worst_ms=800 p90_ms=30 budget_ms=17", stats.describe())
    }

    @Test
    fun frameStatsWithoutFramesDescribeNothing() {
        assertNull(PhoneFrameStats(budgetMs = 8.3).describe())
    }

    @Test
    fun screenNamesFollowThePanelAndSettingsPage() {
        assertEquals("map", phonePerformanceScreenName(tool = null, mode = "CLOSED", settingsPage = null))
        assertEquals("map", phonePerformanceScreenName(tool = "LIBRARY", mode = "CLOSED", settingsPage = null))
        assertEquals("library_split", phonePerformanceScreenName(tool = "LIBRARY", mode = "SPLIT", settingsPage = null))
        assertEquals(
            "maps_expanded:settings_map_online",
            phonePerformanceScreenName(tool = "MAPS", mode = "EXPANDED", settingsPage = "MAP_ONLINE"),
        )
    }

    @Test
    fun onlineRequestsSummariseCountFailuresTimeAndSize() {
        val stats = PhoneOnlineRequestStats()
        assertNull(stats.describe())
        stats.add(durationMs = 100L, failed = false, bytes = 2048L)
        stats.add(durationMs = 300L, failed = true, bytes = 0L)
        stats.add(durationMs = 5_000L, failed = false, bytes = 0L, cancelled = true)

        assertEquals("count=2 failed=1 cancelled=1 avg_ms=200 max_ms=300 kb=2", stats.describe())
    }

    @Test
    fun onlyCancelledRequestsStillShowInTheSummary() {
        val stats = PhoneOnlineRequestStats()
        stats.add(durationMs = 40L, failed = false, bytes = 0L, cancelled = true)

        assertEquals("count=0 failed=0 cancelled=1", stats.describe())
    }

    @Test
    fun batterySummaryReportsDrainPerHour() {
        val summary = PhoneBatterySummary()
        summary.add(
            PhoneBatteryReading(0L, levelPct = 80.0, plugged = false, chargeCounterUah = 3_000_000, screenOn = true),
        )
        summary.add(PhoneBatteryReading(7_200_000L, levelPct = 70.0, plugged = false, chargeCounterUah = 2_600_000))

        val report = summary.report()

        assertTrue(report, "Valid: true" in report)
        assertTrue(report, "Samples: 2 (screen on 1, charging 0)" in report)
        assertTrue(report, "DurationMin: 120" in report)
        assertTrue(report, "LevelPct: 80 -> 70" in report)
        assertTrue(report, "DropPctPerHour: 5.0" in report)
        assertTrue(report, "UsedMah: 400.0" in report)
        assertTrue(report, "AvgMa: 200.0" in report)
    }

    @Test
    fun chargingMakesTheBatterySummaryInvalid() {
        val summary = PhoneBatterySummary()
        summary.add(PhoneBatteryReading(elapsedMs = 0L, levelPct = 50.0, plugged = true))

        val report = summary.report()

        assertTrue(report, "Valid: false" in report)
        assertTrue(report, "UsedMah: na" in report)
        assertTrue(report, "DropPctPerHour: na" in report)
    }
}
