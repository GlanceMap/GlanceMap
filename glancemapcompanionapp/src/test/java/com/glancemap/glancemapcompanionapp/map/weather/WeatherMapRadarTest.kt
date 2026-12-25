package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherMapRadarTest {
    @Test
    fun rainAndSnowOfNowAreNotShownTogetherWithTheForecast() {
        assertEquals(
            listOf(PhoneConditionsLayer.RADAR, PhoneConditionsLayer.SNOW),
            PhoneConditionsLayer.entries.filter { it.mixesWithForecast },
        )
    }
}
