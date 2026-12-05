package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxMapFocus
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePanKind
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapFocusActionsTest {
    @Test
    fun gpxWithoutBoundsShowsContentWithoutTakingCameraOwnership() {
        val f = Fixture()
        val initial = f.ui.value
        f.ui.value = initial.copy(contentVisibility = initial.contentVisibility.copy(gpxTracks = false, pois = false))
        f.actions.onGpxOpen(PhoneGpxMapFocus(token = 1, showTracks = true, showPois = true), null)
        assertTrue(f.ui.value.contentVisibility.gpxTracks)
        assertTrue(f.ui.value.contentVisibility.pois)
        assertFalse(f.fitted.value)
        assertEquals(emptyList<String>(), f.events)
    }

    @Test
    fun missionAndGpxWithCameraClaimOwnerBeforeIssuingCommand() {
        val f = Fixture(comparisonOwns = true)
        val point = PhoneMapCoordinate(46.0, 6.0)
        f.actions.onMissionFocus(point)
        assertEquals(listOf("comparison:true"), f.events)
        val missionCommand = requireNotNull(f.ui.value.cameraCommand)
        assertEquals(point, missionCommand.target)
        f.events.clear()
        f.fitted.value = false
        f.actions.onGpxOpen(PhoneGpxMapFocus(token = 2), point to 11.0)
        assertEquals(listOf("comparison:true"), f.events)
        val gpxCommand = requireNotNull(f.ui.value.cameraCommand)
        assertEquals(11.0, gpxCommand.restoredZoom)
    }

    @Test
    fun hikeFollowPreservesZoomAndCursorUsesVisibleMapInset() {
        val f = Fixture()
        val point = PhoneMapCoordinate(46.0, 6.0)
        f.actions.onHikePan(point, PhoneHikePanKind.FOLLOW, 120)
        assertEquals(listOf("base:true"), f.events)
        val followCommand = requireNotNull(f.ui.value.cameraCommand)
        assertTrue(followCommand.keepZoom)
        assertEquals(120, followCommand.visibleCenterBottomInsetPx)
        f.actions.onHikePan(point, PhoneHikePanKind.CURSOR, 80)
        val cursorCommand = requireNotNull(f.ui.value.cameraCommand)
        assertFalse(cursorCommand.keepZoom)
        assertEquals(80, cursorCommand.visibleCenterBottomInsetPx)
    }

    @Test
    fun hikeRouteAndReturnToLiveKeepTheirExistingCameraTransitions() {
        val f = Fixture()
        val point = PhoneMapCoordinate(46.0, 6.0)
        val expected = f.ui.value.requestSearchTarget(point, 15f)
        f.actions.onHikePan(point, PhoneHikePanKind.ROUTE, 90)
        assertEquals(expected, f.ui.value)
        val current = f.ui.value
        val expectedRecentered = current.copy(mapMode = current.mapMode.recenterOnLocation())
        f.actions.onReturnToLive()
        assertEquals(expectedRecentered, f.ui.value)
    }

    private class Fixture(
        comparisonOwns: Boolean = false,
    ) {
        val events = mutableListOf<String>()
        val ui = mutableStateOf(PhoneMapUiState())
        val fitted = mutableStateOf(false)
        val actions =
            PhoneMapFocusActions(
                ui = ui,
                hasFittedGpx = fitted,
                bearingDegrees = 15f,
                comparisonOwns = comparisonOwns,
                onBaseCameraInput = { events.add("base:${fitted.value}") },
                onComparisonCameraInput = { events.add("comparison:${fitted.value}") },
            )
    }
}
