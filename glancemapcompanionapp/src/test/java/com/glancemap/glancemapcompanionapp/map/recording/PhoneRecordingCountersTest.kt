package com.glancemap.glancemapcompanionapp.map.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneRecordingCountersTest {
    @Test
    fun eachRejectCategoryLandsInItsBucketAndUnknownOnesAreNotCounted() {
        val counters =
            listOf(
                "cadence",
                "invalid_timestamp",
                "invalid_coordinates",
                "older_fix",
                "stale_append",
                "movement_jump",
                "quality_accuracy",
                "something_else",
            ).fold(PhoneRecordingCounters()) { current, category -> current.rejected(category) }

        assertEquals(PhoneRecordingCounters(cadence = 1, invalid = 2, older = 2, movement = 1, quality = 1), counters)
        assertEquals(7, counters.total)
    }

    @Test
    fun theSummaryLineKeepsItsFieldNamesAndOrder() {
        assertEquals(
            "fix_summary accepted=1 rejected_cadence=2 rejected_invalid=3 rejected_older=4 " +
                "rejected_movement=5 rejected_quality=6 obsolete_callbacks=7",
            PhoneRecordingCounters(1, 2, 3, 4, 5, 6, 7).fixSummary(),
        )
    }

    @Test
    fun earlyFixesLogTheirTimingAccuracyAndTheGapToTheNextAcceptedPoint() {
        val counters =
            PhoneRecordingCounters()
                .accepted(elapsedMillis = 10_000L)
                .early(previousAcceptedElapsedMillis = 10_000L, elapsedMillis = 13_120L, accuracyMeters = 8.14f)
                .early(previousAcceptedElapsedMillis = 10_000L, elapsedMillis = 14_010L, accuracyMeters = null)
                .accepted(elapsedMillis = 20_020L)
                .accepted(elapsedMillis = 25_000L)

        assertEquals(3, counters.accepted)
        assertEquals(2, counters.cadence)
        assertEquals(
            "fix_summary accepted=3 rejected_cadence=2 rejected_invalid=0 rejected_older=0 " +
                "rejected_movement=0 rejected_quality=0 obsolete_callbacks=0 " +
                "early_fixes=3120ms/8.1m,4010ms/na accepted_gap_after_early_ms=10020",
            counters.fixSummary(),
        )
    }

    @Test
    fun anEarlyFixAtTheEndOfAWindowIsMatchedWithTheFirstPointOfTheNext() {
        val next =
            PhoneRecordingCounters(accepted = 4)
                .early(previousAcceptedElapsedMillis = 50_000L, elapsedMillis = 53_000L, accuracyMeters = 5f)
                .nextWindow()

        assertEquals(0, next.total)
        assertEquals(
            "fix_summary accepted=1 rejected_cadence=0 rejected_invalid=0 rejected_older=0 " +
                "rejected_movement=0 rejected_quality=0 obsolete_callbacks=0 " +
                "early_fixes=none accepted_gap_after_early_ms=10000",
            next.accepted(elapsedMillis = 60_000L).fixSummary(),
        )
    }
}
