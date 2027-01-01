package com.glancemap.glancemapcompanionapp.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class OpenMeteoWeatherForecastProviderTest {
    @Test
    fun `parser maps current and next hour mountain forecast fields`() {
        val forecast =
            OpenMeteoWeatherForecastParser.parse(
                body =
                    """
                    {
                      "current": {
                        "temperature_2m": 7.4,
                        "apparent_temperature": 3.9,
                        "weather_code": 3,
                        "wind_speed_10m": 24.5,
                        "wind_gusts_10m": 51.2
                      },
                      "hourly": {
                        "time": ["2026-08-05T08:00", "2026-08-05T09:00"],
                        "temperature_2m": [7.4, 8.1],
                        "apparent_temperature": [3.9, 4.7],
                        "precipitation_probability": [25, 65],
                        "precipitation": [0.1, 1.2],
                        "weather_code": [3, 61],
                        "wind_speed_10m": [18.0, 28.0],
                        "wind_gusts_10m": [32.0, 58.0],
                        "visibility": [12000, 3500],
                        "freezing_level_height": [2600, 2450]
                      },
                      "daily": {
                        "time": ["2026-08-05", "2026-08-06"],
                        "weather_code": [3, 61],
                        "temperature_2m_min": [4.2, 5.1],
                        "temperature_2m_max": [12.4, 13.3],
                        "precipitation_probability_max": [25, 65],
                        "precipitation_sum": [0.1, 4.8],
                        "wind_gusts_10m_max": [31.0, 58.0],
                        "sunrise": ["2026-08-05T06:02", "2026-08-06T06:03"],
                        "sunset": ["2026-08-05T20:34", "2026-08-06T20:33"]
                      }
                    }
                    """.trimIndent(),
                location = testLocation(),
                fetchedAtEpochMillis = 5L,
            )

        assertEquals(7.4, forecast.current.temperatureCelsius ?: 0.0, 0.001)
        assertEquals(3, forecast.current.weatherCode)
        assertEquals(65.0, forecast.nextHour?.precipitationProbabilityPercent ?: 0.0, 0.001)
        assertEquals(3_500.0, forecast.nextHour?.visibilityMeters ?: 0.0, 0.001)
        assertEquals(2_450.0, forecast.nextHour?.freezingLevelHeightMeters ?: 0.0, 0.001)
        assertEquals(2, forecast.hourly.size)
        assertEquals("2026-08-05T09:00", forecast.hourly[1].timeIso8601)
        assertEquals(8.1, forecast.hourly[1].temperatureCelsius ?: 0.0, 0.001)
        assertEquals(2, forecast.daily.size)
        assertEquals("2026-08-05", forecast.daily.first().date)
        assertEquals(12.4, forecast.daily.first().maximumTemperatureCelsius ?: 0.0, 0.001)
        assertEquals(58.0, forecast.daily[1].windGustKilometersPerHour ?: 0.0, 0.001)
    }

    @Test
    fun `parser maps wind direction, storm, snow, uv and the 700 hPa level`() {
        val forecast =
            OpenMeteoWeatherForecastParser.parse(
                body =
                    """
                    {
                      "elevation": 2390.0,
                      "current": {"wind_direction_10m": 135},
                      "hourly": {
                        "time": ["2026-08-05T08:00", "2026-08-05T09:00"],
                        "wind_direction_10m": [120, 315],
                        "uv_index": [1.2, 3.4],
                        "cape": [40, 850],
                        "cloud_cover_low": [10, 65],
                        "snow_depth": [0.93, 0.95],
                        "snowfall": [0.0, 0.28],
                        "geopotential_height_700hPa": [3004, null],
                        "temperature_700hPa": [-6.4, -7.0],
                        "wind_speed_700hPa": [35, 40],
                        "wind_direction_700hPa": [300, 310]
                      },
                      "daily": {"time": ["2026-08-05"], "snowfall_sum": [4.06]}
                    }
                    """.trimIndent(),
                location = testLocation(),
                fetchedAtEpochMillis = 5L,
            )

        assertEquals(2_390.0, forecast.modelElevationMeters ?: 0.0, 0.001)
        assertEquals(135.0, forecast.current.windDirectionDegrees ?: 0.0, 0.001)
        val first = forecast.hourly.first()
        assertEquals(120.0, first.windDirectionDegrees ?: 0.0, 0.001)
        assertEquals(1.2, first.uvIndex ?: 0.0, 0.001)
        assertEquals(40.0, first.capeJoulesPerKilogram ?: 0.0, 0.001)
        assertEquals(10.0, first.lowCloudCoverPercent ?: 0.0, 0.001)
        assertEquals(0.93, first.snowDepthMeters ?: 0.0, 0.001)
        assertEquals(3_004.0, first.upper?.heightMeters ?: 0.0, 0.001)
        assertEquals(-6.4, first.upper?.temperatureCelsius ?: 0.0, 0.001)
        assertEquals(300.0, first.upper?.windDirectionDegrees ?: 0.0, 0.001)
        assertEquals(0.28, forecast.hourly[1].snowfallCentimeters ?: 0.0, 0.001)
        assertNull(forecast.hourly[1].upper)
        assertEquals(4.06, forecast.daily.single().snowfallCentimeters ?: 0.0, 0.001)
    }

    @Test
    fun `parser treats unavailable optional fields as absent`() {
        val forecast =
            OpenMeteoWeatherForecastParser.parse(
                body = "{\"current\": {}, \"hourly\": {\"visibility\": [null]}}",
                location = testLocation(),
                fetchedAtEpochMillis = 5L,
            )

        assertNull(forecast.current.temperatureCelsius)
        assertNull(forecast.current.weatherCode)
        assertNull(forecast.modelElevationMeters)
        assertNull(forecast.hourly.firstOrNull()?.upper)
        assertNull(forecast.nextHour?.visibilityMeters)
    }

    @Test
    fun `repository reuses fresh cache and falls back to it after a failed refresh`() =
        runBlocking {
            val firstForecast = forecast(fetchedAtEpochMillis = 1_000L)
            var requestCount = 0
            var failRequests = false
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                requestCount += 1
                                if (failRequests) throw IOException("network unavailable")
                                return firstForecast
                            }
                        },
                    nowEpochMillis = { 2_000L },
                )

            val initial = repository.forecast(testLocation(), forceRefresh = false)
            val cached = repository.forecast(testLocation(), forceRefresh = false)
            failRequests = true
            val stale = repository.forecast(testLocation(), forceRefresh = true)

            assertEquals(2, requestCount)
            assertSame(firstForecast, initial.forecast)
            assertSame(firstForecast, cached.forecast)
            assertEquals(WeatherForecastSource.MEMORY_CACHE, cached.source)
            assertSame(firstForecast, stale.forecast)
            assertEquals(WeatherForecastSource.STALE_CACHE, stale.source)
        }

    @Test
    fun `repository uses a fresh persisted snapshot and exposes its history`() =
        runBlocking {
            val persisted = forecast(fetchedAtEpochMillis = 1_000L)
            val store = InMemoryWeatherForecastStore(persisted)
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation) = unexpectedNetworkCall()
                        },
                    store = store,
                    nowEpochMillis = { 2_000L },
                )

            val result = repository.forecast(testLocation(), forceRefresh = false)

            assertSame(persisted, result.forecast)
            assertEquals(WeatherForecastSource.PERSISTED_CACHE, result.source)
            assertEquals(listOf(persisted), repository.history(testLocation()))
        }

    @Test
    fun `clearing history forgets saved and in-memory forecasts`() =
        runBlocking {
            val persisted = forecast(fetchedAtEpochMillis = 1_000L)
            val live = forecast(fetchedAtEpochMillis = 1_500L)
            var requestCount = 0
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                requestCount += 1
                                return live
                            }
                        },
                    store = InMemoryWeatherForecastStore(persisted),
                    nowEpochMillis = { 2_000L },
                )
            repository.forecast(testLocation(), forceRefresh = true)

            assertTrue(repository.clearHistory())

            assertEquals(emptyList<WeatherForecast>(), repository.history())
            val reloaded = repository.forecast(testLocation(), forceRefresh = false)
            assertEquals(WeatherForecastSource.NETWORK, reloaded.source)
            assertEquals(2, requestCount)
        }

    @Test
    fun `a looked-up place name is saved with the snapshot and kept when it is refreshed`() =
        runBlocking {
            val store = InMemoryWeatherForecastStore(forecast(fetchedAtEpochMillis = 100L))
            var lookups = 0
            var requests = 0
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                requests += 1
                                return forecast(fetchedAtEpochMillis = 1_500L)
                            }
                        },
                    store = store,
                    nowEpochMillis = { 2_000L },
                )

            val first =
                repository.forecastWithPlaceName(testLocation(), forceRefresh = true) {
                    lookups += 1
                    "Cortina"
                }
            val again =
                repository.forecastWithPlaceName(testLocation(), forceRefresh = false) {
                    lookups += 1
                    "Elsewhere"
                }

            assertEquals("Cortina", first.forecast.location.placeName)
            assertEquals("Cortina", store.latestPlaceName())
            assertEquals("Cortina", again.forecast.location.placeName)
            assertEquals("a forecast without hours is fetched again", 2, requests)
            assertEquals(1, lookups)
        }

    @Test
    fun `a forecast without a found place name is returned unchanged`() =
        runBlocking {
            val live = forecast(fetchedAtEpochMillis = 1_500L)
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation) = live
                        },
                    nowEpochMillis = { 2_000L },
                )

            val load = repository.forecastWithPlaceName(testLocation(), forceRefresh = true) { null }

            assertSame(live, load.forecast)
            assertNull(load.forecast.location.placeName)
        }

    @Test
    fun `repository refreshes a legacy snapshot when planned weather needs hourly data`() =
        runBlocking {
            val legacySnapshot = forecast(fetchedAtEpochMillis = 1_000L)
            val hourlySnapshot =
                legacySnapshot.copy(
                    hourly =
                        listOf(
                            WeatherHourlyOutlook(
                                precipitationProbabilityPercent = 20.0,
                                precipitationMillimeters = 0.0,
                                weatherCode = 2,
                                windSpeedKilometersPerHour = 12.0,
                                windGustKilometersPerHour = 24.0,
                                visibilityMeters = 10_000.0,
                                freezingLevelHeightMeters = 2_500.0,
                                timeIso8601 = "2026-08-05T08:00",
                            ),
                        ),
                )
            var requestCount = 0
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                requestCount += 1
                                return hourlySnapshot
                            }
                        },
                    store = InMemoryWeatherForecastStore(legacySnapshot),
                    nowEpochMillis = { 2_000L },
                )

            val result = repository.forecast(testLocation(), forceRefresh = false, requireHourlyForecast = true)

            assertEquals(1, requestCount)
            assertSame(hourlySnapshot, result.forecast)
        }

    @Test
    fun `repository still returns live weather when local cache cannot be read or written`() =
        runBlocking {
            val liveForecast = forecast(fetchedAtEpochMillis = 1_000L)
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation) = liveForecast
                        },
                    store =
                        object : WeatherForecastStore {
                            @Suppress("MaxLineLength")
                            override suspend fun latest(location: WeatherForecastLocation): WeatherForecast? = error("Unreadable cache")

                            @Suppress("MaxLineLength")
                            override suspend fun history(location: WeatherForecastLocation): List<WeatherForecast> = error("Unreadable cache")

                            override suspend fun history(): List<WeatherForecast> = error("Unreadable cache")

                            override suspend fun record(forecast: WeatherForecast) {
                                error("Unwritable cache")
                            }

                            override suspend fun clear() {
                                error("Unwritable cache")
                            }
                        },
                    nowEpochMillis = { 2_000L },
                )

            val result = repository.forecast(testLocation(), forceRefresh = false)

            assertSame(liveForecast, result.forecast)
            assertEquals(WeatherForecastSource.NETWORK, result.source)
            assertEquals(emptyList<WeatherForecast>(), repository.history(testLocation()))
            assertFalse(repository.clearHistory())
        }

    private fun testLocation(): WeatherForecastLocation =
        WeatherForecastLocation(
            latitude = 46.5,
            longitude = 11.9,
            elevationMeters = 2_400.0,
            label = "Route start",
        )

    private fun forecast(fetchedAtEpochMillis: Long): WeatherForecast =
        WeatherForecast(
            location = testLocation(),
            fetchedAtEpochMillis = fetchedAtEpochMillis,
            current =
                WeatherCurrentConditions(
                    temperatureCelsius = 6.0,
                    apparentTemperatureCelsius = 4.0,
                    weatherCode = 2,
                    windSpeedKilometersPerHour = 12.0,
                    windGustKilometersPerHour = 24.0,
                ),
            nextHour = null,
        )

    private class InMemoryWeatherForecastStore(
        initial: WeatherForecast,
    ) : WeatherForecastStore {
        private val snapshots = mutableListOf(initial)

        override suspend fun latest(location: WeatherForecastLocation) = matching(location).firstOrNull()

        override suspend fun history(location: WeatherForecastLocation) = matching(location)

        override suspend fun record(forecast: WeatherForecast) {
            snapshots.removeAll { snapshot -> snapshot.fetchedAtEpochMillis == forecast.fetchedAtEpochMillis }
            snapshots.add(0, forecast)
        }

        override suspend fun history() = snapshots.toList()

        override suspend fun clear() = snapshots.clear()

        private fun matching(location: WeatherForecastLocation) = snapshots.filter { it.location == location }
    }

    private fun unexpectedNetworkCall(): Nothing = error("Network should not be used.")

    private suspend fun InMemoryWeatherForecastStore.latestPlaceName(): String? {
        val latest = history().first()
        return latest.location.placeName
    }
}
