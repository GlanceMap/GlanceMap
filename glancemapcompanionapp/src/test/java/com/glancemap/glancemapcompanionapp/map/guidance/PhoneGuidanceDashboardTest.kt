package com.glancemap.glancemapcompanionapp.map.guidance

import com.glancemap.glancemapcompanionapp.map.recording.encodePhoneDashboardPages
import com.glancemap.glancemapcompanionapp.map.recording.removePhoneDashboardPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneGuidanceDashboardTest {
    @Test
    fun pageSettingsRoundTripWithRepeatedMetrics() {
        val pages = listOf(listOf("REMAINING", "TIME", "ASCENT", "DESCENT"), listOf("PROGRESS", "ETA", "ETA"))
        assertEquals(pages, decodeGuidanceDashboardPages(encodePhoneDashboardPages(pages)))
    }

    @Test
    fun invalidSettingsAreRejected() {
        listOf("", "REMAINING;", "UNKNOWN", "REMAINING,TIME,ASCENT,DESCENT,PROGRESS").forEach {
            assertNull(decodeGuidanceDashboardPages(it))
        }
    }

    @Test
    fun defaultsAndPageLimitsPreserveGuidanceMetrics() {
        assertEquals(listOf(listOf("REMAINING", "TIME", "ASCENT", "DESCENT")), DEFAULT_GUIDANCE_DASHBOARD)
        val maximum = List(5) { listOf("REMAINING") }
        assertEquals(maximum, addGuidanceDashboardPage(maximum))
        assertEquals(2, addGuidanceDashboardPage(DEFAULT_GUIDANCE_DASHBOARD).size)
        assertEquals(DEFAULT_GUIDANCE_DASHBOARD, removePhoneDashboardPage(DEFAULT_GUIDANCE_DASHBOARD, 0))
    }
}
