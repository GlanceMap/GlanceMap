package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsDisplay
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsPanel
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsPanelActions
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.TrailMapView
import com.glancemap.glancemapcompanionapp.gpxopen.center
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenBounds
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenZoom
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWorkspaceData
import com.glancemap.glancemapcompanionapp.hike.closeTrails
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** The Activity panel shows its Find trails tab, so the trails' lines are on the map and answer taps. */
internal fun MapToolPanelState.showsFindTrails(tabs: PhoneHikeWorkspaceData): Boolean {
    val activityOpen = activeTool == MapTool.HIKE && mode != MapToolPanelMode.CLOSED
    return activityOpen && tabs.trailsSelected
}

internal data class PhoneMapFindTrailsInputs(
    /** Changes each time Find trails is chosen in the left menu, so it opens again. */
    val request: Long?,
    val shown: Boolean,
    val mapActive: Boolean,
    val camera: () -> PhoneMapCameraSnapshot,
    /** The map above the panel, in pixels. */
    val viewport: IntSize,
)

/** Opens the tab from the left menu, searches the area the map rests on, and frames the trail that is opened. */
@Composable
internal fun PhoneMapFindTrailsEffects(
    viewModel: FindTrailsViewModel,
    ui: MutableState<PhoneMapUiState>,
    inputs: PhoneMapFindTrailsInputs,
    openTab: suspend () -> Unit,
    moveCamera: (PhoneMapCoordinate, Double) -> Unit,
) {
    var handledRequest by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(inputs.request) {
        if (inputs.request != null && inputs.request != handledRequest) {
            handledRequest = inputs.request
            ui.value = ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
            openTab()
        }
        handledRequest = inputs.request
    }
    val panel = ui.value.toolPanel
    LaunchedEffect(inputs.shown) {
        if (inputs.shown) viewModel.library.refresh() else viewModel.stopSearch()
    }
    FindTrailsSearchEffect(viewModel, panel, inputs)
    FindTrailsCameraEffect(viewModel, panel, inputs, moveCamera)
    PhoneMapTrailPlacePickEffect(viewModel.placePick, ui, inputs, openTab, moveCamera)
}

@Composable
private fun FindTrailsSearchEffect(
    viewModel: FindTrailsViewModel,
    panel: MapToolPanelState,
    inputs: PhoneMapFindTrailsInputs,
) {
    val open by viewModel.open.collectAsStateWithLifecycle()
    // A full panel hides the map; the list then stays on the area last seen.
    var lastView by remember { mutableStateOf<TrailMapView?>(null) }
    val followsMap = inputs.shown && panel.mode == MapToolPanelMode.SPLIT
    val view = if (followsMap) inputs.camera().trailMapView(inputs.viewport) else lastView
    val latestView by rememberUpdatedState(view)
    val density = LocalDensity.current.density
    val searching = inputs.mapActive && inputs.shown && open == null
    LaunchedEffect(searching, view?.settledKey()) {
        if (!searching || view == null) return@LaunchedEffect
        delay(MAP_SETTLE_MILLIS)
        val settled = latestView ?: return@LaunchedEffect
        lastView = settled
        val metersPerPixel = settled.radiusMeters * 2 / inputs.viewport.width.coerceAtLeast(1)
        viewModel.showArea(settled.copy(metersPerDp = metersPerPixel * density))
    }
}

/** Shows the whole of an opened trail, then returns to the list's map unless the hiker moved on from the trail. */
@Composable
private fun FindTrailsCameraEffect(
    viewModel: FindTrailsViewModel,
    panel: MapToolPanelState,
    inputs: PhoneMapFindTrailsInputs,
    moveCamera: (PhoneMapCoordinate, Double) -> Unit,
) {
    val open by viewModel.open.collectAsStateWithLifecycle()
    val density = LocalDensity.current.density.toDouble()
    val latestMove by rememberUpdatedState(moveCamera)
    val latestInputs by rememberUpdatedState(inputs)
    val mapShown by rememberUpdatedState(
        inputs.mapActive && panel.mode == MapToolPanelMode.SPLIT && inputs.viewport.height > 0,
    )
    var listCamera by remember { mutableStateOf<PhoneMapCameraSnapshot?>(null) }
    var trailCenter by remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    LaunchedEffect(open?.trail?.id, open?.trail?.geometryComplete) {
        val trail = open?.trail
        if (trail == null) {
            val back = listCamera
            if (back != null && latestInputs.stillShows(trailCenter)) {
                latestMove(PhoneMapCoordinate(back.latitude, back.longitude), back.zoom)
            }
            listCamera = null
            trailCenter = null
            return@LaunchedEffect
        }
        if (listCamera == null) listCamera = latestInputs.camera()
        val bounds = phoneGpxOpenBounds(trail.geometry.map { it.location }) ?: return@LaunchedEffect
        snapshotFlow { mapShown }.first { it }
        val size = latestInputs.viewport
        val center = bounds.center()
        trailCenter = center
        latestMove(center, phoneGpxOpenZoom(bounds, size.width / density, size.height / density))
    }
}

