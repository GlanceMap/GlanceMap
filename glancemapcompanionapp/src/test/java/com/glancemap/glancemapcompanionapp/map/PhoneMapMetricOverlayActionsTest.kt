package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.overlays.phoneMapMetricOverlayActions
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class PhoneMapMetricOverlayActionsTest {
    @Test
    fun metricActionsUseCurrentSettingsAndPreserveUnrelatedChoices() {
        val measurement =
            mutableStateOf<PhoneMapDistanceMeasurement?>(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(46.0, 6.0), PhoneMapCoordinate(46.1, 6.1)),
            )
        val settings = mutableStateOf(PhoneMapSettings(distanceMeasurementEnabled = true, liveRoutingEnabled = true))
        val saved = mutableListOf<PhoneMapSettings>()
        val actions =
            phoneMapMetricOverlayActions(
                scope = CoroutineScope(EmptyCoroutineContext),
                measurement = measurement,
                settings = settings,
                saveSettings = {
                    saved.add(it)
                    it
                },
            )
        settings.value = settings.value.copy(gpsAccuracyCircleEnabled = true)
        actions.onTurnOffMeasurement()
        assertFalse(settings.value.distanceMeasurementEnabled)
        assertTrue(settings.value.liveRoutingEnabled)
        assertTrue(settings.value.gpsAccuracyCircleEnabled)
        actions.onCloseLiveRoute()
        assertFalse(settings.value.liveRoutingEnabled)
        assertTrue(settings.value.gpsAccuracyCircleEnabled)
        assertEquals(listOf(settings.value.copy(liveRoutingEnabled = true), settings.value), saved)
        actions.onClearMeasurement()
        assertNull(measurement.value)
    }
}
