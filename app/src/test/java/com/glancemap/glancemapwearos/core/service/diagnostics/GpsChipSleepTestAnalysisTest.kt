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
        assertEquals(10_000L, nextGpsChipProbeIntervalMs(emptyList()))
        val awake10 = listOf(result(10_000L, GpsChipProbeVerdict.AWAKE))
        assertEquals(20_000L, nextGpsChipProbeIntervalMs(awake10))
        val asleep20 = awake10 + result(20_000L, GpsChipProbeVerdict.ASLEEP)
        assertEquals(15_000L, nextGpsChipProbeIntervalMs(asleep20))
        val awake15 = asleep20 + result(15_000L, GpsChipProbeVerdict.AWAKE)
        assertNull(nextGpsChipProbeIntervalMs(awake15))

        assertEquals(GpsChipSleepRange(awakeUpToMs = 15_000L, sleepsFromMs = 20_000L), gpsChipSleepRange(awake15))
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
                result(20_000L, GpsChipProbeVerdict.AWAKE),
            )
        assertEquals(30_000L, nextGpsChipProbeIntervalMs(awakeAll))
        val awake30 = awakeAll + result(30_000L, GpsChipProbeVerdict.AWAKE)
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
                    medianUsed = null,
                    statusCount = 0,
                    fixCount = 1,
                ),
            )

        assertEquals(
            "event=probe_result intervalMs=10000 verdict=unknown maxStatusSilenceMs=na " +
                "silenceThresholdMs=5000 medianFixSpacingMs=na medianUsed=na statusCount=0 fixCount=1",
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
    ) = GpsChipProbeResult(
        intervalMs = intervalMs,
        verdict = verdict,
        maxStatusSilenceMs = null,
        medianFixSpacingMs = null,
        medianUsed = null,
        statusCount = 0,
        fixCount = 0,
    )
}
