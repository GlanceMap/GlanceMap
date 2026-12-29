package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherMapWalkTargetTest {
    private val bounds = WeatherMapArea(47.0, 11.0, 47.1, 11.1)
    private val now = TEST_START_SECONDS

    @Test
    fun `a walk today shows the weather from now until an hour after it`() {
        val target = weatherMapWalkTarget(bounds, now + 2 * HOUR, now + 6 * HOUR, now)

        assertEquals(now, target.startEpochSeconds)
        assertEquals(now + 7 * HOUR, target.endEpochSeconds)
        assertEquals(bounds, target.bounds)
        assertNull("the map's zoom does not size a walk's area", target.view)
    }

    @Test
    fun `a walk under way starts now, not at its departure`() {
        assertEquals(now, weatherMapWalkTarget(bounds, now - 2 * HOUR, now + HOUR, now).startEpochSeconds)
    }

    @Test
    fun `a walk on a later day starts an hour before it`() {
        val target = weatherMapWalkTarget(bounds, now + 30 * HOUR, now + 35 * HOUR, now)

        assertEquals(now + 29 * HOUR, target.startEpochSeconds)
        assertEquals(now + 36 * HOUR, target.endEpochSeconds)
    }

    @Test
    fun `without a walk the middle of the map shows the next twelve hours`() {
        val view = WeatherMapSpan(60_000.0, 30_000.0)
        val target = weatherMapPlaceTarget(GeoPoint(47.0, 11.0), now, view)

        assertEquals(12 * HOUR, target.endEpochSeconds - target.startEpochSeconds)
        assertEquals(WeatherMapArea(47.0, 11.0, 47.0, 11.0), target.bounds)
        assertEquals(view, target.view)
    }

    private companion object {
        const val HOUR = 3_600L
    }
}
