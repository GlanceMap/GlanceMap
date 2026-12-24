package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

class TripDistanceUnitsTest {
    private val defaultLocale = Locale.getDefault()

    @Before
    fun useDotDecimals() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(defaultLocale)
        WeatherUnits.apply(true)
    }

    @Test
    fun `trip lines follow the chosen units`() {
        assertEquals("42.1 km · ↑2310 ↓2280 m · 13 h 20 min", tripStatsLine(42_100.0, 2_310.0, 2_280.0, 48_000.0))
        assertEquals("850 m", 850.0.toTripPlanDistance())

        WeatherUnits.apply(false)

        assertEquals("26.2 mi · ↑7579 ↓7480 ft · 13 h 20 min", tripStatsLine(42_100.0, 2_310.0, 2_280.0, 48_000.0))
        assertEquals("2789 ft", 850.0.toTripPlanDistance())
    }

    @Test
    fun `a climb that is not known stays a dash`() {
        assertEquals("↑— ↓12 m", climbAndDescent(null, 12.4, metric = true))
        assertEquals("↑— ↓41 ft", climbAndDescent(null, 12.4, metric = false))
    }

    @Test
    fun `a day's range is typed in the chosen unit`() {
        assertEquals("12.35", 12_345.0.toTypedDistance(metric = true))
        assertEquals("7.67", 12_345.0.toTypedDistance(metric = false))
        assertEquals(8_000.0, typedDistanceMeters("8", 12_345.0, metric = true)!!, 0.001)
        assertEquals(8_046.72, typedDistanceMeters("5,0", 12_345.0, metric = false)!!, 0.001)
        assertNull(typedDistanceMeters("five", 12_345.0, metric = false))
    }

    @Test
    fun `a range that was not edited is not moved by its rounding`() {
        listOf(true, false).forEach { metric ->
            assertEquals(12_345.0, typedDistanceMeters(12_345.0.toTypedDistance(metric), 12_345.0, metric)!!, 0.0)
        }
    }
}
