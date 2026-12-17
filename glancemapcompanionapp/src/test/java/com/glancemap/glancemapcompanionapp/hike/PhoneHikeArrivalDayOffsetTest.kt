package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhoneHikeArrivalDayOffsetTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val departure = Instant.parse("2026-12-12T21:41:00Z") // 22:41 local

    @Test
    fun anArrivalAfterMidnightIsOneDayLater() {
        assertEquals(1, phoneHikeArrivalDayOffset(departure, departure.plusSeconds(3 * 3_600L + 14 * 60L), zone))
        assertEquals(0, phoneHikeArrivalDayOffset(departure, departure.plusSeconds(3_600L), zone))
        assertEquals(2, phoneHikeArrivalDayOffset(departure, departure.plusSeconds(26 * 3_600L), zone))
        assertEquals(0, phoneHikeArrivalDayOffset(null, departure, zone))
    }
}
