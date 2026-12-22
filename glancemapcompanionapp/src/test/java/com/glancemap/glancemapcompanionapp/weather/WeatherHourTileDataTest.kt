package com.glancemap.glancemapcompanionapp.weather

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherHourTileDataTest {
    @Test
    fun aDryRowHasNoRainLineAndAWetRowKeepsOneForEveryHour() {
        val dry = listOf(tile(0.0), tile(null), tile(0.04)).withRainAmountsIfAny()
        assertEquals(listOf(null, null, null), dry.map { it.rainMillimeters })

        val wet = listOf(tile(0.0), tile(null), tile(0.4)).withRainAmountsIfAny()
        assertEquals(listOf(0.0, 0.0, 0.4), wet.map { it.rainMillimeters })
    }

    private fun tile(rain: Double?) =
        WeatherHourTileData(
            label = "10:00",
            code = 3,
            temperature = 5.0,
            rainChance = null,
            wind = null,
            windDirection = null,
            rainMillimeters = rain,
        )
}
