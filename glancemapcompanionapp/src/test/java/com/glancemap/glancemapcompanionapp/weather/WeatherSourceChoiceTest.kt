package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherSourceChoiceTest {
    private val lyon = WeatherForecastLocation(45.76, 4.84, null, "Lyon")
    private val saved = WeatherForecast(lyon, 1L, WeatherCurrentConditions(12.0, null, null, null, null), null)

    @Test
    fun everySourceSurvivesARestartWithItsPlace() {
        listOf(
            WeatherSourceChoice(WeatherSource.HERE),
            WeatherSourceChoice(WeatherSource.MAP, lyon),
            WeatherSourceChoice(WeatherSource.SEARCH, lyon),
        ).forEach { choice ->
            assertEquals(choice, decodeWeatherSourceChoice(choice.encode()))
        }
        // Here never stores a position, even if one is passed.
        assertEquals(setOf("source"), WeatherSourceChoice(WeatherSource.HERE, lyon).encode().keys)
    }

    @Test
    fun damagedOrMissingValuesAreForgotten() {
        assertNull(decodeWeatherSourceChoice(emptyMap()))
        assertNull(decodeWeatherSourceChoice(mapOf("source" to "PLANET")))
        assertNull(decodeWeatherSourceChoice(mapOf("source" to "SEARCH", "latitude" to "45.0", "label" to "x")))
        val bad = WeatherSourceChoice(WeatherSource.MAP, lyon).encode() + ("latitude" to "123.0")
        assertNull(decodeWeatherSourceChoice(bad))
    }

    @Test
    fun theRememberedSourceDecidesWhatOpensBeforeAnySavedForecast() {
        assertEquals(WeatherStartup.Here, weatherStartup(WeatherSourceChoice(WeatherSource.HERE), saved))
        assertEquals(
            WeatherStartup.Place(lyon, WeatherSource.SEARCH),
            weatherStartup(WeatherSourceChoice(WeatherSource.SEARCH, lyon), saved),
        )
        assertEquals(WeatherStartup.Saved(saved), weatherStartup(null, saved))
        assertEquals(WeatherStartup.Nothing, weatherStartup(null, null))
    }

    @Test
    fun eachChosenSourceIsReportedAndShown() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val chosen = mutableListOf<WeatherSourceChoice>()
        val controller =
            LocationWeatherController(
                scope,
                forecast = { location, _ -> RouteWeatherUiState(forecast = saved.copy(location = location)) },
                currentLocation = { lyon.copy(label = "Here") },
                locationUnavailable = "Location unavailable",
                forecastUnavailable = "Forecast unavailable",
                onChosen = { chosen += it },
            )
        try {
            controller.load(lyon)
            assertEquals(WeatherSource.MAP, controller.state.value.source)
            controller.load(lyon, source = WeatherSource.SEARCH)
            assertEquals(WeatherSource.SEARCH, controller.state.value.source)
            controller.current()
            assertEquals(WeatherSource.HERE, controller.state.value.source)
            controller.showSaved(saved)
            assertNull(controller.state.value.source)
            assertEquals(
                listOf(
                    WeatherSourceChoice(WeatherSource.MAP, lyon),
                    WeatherSourceChoice(WeatherSource.SEARCH, lyon),
                    WeatherSourceChoice(WeatherSource.HERE),
                ),
                chosen,
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun aSearchedPlaceBecomesAWeatherPointNamedAfterIt() {
        val result = PhoneMapSearchResult("photon:1", "Chamonix", "Haute-Savoie", PhoneMapCoordinate(45.92, 6.87))
        assertEquals(WeatherForecastLocation(45.92, 6.87, null, "Chamonix"), result.weatherLocation())
        assertEquals(PhoneMapCoordinate(45.76, 4.84), weatherSearchBias(null, lyon))
        assertEquals(PhoneMapCoordinate(0.0, 0.0), weatherSearchBias(null, null))
    }
}