/** The trail is still about where it was framed, so going back to the list may move the map. */
private fun PhoneMapFindTrailsInputs.stillShows(trailCenter: PhoneMapCoordinate?): Boolean {
    val view = camera().trailMapView(viewport)
    return trailCenter != null &&
        view != null &&
        haversineDistanceMeters(view.center, GeoPoint(trailCenter.latitude, trailCenter.longitude)) <= view.radiusMeters
}

internal fun PhoneMapCameraSnapshot.trailMapView(viewport: IntSize): TrailMapView? {
    val widthMeters = (groundResolutionMetersPerPixel ?: 0.0) * viewport.width
    return if (widthMeters > 0) TrailMapView(GeoPoint(latitude, longitude), widthMeters / 2) else null
}

/**
 * Changes when the map moves by about a twentieth of its width. Following a walker then still lets the map settle,
 * as their steps are much smaller.
 */
private fun TrailMapView.settledKey(): Triple<Int, Long, Long> {
    val scale = (log2(radiusMeters) * KEY_ZOOM_STEPS).roundToInt()
    val stepDegrees = 2.0.pow(scale / KEY_ZOOM_STEPS) * KEY_MOVE / METERS_PER_DEGREE
    return Triple(scale, (center.latitude / stepDegrees).roundToLong(), (center.longitude / stepDegrees).roundToLong())
}

@Composable
internal fun PhoneMapFindTrailsPanel(
    viewModel: FindTrailsViewModel,
    ui: MutableState<PhoneMapUiState>,
    isMetric: Boolean,
    navigation: MapNavigationActions,
    map: PhoneMapFindTrailsMapActions,
) {
    FindTrailsPanel(
        viewModel = viewModel,
        display = FindTrailsDisplay(isMetric, expanded = ui.value.toolPanel.mode == MapToolPanelMode.EXPANDED),
        actions =
            FindTrailsPanelActions(
                onClose = map.closeTab,
                onSearchPlace = {
                    ui.value = ui.value.collapseTool()
                    map.search(true)
                },
                onPickPlace = {
                    ui.value = ui.value.closeTool()
                    map.search(false)
                    viewModel.placePick.start()
                },
                onZoomIn = {
                    ui.value = ui.value.collapseTool()
                    map.zoomIn()
                },
                onOpenLibrary = { ui.value = ui.value.openToolPage(MapTool.LIBRARY, featureSettings = false) },
                onMoreInfo = { more -> ui.value = ui.value.run { if (more) expandTool() else collapseTool() } },
                onHike = navigation.onHikeTrail,
                onSendRoute = navigation.onSendRoute,
            ),
    )
}

internal class PhoneMapFindTrailsMapActions(
    /** Opens the place search, or closes it. */
    val search: (Boolean) -> Unit,
    val zoomIn: () -> Unit,
    val closeTab: () -> Unit,
)

internal fun phoneMapFindTrailsMapActions(
    camera: () -> PhoneMapCameraSnapshot,
    viewport: IntSize,
    focus: PhoneMapFocusActions,
    tabs: PhoneHikeViewModel?,
    search: (Boolean) -> Unit,
) = PhoneMapFindTrailsMapActions(
    search = search,
    zoomIn = {
        val shown = camera()
        focus.onTrailFit(PhoneMapCoordinate(shown.latitude, shown.longitude), shown.trailSearchZoom(viewport))
    },
    closeTab = { tabs?.closeTrails() },
)

/** Zooms in to where trails are listed, however far out the map is. */
internal fun PhoneMapCameraSnapshot.trailSearchZoom(viewport: IntSize): Double {
    val radiusMeters = trailMapView(viewport)?.radiusMeters ?: return zoom
    return zoom + log2(radiusMeters / ZOOMED_IN_RADIUS_METERS).coerceAtLeast(0.0)
}

private const val MAP_SETTLE_MILLIS = 600L
private const val KEY_ZOOM_STEPS = 8.0
private const val KEY_MOVE = 0.1
private const val METERS_PER_DEGREE = 111195.0
private const val ZOOMED_IN_RADIUS_METERS = 6000.0
