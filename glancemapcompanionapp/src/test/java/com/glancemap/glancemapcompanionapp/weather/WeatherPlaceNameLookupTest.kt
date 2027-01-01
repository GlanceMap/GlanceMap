package com.glancemap.glancemapcompanionapp.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherPlaceNameLookupTest {
    @Test
    fun `reverse lookup sends coordinates rounded to about a hundred metres`() {
        val url = weatherPlaceNameUrl(49.798437, 9.936012)
        assertEquals("photon.komoot.io", url.host)
        assertEquals("/reverse", url.encodedPath)
        assertEquals("49.798", url.queryParameter("lat"))
        assertEquals("9.936", url.queryParameter("lon"))
        assertEquals("1", url.queryParameter("limit"))
    }

    @Test
    fun `the town is preferred over the nearest feature's own name`() {
        assertEquals(
            "Sévrier",
            parseWeatherPlaceName(reply("""{"type":"house","name":"Chalet","city":"Sévrier","state":"Savoie"}""")),
        )
    }

    @Test
    fun `a named place or area is used when there is no town`() {
        assertEquals(
            "La Grée de Haut",
            parseWeatherPlaceName(reply("""{"type":"locality","name":"La Grée de Haut","state":"Savoie"}""")),
        )
        assertEquals(
            "Haute-Savoie",
            parseWeatherPlaceName(reply("""{"type":"street","name":"Route des Crêtes","county":"Haute-Savoie"}""")),
        )
    }

    @Test
    fun `empty or broken replies name nothing`() {
        assertNull(parseWeatherPlaceName("""{"features":[]}"""))
        assertNull(parseWeatherPlaceName(reply("""{"type":"house","name":"Chalet"}""")))
        assertNull(parseWeatherPlaceName("not json"))
    }

    private fun reply(properties: String): String {
        val geometry = """{"type":"Point","coordinates":[6.1,45.8]}"""
        return """{"features":[{"type":"Feature","geometry":$geometry,"properties":$properties}]}"""
    }
}
