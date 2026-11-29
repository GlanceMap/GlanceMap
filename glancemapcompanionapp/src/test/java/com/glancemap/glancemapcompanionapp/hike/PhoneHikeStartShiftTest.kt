package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class PhoneHikeStartShiftTest {
    private val base = Instant.parse("2026-10-15T08:10:00Z")

    @Test
    fun smallSlideKeepsTheOriginalStart() {
        assertEquals(base, phoneHikeShiftedDeparture(base, 400.0))
        assertEquals(base, phoneHikeShiftedDeparture(base, -400.0))
    }

    @Test
    fun slideSnapsToQuarterHoursBothWays() {
        assertEquals(Instant.parse("2026-10-15T09:15:00Z"), phoneHikeShiftedDeparture(base, 3_700.0))
        assertEquals(Instant.parse("2026-10-15T06:45:00Z"), phoneHikeShiftedDeparture(base, -5_000.0))
    }

    @Test
    fun slideIsLimitedToADay() {
        assertEquals(Instant.parse("2026-10-16T08:15:00Z"), phoneHikeShiftedDeparture(base, 500_000.0))
    }

    @Test
    fun arriveByWorksBackFromTheFinishAcrossMidnight() {
        val arrival = LocalDateTime.parse("2026-10-15T01:30")
        val start = phoneHikeStartForArrival(arrival, 3 * 3_600.0 + 900.0)
        assertEquals(LocalDateTime.parse("2026-10-14T22:15"), start)
        assertEquals(arrival, phoneHikeArrivalForStart(start, 3 * 3_600.0 + 900.0))
    }
}
