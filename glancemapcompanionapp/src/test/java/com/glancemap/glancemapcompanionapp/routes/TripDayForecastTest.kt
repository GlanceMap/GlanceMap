package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastStore
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class TripDayForecastTest {
    private val start = WeatherForecastLocation(45.9, 6.9, 1_200.0, "Day 1 start")
    private var now = 10_000_000L
    private var requests = 0
    private var networkUp = true
    private var online = true
    private val saved = mutableListOf<WeatherForecast>()

    private val repository =
        WeatherForecastRepository(
            provider =
                object : WeatherForecastProvider {
                    override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                        requests++
                        if (!networkUp) throw IOException("offline")
                        return forecastAt(now)
                    }
                },
            store =
                object : WeatherForecastStore {
                    override suspend fun latest(location: WeatherForecastLocation) = saved.lastOrNull()

                    override suspend fun history(location: WeatherForecastLocation) = saved.toList()

                    override suspend fun history() = saved.toList()

                    override suspend fun record(forecast: WeatherForecast) {
                        saved += forecast
                    }

                    override suspend fun clear() = saved.clear()
                },
            nowEpochMillis = { now },
            captureLog = {},
            isOnline = { online },
        )

    @Test
    fun `opening a day offline shows the old saved forecast without asking the network`() =
        runBlocking {
            saved += forecastAt(now - TWO_HOURS)
            networkUp = false
            online = false

            val load = repository.tripDayForecast(start, forceRefresh = false)

            assertEquals(WeatherForecastSource.STALE_CACHE, load.source)
            assertEquals(0, requests)
        }

    @Test
    fun `opening a day online asks again only for an old forecast`() =
        runBlocking {
            saved += forecastAt(now - 60_000L)
            assertEquals(
                WeatherForecastSource.PERSISTED_CACHE,
                repository.tripDayForecast(start, forceRefresh = false).source,
            )
            assertEquals(0, requests)

            now += TWO_HOURS
            assertEquals(
                WeatherForecastSource.NETWORK,
                repository.tripDayForecast(start, forceRefresh = false).source,
            )
            assertEquals(1, requests)
        }

    @Test
    fun `refresh always asks and keeps the saved forecast when the network fails`() =
        runBlocking {
            saved += forecastAt(now - 60_000L)
            networkUp = false
            online = false

            val load = repository.tripDayForecast(start, forceRefresh = true)

            assertEquals(1, requests)
            assertEquals(WeatherForecastSource.STALE_CACHE, load.source)
        }

    private fun forecastAt(fetchedAt: Long) =
        WeatherForecast(
            location = start,
            fetchedAtEpochMillis = fetchedAt,
            current = WeatherCurrentConditions(null, null, null, null, null),
            nextHour = null,
            hourly = listOf(HOUR),
        )

    private companion object {
        const val TWO_HOURS = 2L * 60L * 60L * 1_000L
        val HOUR = WeatherHourlyOutlook(null, null, null, null, null, null, null, timeIso8601 = "2026-12-13T09:00")
    }
}
