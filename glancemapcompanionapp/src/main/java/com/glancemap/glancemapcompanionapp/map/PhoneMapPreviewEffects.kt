package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.gpxopen.center
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenBounds
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenZoom
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsUiState
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsViewModel
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.flow.first

/**
 * The camera and panel effects of lines previewed on the map: Find trails ([findTrails]), and the Snap to trails
 * preview, framed once when it appears.
 */
@Composable
internal fun PhoneMapPreviewEffects(
    findTrails: FindTrailsViewModel,
    ui: MutableState<PhoneMapUiState>,
    inputs: PhoneMapFindTrailsInputs,
    openTrailsTab: suspend () -> Unit,
    moveCamera: (PhoneMapCoordinate, Double) -> Unit,
) {
    PhoneMapFindTrailsEffects(findTrails, ui, inputs, openTrailsTab, moveCamera)
    PhoneSnapTrailsCameraEffect(inputs, moveCamera)
}

/** Frames the snapped route and its recording in the map above the panel once the preview is ready. */
@Composable
private fun PhoneSnapTrailsCameraEffect(
    inputs: PhoneMapFindTrailsInputs,
    moveCamera: (PhoneMapCoordinate, Double) -> Unit,
) {
    val snap: PhoneSnapTrailsViewModel = viewModel(factory = PhoneSnapTrailsViewModel.Factory)
    val state by snap.state.collectAsStateWithLifecycle()
    val preview = state as? PhoneSnapTrailsUiState.Preview
    val density = LocalDensity.current.density.toDouble()
    val latestMove by rememberUpdatedState(moveCamera)
    val latestInputs by rememberUpdatedState(inputs)
    val mapShown by rememberUpdatedState(inputs.mapActive && inputs.viewport.height > 0)
    LaunchedEffect(preview?.result) {
        val shown = preview ?: return@LaunchedEffect
        val points = (shown.result.points + shown.recorded).map { it.location }
        val bounds = phoneGpxOpenBounds(points) ?: return@LaunchedEffect
        snapshotFlow { mapShown }.first { it }
        val size = latestInputs.viewport
        latestMove(bounds.center(), phoneGpxOpenZoom(bounds, size.width / density, size.height / density))
    }
}
