package com.glancemap.glancemapcompanionapp.weather

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class WeatherUnitsTest {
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
    fun `metric texts keep the forecast values`() {
        assertEquals("12°", weatherTemperature(12.0, metric = true))
        assertEquals("-3°C", weatherTemperature(-3.0, withUnit = true, metric = true))
        assertEquals("4–12°C", weatherTemperatureRange(4.0, 12.0, metric = true))
        assertEquals("25 km/h", weatherWind(25.0, metric = true))
        assertEquals("1.2 mm", weatherRain(1.24, 1, metric = true))
        assertEquals("8 cm", weatherSnow(8.0, metric = true))
        assertEquals("2400 m", weatherHeight(2_380.0, roundTo = 100.0, metric = true))
        assertEquals("4.5 km", weatherDistance(4_500.0, metric = true))
        assertEquals("35 cm", weatherSnowDepth(0.35, metric = true))
    }

    @Test
    fun `imperial texts convert every unit`() {
        assertEquals("54°", weatherTemperature(12.0, metric = false))
        assertEquals("32°F", weatherTemperature(0.0, withUnit = true, metric = false))
        assertEquals("39–54°F", weatherTemperatureRange(4.0, 12.0, metric = false))
        assertEquals("16 mph", weatherWind(25.0, metric = false))
        assertEquals("16", weatherWind(25.0, withUnit = false, metric = false))
        assertEquals("0.05 in", weatherRain(1.24, metric = false))
        assertEquals("3.1 in", weatherSnow(8.0, metric = false))
        assertEquals("7800 ft", weatherHeight(2_380.0, roundTo = 100.0, metric = false))
        assertEquals("2.8 mi", weatherDistance(4_500.0, metric = false))
        assertEquals("14 in", weatherSnowDepth(0.35, metric = false))
        assertEquals("4 ft", weatherSnowDepth(1.2, metric = false))
    }

    @Test
    fun `the published setting decides the default and missing values stay a dash`() {
        WeatherUnits.apply(false)

        assertEquals("54°", weatherTemperature(12.0))
        assertEquals("—", weatherWind(null))
    }
}
