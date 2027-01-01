package com.glancemap.glancemapwearos.core.service.location.service

import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import com.glancemap.glancemapwearos.core.service.location.policy.NavigationRuntimeDemandReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingNoFixBackoffControllerTest {
    private var source = LocationSourceMode.WATCH_GPS
    private var requests = 0

    @Test
    fun slowsAfterFiveMinutesAndAFixRestoresTheNormalRate() =
        runTest {
            val controller = controller()
            controller.onRuntimeReasonChanged(IDLE, RECORDING)
            assertEquals(1_000L, controller.requestIntervalMs(1_000L))

            advanceTimeBy(RECORDING_NO_FIX_BACKOFF_AFTER_MS)
            runCurrent()
            assertEquals(1, requests)
            assertEquals(RECORDING_NO_FIX_BACKOFF_GPS_INTERVAL_MS, controller.requestIntervalMs(1_000L))

            controller.onFixAccepted()
            assertEquals(2, requests)
            assertEquals(1_000L, controller.requestIntervalMs(1_000L))
            controller.onRuntimeReasonChanged(RECORDING, IDLE)
        }

    @Test
    fun aSourceChangeGivesTheNewSourceAFullSearch() =
        runTest {
            source = LocationSourceMode.AUTO_FUSED
            val controller = controller()
            controller.onRuntimeReasonChanged(IDLE, RECORDING)
            advanceTimeBy(RECORDING_NO_FIX_BACKOFF_AFTER_MS)
            runCurrent()

            source = LocationSourceMode.WATCH_GPS
            assertEquals(1_000L, controller.requestIntervalMs(1_000L))
            advanceTimeBy(RECORDING_NO_FIX_BACKOFF_AFTER_MS)
            runCurrent()
            assertEquals(RECORDING_NO_FIX_BACKOFF_GPS_INTERVAL_MS, controller.requestIntervalMs(1_000L))
            controller.onRuntimeReasonChanged(RECORDING, IDLE)
        }

    @Test
    fun stoppingTheRecordingCancelsTheCheck() =
        runTest {
            val controller = controller()
            controller.onRuntimeReasonChanged(IDLE, RECORDING)
            controller.onRuntimeReasonChanged(RECORDING, IDLE)

            advanceTimeBy(2 * RECORDING_NO_FIX_BACKOFF_AFTER_MS)
            runCurrent()

            assertEquals(0, requests)
            assertEquals(1_000L, controller.requestIntervalMs(1_000L))
        }

    private fun TestScope.controller() =
        RecordingNoFixBackoffController(
            scope = this,
            conditions = { RecordingNoFixConditions(RECORDING, LocationScreenState.SCREEN_OFF, source) },
            lastAcceptedFixAtElapsedMs = { 0L },
            requestLocationUpdate = { requests += 1 },
            elapsedRealtimeMs = { START_MS + currentTime },
        )

    private companion object {
        const val START_MS = 1_000_000L
        const val IDLE = "idle"
        const val RECORDING = NavigationRuntimeDemandReason.RECORDING
    }
}
