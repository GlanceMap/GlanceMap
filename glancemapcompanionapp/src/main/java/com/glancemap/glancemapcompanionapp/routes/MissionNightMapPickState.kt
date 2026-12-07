package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.haversineMeters
import kotlinx.coroutines.flow.first

/**
 * Moving a night from the map: a long-press on its moon selects it, then a tap on the track drops it there. The
 * night moves exactly as when its dot is dragged on the trip profile, within the same limits.
 */
@Stable
internal class MissionNightMapPickState {
    /** The day whose night is selected, or null when no night is being moved. */
    var dayId by mutableStateOf<String?>(null)
        private set

    /** How far from the track a tap may land, from the map's scale when the moon was selected. */
    var reachMeters by mutableStateOf(0.0)
        private set

    /** Night moves, dragged on the trip profile or tapped on the map, for the trip tab's undo. */
    val undo = MissionNightUndoHistory()

    /** Bumped to wait for another tap after one that missed the track. */
    var attempt by mutableIntStateOf(0)
        private set

    fun select(
        dayId: String,
        reachMeters: Double,
    ) {
        this.dayId = dayId
        this.reachMeters = reachMeters
    }

    fun retry() {
        attempt += 1
    }

    fun cancel() {
        dayId = null
    }
}

@Composable
internal fun rememberMissionNightMapPickState(): MissionNightMapPickState = remember { MissionNightMapPickState() }

/** The movable night whose moon is within [reachMeters] of a long-press at [point], if any. */
internal fun MissionTripMapLayer.movableNightAt(
    stages: List<MissionTripStage>,
    point: PhoneMapCoordinate,
    reachMeters: Double,
): String? {
    val movable = stages.nightHandles().map(MissionNightHandle::dayId).toSet()
    val pressed = GeoPoint(point.latitude, point.longitude)
    return dayMarkers
        .filter { (dayId, _) -> dayId in movable }
        .map { (dayId, marker) ->
            dayId to haversineMeters(pressed, GeoPoint(marker.point.latitude, marker.point.longitude))
        }.filter { (_, meters) -> meters <= reachMeters }
        .minByOrNull { (_, meters) -> meters }
        ?.first
}

/** The same layer with the selected night drawn in the selection colour, so the hiker sees which one moves. */
internal fun MissionTripMapLayer.withSelectedNight(dayId: String?): MissionTripMapLayer =
    if (dayId == null) {
        this
    } else {
        copy(
            dayMarkers =
                dayMarkers.map { (id, marker) ->
                    id to if (id == dayId) marker.copy(colorArgb = MISSION_SELECTED_NIGHT_ARGB) else marker
                },
        )
    }

/**
 * Waits for the tap that drops the selected night, borrowing the map's one-point pick. A tap off the night's
 * track asks again; Back or Cancel ends the move.
 */
@Composable
internal fun MissionNightMapPickEffect(
    state: MissionNightMapPickState,
    hikeController: PhoneHikeViewModel,
    locate: suspend (dayId: String, point: GeoPoint) -> MissionArrivalFix?,
    onMove: (dayId: String, gpxEndMeters: Double) -> Unit,
    onOffTrack: () -> Unit,
) {
    val latestLocate by rememberUpdatedState(locate)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnOffTrack by rememberUpdatedState(onOffTrack)
    LaunchedEffect(state.dayId, state.attempt) {
        val dayId = state.dayId ?: return@LaunchedEffect
        var tapped: GeoPoint? = null
        try {
            hikeController.pickMapPoint { tapped = it }
            hikeController.state.first { !it.pickingCheckpoint }
        } finally {
            if (tapped == null) hikeController.cancelMapPoint()
        }
        val point = tapped
        if (point == null) {
            state.cancel()
            return@LaunchedEffect
        }
        val fix = latestLocate(dayId, point)
        if (fix == null || fix.offRouteMeters > maxOf(MIN_OFF_TRACK_METERS, state.reachMeters)) {
            latestOnOffTrack()
            state.retry()
        } else {
            latestOnMove(dayId, fix.arrivalMeters)
            state.cancel()
        }
    }
}

/** "Night 3 selected · tap the track where it should go." with Cancel, at the top of the Mission tab. */
@Composable
internal fun MissionNightMapPickBanner(
    state: MissionNightMapPickState,
    uiState: MissionPlanUiState,
) {
    val day = uiState.planDays.firstOrNull { it.id == state.dayId } ?: return
    Text(
        stringResource(R.string.mission_night_pick_hint, day.dayNumber),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
    TextButton(onClick = state::cancel, modifier = Modifier.testTag("mission-night-pick-cancel")) {
        Text(stringResource(R.string.common_action_cancel))
    }
}

private const val MIN_OFF_TRACK_METERS = 150.0
private const val MISSION_SELECTED_NIGHT_ARGB = 0xFF1F2937.toInt()
