package com.glancemap.glancemapwearos.core.service.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsBatchingCheckAnalysisTest {
    @Test
    fun fixesHandedOverTogetherAreBatched() {
        // 1 s fixes held for up to 60 s: two callbacks of 60 fixes each.
        val deliveries =
            listOf(
                GpsBatchingDelivery(deliveredAtMs = 61_000L, fixAtMs = (1_000L..60_000L step 1_000L).toList()),
                GpsBatchingDelivery(deliveredAtMs = 121_000L, fixAtMs = (61_000L..120_000L step 1_000L).toList()),
            )

        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 150_000L, deliveries = deliveries)

        assertEquals(GpsScreenOffBatchingVerdict.BATCHED, result.verdict)
        assertEquals(60, result.maxBatchSize)
        assertEquals(120, result.fixCount)
        assertEquals(61_000L, result.maxDeliveryGapMs)
        assertEquals(30_000L, result.maxFixGapMs)
    }

    @Test
    fun fixesArrivingOneByOneAreNotBatched() {
        // OnePlus OPWWE251 with the screen on: every 1 s fix in its own callback.
        val deliveries = (1_000L..150_000L step 1_000L).map { GpsBatchingDelivery(it + 50L, listOf(it)) }

        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 150_000L, deliveries = deliveries)

        assertEquals(GpsScreenOffBatchingVerdict.NOT_BATCHED, result.verdict)
        assertEquals(1, result.maxBatchSize)
        assertEquals(150, result.callbackCount)
    }

    @Test
    fun longStretchWithoutFixesIsGpsPaused() {
        // Fixes for 20 s after the screen went off, then nothing (for example Battery Saver).
        val deliveries = (1_000L..20_000L step 1_000L).map { GpsBatchingDelivery(it, listOf(it)) }

        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 150_000L, deliveries = deliveries)

        assertEquals(GpsScreenOffBatchingVerdict.GPS_PAUSED, result.verdict)
        assertEquals(130_000L, result.maxFixGapMs)
    }

    @Test
    fun noCallbacksAtAllIsGpsPaused() {
        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 150_000L, deliveries = emptyList())

        assertEquals(GpsScreenOffBatchingVerdict.GPS_PAUSED, result.verdict)
        assertEquals(0, result.maxBatchSize)
        assertEquals(150_000L, result.maxDeliveryGapMs)
    }

    @Test
    fun fewSingleFixesInAShortWindowAreUnknown() {
        val deliveries = (1_000L..5_000L step 1_000L).map { GpsBatchingDelivery(it, listOf(it)) }

        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 6_000L, deliveries = deliveries)

        assertEquals(GpsScreenOffBatchingVerdict.UNKNOWN, result.verdict)
    }

    @Test
    fun fixesMeasuredBeforeTheScreenWentOffAreIgnored() {
        // A batch flushed just after screen off may still hold fixes from the screen-on period.
        val deliveries =
            listOf(GpsBatchingDelivery(deliveredAtMs = 2_000L, fixAtMs = listOf(-3_000L, -2_000L, -1_000L, 1_000L)))

        val result = classifyScreenOffBatching(screenOffAtMs = 0L, endAtMs = 150_000L, deliveries = deliveries)

        assertEquals(1, result.fixCount)
        assertEquals(149_000L, result.maxFixGapMs)
    }

    @Test
    fun warmupNeedsFiveFixes() {
        assertFalse(gpsBatchingWarmupGood(fixCount = 4))
        assertTrue(gpsBatchingWarmupGood(fixCount = 5))
    }

    @Test
    fun resultLineListsEveryValue() {
        val line =
            gpsScreenOffBatchingLine(
                GpsScreenOffBatchingResult(
                    verdict = GpsScreenOffBatchingVerdict.BATCHED,
                    screenOffMs = 150_000L,
                    callbackCount = 2,
                    fixCount = 120,
                    maxBatchSize = 60,
                    maxDeliveryGapMs = 61_000L,
                    maxFixGapMs = 30_000L,
                ),
            )

        assertEquals(
            "event=screen_off_result verdict=batched screenOffMs=150000 callbacks=2 fixes=120 " +
                "maxBatchSize=60 maxDeliveryGapMs=61000 maxFixGapMs=30000",
            line,
        )
    }
}
