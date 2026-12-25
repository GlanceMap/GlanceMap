package com.glancemap.glancemapcompanionapp.map.weather

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherMapStyleTest {
    @Test
    fun `the areas fade out where one forecast cell fills the screen`() {
        assertEquals(1f, weatherMapVisibility(9f), 0f)
        assertEquals(1f, weatherMapVisibility(14f), 0f)
        assertEquals(0.5f, weatherMapVisibility(15f), 0f)
        assertEquals(0f, weatherMapVisibility(16f), 0f)
        assertEquals(0f, weatherMapVisibility(19f), 0f)
    }

    @Test
    fun `opacity replaces a colour's own`() {
        assertEquals(0x802F80D8.toInt(), 0xFF2F80D8.toInt().withOpacity(0.5f))
        assertEquals(0x002F80D8, 0xFF2F80D8.toInt().withOpacity(-1f))
    }
}
