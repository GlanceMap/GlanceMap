package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.camera.forMapMode
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapNorthIndicatorMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.settings.isVisibleFor
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapNorthLockTest {
    private val stored = InMemorySharedPreferences()
    private val ui = mutableStateOf(PhoneMapUiState())
    private val camera = mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
    private val settings = mutableStateOf(PhoneMapSettings())
    private val lock = PhoneMapNorthLock(ui, camera, settings, PhoneMapSettingsPreferences(stored)::save)
    private val locked = PhoneMapMode(northLocked = true)

    @Test
    fun `locking turns a hand-turned map north and keeps it where it is`() {
        ui.value = PhoneMapUiState(mapMode = PhoneMapMode().detachAfterManualRotation(73f))
        camera.value = PhoneMapCameraState(defaultPhoneMapCamera.copy(bearingDegrees = 73f))

        lock.toggle()

        assertEquals(PhoneMapMode(follow = PhoneMapFollowMode.FREE, northLocked = true), ui.value.mapMode)
        assertEquals(defaultPhoneMapCamera.copy(bearingDegrees = 0f), camera.value.camera)
        assertTrue(settings.value.northLocked)
    }

    @Test
    fun `a twist cannot turn a locked map or stop it following`() {
        assertFalse(locked.allowsManualRotation)
        assertEquals(locked, locked.withManualBearing(40f))
        val gpsOff = locked.toggleOfflineMode()
        assertTrue(gpsOff.northLocked)
        assertFalse(gpsOff.allowsManualRotation)
        assertEquals(gpsOff, gpsOff.withManualBearing(40f))
        assertEquals(locked, gpsOff.toggleOfflineMode())
    }

    @Test
    fun `heading-up cannot turn a locked map but the marker still shows the heading`() {
        ui.value = PhoneMapUiState(mapMode = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP))
        lock.toggle()

        val pressed = ui.value.toggleMapOrientation()
        val presentation = phoneMapCompassPresentation(pressed.mapMode, headingDegrees = 120f)

        assertEquals(locked, pressed.mapMode)
        assertEquals(0f, presentation.mapBearingDegrees, 0f)
        assertEquals(120f, requireNotNull(presentation.markerScreenRotationDegrees), 0f)
    }

    @Test
    fun `panning, searching and recentring keep a locked map north-up`() {
        val panned = locked.detachFromLocation(25f)

        assertEquals(PhoneMapFollowMode.FREE, panned.follow)
        assertNull(panned.manualBearingDegrees)
        assertEquals(locked, panned.recenterOnLocation())
        val search = PhoneMapUiState(mapMode = locked).requestSearchTarget(PhoneMapCoordinate(46.0, 6.0), 25f)
        assertNull(search.mapMode.manualBearingDegrees)
        // A camera another renderer left turned is copied north-up.
        assertEquals(0f, defaultPhoneMapCamera.copy(bearingDegrees = 25f).forMapMode(panned).bearingDegrees, 0f)
    }

    @Test
    fun `a tap while locked does nothing`() {
        lock.toggle()
        val before = Triple(ui.value, camera.value, settings.value)

        lock.faceNorth()

        assertEquals(before, Triple(ui.value, camera.value, settings.value))
    }

    @Test
    fun `unlocking gives back rotation, heading-up and the tap`() {
        lock.toggle()
        lock.toggle()

        assertFalse(settings.value.northLocked)
        assertEquals(PhoneMapMode(), ui.value.mapMode)
        assertTrue(ui.value.mapMode.allowsManualRotation)
        assertEquals(
            PhoneMapOrientation.HEADING_UP,
            ui.value
                .toggleMapOrientation()
                .mapMode.orientation,
        )
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.withManualBearing(40f))
        lock.faceNorth()
        assertNull(ui.value.mapMode.manualBearingDegrees)
        assertTrue(requireNotNull(ui.value.cameraCommand).northUp)
    }

    @Test
    fun `3D turns freely and the saved lock returns with the 2D map`() {
        lock.toggle()

        lock.sync(in3d = true)
        assertFalse(ui.value.mapMode.northLocked)
        assertTrue(settings.value.northLocked)
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachAfterManualRotation(90f))
        camera.value = PhoneMapCameraState(defaultPhoneMapCamera.copy(bearingDegrees = 90f))

        lock.sync(in3d = false)
        assertEquals(PhoneMapMode(follow = PhoneMapFollowMode.FREE, northLocked = true), ui.value.mapMode)
        assertEquals(0f, camera.value.camera.bearingDegrees, 0f)
    }

    @Test
    fun `the lock is off by default and survives two loads`() {
        assertFalse(PhoneMapSettingsPreferences(stored).load().northLocked)
        settings.value = PhoneMapSettingsPreferences(stored).load()
        lock.toggle()

        assertTrue(PhoneMapSettingsPreferences(stored).load().northLocked)
        assertTrue(PhoneMapSettingsPreferences(stored).load().northLocked)

        lock.toggle()
        assertFalse(PhoneMapSettingsPreferences(stored).load().northLocked)
    }

    @Test
    fun `the indicator always shows while locked`() {
        PhoneMapNorthIndicatorMode.entries.forEach { assertTrue(it.isVisibleFor(locked, compassRenderable = false)) }
        assertFalse(PhoneMapNorthIndicatorMode.NEVER.isVisibleFor(PhoneMapMode(), compassRenderable = true))
    }
}
