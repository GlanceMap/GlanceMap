package com.glancemap.glancemapcompanionapp.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.TrailPlacePick
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptPosition
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Asks for the tap; [interrupted] when search or another map prompt takes the map over. */
@Composable
internal fun BoxScope.PhoneMapTrailPlacePickPrompt(
    pick: TrailPlacePick,
    interrupted: Boolean,
) {
    if (!pick.picking) return
    LaunchedEffect(interrupted) { if (interrupted) pick.abandon() }
    BackHandler(onBack = pick::cancel)
    PhoneMapPromptCard(
        title = stringResource(R.string.trails_action_pick),
        hint = stringResource(R.string.trails_pick_hint),
        onCancel = pick::cancel,
        position = PhoneMapPromptPosition.TOP_FULL_WIDTH,
    )
}

/** Brings the panel back after a pick and zooms the map to where trails are listed around the tapped place. */
@Composable
internal fun PhoneMapTrailPlacePickEffect(
    pick: TrailPlacePick,
    ui: MutableState<PhoneMapUiState>,
    inputs: PhoneMapFindTrailsInputs,
    openTab: suspend () -> Unit,
    moveCamera: (PhoneMapCoordinate, Double) -> Unit,
) {
    val panel = ui.value.toolPanel
    val takenOver = panel.mode != MapToolPanelMode.CLOSED || ui.value.toolLauncherExpanded
    LaunchedEffect(pick.picking, takenOver) { if (pick.picking && takenOver) pick.abandon() }
    val latestInputs by rememberUpdatedState(inputs)
    val latestMove by rememberUpdatedState(moveCamera)
    LaunchedEffect(pick.ended) {
        val end = pick.ended ?: return@LaunchedEffect
        ui.value = ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
        openTab()
        end.place?.let { place ->
            // The place belongs in the middle of the map the panel leaves, so the panel has to be there first.
            withTimeoutOrNull(PANEL_OPEN_MILLIS) { snapshotFlow { latestInputs.shown }.first { it } }
            val zoom = latestInputs.camera().trailSearchZoom(latestInputs.viewport)
            latestMove(PhoneMapCoordinate(place.latitude, place.longitude), zoom)
        }
        pick.handled()
    }
}

internal fun PhoneMapCoordinate.toGeoPoint() = GeoPoint(latitude, longitude)

private const val PANEL_OPEN_MILLIS = 1_000L
