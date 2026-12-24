package com.glancemap.glancemapwearos.presentation.features.recording.dashboard

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.recording.RecordedTracePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingDashboardStatisticsFlowTest {
    @Test
    fun aLongBuildIsFollowedByARestAndThenOnlyTheNewestPoints() =
        runTest {
            val clock = TestTimeSource()
            val built = mutableListOf<RecordingDashboardStatisticsInputs>()
            val shown = MutableStateFlow(inputs())
            val first = shown.value
            backgroundScope.launch {
                shown
                    .recordingDashboardStatistics(
                        dispatcher = StandardTestDispatcher(testScheduler),
                        build = {
                            built += it
                            clock += 200.milliseconds
                            RecordingDashboardStatistics.NOT_READY
                        },
                        timeSource = clock,
                    ).collect {}
            }
            runCurrent()
            assertEquals(listOf(first), built)

            shown.value = inputs()
            advanceTimeBy(1_000)
            val newest = inputs()
            shown.value = newest
            advanceTimeBy(700)
            assertEquals(listOf(first), built)

            advanceTimeBy(200)
            runCurrent()
            assertEquals(listOf(first, newest), built)
        }

    @Test
    fun inputsAreTheSameOnlyForTheSameListAndSettings() {
        val points = mutableListOf<RecordedTracePoint>()
        assertEquals(inputs(points), inputs(points))
        assertNotEquals(inputs(points), inputs(mutableListOf()))
        assertNotEquals(inputs(points), inputs(points, userWeightKg = 90f))
    }

    private fun inputs(
        points: List<RecordedTracePoint> = mutableListOf(),
        userWeightKg: Float = 70f,
    ) = RecordingDashboardStatisticsInputs(
        points = points,
        userWeightKg = userWeightKg,
        backpackWeightKg = 5f,
        bikeWeightKg = 12f,
        activityProfile = SettingsRepository.DEFAULT_ACTIVITY_PROFILE,
    )
}
