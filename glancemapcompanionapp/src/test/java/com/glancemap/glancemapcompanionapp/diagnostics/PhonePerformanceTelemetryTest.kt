package com.glancemap.glancemapcompanionapp.diagnostics

import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState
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
    fun slowFramesAreCountedByTheirLongestStage() {
        val stats = PhoneFrameStats(budgetMs = 16.7)
        val mostlyUi = PhoneFrameStages(waitMs = 1.0, uiMs = 30.0, layoutMs = 5.0, renderMs = 4.0)
        stats.add(40.0, mostlyUi)
        stats.add(50.0, mostlyUi.copy(waitMs = 45.0))
        stats.add(60.0, mostlyUi)
        // On time, so its stages do not matter.
        stats.add(10.0, mostlyUi)

        assertEquals(
            "frames=4 slow=3 frozen=0 worst_ms=60 p90_ms=60 budget_ms=17 slow_by=ui:2,wait:1",
            stats.describe(),
        )
        assertEquals("wait_ms=1 ui_ms=30 layout_ms=5 render_ms=4", mostlyUi.describe())
    }

    @Test
    fun framesAreCountedByWhatWasComposedInThem() {
        val stats = PhoneFrameStats(budgetMs = 16.7)
        stats.add(40.0, build = "turn")
        stats.add(12.0, build = "turn")
        stats.add(10.0, build = "none")

        assertEquals(
            "frames=3 slow=1 frozen=0 worst_ms=40 p90_ms=40 budget_ms=17 built=turn:2/1,none:1/0",
            stats.describe(),
        )
    }

    @Test
    fun aWindowWithNothingComposedLeavesTheBuildsOut() {
        val stats = PhoneFrameStats(budgetMs = 16.7)
        stats.add(10.0, build = "none")

        assertEquals("frames=1 slow=0 frozen=0 worst_ms=10 p90_ms=10 budget_ms=17", stats.describe())
    }

    @Test
    fun aFrameTakesOnlyWhatWasComposedBeforeItsMainThreadWorkEnded() {
        val builds = PhoneFrameBuilds()
        builds.note(PhoneFrameBuild.TURN, atNanos = 10L)
        builds.note(PhoneFrameBuild.SCREEN, atNanos = 20L)
        builds.note(PhoneFrameBuild.MAP, atNanos = 21L)
        // The next frame composed before the first one was reported.
        builds.note(PhoneFrameBuild.SCREEN, atNanos = 40L)
        builds.note(PhoneFrameBuild.MAP, atNanos = 60L)

        assertEquals("turn", builds.take(untilNanos = 30L))
        assertEquals("turn", builds.take(untilNanos = 50L))
        assertEquals("map", builds.take(untilNanos = 70L))
        assertEquals("none", builds.take(untilNanos = 90L))
    }

    @Test
    fun aTurnCountsOnlyWithTheScreenComposedInItsFrameOrTheNext() {
        val builds = PhoneFrameBuilds()
        builds.note(PhoneFrameBuild.TURN, atNanos = 10L)

        assertEquals("none", builds.take(untilNanos = 30L))
        builds.note(PhoneFrameBuild.SCREEN, atNanos = 40L)
        assertEquals("turn", builds.take(untilNanos = 50L))
        builds.note(PhoneFrameBuild.SCREEN, atNanos = 60L)
        assertEquals("screen", builds.take(untilNanos = 70L))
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

    @Test
    fun everyCaptureRecordsWhatSlowsThePhone() {
        val reading =
            PhoneBatteryReading(0L, levelPct = 55.0, plugged = false, temperatureC = 41.5, powerSave = true)

        val normal = phoneBatteryLine(false, "periodic", reading, 1_200L, PhoneRecordingUiState())
        val batteryOnly = phoneBatteryLine(true, "start", reading, null, PhoneRecordingUiState())

        assertTrue(normal, normal.startsWith("event=phone_state reason=periodic level=55 plugged=false temp_c=41.5 "))
        assertTrue(normal, "saver=true thermal=na proc_cpu_delta_ms=1200 rec=off" in normal)
        assertTrue(batteryOnly, batteryOnly.startsWith("event=battery_sample reason=start level=55 "))
        assertTrue(batteryOnly, "proc_cpu_delta_ms=na" in batteryOnly)
    }
}
