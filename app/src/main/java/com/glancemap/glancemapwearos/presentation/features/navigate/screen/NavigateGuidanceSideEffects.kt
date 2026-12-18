package com.glancemap.glancemapwearos.presentation.features.navigate.screen

import android.location.Location
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.isNonInteractive
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.navigate.LocationViewModel
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.WatchActiveHikePublisher
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.toActiveHikeSnapshot
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.GpxGuidanceSession
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.TurnByTurnGuidanceState
import com.glancemap.glancemapwearos.presentation.features.navigate.resolveAdaptiveTurnByTurnScreenOffIntervalMs
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingViewModel

/**
 * Side effects that follow turn-by-turn guidance while the interactive navigate screen is shown:
 * the adaptive screen-off GPS interval override, then active-hike publishing to the phone.
 *
 * Called after the ambient early return in `NavigateScreen`, so these effects stop in ambient mode.
 */
@Composable
internal fun NavigateGuidanceSideEffects(
    locationViewModel: LocationViewModel,
    traceRecordingViewModel: TraceRecordingViewModel,
    activeHikePublisher: WatchActiveHikePublisher,
    inputs: NavigateGuidanceEffectInputs,
) {
    TurnByTurnScreenOffIntervalEffect(locationViewModel = locationViewModel, inputs = inputs)
    ActiveHikePublishingEffect(
        traceRecordingViewModel = traceRecordingViewModel,
        activeHikePublisher = activeHikePublisher,
        inputs = inputs,
    )
}

/** Guidance and recording state read by [NavigateGuidanceSideEffects]. */
internal data class NavigateGuidanceEffectInputs(
    val guidanceState: TurnByTurnGuidanceState,
    val turnByTurnGuidanceSession: GpxGuidanceSession?,
    val activeTurnByTurnGuidanceSession: GpxGuidanceSession?,
    val turnByTurnGuidancePaused: Boolean,
    val turnByTurnScreenOffGpsIntervalSeconds: Int,
    val screenState: LocationScreenState,
    val rawCurrentLocation: Location?,
    val activityProfile: String,
    val traceRecordingState: TraceRecordingUiState,
)

@Composable
private fun TurnByTurnScreenOffIntervalEffect(
    locationViewModel: LocationViewModel,
    inputs: NavigateGuidanceEffectInputs,
) {
    val adaptiveTurnByTurnScreenOffIntervalMs =
        if (
            inputs.turnByTurnScreenOffGpsIntervalSeconds ==
            SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS &&
            inputs.screenState.isNonInteractive &&
            inputs.activeTurnByTurnGuidanceSession != null
        ) {
            resolveAdaptiveTurnByTurnScreenOffIntervalMs(
                state = inputs.guidanceState,
                currentSpeedMps = inputs.rawCurrentLocation?.speed,
                activityProfile = inputs.activityProfile,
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
}

@Composable
private fun ActiveHikePublishingEffect(
    traceRecordingViewModel: TraceRecordingViewModel,
    activeHikePublisher: WatchActiveHikePublisher,
    inputs: NavigateGuidanceEffectInputs,
) {
    val guidanceState = inputs.guidanceState
    val turnByTurnGuidanceSession = inputs.turnByTurnGuidanceSession
    val turnByTurnGuidancePaused = inputs.turnByTurnGuidancePaused
    val traceRecordingState = inputs.traceRecordingState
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
