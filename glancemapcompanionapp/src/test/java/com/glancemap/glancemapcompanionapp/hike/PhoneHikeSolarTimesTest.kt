package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PhoneHikeSolarTimesTest {
    @Test
    fun berlinSummerSunTimesAreCloseToPublishedApproximation() {
        val (rise, set) =
            phoneHikeSolarTimes(GeoPoint(52.52, 13.405), LocalDate.parse("2026-06-21"), ZoneId.of("Europe/Berlin"))
        assertTrue(Duration.between(Instant.parse("2026-06-21T02:43:00Z"), rise).abs().toMinutes() < 10)
        assertTrue(Duration.between(Instant.parse("2026-06-21T19:33:00Z"), set).abs().toMinutes() < 10)
    }

    @Test
    fun polarDayAndNightDoNotInventSunTimes() {
        val point = GeoPoint(78.2, 15.6)
        val zone = ZoneId.of("Arctic/Longyearbyen")
        listOf("2026-06-21", "2026-12-21").forEach { day ->
            val (rise, set) = phoneHikeSolarTimes(point, LocalDate.parse(day), zone)
            assertNull(rise)
            assertNull(set)
        }
    }

    @Test
    fun dateLineSunsetUsesRequestedLocalDate() {
        val date = LocalDate.parse("2026-01-15")
        val zone = ZoneId.of("Pacific/Auckland")
        val (rise, set) = phoneHikeSolarTimes(GeoPoint(-36.85, 174.76), date, zone)
        assertTrue(rise?.atZone(zone)?.toLocalDate() == date)
        assertTrue(set?.atZone(zone)?.toLocalDate() == date)
        assertTrue(rise!! < set!!)
    }
}
