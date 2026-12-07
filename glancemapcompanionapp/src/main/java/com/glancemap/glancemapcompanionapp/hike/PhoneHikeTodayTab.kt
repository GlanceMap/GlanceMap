package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMissionDayDone
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMissionRequest
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteActions
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeStartAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabCallbacks
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWorkspace
import com.glancemap.glancemapcompanionapp.hike.missionSource
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.phoneHikeSendToWatchState
import com.glancemap.glancemapcompanionapp.hike.phoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.tabSection
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDayUi
import com.glancemap.glancemapcompanionapp.routes.MissionPlanUiState
import com.glancemap.glancemapcompanionapp.routes.MissionRouteSource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState

/** Where the open activity's GPX lives, which decides what Send to watch and Plan as a mission do. */
private data class TodayHikeSources(
    val watchTarget: PhoneHikeWatchTarget?,
    val gpxFile: PhoneHikeGpxFile?,
    /** Read when Create is tapped, so a received copy's export id matches the file at that moment. */
    val missionSource: (() -> MissionRouteSource)?,
)

@Composable
internal fun PhoneHikeTodayTab(
    hikeController: PhoneHikeViewModel,
    start: PhoneHikeStartAction,
    inputs: PhoneHikeTodayInputs,
    callbacks: PhoneHikeTabCallbacks,
    /** With no activity open: opens Mission Plan to plan a multi-day hike. */
    onPlanMultiDayHike: (() -> Unit)? = null,
) {
    val hike by hikeController.state.collectAsStateWithLifecycle()
    var planningMission by remember { mutableStateOf(false) }
    val libraryState = inputs.libraryState
    val missionPlanUiState = inputs.missionPlanUiState
    val sources = rememberTodayHikeSources(hikeController, libraryState, missionPlanUiState)
    PhoneHikeWorkspace(
        hikeController,
        start,
        todayHikeRouteActions(sources, inputs, callbacks, onPlanMultiDayHike) { source, request ->
            planningMission = true
            callbacks.onPlanMission(source, request, hike.plan?.startTime)
        },
    ) {
        if (libraryState.isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        libraryState.message?.takeIf(String::isNotBlank)?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (planningMission) {
            missionPlanUiState.message?.takeIf(String::isNotBlank)?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun rememberTodayHikeSources(
    hikeController: PhoneHikeViewModel,
    libraryState: RouteLibraryUiState,
    missionPlanUiState: MissionPlanUiState,
): TodayHikeSources {
    val hike by hikeController.state.collectAsStateWithLifecycle()
    val watchTarget =
        remember(hike.model, libraryState.routes, missionPlanUiState.days) {
            hike.model?.let { model ->
                phoneHikeWatchTarget(
                    model.tabSection(),
                    libraryState.routes,
                    missionPlanUiState.days.map(MissionPlanDayUi::day),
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
    val missionSource: (() -> MissionRouteSource)? =
        when {
            watchTarget?.day != null -> null
            watchTarget != null -> {
                { MissionRouteSource.Library(watchTarget.routeId) }
            }
            gpxFile != null -> {
                { gpxFile.missionSource() }
            }
            else -> null
        }
    return TodayHikeSources(watchTarget, gpxFile, missionSource)
}

private fun todayHikeRouteActions(
    sources: TodayHikeSources,
    inputs: PhoneHikeTodayInputs,
    callbacks: PhoneHikeTabCallbacks,
    onPlanMultiDayHike: (() -> Unit)?,
    onPlanMission: (MissionRouteSource, PhoneHikeMissionRequest) -> Unit,
): PhoneHikeRouteActions {
    val watchTarget = sources.watchTarget
    val gpxFile = sources.gpxFile
    val missionDay = watchTarget?.day
    return PhoneHikeRouteActions(
        sendToWatch =
            phoneHikeSendToWatchState(
                inputs.watchEnabled,
                hasGpx = watchTarget != null || gpxFile != null,
                preparing = inputs.missionPlanUiState.isPreparingTransfer,
            ),
        onSendToWatch = {
            when {
                watchTarget != null -> callbacks.onSendRoute(watchTarget)
                gpxFile != null -> callbacks.onSendFile(gpxFile)
            }
        },
        onPlanMission =
            sources.missionSource?.let { source ->
                { request -> onPlanMission(source(), request) }
            },
        onMissionOverview = missionDay?.adventureId?.let { id -> { callbacks.onMissionOverview(id) } },
        missionDayDone =
            missionDay?.takeUnless { it.isRestDay }?.let { day ->
                val adventureId = day.adventureId
                PhoneHikeMissionDayDone(day.completed) {
                    when {
                        day.completed -> callbacks.onReopenMissionDay(day.id)
                        adventureId != null -> callbacks.onMissionDayDone(adventureId, day.id)
                    }
                }
            },
        onPlanMultiDayHike = onPlanMultiDayHike,
    )
}
