package com.glancemap.glancemapcompanionapp.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherForecastSavedNearTest {
    private val tripStart = WeatherForecastLocation(45.9000, 6.9000, 1_200.0, "Day 1 start")
    private var now = 100_000L
    private var requests = 0
    private var historyReads = 0
    private val saved = mutableListOf<WeatherForecast>()

    private val store =
        object : WeatherForecastStore {
            override suspend fun latest(location: WeatherForecastLocation): WeatherForecast? = null

            override suspend fun history(location: WeatherForecastLocation) = emptyList<WeatherForecast>()

            override suspend fun history(): List<WeatherForecast> = saved.also { historyReads++ }

            override suspend fun record(forecast: WeatherForecast) {
                saved += forecast
            }

            override suspend fun clear() = saved.clear()
        }

    private val repository =
        WeatherForecastRepository(
            provider =
                object : WeatherForecastProvider {
                    override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                        requests++
                        return forecastAt(location, fetchedAt = now)
                    }
                },
            store = store,
            nowEpochMillis = { now },
            captureLog = {},
        )

    @Test
    fun `a trip point's saved forecast serves the Activity's point a few metres away without a request`() =
        runBlocking {
            saved += forecastAt(tripStart, fetchedAt = now - 60_000L)
            val activityStart = WeatherForecastLocation(45.9004, 6.9003, 1_212.0, "Route forecast")

            val load = repository.savedNear(activityStart)

            assertEquals(tripStart, load?.forecast?.location)
            assertEquals(WeatherForecastSource.PERSISTED_CACHE, load?.source)
            assertEquals(0, requests)
        }

    @Test
    fun `an old saved forecast is offered as stale`() =
        runBlocking {
            saved += forecastAt(tripStart, fetchedAt = now)
            now += 31L * 60L * 1_000L

            assertEquals(WeatherForecastSource.STALE_CACHE, repository.savedNear(tripStart)?.source)
        }

    @Test
    fun `the newest of several nearby forecasts wins`() =
        runBlocking {
            saved += forecastAt(tripStart, fetchedAt = 1_000L)
            saved += forecastAt(tripStart.copy(latitude = 45.9001), fetchedAt = 2_000L)

            assertEquals(2_000L, repository.savedNear(tripStart)?.forecast?.fetchedAtEpochMillis)
        }

    @Test
    fun `nothing is offered for a point too far, too high or without hourly data`() =
        runBlocking {
            saved += forecastAt(tripStart.copy(latitude = 45.9040), fetchedAt = now)
            saved += forecastAt(tripStart.copy(elevationMeters = 1_260.0), fetchedAt = now)
            saved += forecastAt(tripStart, fetchedAt = now).copy(hourly = emptyList())

            assertNull(repository.savedNear(tripStart))
            assertEquals(0, requests)
        }

    @Test
    fun `one preview reads the saved history once for all its points, with the same results`() =
        runBlocking {
            saved += forecastAt(tripStart, fetchedAt = now - 60_000L)
            saved += forecastAt(tripStart.copy(latitude = 45.9100), fetchedAt = now - 30_000L)
            val points =
                listOf(
                    tripStart.copy(label = "Route forecast"),
                    tripStart.copy(latitude = 45.9101, label = "Route forecast"),
                    tripStart.copy(latitude = 46.5, label = "Route forecast"),
                )
            val oneByOne = points.map { repository.savedNear(it) }
            historyReads = 0

            val reader = repository.savedNearReader()
            val shared = points.map { reader(it) }

            assertEquals(oneByOne, shared)
            assertEquals(1, historyReads)
            assertNull(shared[2])
        }

    @Test
    fun `nearness allows a few hundred metres and a small height gap`() {
        assertTrue(tripStart.isNear(tripStart.copy(latitude = 45.9020, elevationMeters = 1_225.0)))
        assertFalse(tripStart.isNear(tripStart.copy(latitude = 45.9030)))
        assertFalse(tripStart.isNear(tripStart.copy(elevationMeters = 1_240.0)))
        assertTrue(tripStart.isNear(tripStart.copy(elevationMeters = null)))
    }

    private fun forecastAt(
        location: WeatherForecastLocation,
        fetchedAt: Long,
    ) = WeatherForecast(
        location = location,
        fetchedAtEpochMillis = fetchedAt,
        current = WeatherCurrentConditions(null, null, null, null, null),
        nextHour = null,
        hourly =
            listOf(WeatherHourlyOutlook(null, null, null, null, null, null, null, timeIso8601 = "2026-12-07T09:00")),
    )
}
