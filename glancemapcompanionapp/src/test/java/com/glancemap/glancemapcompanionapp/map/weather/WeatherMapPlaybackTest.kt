package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGraphPlayback
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherMapPlaybackTest {
    @Test
    fun theWeatherFollowsPlaybackInFiveMinuteStepsOfTheWalk() {
        val departure = 1_000_000L

        assertEquals(departure, playbackAt(0.0).weatherMapMoment(departure))
        assertEquals(departure, playbackAt(299.9).weatherMapMoment(departure))
        assertEquals(departure + 300, playbackAt(300.0).weatherMapMoment(departure))
        assertEquals(departure + 7_200, playbackAt(7_260.0).weatherMapMoment(departure))
    }

    private fun playbackAt(plannedSeconds: Double) =
        object : PhoneHikeGraphPlayback {
            override val cursorSeconds = plannedSeconds

            override fun seek(plannedSeconds: Double) = Unit
        }
}
