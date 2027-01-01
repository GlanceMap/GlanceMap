package com.glancemap.glancemapcompanionapp.livehike

import com.glancemap.shared.transfer.ActiveHikeDashboard
import com.glancemap.shared.transfer.ActiveHikeMetricValue
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Live Watch must not lose tiles, and shift its pages, when one update lacks a sensor reading. */
class PhoneRecordingMetricLayoutTest {
    @Test
    fun `a metric read earlier in the recording keeps its tile when an update has no reading`() {
        val withReadings = update("a", 1_000L, withSensors = true)
        val withoutReadings = update("a", 8_000L, withSensors = false)

        val first = withReadings.keepingRecordingMetricsOf(null)
        val second = withoutReadings.keepingRecordingMetricsOf(first)

        assertEquals(pagesOf(first), pagesOf(second))
        assertTrue("max_heart_rate" in pagesOf(second).flatten())
        assertTrue("barometric_pressure" in pagesOf(second).flatten())
    }

    @Test
    fun `a new recording or another watch starts without the earlier tiles`() {
        val earlier = update("a", 1_000L, withSensors = true).keepingRecordingMetricsOf(null)
        val idle = update("a", 2_000L, withSensors = false, phase = ActiveHikePhase.IDLE)
        val next = update("a", 3_000L, withSensors = false)

        val afterIdle = next.keepingRecordingMetricsOf(idle.keepingRecordingMetricsOf(earlier))
        val otherWatch = update("b", 3_000L, withSensors = false).keepingRecordingMetricsOf(earlier)

        assertEquals(setOf("distance", "duration", "calories"), afterIdle.recordingMetricIds)
        assertEquals(setOf("distance", "duration", "calories"), otherWatch.recordingMetricIds)
    }

    private fun pagesOf(update: PhoneActiveHikeSnapshot): List<List<String>> {
        val dashboard = update.snapshot.dashboard!!
        return liveRecordingMetricPages(dashboard.recordingPages, dashboard.recordingValues, update.recordingMetricIds)
    }

    private fun update(
        node: String,
        at: Long,
        withSensors: Boolean,
        phase: ActiveHikePhase = ActiveHikePhase.RECORDING,
    ) = PhoneActiveHikeSnapshot(
        sourceNodeId = node,
        snapshot =
            ActiveHikeSnapshot(
                phase = phase,
                routeId = null,
                routeTitle = null,
                distanceFromStartMeters = null,
                distanceRemainingMeters = null,
                progressFraction = null,
                estimatedRemainingSeconds = null,
                remainingAscentMeters = null,
                remainingDescentMeters = null,
                offRoute = false,
                recordedAtEpochMillis = at,
                dashboard =
                    ActiveHikeDashboard(
                        activityProfile = "HIKE",
                        recording = ActiveHikeRecordingState.RUNNING.takeIf { phase == ActiveHikePhase.RECORDING },
                        recordingPages = listOf(listOf("distance", "duration"), listOf("heart_rate", "average_speed")),
                        guidancePages = emptyList(),
                        recordingValues =
                            mapOf(
                                "distance" to ActiveHikeMetricValue(0.0),
                                "duration" to ActiveHikeMetricValue(30.0),
                                "heart_rate" to ActiveHikeMetricValue(62.0.takeIf { withSensors }),
                                "average_speed" to ActiveHikeMetricValue(null),
                                "max_heart_rate" to ActiveHikeMetricValue(66.0.takeIf { withSensors }),
                                "barometric_pressure" to ActiveHikeMetricValue(1_016.3.takeIf { withSensors }),
                                "calories" to ActiveHikeMetricValue(0.0),
                            ).filterKeys { phase == ActiveHikePhase.RECORDING },
                    ),
            ),
        receivedAtEpochMillis = at,
    )
}
