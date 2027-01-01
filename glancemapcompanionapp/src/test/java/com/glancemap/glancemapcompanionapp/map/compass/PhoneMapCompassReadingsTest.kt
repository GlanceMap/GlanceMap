package com.glancemap.glancemapcompanionapp.map.compass

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneMapCompassReadingsTest {
    private val compass = mutableStateOf(heading(90f))
    private val mode = mutableStateOf(PhoneMapMode(orientation = PhoneMapOrientation.NORTH_UP))
    private val turnsMarker = mutableStateOf(false)
    private val readings = PhoneMapCompassReadings(compass, mode, turnsMarker)

    @Test
    fun aTurningPhoneChangesNothingForANorthUpOnlineMap() {
        val before = readings.presentation

        compass.value = heading(200f)

        assertSame(before, readings.presentation)
        assertEquals(0f, before.markerScreenRotationDegrees)
        assertNull(readings.markerHeadingDegrees)
    }

    @Test
    fun theArrowStillFollowsEverySample() {
        compass.value = heading(90.1f)
        assertEquals(90.1f, readings.arrowHeadingDegrees())

        compass.value = heading(90.2f)
        assertEquals(90.2f, readings.arrowHeadingDegrees())
    }

    @Test
    fun aHeadingUpMapFollowsEverySample() {
        mode.value = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP)
        assertEquals(90f, readings.presentation.mapBearingDegrees)

        compass.value = heading(90.25f)

        assertEquals(90.25f, readings.presentation.mapBearingDegrees)
    }

    @Test
    fun losingTheHeadingReachesAnOnlineMap() {
        readings.presentation
        compass.value = PhoneCompassState()

        assertNull(readings.presentation.markerScreenRotationDegrees)
        assertNull(readings.arrowHeadingDegrees())
    }

    @Test
    fun aMapThatTurnsItsMarkerIgnoresSmallTurnsButNotADrift() {
        turnsMarker.value = true
        val before = readings.presentation
        assertEquals(90f, before.markerScreenRotationDegrees)
        assertEquals(90f, readings.markerHeadingDegrees)

        compass.value = heading(90.25f)
        assertSame(before, readings.presentation)
        assertEquals(90f, readings.markerHeadingDegrees)

        compass.value = heading(90.75f)
        assertNotSame(before, readings.presentation)
        assertEquals(90.75f, readings.presentation.markerScreenRotationDegrees)
        assertEquals(90.75f, readings.markerHeadingDegrees)
    }

    @Test
    fun switchingToAMapThatTurnsItsMarkerGivesTheHeadingAtOnce() {
        assertEquals(0f, readings.presentation.markerScreenRotationDegrees)

        turnsMarker.value = true

        assertEquals(90f, readings.presentation.markerScreenRotationDegrees)
    }

    @Test
    fun theStatusForPanelsIsTheSameForEverySample() {
        assertEquals(heading(90f, at = 1L).withoutSample(), heading(200f, at = 2L).withoutSample())
    }

    private fun heading(
        degrees: Float,
        at: Long = 1L,
    ) = PhoneCompassState(
        headingDegrees = degrees,
        isRenderable = true,
        hasSample = true,
        sampleElapsedRealtimeMillis = at,
    )
}
