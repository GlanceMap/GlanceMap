package com.glancemap.glancemapcompanionapp.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGnssActivityCounterTest {
    @Test
    fun aSleepingChipHasNoWakes() {
        val line = PhoneGnssActivityCounter(START).takeWindowLine(START + 60_000L)

        assertTrue(line, " wakes=0 " in line)
        assertTrue(line, " active_pct=0 longest_sleep_s=60 " in line)
    }

    @Test
    fun aChipKeptAwakeWakesOnceAndIsActiveThroughout() {
        val counter = PhoneGnssActivityCounter(START)
        (0L..60L).forEach { counter.onStatus(START + it * 1_000L, satellitesUsed = 20) }

        val line = counter.takeWindowLine(START + 60_000L)

        assertTrue(line, " wakes=1 " in line)
        assertTrue(line, " active_s=60 active_pct=100 longest_sleep_s=0 " in line)
        assertTrue(line, line.endsWith("used_avg=20.0"))
    }

    @Test
    fun aDutyCycledChipCountsEachWakeWithoutEngineEvents() {
        val counter = PhoneGnssActivityCounter(START)
        // Awake for 5 s every 30 s, as a chip answering sparse requests.
        listOf(0L, 30L, 60L, 90L).forEach { wake ->
            (0L..5L).forEach { counter.onStatus(START + (wake + it) * 1_000L, satellitesUsed = 10) }
        }

        val line = counter.takeWindowLine(START + 120_000L)

        assertTrue(line, " wakes=4 engine_starts=0 " in line)
        assertTrue(line, " active_s=20 active_pct=17 longest_sleep_s=25 " in line)
    }

    @Test
    fun windowsSplitActiveTimeAndTheReportKeepsTheTotal() {
        val counter = PhoneGnssActivityCounter(START)
        counter.onEngineStarted()
        counter.onStatus(START + 58_000L, satellitesUsed = 8)
        val first = counter.takeWindowLine(START + 60_000L)
        counter.onStatus(START + 61_000L, satellitesUsed = 8)
        counter.onEngineStopped()
        val second = counter.takeWindowLine(START + 120_000L)

        assertTrue(first, " wakes=1 engine_starts=1 engine_stops=0 active_s=0 " in first)
        assertTrue(second, " wakes=0 engine_starts=0 engine_stops=1 active_s=1 " in second)
        assertEquals(
            listOf(
                "Phone GPS chip",
                "DurationMin: 2",
                "Wakes: 1 (30.0 per hour)",
                "EngineStarts: 1",
                "ActiveMin: 0.1",
                "ActivePct: 3",
                "LongestSleepSec: 59",
            ),
            counter.report(START + 120_000L).lines(),
        )
    }

    private companion object {
        const val START = 1_000_000L
    }
}
