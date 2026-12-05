package com.glancemap.glancemapcompanionapp.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.SocketTimeoutException

class WeatherForecastCaptureTest {
    private val location = WeatherForecastLocation(45.9, 6.9, null, "Point")
    private val lines = mutableListOf<String>()
    private var clock = 0L
    private var failure: Exception? = null

    private val repository =
        WeatherForecastRepository(
            provider =
                object : WeatherForecastProvider {
                    override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                        clock += 1_250L
                        failure?.let { throw it }
                        return emptyForecast(location)
                    }
                },
            nowEpochMillis = { 2_000L },
            elapsedMillis = { clock },
            captureLog = { lines += it },
        )

    @Test
    fun `network, cache and stale cache each log their source and the request time`() =
        runBlocking {
            repository.forecast(location, forceRefresh = false)
            repository.forecast(location, forceRefresh = false)
            failure = SocketTimeoutException("timeout")
            repository.forecast(location, forceRefresh = true)

            assertEquals(
                listOf(
                    "event=forecast source=network duration_ms=1250",
                    "event=forecast source=memory_cache",
                    "event=forecast source=stale_cache duration_ms=1250 reason=timeout",
                ),
                lines,
            )
        }

    @Test
    fun `a failure without any cached forecast logs the reason and still throws`() {
        failure = SocketTimeoutException("timeout")

        assertThrows(SocketTimeoutException::class.java) {
            runBlocking { repository.forecast(location, forceRefresh = false) }
        }
        assertEquals(listOf("event=forecast source=failed duration_ms=1250 reason=timeout"), lines)
    }

    @Test
    fun `waiting for a place name logs how long the forecast waited`() =
        runBlocking {
            repository.forecastWithPlaceName(location, forceRefresh = false) {
                clock += 400L
                "Chamonix"
            }

            assertEquals("event=place_name_wait outcome=found duration_ms=400", lines.last())
        }

    private fun emptyForecast(location: WeatherForecastLocation) =
        WeatherForecast(
            location = location,
            fetchedAtEpochMillis = 1_500L,
            current = WeatherCurrentConditions(null, null, null, null, null),
            nextHour = null,
        )
}
