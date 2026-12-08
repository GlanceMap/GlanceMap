package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingDashboardTest {
    @Test
    fun savedPagesRoundTripWithoutLosingOrderOrDuplicates() {
        val pages = listOf(listOf("DISTANCE", "STEPS", "DISTANCE"), listOf("ACTIVE_TIME"))
        assertEquals(pages, decodePhoneDashboardPages(encodePhoneDashboardPages(pages)))
    }

    @Test
    fun malformedOrUnsupportedPagesFallBackToDefaults() {
        listOf("", "DISTANCE;", "NOT_A_METRIC", "DISTANCE,,,,STEPS").forEach {
            assertNull(decodePhoneDashboardPages(it))
        }
    }

    @Test
    fun minimumAndMaximumPageCountsAreEnforced() {
        val single = listOf(listOf("DISTANCE"))
        assertEquals(single, removePhoneDashboardPage(single, 0))
        val maximum = List(5) { listOf("DISTANCE") }
        assertEquals(maximum, addPhoneDashboardPage(maximum))
        assertEquals(2, addPhoneDashboardPage(single).size)
    }

    @Test
    fun defaultsLeadWithTimeDistanceAndAscentAndLeaveOutSensorsThePhoneLacks() {
        PhoneActivityProfile.entries.forEach { profile ->
            val rows = defaultPhoneDashboardPages(profile)
            assertEquals(listOf("ACTIVE_TIME", "DISTANCE", "ASCENT"), rows.first())
            assertEquals(rows, decodePhoneDashboardPages(encodePhoneDashboardPages(rows)))
            val metrics = rows.flatten()
            listOf("AVERAGE_HR", "MAX_HR", "AVERAGE_CADENCE").forEach { assertFalse(it in metrics) }
            assertEquals(metrics.size, metrics.toSet().size)
        }
        assertFalse("STEPS" in defaultPhoneDashboardPages(PhoneActivityProfile.BIKE).flatten())
        assertTrue("STEPS" in defaultPhoneDashboardPages(PhoneActivityProfile.HIKE).flatten())
    }

    @Test
    fun rowEditsMoveChangeAddAndRemoveMetricsWithinLimits() {
        val rows = listOf(listOf("DISTANCE", "ASCENT", "DESCENT"), listOf("STEPS"))
        assertEquals(listOf(rows[1], rows[0]), rows.movedItem(1, 0))
        assertEquals(rows, rows.movedItem(0, 5))
        assertEquals(listOf("DESCENT", "DISTANCE", "ASCENT"), movePhoneDashboardMetric(rows, 0, 2, 0)[0])
        val changed = changePhoneDashboardMetric(rows, 0, 1, "TOTAL_TIME")
        assertEquals(listOf("DISTANCE", "TOTAL_TIME", "DESCENT"), changed[0])
        assertEquals(listOf("DISTANCE", "DESCENT"), removePhoneDashboardMetric(rows, 0, 1)[0])
        assertEquals(rows, removePhoneDashboardMetric(rows, 1, 0))
        val options = phoneDashboardMetricOptions(PhoneActivityProfile.HIKE)
        val added = addPhoneDashboardMetric(rows, 0, options)
        assertEquals(4, added[0].size)
        assertFalse(added[0].last() in rows.flatten())
        assertEquals(added, addPhoneDashboardMetric(added, 0, options))
        assertFalse(PhoneDashboardMetric.STEPS in phoneDashboardMetricOptions(PhoneActivityProfile.BIKE))
    }

    @Test
    fun rowLayoutFollowsItsMetricCount() {
        assertEquals(listOf(1, 2, 3, 2), (1..4).map(::phoneDashboardRowColumns))
    }

    @Test
    fun heldItemLandsByWholePitchesAndOthersSlideAside() {
        assertEquals(-1, phoneReorderTarget(-1, 0f, 100f, 3))
        assertEquals(0, phoneReorderTarget(0, 40f, 100f, 3))
        assertEquals(1, phoneReorderTarget(0, 60f, 100f, 3))
        assertEquals(2, phoneReorderTarget(0, 900f, 100f, 3))
        assertEquals(0, phoneReorderTarget(2, -900f, 100f, 3))
        assertEquals(listOf(0f, -1f, -1f), (0..2).map { phoneReorderShift(it, 0, 2) })
        assertEquals(listOf(1f, 1f, 0f), (0..2).map { phoneReorderShift(it, 2, 0) })
        assertEquals(listOf(0f, 0f, 0f), (0..2).map { phoneReorderShift(it, -1, -1) })
    }
}
