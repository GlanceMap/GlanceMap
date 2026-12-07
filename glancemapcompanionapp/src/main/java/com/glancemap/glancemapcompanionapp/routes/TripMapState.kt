package com.glancemap.glancemapcompanionapp.routes

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.routes.TripArrivalPickState
import com.glancemap.glancemapcompanionapp.routes.TripNightMapPickEffect
import com.glancemap.glancemapcompanionapp.routes.TripNightMapPickState
import com.glancemap.glancemapcompanionapp.routes.TripNightPreview
import com.glancemap.glancemapcompanionapp.routes.TripOverviewActions
import com.glancemap.glancemapcompanionapp.routes.TripOverviewMapLayer
import com.glancemap.glancemapcompanionapp.routes.TripOverviewPanel
import com.glancemap.glancemapcompanionapp.routes.TripPlanUiState
import com.glancemap.glancemapcompanionapp.routes.TripPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.rememberTripArrivalPickState
import com.glancemap.glancemapcompanionapp.routes.rememberTripNightMapPickState
import com.glancemap.glancemapcompanionapp.routes.toUpdate
import com.glancemap.glancemapcompanionapp.routes.tripMapLayer
import com.glancemap.glancemapcompanionapp.routes.tripStages
import com.glancemap.glancemapcompanionapp.routes.withSelectedNight
import kotlinx.coroutines.flow.first

/**
 * The Trip tab on the map: the day it shows, a night focused from the Library, a night being moved on the
 * trip profile, and picking the real stop or a night's place on the map.
 */
@Stable
internal class TripMapState(
    tabDayIdState: MutableState<String?>,
    val arrivalPick: TripArrivalPickState,
    val nightPick: TripNightMapPickState,
) {
    var tabDayId by tabDayIdState

    // A night dragged on the trip profile moves its moon on the map live. After a drop the preview stays until
    // the saved plan redraws the days, so the moon does not jump back to its old place in between.
    var nightPreview by mutableStateOf<TripNightPreview?>(null)
    var nightMoveSaving by mutableStateOf(false)

    /** Ends picking the real stop or a night's place, for example when the map or the Trip tab is left. */
    fun cancelMapPicks() {
        arrivalPick.pickingOnMap = false
        nightPick.cancel()
    }
}

@Composable
internal fun rememberTripMapState(): TripMapState {
    val tabDayId = rememberSaveable { mutableStateOf<String?>(null) }
    val arrivalPick = rememberTripArrivalPickState()
    val nightPick = rememberTripNightMapPickState()
    return remember(tabDayId, arrivalPick, nightPick) {
        TripMapState(tabDayId, arrivalPick, nightPick)
    }
}

/** The trip drawn on the map while the Trip tab shows the selected trip; null otherwise. */
@Composable
internal fun rememberTripMapLayer(
    state: TripMapState,
    tripTabId: String?,
    tripPlanUiState: TripPlanUiState,
): TripOverviewMapLayer? {
    val baseLayer =
        remember(
            tripTabId,
            tripPlanUiState.days,
            tripPlanUiState.planDays,
            state.tabDayId,
        ) {
            tripTabId?.takeIf { it == tripPlanUiState.selectedTripId }?.let {
                tripPlanUiState.tripStages().tripMapLayer(state.tabDayId)
            }
        }
    LaunchedEffect(tripPlanUiState.days, tripPlanUiState.message) {
        state.nightMoveSaving = false
        state.nightPreview = null
    }
    return remember(baseLayer, state.nightPreview, state.nightPick.dayId) {
        baseLayer?.withNightAt(state.nightPreview)?.withSelectedNight(state.nightPick.dayId)
    }
}

/**
 * Runs the Trip tab's picks on the map. The host ends them with [TripMapState.cancelMapPicks] when
 * the map or the tab is left.
 */
@Composable
internal fun TripMapPickEffects(
    state: TripMapState,
    hikeController: PhoneHikeViewModel,
    tripPlanViewModel: TripPlanViewModel,
) {
    val context = LocalContext.current
    TripNightMapPickEffect(
        state = state.nightPick,
        hikeController = hikeController,
        locate = tripPlanViewModel::arrivalNear,
        onMove = { dayId, gpxEndMeters ->
            // Recorded like a drag, so Undo puts a night moved from the map back too.
            tripPlanViewModel.uiState.value
                .tripStages()
                .nightHandles()
                .firstOrNull { it.dayId == dayId }
                ?.let { state.nightPick.undo.record(TripNightUndo(dayId, it.gpxEndMeters)) }
            tripPlanViewModel.changeDay(dayId) { day -> day.toUpdate().copy(endDistanceMeters = gpxEndMeters) }
        },
        onOffTrack = {
            Toast.makeText(context, R.string.trip_night_pick_off_track, Toast.LENGTH_SHORT).show()
        },
    )
    // The map already knows how to hand one tapped point to the Hike panel; the Trip tab borrows that.
    LaunchedEffect(state.arrivalPick.pickingOnMap) {
        if (state.arrivalPick.pickingOnMap) {
            hikeController.pickMapPoint(state.arrivalPick::onMapTap)
            // Back, or closing the panel, cancels the pick on the map's side.
            hikeController.state.first { !it.pickingCheckpoint }
            state.arrivalPick.pickingOnMap = false
        } else {
            hikeController.cancelMapPoint()
        }
    }
}

/** The Hike panel's Trip tab for [tripId]. */
@Composable
internal fun TripTab(
    tripId: String,
    state: TripMapState,
    tripPlanViewModel: TripPlanViewModel,
    hikeController: PhoneHikeViewModel,
    onOpenPlan: () -> Unit,
) {
    val tripPlanUiState by tripPlanViewModel.uiState.collectAsStateWithLifecycle()
    TripOverviewPanel(
        uiState = tripPlanUiState,
        tripId = tripId,
        selectedDayId = state.tabDayId,
        actions =
            TripOverviewActions(
                onSelectDay = { state.tabDayId = it },
                onOpenDay = hikeController::openTripDay,
                onMoveNight = { dayId, gpxEndMeters ->
                    state.nightMoveSaving = true
                    tripPlanViewModel.changeDay(dayId) { day ->
                        day.toUpdate().copy(endDistanceMeters = gpxEndMeters)
                    }
                },
                onPreviewNight = { preview ->
                    if (preview != null || !state.nightMoveSaving) {
                        state.nightPreview = preview
                    }
                },
                onMarkDone = state.arrivalPick::begin,
                onReopenDay = { dayId ->
                    tripPlanViewModel.changeDay(dayId) { day ->
                        day.toUpdate().copy(completed = false)
                    }
                },
                onRebalance = tripPlanViewModel::rebalanceRemainingDays,
                onRemoveDay = tripPlanViewModel::removeDay,
                onOpenPlan = onOpenPlan,
                onUseTrip = { tripPlanViewModel.selectTrip(tripId) },
            ),
        arrivalPick = state.arrivalPick,
        nightPick = state.nightPick,
    )
}
