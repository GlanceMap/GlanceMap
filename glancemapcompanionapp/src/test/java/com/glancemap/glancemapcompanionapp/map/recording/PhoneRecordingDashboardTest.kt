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
        val hike = phoneDashboardMetricOptions(PhoneActivityProfile.HIKE)
        assertEquals(maximum, addPhoneDashboardPage(maximum, 2, hike))
        val added = addPhoneDashboardPage(single, 3, hike)
        assertEquals(2, added.size)
        assertEquals(3, added.last().size)
        assertTrue(added.last().none { it in single.flatten() })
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
        val options = phoneDashboardMetricOptions(PhoneActivityProfile.HIKE)
        // The layout picker: fewer keeps the first metrics, more adds ones not yet on the dashboard.
        assertEquals(listOf("DISTANCE"), resizePhoneDashboardRow(rows, 0, 1, options)[0])
        val grown = resizePhoneDashboardRow(rows, 0, 4, options)
        assertEquals(rows[0], grown[0].take(3))
        assertEquals(4, grown[0].size)
        assertFalse(grown[0].last() in rows.flatten())
        assertEquals(rows[1], grown[1])
        assertEquals(grown, resizePhoneDashboardRow(grown, 0, 4, options))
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
