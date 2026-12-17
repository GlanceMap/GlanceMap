package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reference times come from NOAA's longer solar position formulae, evaluated apart from the app. */
class PhoneHikeSolarTimesTest {
    private fun assertTimes(
        point: GeoPoint,
        date: String,
        zone: String,
        expected: Pair<String, String>,
    ) {
        val (rise, set) = phoneHikeSolarTimes(point, LocalDate.parse(date), ZoneId.of(zone))
        listOf(rise to expected.first, set to expected.second).forEach { (actual, reference) ->
            val difference = Duration.between(Instant.parse(reference), requireNotNull(actual)).abs()
            assertTrue("$actual is $difference from $reference", difference.toMinutes() < 3)
        }
    }

    @Test
    fun timesAreCloseToTheReferenceAcrossSeasonsAndLatitudes() {
        val berlin = GeoPoint(52.52, 13.405)
        assertTimes(berlin, "2026-06-21", "Europe/Berlin", "2026-06-21T02:43:05Z" to "2026-06-21T19:33:18Z")
        assertTimes(berlin, "2026-12-21", "Europe/Berlin", "2026-12-21T07:14:54Z" to "2026-12-21T14:53:57Z")
        val quito = GeoPoint(-0.18, -78.47)
        assertTimes(quito, "2026-03-20", "America/Guayaquil", "2026-03-20T11:17:59Z" to "2026-03-20T23:24:30Z")
    }

    @Test
    fun farEasternZonesGetTheLocalDay() {
        val auckland = GeoPoint(-36.85, 174.76)
        assertTimes(auckland, "2026-01-15", "Pacific/Auckland", "2026-01-14T17:17:46Z" to "2026-01-15T07:42:13Z")
    }

    @Test
    fun aSummerSunsetAfterMidnightBelongsToTheDayBefore() {
        // Fairbanks: the sun of 21 June sets at 00:48 on the 22nd, not at 00:47 on the 21st.
        val fairbanks = GeoPoint(64.84, -147.72)
        assertTimes(fairbanks, "2026-06-21", "America/Anchorage", "2026-06-21T10:57:32Z" to "2026-06-22T08:47:55Z")
    }

    @Test
    fun polarDayAndNightDoNotInventSunTimes() {
        val svalbard = GeoPoint(78.2, 15.6)
        listOf("2026-06-21", "2026-12-21").forEach { day ->
            val times = phoneHikeSolarTimes(svalbard, LocalDate.parse(day), ZoneId.of("Arctic/Longyearbyen"))
            assertEquals(null to null, times)
        }
    }

    @Test
    fun aZoneThatCannotBeTheRoutesGivesNoTimes() {
        val date = LocalDate.parse("2026-06-21")
        val colorado = GeoPoint(39.0, -106.0)
        assertEquals(null to null, phoneHikeSolarTimes(colorado, date, ZoneId.of("Europe/Berlin")))
        // Real zones far from the sun's time still work, and so does the date line.
        val kashgar = GeoPoint(39.5, 76.0)
        assertTrue(phoneHikeSolarTimes(kashgar, date, ZoneId.of("Asia/Shanghai")).second != null)
        val samoa = GeoPoint(-13.8, -172.1)
        assertTrue(phoneHikeSolarTimes(samoa, date, ZoneId.of("Pacific/Apia")).second != null)
    }
}
