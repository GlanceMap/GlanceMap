package com.glancemap.glancemapcompanionapp.livehike

import com.glancemap.shared.transfer.ActiveHikeMetricValue
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchDashboardTileTest {
    @Test
    fun `the phone shows the dashboard tiles first and then every other metric the watch reports`() {
        val pages = listOf(listOf("distance", "duration"), listOf("heart_rate", "future_metric"))
        val values =
            mapOf(
                "distance" to ActiveHikeMetricValue(1_200.0),
                "duration" to ActiveHikeMetricValue(900.0),
                "heart_rate" to ActiveHikeMetricValue(null),
                "current_elevation" to ActiveHikeMetricValue(1_840.0),
                "calories" to ActiveHikeMetricValue(310.0),
                "power" to ActiveHikeMetricValue(null),
                "future_metric" to ActiveHikeMetricValue(3.0),
            )

        assertEquals(
            listOf(listOf("distance", "duration", "heart_rate", "current_elevation"), listOf("calories")),
            liveRecordingMetricPages(pages, values),
        )
    }

    @Test
    fun `an older watch that sends only its dashboard values shows just its dashboard tiles`() {
        val pages = listOf(listOf("distance", "elevation_gain"))
        val values =
            mapOf(
                "distance" to ActiveHikeMetricValue(1_200.0),
                "elevation_gain" to ActiveHikeMetricValue(40.0),
            )

        assertEquals(pages, liveRecordingMetricPages(pages, values))
    }

    @Test
    fun `pages keep the watch order and skip ids from a newer watch app`() {
        val pages =
            dashboardPages(listOf(listOf("distance", "future_metric", "duration"), listOf("future_metric"))) { id ->
                id.takeUnless { it == "future_metric" }
            }

        assertEquals(listOf(listOf("distance", "duration")), pages)
    }

    @Test
    fun `time tiles keep counting between updates while the recording runs`() {
        val values = mapOf("duration" to ActiveHikeMetricValue(100.0), "total_time" to ActiveHikeMetricValue(120.0))

        val running = tickedRecordingValues(values, ActiveHikeRecordingState.RUNNING, 4.0)
        val paused = tickedRecordingValues(values, ActiveHikeRecordingState.PAUSED, 4.0)

        assertEquals(104.0, running["duration"]?.value)
        assertEquals(124.0, running["total_time"]?.value)
        assertEquals(100.0, paused["duration"]?.value)
        assertEquals(124.0, paused["total_time"]?.value)
        assertEquals(values, tickedRecordingValues(values, null, 4.0))
    }

    @Test
    fun `counting stops a minute after the last update`() {
        assertEquals(0.0, elapsedSinceUpdateSeconds(10_000L, 9_000L), 0.0)
        assertEquals(5.0, elapsedSinceUpdateSeconds(10_000L, 15_000L), 0.0)
        assertEquals(60.0, elapsedSinceUpdateSeconds(10_000L, 600_000L), 0.0)
    }
}
