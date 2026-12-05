package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun liveDashboardCanShowAllPagesOrOnePage() {
        val pages = listOf(listOf("DISTANCE"), listOf("ACTIVE_TIME"))
        assertEquals(pages, visiblePhoneDashboardPages(pages, -1))
        assertEquals(listOf(pages[1]), visiblePhoneDashboardPages(pages, 1))
        assertEquals(pages, visiblePhoneDashboardPages(pages, 9))
    }

    @Test
    fun defaultsKeepExistingPhoneMetricOrderForEachActivity() {
        val hike = defaultPhoneDashboardPages(PhoneActivityProfile.HIKE).flatten()
        val bike = defaultPhoneDashboardPages(PhoneActivityProfile.BIKE).flatten()
        assertEquals(16, hike.size)
        assertEquals("DISTANCE", hike.first())
        assertEquals("RESTING_CALORIES", hike.last())
        val current = listOf("CURRENT_ELEVATION", "CURRENT_SPEED", "CURRENT_PACE", "BAROMETRIC_PRESSURE")
        assertEquals(false, current.any { it in hike || it in bike })
        assertEquals(listOf(current), decodePhoneDashboardPages(encodePhoneDashboardPages(listOf(current))))
        assertEquals(listOf("DISTANCE", "TOTAL_CALORIES", "ACTIVE_CALORIES", "RESTING_CALORIES"), bike.take(4))
        assertEquals(false, "STEPS" in bike)
        assertEquals(15, bike.size)
    }
}
