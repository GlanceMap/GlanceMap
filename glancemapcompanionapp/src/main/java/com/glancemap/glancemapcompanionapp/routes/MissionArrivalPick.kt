@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.rememberCurrentWeatherRequest
import com.glancemap.glancemapcompanionapp.weather.requestCurrentWeatherLocation
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.launch

/**
 * The "day done" dialog for the Mission tab. It steps aside while the hiker taps the map, and returns with the
 * tapped place, or the phone's position, already placed on the day's GPX.
 */
@Composable
internal fun MissionArrivalPickHost(
    state: MissionArrivalPickState,
    uiState: MissionPlanUiState,
    locate: suspend (dayId: String, point: GeoPoint) -> MissionArrivalFix?,
    onComplete: (dayId: String, arrivalMeters: Double?) -> Unit,
) {
    val day = uiState.planDays.firstOrNull { it.id == state.dayId && !it.isRestDay }
    LaunchedEffect(day == null) { if (day == null && state.dayId != null) state.cancel() }
    if (day == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notOnRoute = stringResource(R.string.day_done_not_on_route)
    val noLocation = stringResource(R.string.day_done_location_unavailable)
    val myLocation = stringResource(R.string.day_done_my_location)

    suspend fun place(point: GeoPoint) {
        val fix = locate(day.id, point)
        state.arrival = if (fix == null) MissionDayDoneArrival(message = notOnRoute) else MissionDayDoneArrival(fix)
    }
    LaunchedEffect(state.tappedPoint) {
        state.tappedPoint?.let { point ->
            place(point)
            state.consumeTap()
        }
    }
    val requestLocation =
        rememberCurrentWeatherRequest { granted ->
            if (!granted) {
                state.arrival = MissionDayDoneArrival(message = noLocation)
            } else {
                state.arrival = state.arrival.copy(locating = true, message = null)
                scope.launch {
                    val position = requestCurrentWeatherLocation(context, myLocation)
                    if (position == null) {
                        state.arrival = MissionDayDoneArrival(message = noLocation)
                    } else {
                        place(GeoPoint(position.latitude, position.longitude))
                    }
                }
            }
        }
    BackHandler(enabled = state.pickingOnMap) { state.pickingOnMap = false }
    if (!state.pickingOnMap) {
        MissionDayDoneDialog(
            day = day,
            range = uiState.arrivalRange(day.id),
            arrival = state.arrival,
            actions =
                MissionDayDoneActions(
                    onPickOnMap = {
                        state.arrival = state.arrival.copy(message = null)
                        state.pickingOnMap = true
                    },
                    onUseMyLocation = requestLocation,
                    onUsePlanned = { state.arrival = MissionDayDoneArrival() },
                ),
            onDismiss = state::cancel,
            onConfirm = { arrivalMeters ->
                onComplete(day.id, arrivalMeters)
                state.cancel()
            },
        )
    }
}

/** Shown in the Mission tab while the next map tap sets where the day really ended. */
@Composable
internal fun MissionArrivalPickBanner(
    state: MissionArrivalPickState,
    uiState: MissionPlanUiState,
) {
    val day = uiState.planDays.firstOrNull { it.id == state.dayId }
    if (!state.pickingOnMap || day == null) return
    Text(
        stringResource(R.string.day_done_map_hint, day.dayNumber),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
    TextButton(onClick = { state.pickingOnMap = false }, modifier = Modifier.testTag("day-done-map-cancel")) {
        Text(stringResource(R.string.common_action_cancel))
    }
}
