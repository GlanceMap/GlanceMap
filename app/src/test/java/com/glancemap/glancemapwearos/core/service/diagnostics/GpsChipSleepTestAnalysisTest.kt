package com.glancemap.glancemapwearos.core.service.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsChipSleepTestAnalysisTest {
    @Test
    fun continuousStatusWithOnTimeFixesIsAwake() {
        // OnePlus OPWWE251 at 10 s: status about every second, fixes on time.
        val result =
            classifyGpsChipProbe(
                observation(
                    intervalMs = 10_000L,
                    statusAtMs = (1_000L..30_000L step 1_000L).toList(),
                    fixAtMs = listOf(5_000L, 15_000L, 25_000L),
                ),
            )

        assertEquals(GpsChipProbeVerdict.AWAKE, result.verdict)
        assertEquals(1_000L, result.maxStatusSilenceMs)
        assertEquals(10_000L, result.medianFixSpacingMs)
    }

    @Test
    fun longStatusSilenceIsAsleep() {
        // OnePlus OPWWE251 at 20 s: about 37 s quiet between short bursts.
        val burst1 = (2_000L..6_000L step 1_000L).toList()
        val burst2 = (43_000L..47_000L step 1_000L).toList()
        val result =
            classifyGpsChipProbe(
                observation(
                    intervalMs = 20_000L,
                    windowEndMs = 60_000L,
                    statusAtMs = burst1 + burst2,
                    fixAtMs = listOf(6_000L, 47_000L),
                ),
            )

        assertEquals(GpsChipProbeVerdict.ASLEEP, result.verdict)
        assertEquals(37_000L, result.maxStatusSilenceMs)
    }

    @Test
    fun lateFixesAreAsleepEvenWhenStatusKeepsComing() {
        val result =
            classifyGpsChipProbe(
                observation(
                    intervalMs = 20_000L,
                    windowEndMs = 60_000L,
                    statusAtMs = (1_000L..60_000L step 1_000L).toList(),
                    fixAtMs = listOf(0L, 30_000L, 60_000L),
                ),
            )

        assertEquals(GpsChipProbeVerdict.ASLEEP, result.verdict)
    }

    @Test
    fun silenceAtTheEndOfTheWindowCounts() {
        val result =
            classifyGpsChipProbe(
                observation(
                    intervalMs = 10_000L,
                    statusAtMs = listOf(1_000L, 2_000L, 3_000L),
                    fixAtMs = listOf(3_000L),
                ),
            )

        assertEquals(GpsChipProbeVerdict.ASLEEP, result.verdict)
        assertEquals(27_000L, result.maxStatusSilenceMs)
    }

    @Test
    fun noStatusAndFewFixesIsUnknown() {
        val result =
            classifyGpsChipProbe(
                observation(intervalMs = 10_000L, statusAtMs = emptyList(), fixAtMs = listOf(5_000L)),
            )

        assertEquals(GpsChipProbeVerdict.UNKNOWN, result.verdict)
        assertNull(result.maxStatusSilenceMs)
    }

    @Test
    fun ladderBisectsTowardsTheSleepPoint() {
        // OnePlus OPWWE251 on 2026-11-21: awake at 10 s, asleep at 15 s; 12 s decides the point.
        assertEquals(10_000L, nextGpsChipProbeIntervalMs(emptyList()))
        val awake10 = listOf(result(10_000L, GpsChipProbeVerdict.AWAKE))
        assertEquals(15_000L, nextGpsChipProbeIntervalMs(awake10))
        val asleep15 = awake10 + result(15_000L, GpsChipProbeVerdict.ASLEEP, medianFixSpacingMs = 30_700L)
        assertEquals(12_000L, nextGpsChipProbeIntervalMs(asleep15))
        val awake12 = asleep15 + result(12_000L, GpsChipProbeVerdict.AWAKE)
        assertNull(nextGpsChipProbeIntervalMs(awake12))

        assertEquals(
            GpsChipSleepRange(awakeUpToMs = 12_000L, sleepsFromMs = 15_000L, sleepFixSpacingMs = 30_700L),
            gpsChipSleepRange(awake12),
        )
    }

    @Test
    fun sleepRangeReportsTheSpacingAtTheFirstSleepingInterval() {
        val results =
            listOf(
                result(10_000L, GpsChipProbeVerdict.AWAKE),
                result(20_000L, GpsChipProbeVerdict.ASLEEP, medianFixSpacingMs = 39_000L),
                result(12_000L, GpsChipProbeVerdict.ASLEEP, medianFixSpacingMs = 24_500L),
            )

        assertEquals(
            GpsChipSleepRange(awakeUpToMs = 10_000L, sleepsFromMs = 12_000L, sleepFixSpacingMs = 24_500L),
            gpsChipSleepRange(results),
        )
    }

    @Test
    fun satellitesAtFixIgnoreReacquisitionReportsBeforeIt() {
        // A waking chip reports 0 used while reacquiring, then 14-15 at the fix.
        val result =
            classifyGpsChipProbe(
                GpsChipProbeObservation(
                    intervalMs = 15_000L,
                    windowStartMs = 0L,
                    windowEndMs = 60_000L,
                    statusAtMs = listOf(1_500L, 3_000L, 4_400L, 31_000L, 32_500L, 35_100L),
                    statusUsed = listOf(14, 0, 0, 0, 15, 0),
                    fixAtMs = listOf(4_500L, 35_200L),
                ),
            )

        assertEquals(GpsChipProbeVerdict.ASLEEP, result.verdict)
        assertEquals(30_700L, result.medianFixSpacingMs)
        assertEquals(15, result.medianUsedAtFix)
    }

    @Test
    fun sleepingProbeWantsMoreFixesUntilThree() {
        // OnePlus OPWWE251 indoors at 15 s: one fix in the 60 s window, the next ~30 s later.
        assertTrue(result(15_000L, GpsChipProbeVerdict.ASLEEP, fixCount = 1).wantsMoreFixes)
        assertTrue(result(15_000L, GpsChipProbeVerdict.ASLEEP, fixCount = 2).wantsMoreFixes)
        assertFalse(result(15_000L, GpsChipProbeVerdict.ASLEEP, fixCount = 3).wantsMoreFixes)
        assertFalse(result(10_000L, GpsChipProbeVerdict.AWAKE, fixCount = 1).wantsMoreFixes)
    }

    @Test
    fun slowWakeFixesMarkWeakSignalAndDropTheSpacing() {
        // OnePlus OPWWE251 indoors on 2026-11-21: 8-11 s to fix after waking, 8 satellites.
        val indoor =
            classifyGpsChipProbe(
                GpsChipProbeObservation(
                    intervalMs = 12_000L,
                    windowStartMs = 0L,
                    windowEndMs = 70_000L,
                    statusAtMs = listOf(6_000L, 8_000L, 36_000L, 38_000L),
                    statusUsed = listOf(0, 8, 0, 8),
                    fixAtMs = listOf(8_100L, 38_200L),
                    firstFixTtffMs = listOf(8_114L, 9_100L),
                ),
            )
        assertEquals(9_100L, indoor.medianTtffMs)
        assertEquals(8, indoor.medianUsedAtFix)
        assertTrue(indoor.weakSignal)
        assertEquals(
            GpsChipSleepRange(awakeUpToMs = 10_000L, sleepsFromMs = 12_000L, weakSignal = true),
            gpsChipSleepRange(listOf(result(10_000L, GpsChipProbeVerdict.AWAKE), indoor)),
        )

        // By an open window: 3-5 s to fix with 14-15 satellites.
        val window = result(15_000L, GpsChipProbeVerdict.ASLEEP).copy(medianUsedAtFix = 15, medianTtffMs = 4_459L)
        assertFalse(window.weakSignal)
        assertTrue(window.copy(medianUsedAtFix = 8).weakSignal)
    }

    @Test
    fun ladderEndsAtEitherExtreme() {
        val asleep10 = listOf(result(10_000L, GpsChipProbeVerdict.ASLEEP))
        assertEquals(5_000L, nextGpsChipProbeIntervalMs(asleep10))
        val asleep5 = asleep10 + result(5_000L, GpsChipProbeVerdict.ASLEEP)
        assertNull(nextGpsChipProbeIntervalMs(asleep5))
        assertEquals(GpsChipSleepRange(awakeUpToMs = null, sleepsFromMs = 5_000L), gpsChipSleepRange(asleep5))

        val awakeAll =
            listOf(
                result(10_000L, GpsChipProbeVerdict.AWAKE),
                result(15_000L, GpsChipProbeVerdict.AWAKE),
            )
        assertEquals(20_000L, nextGpsChipProbeIntervalMs(awakeAll))
        val awake20 = awakeAll + result(20_000L, GpsChipProbeVerdict.AWAKE)
        assertEquals(30_000L, nextGpsChipProbeIntervalMs(awake20))
        val awake30 = awake20 + result(30_000L, GpsChipProbeVerdict.AWAKE)
        assertNull(nextGpsChipProbeIntervalMs(awake30))
        assertEquals(GpsChipSleepRange(awakeUpToMs = 30_000L, sleepsFromMs = null), gpsChipSleepRange(awake30))
    }

    @Test
    fun unknownProbeStopsTheTestWithoutARange() {
        val results = listOf(result(10_000L, GpsChipProbeVerdict.UNKNOWN))

        assertNull(nextGpsChipProbeIntervalMs(results))
        assertNull(gpsChipSleepRange(results))
    }

    @Test
    fun warmupNeedsFixesAndSatellites() {
        assertTrue(gpsChipWarmupGood(fixCount = 5, statusUsed = listOf(3, 20, 22, 24, 25, 26)))
        assertFalse(gpsChipWarmupGood(fixCount = 4, statusUsed = listOf(20, 22, 24, 25, 26)))
        assertFalse(gpsChipWarmupGood(fixCount = 8, statusUsed = listOf(2, 3, 4, 5, 5)))
    }

    @Test
    fun batchingNeedsSeveralFixesPerCallback() {
        assertEquals(GpsChipBatchingVerdict.BATCHED, classifyGpsChipBatching(listOf(30, 10)).verdict)
        assertEquals(GpsChipBatchingVerdict.NOT_BATCHED, classifyGpsChipBatching(List(40) { 1 }).verdict)
        assertEquals(GpsChipBatchingVerdict.UNKNOWN, classifyGpsChipBatching(listOf(1, 1, 1)).verdict)
    }

    @Test
    fun probeLineReportsUnknownValuesAsNa() {
        val line =
            gpsChipProbeLine(
                GpsChipProbeResult(
                    intervalMs = 10_000L,
                    verdict = GpsChipProbeVerdict.UNKNOWN,
                    maxStatusSilenceMs = null,
                    medianFixSpacingMs = null,
                    medianUsedAtFix = null,
                    statusCount = 0,
                    fixCount = 1,
                ),
            )

        assertEquals(
            "event=probe_result intervalMs=10000 verdict=unknown maxStatusSilenceMs=na " +
                "silenceThresholdMs=5000 medianFixSpacingMs=na medianUsedAtFix=na medianTtffMs=na weakSignal=false " +
                "statusCount=0 fixCount=1",
            line,
        )
    }

    private fun observation(
        intervalMs: Long,
        statusAtMs: List<Long>,
        fixAtMs: List<Long>,
        windowEndMs: Long = 30_000L,
    ) = GpsChipProbeObservation(
        intervalMs = intervalMs,
        windowStartMs = 0L,
        windowEndMs = windowEndMs,
        statusAtMs = statusAtMs,
        statusUsed = statusAtMs.map { 30 },
        fixAtMs = fixAtMs,
    )

    private fun result(
        intervalMs: Long,
        verdict: GpsChipProbeVerdict,
        medianFixSpacingMs: Long? = null,
        fixCount: Int = 0,
    ) = GpsChipProbeResult(
        intervalMs = intervalMs,
        verdict = verdict,
        maxStatusSilenceMs = null,
        medianFixSpacingMs = medianFixSpacingMs,
        medianUsedAtFix = null,
        statusCount = 0,
        fixCount = fixCount,
    )
}
