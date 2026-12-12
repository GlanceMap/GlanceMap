package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhoneHikePlanStartingNowTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val now = Instant.parse("2026-11-21T09:42:00Z")

    @Test
    fun planWithoutStartBeginsNow() {
        val plan = phoneHikePlanStartingNow(PhoneHikePlan("r"), now, zone)

        assertEquals("2026-11-21", plan.date)
        assertEquals("10:42", plan.startTime)
    }

    @Test
    fun startOnAnEarlierDayMovesToNow() {
        val plan = phoneHikePlanStartingNow(PhoneHikePlan("r", "2026-11-18", "08:00"), now, zone)

        assertEquals("2026-11-21", plan.date)
        assertEquals("10:42", plan.startTime)
    }

    @Test
    fun startTodayOrLaterIsKept() {
        val earlierToday = PhoneHikePlan("r", "2026-11-21", "07:00")
        val tomorrow = PhoneHikePlan("r", "2026-11-22", "08:00")

        assertSame(earlierToday, phoneHikePlanStartingNow(earlierToday, now, zone))
        assertSame(tomorrow, phoneHikePlanStartingNow(tomorrow, now, zone))
    }

    @Test
    fun planZoneDecidesWhichDayItIs() {
        val plan = PhoneHikePlan("r", "2026-11-20", "23:00", zoneId = "America/Los_Angeles")

        assertSame(plan, phoneHikePlanStartingNow(plan, Instant.parse("2026-11-21T03:00:00Z"), zone))
    }
}
