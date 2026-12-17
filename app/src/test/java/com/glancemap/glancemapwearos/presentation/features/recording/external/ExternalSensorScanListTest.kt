package com.glancemap.glancemapwearos.presentation.features.recording.external

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalSensorScanListTest {
    private data class Device(
        val name: String,
        val rssi: Int,
        val sensor: Boolean,
    )

    private val list = ExternalSensorScanList<Device> { it.sensor }

    private fun see(
        name: String,
        rssi: Int,
        sensor: Boolean = true,
    ) = list.update(name) { previous -> Device(name, rssi, sensor || previous?.sensor == true) }

    private fun order() = list.devices.map { it.name }

    @Test
    fun changingSignalStrengthNeverMovesARow() {
        see("A", rssi = -50)
        see("B", rssi = -70)

        see("B", rssi = -30)
        see("A", rssi = -90)

        assertEquals(listOf("A", "B"), order())
        assertEquals(listOf(-90, -30), list.devices.map { it.rssi })
    }

    @Test
    fun aNewSensorLandsBelowTheSensorsAndAboveUnknownDevices() {
        see("unknown", rssi = -20, sensor = false)
        see("A", rssi = -80)
        see("B", rssi = -30)

        assertEquals(listOf("A", "B", "unknown"), order())
    }

    @Test
    fun aDeviceRecognisedLateLandsBelowTheSensorsAndStaysASensor() {
        see("late", rssi = -20, sensor = false)
        see("A", rssi = -80)

        see("late", rssi = -20, sensor = true)
        see("late", rssi = -20, sensor = false)

        assertEquals(listOf("A", "late"), order())
    }

    @Test
    fun aLinkedDeviceFoundLaterTakesTheTopSlotItsRowAlreadyHad() {
        list.keepFirst(listOf(" linked ", null))
        see("A", rssi = -50)

        see("LINKED", rssi = -90)

        assertEquals(listOf("LINKED", "A"), order())
    }
}
