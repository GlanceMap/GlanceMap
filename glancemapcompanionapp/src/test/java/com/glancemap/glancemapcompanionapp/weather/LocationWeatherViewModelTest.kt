package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchReply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationWeatherViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val place = WeatherForecastLocation(45.9, 6.9, null, "Picked point")
    private val store = InMemoryForecastStore()
    private val placeNameRequests = mutableListOf<Pair<Double, Double>>()
    private val savedChoices = mutableListOf<WeatherSourceChoice>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun aSearchedPlaceShowsItsNamedForecastAndIsRemembered() =
        runTest(dispatcher) {
            val viewModel = LocationWeatherViewModel(dependencies(onlineSearch = true))

            viewModel.controller.load(place, source = WeatherSource.SEARCH)

            val weather = viewModel.controller.state.value.weather
            assertEquals("Picked point", weather.forecast?.location?.label)
            assertEquals("Lac Blanc", weather.forecast?.location?.placeName)
            assertFalse(weather.isCached)
            assertEquals(listOf(place.latitude to place.longitude), placeNameRequests)
            assertEquals(listOf(WeatherSourceChoice(WeatherSource.SEARCH, place)), savedChoices)
        }

    @Test
    fun withOnlineSearchOffNoPlaceNameIsLookedUp() =
        runTest(dispatcher) {
            val viewModel = LocationWeatherViewModel(dependencies(onlineSearch = false))

            viewModel.controller.load(place)

            assertFalse(viewModel.isOnlineSearchEnabled())
            assertNull(
                viewModel.controller.state.value.weather.forecast
                    ?.location
                    ?.placeName,
            )
            assertTrue(placeNameRequests.isEmpty())
        }

    @Test
    fun savedForecastsAndClearingGoThroughTheRepository() =
        runTest(dispatcher) {
            store.record(forecast(place, fetchedAtEpochMillis = 1L))
            val viewModel = LocationWeatherViewModel(dependencies(onlineSearch = false))

            assertEquals(listOf("Picked point"), viewModel.savedForecasts().map { it.location.label })
            assertTrue(viewModel.clearSavedForecasts())
            assertTrue(viewModel.savedForecasts().isEmpty())
        }

    private fun dependencies(onlineSearch: Boolean) =
        LocationWeatherDependencies(
            repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                val now = System.currentTimeMillis()
                                return forecast(location, fetchedAtEpochMillis = now)
                            }
                        },
                    store = store,
                    captureLog = {},
                ),
            places =
                LocationWeatherPlaces(
                    onlineSearchEnabled = { onlineSearch },
                    placeName = { latitude, longitude ->
                        placeNameRequests += latitude to longitude
                        "Lac Blanc"
                    },
                    search = { _, _ -> PhoneMapSearchReply(emptyList()) },
                    currentLocation = { null },
                ),
            sources = LocationWeatherSources(load = { null }, save = { savedChoices += it }),
            texts = LocationWeatherTexts(locationUnavailable = "no location", forecastUnavailable = "no forecast"),
            io = dispatcher,
        )

    private fun forecast(
        location: WeatherForecastLocation,
        fetchedAtEpochMillis: Long,
    ) = WeatherForecast(
        location = location,
        fetchedAtEpochMillis = fetchedAtEpochMillis,
        current = WeatherCurrentConditions(12.0, null, null, null, null),
        nextHour = null,
    )

    private class InMemoryForecastStore : WeatherForecastStore {
        private val forecasts = mutableListOf<WeatherForecast>()

        override suspend fun latest(location: WeatherForecastLocation) = history(location).firstOrNull()

        override suspend fun history(location: WeatherForecastLocation): List<WeatherForecast> {
            val samePlace = { forecast: WeatherForecast -> forecast.location.latitude == location.latitude }
            return forecasts.filter { samePlace(it) && it.location.longitude == location.longitude }
        }

        override suspend fun history() = forecasts.toList()

        override suspend fun record(forecast: WeatherForecast) {
            forecasts.add(0, forecast)
        }

        override suspend fun clear() {
            forecasts.clear()
        }
    }
}
