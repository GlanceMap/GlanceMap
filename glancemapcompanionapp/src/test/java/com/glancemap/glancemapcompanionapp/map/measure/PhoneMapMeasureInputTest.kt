package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapMeasureInputTest {
    private val settings = mutableStateOf(PhoneMapSettings(distanceMeasurementEnabled = true))
    private val measurement = mutableStateOf<PhoneMapDistanceMeasurement?>(null)
    private val input = PhoneMapMeasureInput(settings, measurement)
    private val a = PhoneMapCoordinate(46.0, 6.0)
    private val b = PhoneMapCoordinate(46.1, 6.1)

    @Test
    fun gesturesPlaceMoveAndClearTheSharedMeasurement() {
        input.place(a, b)
        assertEquals(PhoneMapDistanceMeasurement(a, b), measurement.value)
        val moved = PhoneMapCoordinate(46.2, 6.2)
        input.movePoint(1, moved)
        assertEquals(PhoneMapDistanceMeasurement(a, moved), measurement.value)
        input.clear()
        assertNull(measurement.value)
    }

    @Test
    fun nothingIsPlacedOrMovedWhileMeasureIsOff() {
        input.place(a, b)
        settings.value = PhoneMapSettings(distanceMeasurementEnabled = false)
        input.movePoint(0, b)
        assertEquals(PhoneMapDistanceMeasurement(a, b), measurement.value)
        measurement.value = null
        input.place(a, b)
        assertNull(measurement.value)
    }
}
