package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class WeatherMapAreaTest {
    @Test
    fun `a short walk gets an area wide enough to see weather coming`() {
        val area = areaAround(GeoPoint(47.0, 11.0), GeoPoint(47.01, 11.01))

        assertEquals(24_000.0, (area.north - area.south) * METERS, 1.0)
        assertEquals(24_000.0, (area.east - area.west) * METERS * cos(Math.toRadians(47.005)), 1.0)
    }

    @Test
    fun `a long route keeps a margin on every side`() {
        val area = areaAround(GeoPoint(47.0, 11.0), GeoPoint(47.6, 11.1))

        assertEquals(47.0 - 8_000.0 / METERS, area.south, 1e-6)
        assertEquals(47.6 + 8_000.0 / METERS, area.north, 1e-6)
    }

    @Test
    fun `the grid covers its area without asking for too many or too close points`() {
        val areas =
            listOf(
                areaAround(GeoPoint(47.0, 11.0)),
                areaAround(GeoPoint(47.0, 11.0), GeoPoint(48.5, 11.2)),
                areaAround(GeoPoint(47.0, 6.0), GeoPoint(47.2, 13.0)),
                areaAround(GeoPoint(69.0, 19.0), GeoPoint(69.4, 20.0)),
            )

        areas.forEach { area ->
            val grid = weatherMapGridOver(area)
            assertTrue("${grid.size} points", grid.size in 4..WEATHER_MAP_MAX_POINTS)
            assertTrue(grid.area.contains(shrunk(area)))
            assertEquals(area.north, grid.area.north, 1e-9)
            assertEquals(area.east, grid.area.east, 1e-9)
        }
    }

    @Test
    fun `areas over the date line or a pole are not supported`() {
        assertNull(weatherMapAreaAround(requireNotNull(weatherMapBounds(listOf(GeoPoint(0.0, 179.99))))))
        assertNull(weatherMapAreaAround(WeatherMapArea(-17.0, -179.0, -16.0, 179.0)))
        assertNull(weatherMapAreaAround(WeatherMapArea(85.0, 10.0, 85.1, 10.1)))
        assertNull(weatherMapBounds(emptyList()))
        assertNotNull(weatherMapAreaAround(WeatherMapArea(-45.0, 170.0, -44.9, 170.1)))
    }

    @Test
    fun `an area contains only what lies wholly inside it`() {
        val area = WeatherMapArea(47.0, 11.0, 47.2, 11.2)

        assertTrue(area.contains(area))
        assertFalse(area.contains(area.copy(east = 11.3)))
        assertTrue(area.contains(GeoPoint(47.1, 11.1)))
        assertFalse(area.contains(GeoPoint(47.3, 11.1)))
    }

    private fun areaAround(vararg points: GeoPoint): WeatherMapArea {
        val bounds = requireNotNull(weatherMapBounds(points.toList()))
        return requireNotNull(weatherMapAreaAround(bounds))
    }

    private fun shrunk(area: WeatherMapArea): WeatherMapArea {
        val edge = 1e-9
        return WeatherMapArea(area.south + edge, area.west + edge, area.north - edge, area.east - edge)
    }

    private companion object {
        const val METERS = 111_320.0
    }
}
