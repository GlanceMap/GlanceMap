package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.comparison.closed
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteCreationMode
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteDraft
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteModificationMode
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRoutePanelAction
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteSelectionPreview
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.routetools.buildPhoneRoutedRouteSelectionPreview
import com.glancemap.glancemapcompanionapp.map.routetools.builderHintResource
import com.glancemap.glancemapcompanionapp.map.routetools.canSaveFromMap
import com.glancemap.glancemapcompanionapp.map.routetools.hasDraftToLose
import com.glancemap.glancemapcompanionapp.map.routetools.isMapBuilder
import com.glancemap.glancemapcompanionapp.map.routetools.mapRouteCreationPoints
import com.glancemap.glancemapcompanionapp.map.routetools.phoneRoutePanelAction
import com.glancemap.glancemapcompanionapp.map.routetools.rememberedRouteMode
import com.glancemap.glancemapcompanionapp.map.routetools.returningToStart
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPointSelectionTest {
    @Test
    fun pointToPointSelectionExplainsNextTapAndKeepsBothMarkers() {
        val pointA = GeoPoint(46.0, 6.0)
        val pointB = GeoPoint(46.1, 6.1)
        val selectingB =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.POINT_A_TO_B,
                pointA = pointA,
            )

        assertEquals(PhoneMapPointSelectionPhase.POINT_B, selectingB.pointSelectionPhase())
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.POINT_A),
            phoneMapPointSelectionMarkers(null, selectingB).map { marker -> marker.kind },
        )

        val pointsSelected = selectingB.copy(pointB = pointB)
        assertNull(pointsSelected.pointSelectionPhase())
        assertEquals(
            listOf(
                PhoneMapPointSelectionMarkerKind.POINT_A,
                PhoneMapPointSelectionMarkerKind.POINT_B,
            ),
            phoneMapPointSelectionMarkers(null, pointsSelected).map { marker -> marker.kind },
        )
    }

    @Test
    fun destinationAndPoiUseDistinctVisibleMarkers() {
        val destinationState =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
                destination = GeoPoint(45.0, 7.0),
            )
        val markers =
            phoneMapPointSelectionMarkers(
                poiPoint = PhoneMapCoordinate(44.0, 6.0),
                routeTools = destinationState,
            )

        assertEquals(
            listOf(
                PhoneMapPointSelectionMarkerKind.POI,
                PhoneMapPointSelectionMarkerKind.DESTINATION,
            ),
            markers.map { marker -> marker.kind },
        )
        assertEquals(44.0, markers.first().point.latitude, 0.0)
        assertEquals(7.0, markers.last().point.longitude, 0.0)
    }

    @Test
    fun multiPointRouteMarksItsStartInBetweenAndNumberedEnd() {
        val points = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.1, 6.1), GeoPoint(46.2, 6.2))
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MULTI_POINT_CHAIN,
                chainPoints = points,
            )

        assertEquals(PhoneMapPointSelectionPhase.CHAIN_POINT, state.pointSelectionPhase())
        assertEquals(
            listOf(
                PhoneMapPointSelectionMarkerKind.ROUTE_START,
                PhoneMapPointSelectionMarkerKind.WAYPOINT,
                PhoneMapPointSelectionMarkerKind.ROUTE_END,
            ),
            phoneMapPointSelectionMarkers(null, state).map { marker -> marker.kind },
        )
        assertEquals("3", phoneMapPointSelectionMarkers(null, state).last().label)
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.ROUTE_START),
            phoneMapPointSelectionMarkers(null, state.copy(chainPoints = points.take(1))).map { it.kind },
        )
    }

    @Test
    fun reshapeRequestsAnchorThenBend() {
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MODIFY_ROUTE,
                modificationMode = PhoneRouteModificationMode.RESHAPE_ROUTE,
                selectedRouteId = "route",
                pointA = GeoPoint(46.0, 6.0),
            )

        assertEquals(PhoneMapPointSelectionPhase.RESHAPE_BEND, state.pointSelectionPhase())
    }

    @Test
    fun selectionProgressAdvancesAndUndoReturnsToThePreviousStep() {
        val pointA = GeoPoint(46.0, 6.0)
        val pointB = GeoPoint(46.1, 6.1)
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.POINT_A_TO_B,
            )

        assertEquals(PhoneMapPointSelectionProgress(completed = 0, total = 2), state.pointSelectionProgress())

        val afterA = state.copy(pointA = pointA)
        assertEquals(PhoneMapPointSelectionProgress(completed = 1, total = 2), afterA.pointSelectionProgress())
        assertTrue(afterA.canUndoLastMapPoint())
        assertEquals(state, afterA.undoLastMapPoint())

        val afterB = afterA.copy(pointB = pointB)
        assertTrue(afterB.canUndoLastMapPoint())
        assertEquals(afterA, afterB.undoLastMapPoint())
    }

    @Test
    fun multiPointProgressKeepsCountAndUndoDropsOnlyTheLastPoint() {
        val points = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.1, 6.1), GeoPoint(46.2, 6.2))
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MULTI_POINT_CHAIN,
                chainPoints = points,
            )

        assertEquals(PhoneMapPointSelectionProgress(completed = 3, total = null), state.pointSelectionProgress())
        assertEquals(points.dropLast(1), state.undoLastMapPoint().chainPoints)
    }

    @Test
    fun trimEndUsesOnePointStepProgress() {
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MODIFY_ROUTE,
                modificationMode = PhoneRouteModificationMode.TRIM_END_FROM_HERE,
                selectedRouteId = "route",
            )

        assertEquals(PhoneMapPointSelectionPhase.POINT_B, state.pointSelectionPhase())
        assertEquals(PhoneMapPointSelectionProgress(completed = 0, total = 1), state.pointSelectionProgress())
    }

    @Test
    fun aRouteIsSavedOnlyOnceItsPreviewIsComplete() {
        val points = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.1, 6.1))
        val summary = PhoneRouteSelectionPreview(1_000.0, null, null, 600.0)
        val ready =
            PhoneRouteDraft(
                waypoints = points,
                legs = listOf(points.map(::TrailPoint)),
                summary = summary,
            )
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.POINT_A_TO_B,
                pointA = points.first(),
                pointB = points.last(),
                draft = ready,
            )

        assertTrue(state.isMapBuilder())
        assertTrue(state.canSaveFromMap())
        assertFalse(state.copy(draft = null).canSaveFromMap())
        assertFalse(state.copy(draft = ready.copy(isUpdating = true)).canSaveFromMap())
        assertFalse(state.copy(draft = ready.copy(error = "No route found.")).canSaveFromMap())
        assertFalse(state.copy(isRouting = true).canSaveFromMap())
    }

    @Test
    fun pointsCanBeAddedAndUndoneWhileTheRouteIsCalculated() {
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MULTI_POINT_CHAIN,
                chainPoints = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.1, 6.1)),
            )
        val updating =
            state.copy(draft = PhoneRouteDraft(state.chainPoints, listOf(null), isUpdating = true))

        assertEquals(PhoneMapPointSelectionPhase.CHAIN_POINT, updating.pointSelectionPhase())
        assertTrue(updating.canUndoLastMapPoint())
    }

    @Test
    fun aRouteOnTheMapSurvivesItsPanelClosingButPanelModesDoNot() {
        val builder = PhoneRouteToolsUiState(isOpen = true, mode = PhoneRouteCreationMode.MULTI_POINT_CHAIN)
        val modify = builder.copy(mode = PhoneRouteCreationMode.MODIFY_ROUTE)
        val extend = builder.copy(mode = PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION)

        assertEquals(PhoneRoutePanelAction.NONE, phoneRoutePanelAction(panelOpen = false, builder))
        assertEquals(PhoneRoutePanelAction.CLOSE_PANEL, phoneRoutePanelAction(panelOpen = true, builder))
        assertEquals(PhoneRoutePanelAction.NONE, phoneRoutePanelAction(panelOpen = true, modify))
        assertEquals(PhoneRoutePanelAction.LEAVE, phoneRoutePanelAction(panelOpen = false, modify))
        assertEquals(PhoneRoutePanelAction.NONE, phoneRoutePanelAction(panelOpen = true, extend))
        assertEquals(
            PhoneRoutePanelAction.CLOSE_PANEL,
            phoneRoutePanelAction(panelOpen = true, extend.copy(selectedRouteId = "route")),
        )
        assertEquals(
            PhoneRoutePanelAction.NONE,
            phoneRoutePanelAction(panelOpen = false, PhoneRouteToolsUiState()),
        )
    }

    @Test
    fun onlyARealRouteAsksBeforeItIsDiscarded() {
        val start = GeoPoint(46.0, 6.0)
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.MULTI_POINT_CHAIN,
                chainPoints = listOf(start),
            )

        assertFalse(state.hasDraftToLose())
        assertTrue(state.copy(chainPoints = listOf(start, GeoPoint(46.1, 6.1))).hasDraftToLose())
    }

    @Test
    fun aRouteToADestinationNeedsItsStart() {
        val destination = GeoPoint(46.1, 6.1)
        val state =
            PhoneRouteToolsUiState(
                isOpen = true,
                mode = PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
                destination = destination,
            )

        assertEquals(listOf(destination), state.mapRouteCreationPoints())
        assertEquals(
            R.string.route_builder_waiting_for_location,
            state.builderHintResource(currentLocationAvailable = false),
        )
        val located = state.copy(origin = GeoPoint(46.0, 6.0))
        assertEquals(listOf(GeoPoint(46.0, 6.0), destination), located.mapRouteCreationPoints())
        assertNull(located.undoLastMapPoint().origin)
    }

    @Test
    fun returningToTheStartClosesTheRouteOnce() {
        val points = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.1, 6.1))
        val closed = points.returningToStart()

        assertEquals(points + points.first(), closed)
        assertEquals(closed, closed.returningToStart())
        assertEquals(points.take(1), points.take(1).returningToStart())
        val full = List(PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS) { GeoPoint(46.0 + it / 1_000.0, 6.0) }
        assertEquals(full, full.returningToStart())
    }

    @Test
    fun theBuilderReopensOnlyInModesThatStartOnTheMap() {
        assertEquals(PhoneRouteCreationMode.MULTI_POINT_CHAIN, rememberedRouteMode(null))
        assertEquals(PhoneRouteCreationMode.POINT_A_TO_B, rememberedRouteMode("POINT_A_TO_B"))
        assertEquals(PhoneRouteCreationMode.MULTI_POINT_CHAIN, rememberedRouteMode("MODIFY_ROUTE"))
    }

    @Test
    fun routedPreviewUsesPacingSettingsAndOnlyReportsCompleteElevation() {
        val points =
            listOf(
                TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 1_000.0),
                TrailPoint(GeoPoint(46.01, 6.0), elevationMeters = 1_100.0),
            )
        val slow = preview(points, speed = 1f)
        val fast = preview(points, speed = 2f)
        val elevationUnavailable = preview(points.map { it.copy(elevationMeters = null) }, speed = 1f)

        assertEquals(100.0, requireNotNull(slow.elevationGainMeters), 0.0)
        assertTrue(slow.estimatedDurationSeconds > fast.estimatedDurationSeconds)
        assertNull(elevationUnavailable.elevationGainMeters)
    }

    private fun preview(
        points: List<TrailPoint>,
        speed: Float,
    ): PhoneRouteSelectionPreview =
        requireNotNull(
            buildPhoneRoutedRouteSelectionPreview(
                points = points,
                settings = PhoneMapGpxSettings(flatSpeedMetersPerSecond = speed),
                generalSettings = PhoneGeneralSettings(),
            ),
        )
}
