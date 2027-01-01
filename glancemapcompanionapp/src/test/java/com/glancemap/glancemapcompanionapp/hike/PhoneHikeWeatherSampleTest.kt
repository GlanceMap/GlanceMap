package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLoad
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class PhoneHikeWeatherSampleTest {
    private val positions = (0..3).map { position(it) }

    @Test
    fun keepsRouteOrderAndMarksStaleForecasts() =
        runBlocking {
            val requested = mutableListOf<WeatherForecastLocation>()
            val samples =
                fetchPhoneHikeWeatherSamples(positions) { location ->
                    synchronized(requested) { requested += location }
                    val stale = location.longitude == 12.0
                    WeatherForecastLoad(
                        forecast(location),
                        if (stale) WeatherForecastSource.STALE_CACHE else WeatherForecastSource.NETWORK,
                    )
                }
            assertEquals(listOf(0, 1, 2, 3), samples.map(PhoneHikeWeatherSample::segmentIndex))
            assertEquals(listOf(false, true, false, false), samples.map(PhoneHikeWeatherSample::stale))
            val first = requested.single { it.longitude == 11.0 }
            assertEquals(WeatherForecastLocation(46.0, 11.0, 1_000.0, "Route forecast"), first)
        }

    @Test
    fun failedPositionsAreLeftOutAndRunTwoAtATime() =
        runBlocking {
            val running = AtomicInteger()
            val peak = AtomicInteger()
            val samples =
                fetchPhoneHikeWeatherSamples(positions) { location ->
                    peak.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                    delay(20)
                    running.decrementAndGet()
                    if (location.longitude == 13.0) throw IOException("offline")
                    WeatherForecastLoad(forecast(location), WeatherForecastSource.NETWORK)
                }
            assertEquals(listOf(0, 1, 3), samples.map(PhoneHikeWeatherSample::segmentIndex))
            assertEquals(2, peak.get())
        }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotTreatedAsAFailedPosition() {
        runBlocking {
            fetchPhoneHikeWeatherSamples(positions) { throw CancellationException("stopped") }
        }
    }

    @Test
    fun partialMessageOnlyWhenSomePositionsFailed() {
        assertEquals(R.string.hike_weather_partial, phoneHikeWeatherLoadedMessage(3, 4))
        assertNull(phoneHikeWeatherLoadedMessage(4, 4))
    }

    private fun position(index: Int) =
        PhoneHikePosition(
            index,
            0.5,
            GeoPoint(46.0, 11.0 + index),
            index * 1_000.0,
            index * 600.0,
            1_000.0,
            null,
            null,
        )

    private fun forecast(location: WeatherForecastLocation) =
        WeatherForecast(
            location,
            0L,
            WeatherCurrentConditions(null, null, null, null, null),
            null,
        )
}
