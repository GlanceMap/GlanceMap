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
import com.glancemap.glancemapcompanionapp.routes.MissionArrivalPickState
import com.glancemap.glancemapcompanionapp.routes.MissionNightMapPickEffect
import com.glancemap.glancemapcompanionapp.routes.MissionNightMapPickState
import com.glancemap.glancemapcompanionapp.routes.MissionNightPreview
import com.glancemap.glancemapcompanionapp.routes.MissionPlanUiState
import com.glancemap.glancemapcompanionapp.routes.MissionPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.MissionTripActions
import com.glancemap.glancemapcompanionapp.routes.MissionTripMapLayer
import com.glancemap.glancemapcompanionapp.routes.MissionTripPanel
import com.glancemap.glancemapcompanionapp.routes.rememberMissionArrivalPickState
import com.glancemap.glancemapcompanionapp.routes.rememberMissionNightMapPickState
import com.glancemap.glancemapcompanionapp.routes.toUpdate
import com.glancemap.glancemapcompanionapp.routes.tripMapLayer
import com.glancemap.glancemapcompanionapp.routes.tripStages
import com.glancemap.glancemapcompanionapp.routes.withSelectedNight
import kotlinx.coroutines.flow.first

/**
 * The Mission tab on the map: the day it shows, a night focused from the Library, a night being moved on the
 * trip profile, and picking the real stop or a night's place on the map.
 */
@Stable
internal class MissionMapState(
    tabDayIdState: MutableState<String?>,
    val arrivalPick: MissionArrivalPickState,
    val nightPick: MissionNightMapPickState,
) {
    var tabDayId by tabDayIdState

    /** The day whose night the map centres on, with a key so the same night can be focused again. */
    var libraryNightFocus by mutableStateOf<Pair<String, String>?>(null)

    // A night dragged on the trip profile moves its moon on the map live. After a drop the preview stays until
    // the saved plan redraws the days, so the moon does not jump back to its old place in between.
    var nightPreview by mutableStateOf<MissionNightPreview?>(null)
    var nightMoveSaving by mutableStateOf(false)

    /** Ends picking the real stop or a night's place, for example when the map or the Mission tab is left. */
    fun cancelMapPicks() {
        arrivalPick.pickingOnMap = false
        nightPick.cancel()
    }
}

@Composable
internal fun rememberMissionMapState(): MissionMapState {
    val tabDayId = rememberSaveable { mutableStateOf<String?>(null) }
    val arrivalPick = rememberMissionArrivalPickState()
    val nightPick = rememberMissionNightMapPickState()
    return remember(tabDayId, arrivalPick, nightPick) {
        MissionMapState(tabDayId, arrivalPick, nightPick)
    }
}

/** The trip drawn on the map while the Mission tab shows the selected adventure; null otherwise. */
@Composable
internal fun rememberMissionMapLayer(
    state: MissionMapState,
    missionTabId: String?,
    missionPlanUiState: MissionPlanUiState,
): MissionTripMapLayer? {
    val baseLayer =
        remember(
            missionTabId,
            missionPlanUiState.days,
            missionPlanUiState.planDays,
            state.tabDayId,
            state.libraryNightFocus,
        ) {
            missionTabId?.takeIf { it == missionPlanUiState.selectedAdventureId }?.let {
                val layer = missionPlanUiState.tripStages().tripMapLayer(state.tabDayId)
                val nightFocus = state.libraryNightFocus
                val marker = layer.dayMarkers.firstOrNull { (dayId, _) -> dayId == nightFocus?.first }?.second
                if (nightFocus != null && marker != null) {
                    layer.copy(focus = marker.point, focusKey = nightFocus.second)
                } else {
                    layer
                }
            }
        }
    LaunchedEffect(missionPlanUiState.days, missionPlanUiState.message) {
        state.nightMoveSaving = false
        state.nightPreview = null
    }
    return remember(baseLayer, state.nightPreview, state.nightPick.dayId) {
        baseLayer?.withNightAt(state.nightPreview)?.withSelectedNight(state.nightPick.dayId)
    }
}

/**
 * Runs the Mission tab's picks on the map. The host ends them with [MissionMapState.cancelMapPicks] when
 * the map or the tab is left.
 */
@Composable
internal fun MissionMapPickEffects(
    state: MissionMapState,
    hikeController: PhoneHikeViewModel,
    missionPlanViewModel: MissionPlanViewModel,
) {
    val context = LocalContext.current
    MissionNightMapPickEffect(
        state = state.nightPick,
        hikeController = hikeController,
        locate = missionPlanViewModel::arrivalNear,
        onMove = { dayId, gpxEndMeters ->
            missionPlanViewModel.changeDay(dayId) { day -> day.toUpdate().copy(endDistanceMeters = gpxEndMeters) }
        },
        onOffTrack = {
            Toast.makeText(context, R.string.mission_night_pick_off_track, Toast.LENGTH_SHORT).show()
        },
    )
    // The map already knows how to hand one tapped point to the Hike panel; the Mission tab borrows that.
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

/** The Hike panel's Mission tab for [adventureId]. */
@Composable
internal fun MissionTab(
    adventureId: String,
    state: MissionMapState,
    missionPlanViewModel: MissionPlanViewModel,
    hikeController: PhoneHikeViewModel,
    onOpenPlan: () -> Unit,
) {
    val missionPlanUiState by missionPlanViewModel.uiState.collectAsStateWithLifecycle()
    MissionTripPanel(
        uiState = missionPlanUiState,
        missionAdventureId = adventureId,
        selectedDayId = state.tabDayId,
        actions =
            MissionTripActions(
                onSelectDay = {
                    state.libraryNightFocus = null
                    state.tabDayId = it
                },
                onOpenDay = hikeController::openMissionDay,
                onMoveNight = { dayId, gpxEndMeters ->
                    state.nightMoveSaving = true
                    missionPlanViewModel.changeDay(dayId) { day ->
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
                    missionPlanViewModel.changeDay(dayId) { day ->
                        day.toUpdate().copy(completed = false)
                    }
                },
                onRebalance = missionPlanViewModel::rebalanceRemainingDays,
                onRemoveDay = missionPlanViewModel::removeDay,
                onOpenPlan = onOpenPlan,
                onUseAdventure = { missionPlanViewModel.selectAdventure(adventureId) },
            ),
        arrivalPick = state.arrivalPick,
        nightPick = state.nightPick,
    )
}
