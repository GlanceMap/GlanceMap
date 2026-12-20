package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteActions
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeStartAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabCallbacks
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripDayDone
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWorkspace
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.phoneHikeSendToWatchState
import com.glancemap.glancemapcompanionapp.hike.phoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.tabSection
import com.glancemap.glancemapcompanionapp.hike.tripSource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.routes.TripPlanDayUi
import com.glancemap.glancemapcompanionapp.routes.TripPlanUiState
import com.glancemap.glancemapcompanionapp.routes.TripRouteSource

/** Where the open activity's GPX lives, which decides what Send to watch and Plan as a trip do. */
private data class TodayHikeSources(
    val watchTarget: PhoneHikeWatchTarget?,
    val gpxFile: PhoneHikeGpxFile?,
    /** Read when Create is tapped, so a received copy's export id matches the file at that moment. */
    val tripSource: (() -> TripRouteSource)?,
)

@Composable
internal fun PhoneHikeTodayTab(
    hikeController: PhoneHikeViewModel,
    start: PhoneHikeStartAction,
    inputs: PhoneHikeTodayInputs,
    callbacks: PhoneHikeTabCallbacks,
    /** With no activity open: opens Trip Plan to plan a multi-day trip. */
    onPlanMultiDayHike: (() -> Unit)? = null,
) {
    val hike by hikeController.state.collectAsStateWithLifecycle()
    var planningTrip by remember { mutableStateOf(false) }
    val libraryState = inputs.libraryState
    val tripPlanUiState = inputs.tripPlanUiState
    val sources = rememberTodayHikeSources(hikeController, libraryState, tripPlanUiState)
    TripDayTabName(hikeController, hike.model?.route?.id, sources.watchTarget?.day)
    PhoneHikeOpenTimingEffect(hike.model?.route?.id, hike.model)
    PhoneHikeWorkspace(
        hikeController,
        start,
        todayHikeRouteActions(sources, inputs, callbacks.sendingActivates(hikeController), onPlanMultiDayHike) {
            source,
            request,
            ->
            planningTrip = true
            callbacks.onPlanTrip(source, request, hike.plan?.startTime)
        },
        playback = { timeline ->
            hike.model?.let { model ->
                rememberActivityPlayback(
                    hikeController.playback,
                    ActivityPlaybackPlan(model, timeline, hike.plan?.departureInstant(hike.routeZone())),
                    hike.routeZone(),
                )
            } ?: PhoneHikePlayback()
        },
    ) {
        if (libraryState.isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        libraryState.message?.takeIf(String::isNotBlank)?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (planningTrip) {
            tripPlanUiState.message?.takeIf(String::isNotBlank)?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Sending the open activity to the watch also makes it the Active activity. */
private fun PhoneHikeTabCallbacks.sendingActivates(hikeController: PhoneHikeViewModel): PhoneHikeTabCallbacks =
    PhoneHikeTabCallbacks(
        onSendRoute = { target ->
            hikeController.requestActivate()
            onSendRoute(target)
        },
        onSendFile = { file ->
            hikeController.requestActivate()
            onSendFile(file)
        },
        onPlanTrip = onPlanTrip,
        onTripOverview = onTripOverview,
        onTripDayDone = onTripDayDone,
        onReopenTripDay = onReopenTripDay,
    )

/** The open trip day's tab follows the trip, and a tab saved before tabs knew their day gets its name. */
@Composable
private fun TripDayTabName(
    hikeController: PhoneHikeViewModel,
    routeId: String?,
    day: TripPlanDay?,
) {
    LaunchedEffect(routeId, day) {
        if (routeId != null && day != null) hikeController.nameTripDayTab(routeId, day)
    }
}

@Composable
private fun rememberTodayHikeSources(
    hikeController: PhoneHikeViewModel,
    libraryState: RouteLibraryUiState,
    tripPlanUiState: TripPlanUiState,
): TodayHikeSources {
    val hike by hikeController.state.collectAsStateWithLifecycle()
    val watchTarget =
        remember(hike.model, libraryState.routes, tripPlanUiState.days) {
            hike.model?.let { model ->
                phoneHikeWatchTarget(
                    model.tabSection(),
                    libraryState.routes,
                    tripPlanUiState.days.map(TripPlanDayUi::day),
                )
            }
        }
    // A GPX from the folder picked in storage, or one received from the watch, gets the same actions.
    val gpxFile =
        remember(hike.model) {
            hike.model
                ?.route
                ?.trackId
                ?.let(::phoneHikeGpxFile)
        }
    val tripSource: (() -> TripRouteSource)? =
        when {
            watchTarget?.day != null -> null
            watchTarget != null -> {
                { TripRouteSource.Library(watchTarget.routeId) }
            }
            gpxFile != null -> {
                { gpxFile.tripSource() }
            }
            else -> null
        }
    return TodayHikeSources(watchTarget, gpxFile, tripSource)
}

private fun todayHikeRouteActions(
    sources: TodayHikeSources,
    inputs: PhoneHikeTodayInputs,
    callbacks: PhoneHikeTabCallbacks,
    onPlanMultiDayHike: (() -> Unit)?,
    onPlanTrip: (TripRouteSource, PhoneHikeTripRequest) -> Unit,
): PhoneHikeRouteActions {
    val watchTarget = sources.watchTarget
    val gpxFile = sources.gpxFile
    val tripDay = watchTarget?.day
    return PhoneHikeRouteActions(
        sendToWatch =
            phoneHikeSendToWatchState(
                inputs.watchEnabled,
                hasGpx = watchTarget != null || gpxFile != null,
                preparing = inputs.tripPlanUiState.isPreparingTransfer,
            ),
        onSendToWatch = {
            when {
                watchTarget != null -> callbacks.onSendRoute(watchTarget)
                gpxFile != null -> callbacks.onSendFile(gpxFile)
            }
        },
        onPlanTrip =
            sources.tripSource?.let { source ->
                { request -> onPlanTrip(source(), request) }
            },
        tripDay =
            tripDay?.let { day ->
                day.tripId?.let { id -> PhoneHikeTripDayLink(day) { callbacks.onTripOverview(id) } }
            },
        tripDayDone =
            tripDay?.takeUnless { it.isRestDay }?.let { day ->
                val tripId = day.tripId
                PhoneHikeTripDayDone(day.completed, day.dayNumber) {
                    when {
                        day.completed -> callbacks.onReopenTripDay(day.id)
                        tripId != null -> callbacks.onTripDayDone(tripId, day.id)
                    }
                }
            },
        onPlanMultiDayHike = onPlanMultiDayHike,
    )
}
