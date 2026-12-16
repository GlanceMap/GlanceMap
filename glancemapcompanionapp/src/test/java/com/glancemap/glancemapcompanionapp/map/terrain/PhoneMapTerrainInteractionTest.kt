package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapTerrainInteractionTest {
    @Test
    fun cameraChangeAndHideKeepCenterTiltAndLocationForTheNextSurface() {
        val fixture = Fixture()
        val changed =
            fixture.camera.value.camera
                .copy(latitude = 47.0, longitude = 8.0, zoom = 13.0)
        fixture.interaction.callbacks().onCameraChanged(changed, 72.0)

        assertEquals(GeoPoint(47.0, 8.0), fixture.center[0])
        assertEquals(72.0, fixture.tilt[0], 0.0)
        assertEquals(PhoneMapCameraState(changed), fixture.camera.value)
        // The pointer reads the ground drawn under it, here a ridge in front of the camera's target.
        assertNull(fixture.position.value)
        fixture.interaction.callbacks().onPointerGround(PhoneMapCoordinate(46.9, 7.9))
        assertEquals(
            PhoneMapLiveMetricsPosition(
                PhoneMapCoordinate(46.9, 7.9),
                null,
                PhoneMapCoordinate(46.0, 7.0),
                drawnOnTerrain = true,
            ),
            fixture.position.value,
        )
        fixture.interaction.onHidden()
        assertEquals(changed, fixture.preview.value?.camera)
        assertEquals(72.0, requireNotNull(fixture.preview.value).tiltDegrees, 0.0)

        fixture.preview.value = null
        fixture.interaction.onHidden()
        assertNull(fixture.preview.value)
    }

    @Test
    fun panRotationAndCommandCallbacksKeepTheirCurrentStateTransitions() {
        val fixture = Fixture()
        val initial = fixture.ui.value
        fixture.interaction.callbacks().onUserPan()
        assertEquals(listOf("pan"), fixture.events)
        assertEquals(
            initial.mapMode.detachFromLocation(fixture.capturedCamera.bearingDegrees),
            fixture.ui.value.mapMode,
        )

        val beforeRotation = fixture.ui.value
        fixture.interaction.callbacks().onUserRotation(123f)
        assertEquals(beforeRotation.mapMode.detachAfterManualRotation(123f), fixture.ui.value.mapMode)

        fixture.ui.value = fixture.ui.value.requestSearchTarget(PhoneMapCoordinate(47.0, 8.0), 0f)
        val id = requireNotNull(fixture.ui.value.cameraCommand).id
        fixture.interaction.callbacks().onCommandHandled(id + 1)
        assertEquals(
            id,
            fixture.ui.value.cameraCommand
                ?.id,
        )
        fixture.interaction.callbacks().onCommandHandled(id)
        assertNull(fixture.ui.value.cameraCommand)
    }

    @Test
    fun terrainTapsOnlySelectPointsWhilePoiCreationIsActive() {
        val fixture = Fixture()
        val point = PhoneMapCoordinate(47.0, 8.0)
        fixture.interaction.callbacks().onTerrainTap(point)
        assertFalse(fixture.events.contains("point"))
        fixture.poiCreation = true
        fixture.interaction.callbacks().onTerrainTap(point)
        assertTrue(fixture.events.contains("point"))
        assertEquals(point, fixture.selectedPoint)
    }

    @Test
    fun aTerrainTapWhilePickingBecomesTheStartInsteadOfAPoiPoint() {
        val fixture = Fixture()
        fixture.poiCreation = true
        fixture.pickedStart.startPicking()
        val point = PhoneMapCoordinate(47.0, 8.0)

        fixture.interaction.callbacks().onTerrainTap(point)

        assertEquals(point, fixture.pickedStart.point)
        assertFalse(fixture.events.contains("point"))
    }

    private class Fixture {
        val capturedCamera = defaultPhoneMapCamera.copy(latitude = 46.0, longitude = 7.0, bearingDegrees = 31f)
        val camera = mutableStateOf(PhoneMapCameraState(capturedCamera))
        val ui = mutableStateOf(PhoneMapUiState())
        val position = mutableStateOf<PhoneMapLiveMetricsPosition?>(null)
        val preview =
            mutableStateOf<PhoneWorldWindPreview?>(
                PhoneWorldWindPreview(
                    map = null,
                    onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                    onlineElevationEnabled = false,
                    theme = PhoneOfflineThemeCatalog.defaultConfig,
                    demSource = PhoneMapSettings().demSource,
                    terrainDataVersion = 0L,
                    camera = capturedCamera,
                ),
            )
        val center = arrayOfNulls<GeoPoint>(1)
        val tilt = doubleArrayOf(55.0)
        val events = mutableListOf<String>()
        var poiCreation = false
        var selectedPoint: PhoneMapCoordinate? = null
        val pickedStart = PhoneMapPickedStartState()
        val interaction =
            PhoneMapTerrainInteraction(
                terrain = PhoneMapTerrainPanelSlots(preview, mutableStateOf(true), center, tilt),
                ui = ui,
                camera = camera,
                position = position,
                dependencies =
                    PhoneMapTerrainInteractionDependencies(
                        currentMapCamera = { capturedCamera },
                        location = GeoPoint(46.0, 7.0),
                        onUserMapPan = { events += "pan" },
                        poiCreationActive = { poiCreation },
                        selectPoiPoint = {
                            selectedPoint = it
                            events += "point"
                        },
                        pickedStart = pickedStart,
                    ),
            )
    }
}
