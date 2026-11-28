package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.map.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.*
import org.junit.Test

class PhoneHikeMapTest {
    @Test
    fun inspectionMarkerIsSeparateFromCurrentPositionAndHiddenInLiveMode() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan =
            PhoneHikePlan(
                model.route.id,
                cursorFraction = .25,
                inspecting = true,
                checkpoints = listOf(checkpoint(1, .5)),
            )
        val ui =
            PhoneHikeUiState(data = PhoneHikeWorkspaceData(todayId = model.route.id, todayPlan = plan), model = model)
        val markers = phoneHikeMapMarkers(ui)
        assertEquals(2, markers.size)
        assertEquals(PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION, markers.last().kind)
        val live = phoneHikeMapMarkers(ui.copy(data = ui.data.copy(todayPlan = plan.copy(inspecting = false))))
        assertEquals(listOf(PhoneMapPointSelectionMarkerKind.CHECKPOINT), live.map { it.kind })
        assertEquals(plan, ui.plan)
    }

    @Test
    fun checkpointMarkersCarryTheirNumberAlongTheRoute() {
        val model = PhoneHikeRouteModel(hikeRoute())
        // Stored out of route order; the badge numbers follow the route.
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(checkpoint(1, .5), checkpoint(0, .5)))
        val ui =
            PhoneHikeUiState(data = PhoneHikeWorkspaceData(todayId = model.route.id, todayPlan = plan), model = model)

        val markers = phoneHikeMapMarkers(ui)

        assertEquals(listOf("1", "2"), markers.map { it.label })
        assertEquals(requireNotNull(model.position(0, .5)).coordinate.longitude, markers.first().point.longitude, 1e-9)
    }

    @Test
    fun edgePanUsesRealGroundResolutionAndWorksWithEitherScreenOrientation() {
        val camera =
            PhoneMapCameraSnapshot(46.0, 11.0, 12.0, bearingDegrees = 90f, groundResolutionMetersPerPixel = 2.0)
        val nearby = GeoPoint(46.0, 11.001)
        val outside = GeoPoint(46.0, 11.02)
        assertFalse(phoneHikeShouldPan(camera, IntSize(720, 1000), nearby))
        assertTrue(phoneHikeShouldPan(camera, IntSize(720, 1000), outside))
        assertTrue(phoneHikeShouldPan(camera, IntSize(1000, 720), outside))
        assertFalse(phoneHikeShouldPan(camera.copy(groundResolutionMetersPerPixel = null), IntSize(720, 1000), outside))
    }

    @Test
    fun onlyClosingTheHikePanelEndsInspection() {
        assertTrue(phoneHikeInspectionEndsOnPanelChange(wasOpen = true, isOpen = false))
        assertFalse(phoneHikeInspectionEndsOnPanelChange(wasOpen = false, isOpen = false))
        assertFalse(phoneHikeInspectionEndsOnPanelChange(wasOpen = false, isOpen = true))
        assertFalse(phoneHikeInspectionEndsOnPanelChange(wasOpen = true, isOpen = true))
    }

    @Test
    fun routeRequestFramesTheRouteStartWhenTheHikerIsNotOnIt() {
        val ui = todayUi()
        val action = phoneHikeCameraAction(routeRequest, ui, followingLocation = true, guidanceFollowsModel = false)
        assertEquals(PhoneHikeCameraAction.Pan(requireNotNull(ui.model?.atDistance(0.0)).coordinate), action)
    }

    @Test
    fun routeRequestKeepsFollowingWhenTheHikerIsAlreadyOnTheRoute() {
        val ui = todayUi().let { it.copy(currentPosition = it.model?.position(0, .5)) }
        assertEquals(
            PhoneHikeCameraAction.None,
            phoneHikeCameraAction(routeRequest, ui, followingLocation = true, guidanceFollowsModel = false),
        )
        // A detached map still frames the hiker's place on the route.
        assertEquals(
            PhoneHikeCameraAction.Pan(requireNotNull(ui.currentPosition).coordinate),
            phoneHikeCameraAction(routeRequest, ui, followingLocation = false, guidanceFollowsModel = false),
        )
    }

    @Test
    fun routeRequestIsSkippedWhileGuidanceFollowsThisRoute() {
        assertEquals(
            PhoneHikeCameraAction.None,
            phoneHikeCameraAction(routeRequest, todayUi(), followingLocation = false, guidanceFollowsModel = true),
        )
    }

    @Test
    fun checkpointInspectionFramesTheCursorEvenWhileFollowing() {
        val ui = todayUi(inspecting = true).let { it.copy(currentPosition = it.model?.position(0, .1)) }
        val action = phoneHikeCameraAction(routeRequest, ui, followingLocation = true, guidanceFollowsModel = true)
        assertEquals(PhoneHikeCameraAction.Pan(requireNotNull(ui.cursor).coordinate), action)
    }

    @Test
    fun returnToLiveAndMissingRouteResolveWithoutPanning() {
        val back = PhoneHikeCameraRequest(2L, PhoneHikeCameraTarget.RETURN_TO_LIVE)
        assertEquals(
            PhoneHikeCameraAction.ReturnToLive,
            phoneHikeCameraAction(back, todayUi(), followingLocation = false, guidanceFollowsModel = false),
        )
        assertEquals(
            PhoneHikeCameraAction.None,
            phoneHikeCameraAction(
                routeRequest,
                PhoneHikeUiState(),
                followingLocation = false,
                guidanceFollowsModel = false,
            ),
        )
    }

    private val routeRequest = PhoneHikeCameraRequest(1L, PhoneHikeCameraTarget.ROUTE)

    private fun todayUi(inspecting: Boolean = false): PhoneHikeUiState {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id, cursorFraction = .75, inspecting = inspecting)
        val data = PhoneHikeWorkspaceData(todayId = model.route.id, todayPlan = plan)
        return PhoneHikeUiState(data = data, model = model)
    }
}
