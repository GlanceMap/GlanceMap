package com.glancemap.glancemapcompanionapp.map.weather

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class WeatherMapControllerTest {
    private val start = TEST_START_SECONDS
    private val target = WeatherMapTarget(WeatherMapArea(47.02, 11.02, 47.04, 11.04), start, start + 3_600)
    private var now = start * 1_000L
    private val store = MemoryStore()
    private val requests = mutableListOf<WeatherMapRequest>()
    private var reply: suspend (WeatherMapRequest) -> WeatherMapForecast = { dry(now) }
    private val controller =
        WeatherMapController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            provider = { request ->
                requests += request
                reply(request)
            },
            store = store,
            nowEpochMillis = { now },
        )
    private val state get() = controller.state.value

    @Test
    fun `the first look asks once, saves the forecast and then reuses it`() {
        controller.show(target)
        controller.hide()
        controller.show(target)

        assertEquals(1, requests.size)
        assertEquals(1, store.saved.size)
        assertEquals(now, state.forecast?.fetchedAtEpochMillis)
        assertFalse(state.loading)
    }

    @Test
    fun `a fresh saved forecast shows without a request`() {
        store.saved += dry(now - 60_000)

        controller.show(target)

        assertTrue(requests.isEmpty())
        assertEquals(now - 60_000, state.forecast?.fetchedAtEpochMillis)
    }

    @Test
    fun `without a connection the old saved forecast stays, with the failure`() {
        store.saved += dry(now - 7_200_000)
        reply = { throw IOException("offline") }

        controller.show(target)

        assertEquals(now - 7_200_000, state.forecast?.fetchedAtEpochMillis)
        assertEquals(WeatherMapFailure.UNAVAILABLE, state.failure)
        assertFalse(state.loading)
    }

    @Test
    fun `an old saved forecast shows while the new one loads`() {
        store.saved += dry(now - 7_200_000)
        val pending = CompletableDeferred<WeatherMapForecast>()
        reply = { pending.await() }

        controller.show(target)
        assertEquals(now - 7_200_000, state.forecast?.fetchedAtEpochMillis)
        assertTrue(state.loading)

        pending.complete(dry(now))
        assertEquals(now, state.forecast?.fetchedAtEpochMillis)
        assertFalse(state.loading)
    }

    @Test
    fun `another area never keeps the last one's weather`() {
        controller.show(target)
        reply = { throw IOException("offline") }

        controller.show(target.copy(bounds = WeatherMapArea(45.0, 7.0, 45.1, 7.1)))

        assertNull(state.forecast)
        assertEquals(WeatherMapFailure.UNAVAILABLE, state.failure)
    }

    @Test
    fun `a reply for something no longer shown is dropped`() {
        val pending = CompletableDeferred<WeatherMapForecast>()
        reply = { pending.await() }
        controller.show(target)
        controller.hide()

        pending.complete(dry(now))

        assertNull(state.forecast)
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun `refresh asks again even while the forecast is fresh`() {
        controller.show(target)
        now += 60_000
        controller.refresh(target)

        assertEquals(2, requests.size)
        assertEquals(now, state.forecast?.fetchedAtEpochMillis)
    }

    @Test
    fun `a broken store does not hide live weather`() {
        store.broken = true

        controller.show(target)

        assertEquals(now, state.forecast?.fetchedAtEpochMillis)
        assertNull(state.failure)
    }

    @Test
    fun `a new area forgets the chosen time`() {
        controller.show(target)
        controller.pickTime(start + 900)
        controller.show(target)
        assertEquals(start + 900, state.pickedEpochSeconds)

        controller.show(target.copy(bounds = WeatherMapArea(45.0, 7.0, 45.1, 7.1)))
        assertNull(state.pickedEpochSeconds)
    }

    @Test
    fun `soon is asked in quarter hours, later or longer by the hour, and too far not at all`() {
        val day = 24 * 3_600L

        assertEquals(WEATHER_MAP_QUARTER_SECONDS, planned(start, start + 3_600).stepSeconds)
        assertEquals(WEATHER_MAP_HOUR_SECONDS, planned(start + 3 * day, start + 3 * day + 3_600).stepSeconds)
        assertEquals(WEATHER_MAP_HOUR_SECONDS, planned(start, start + 30 * 3_600).stepSeconds)
        assertEquals(start + 9 * day, planned(start + 8 * day, start + 12 * day).endEpochSeconds)
        assertEquals(
            WeatherMapRequestPlan.Refused(WeatherMapFailure.TOO_FAR_AHEAD),
            weatherMapRequest(WeatherMapTarget(target.bounds, start + 12 * day, start + 13 * day), start),
        )
        assertEquals(
            WeatherMapRequestPlan.Refused(WeatherMapFailure.AREA),
            weatherMapRequest(target.copy(bounds = WeatherMapArea(0.0, 179.9, 0.1, 180.0)), start),
        )
    }

    private fun planned(
        from: Long,
        until: Long,
    ): WeatherMapRequest {
        val plan = weatherMapRequest(target.copy(startEpochSeconds = from, endEpochSeconds = until), start)
        return (plan as WeatherMapRequestPlan.Ready).request
    }

    private fun dry(fetchedAt: Long): WeatherMapForecast {
        val condition = WeatherMapCondition.DRY
        return testForecast(fetchedAtEpochMillis = fetchedAt) { _, _, _ -> condition }
    }

    private class MemoryStore : WeatherMapForecastStore {
        val saved = mutableListOf<WeatherMapForecast>()
        var broken = false

        override suspend fun newest(
            area: WeatherMapArea,
            startEpochSeconds: Long,
            endEpochSeconds: Long,
        ): WeatherMapForecast? {
            if (broken) throw IOException("broken")
            return saved
                .filter { it.reaches(area, startEpochSeconds, endEpochSeconds) }
                .maxByOrNull { it.fetchedAtEpochMillis }
        }

        override suspend fun save(forecast: WeatherMapForecast) {
            if (broken) throw IOException("broken")
            saved += forecast
        }
    }
}
