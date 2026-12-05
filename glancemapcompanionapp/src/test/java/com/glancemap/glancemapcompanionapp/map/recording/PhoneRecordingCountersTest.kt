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
}
