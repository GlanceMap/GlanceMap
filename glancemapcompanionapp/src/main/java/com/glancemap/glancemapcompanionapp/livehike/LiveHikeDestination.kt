package com.glancemap.glancemapcompanionapp.livehike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.livehike.LiveHikeDashboardScreen
import com.glancemap.glancemapcompanionapp.livehike.LiveHikeDashboardWaitingScreen
import com.glancemap.glancemapcompanionapp.livehike.LiveWatchEndedRecording
import com.glancemap.glancemapcompanionapp.routes.MissionPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.liveHikeWeatherContext
import com.glancemap.glancemapcompanionapp.routes.matchesActiveHike
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import com.glancemap.shared.transfer.ActiveHikePhase

/** The live dashboard of the hike recording on the watch, or a waiting page while none is running. */
@Composable
internal fun LiveHikeDestination(
    viewModel: FileTransferViewModel,
    missionPlanViewModel: MissionPlanViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activeHikeSnapshot by viewModel.activeHikeSnapshot.collectAsStateWithLifecycle()
    val endedRecording by viewModel.endedRecording.collectAsStateWithLifecycle()
    val liveHikeSyncEnabled by viewModel.liveHikeSyncEnabled.collectAsStateWithLifecycle()
    val missionPlanUiState by missionPlanViewModel.uiState.collectAsStateWithLifecycle()
    val onSyncEnabledChanged: (Boolean) -> Unit = { enabled ->
        viewModel.setLiveHikeSyncEnabled(context, enabled)
    }
    val runningUpdate =
        activeHikeSnapshot?.takeIf { it.snapshot.phase != ActiveHikePhase.IDLE }
            ?: endedRecording?.last
    runningUpdate?.let { update ->
        val activeMissionDay =
            missionPlanUiState.selectedDay?.takeIf { dayUi ->
                dayUi.matchesActiveHike(update.snapshot)
            }
        val weather =
            activeMissionDay?.let { dayUi ->
                missionPlanUiState.weatherByDayId[dayUi.day.id]
                    ?.takeIf { state ->
                        state.plannedDate == dayUi.day.plannedDate &&
                            state.plannedStartTime == dayUi.day.plannedStartTime
                    }
            }
        LiveHikeDashboardScreen(
            update = update,
            endedRecording =
                endedRecording?.let { LiveWatchEndedRecording(it, viewModel::clearEndedRecording) },
            weather = activeMissionDay?.liveHikeWeatherContext(weather),
            onLoadWeather =
                activeMissionDay?.let { dayUi ->
                    { forceRefresh ->
                        missionPlanViewModel.loadDayWeather(dayUi.day.id, forceRefresh)
                    }
                },
            onSyncEnabledChanged = onSyncEnabledChanged,
            onBack = onBack,
        )
    } ?: LiveHikeDashboardWaitingScreen(
        syncEnabled = liveHikeSyncEnabled,
        watchIdle = liveHikeSyncEnabled && activeHikeSnapshot != null,
        onSyncEnabledChanged = onSyncEnabledChanged,
        onBack = onBack,
    )
}
