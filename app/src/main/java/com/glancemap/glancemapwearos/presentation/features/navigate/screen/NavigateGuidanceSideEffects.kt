package com.glancemap.glancemapwearos.presentation.features.navigate

import android.location.Location
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.isNonInteractive
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.WatchActiveHikePublisher
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.toActiveHikeSnapshot
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.GpxGuidanceSession
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.TurnByTurnGuidanceState
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingViewModel

/**
 * Side effects that follow turn-by-turn guidance while the interactive navigate screen is shown:
 * the adaptive screen-off GPS interval override and active-hike publishing to the phone.
 *
 * Called after the ambient early return in [NavigateScreen], so these effects stop in ambient mode.
 */
@Composable
internal fun NavigateGuidanceSideEffects(
    locationViewModel: LocationViewModel,
    traceRecordingViewModel: TraceRecordingViewModel,
    activeHikePublisher: WatchActiveHikePublisher,
    guidanceState: TurnByTurnGuidanceState,
    turnByTurnGuidanceSession: GpxGuidanceSession?,
    activeTurnByTurnGuidanceSession: GpxGuidanceSession?,
    turnByTurnGuidancePaused: Boolean,
    turnByTurnScreenOffGpsIntervalSeconds: Int,
    screenState: LocationScreenState,
    rawCurrentLocation: Location?,
    activityProfile: String,
    traceRecordingState: TraceRecordingUiState,
) {
    val adaptiveTurnByTurnScreenOffIntervalMs =
        if (
            turnByTurnScreenOffGpsIntervalSeconds ==
            SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS &&
            screenState.isNonInteractive &&
            activeTurnByTurnGuidanceSession != null
        ) {
            resolveAdaptiveTurnByTurnScreenOffIntervalMs(
                state = guidanceState,
                currentSpeedMps = rawCurrentLocation?.speed,
                activityProfile = activityProfile,
            )
        } else {
            null
        }
    LaunchedEffect(adaptiveTurnByTurnScreenOffIntervalMs) {
        locationViewModel.setTurnByTurnScreenOffIntervalOverride(
            intervalMs = adaptiveTurnByTurnScreenOffIntervalMs,
        )
    }
    DisposableEffect(locationViewModel) {
        onDispose {
            locationViewModel.setTurnByTurnScreenOffIntervalOverride(intervalMs = null)
        }
    }

    LaunchedEffect(
        guidanceState,
        turnByTurnGuidancePaused,
        turnByTurnGuidanceSession?.trackId,
        turnByTurnGuidanceSession?.trackTitle,
        traceRecordingState.active,
        traceRecordingState.paused,
        traceRecordingState.distanceMeters,
        traceRecordingState.startedAtMillis,
        traceRecordingState.pausedAtMillis,
        traceRecordingState.accumulatedPausedMillis,
        traceRecordingState.externalSpeedMps,
        traceRecordingState.latestLivePoint,
    ) {
        activeHikePublisher.publish(
            if (guidanceState.active || turnByTurnGuidancePaused) {
                guidanceState.toActiveHikeSnapshot(
                    routeId = turnByTurnGuidanceSession?.trackId,
                    paused = turnByTurnGuidancePaused,
                    pausedRouteTitle = turnByTurnGuidanceSession?.trackTitle,
                )
            } else if (traceRecordingState.active) {
                traceRecordingViewModel.uiState.value.toActiveHikeSnapshot()
            } else {
                guidanceState.toActiveHikeSnapshot(
                    routeId = null,
                    paused = false,
                    pausedRouteTitle = null,
                )
            },
            recording = traceRecordingViewModel.uiState.value,
        )
    }
}
