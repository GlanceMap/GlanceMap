package com.glancemap.glancemapwearos.presentation.features.navigate.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapwearos.AppContainer
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.presentation.features.navigate.collectNavigateSettingsState
import com.glancemap.glancemapwearos.presentation.features.navigate.rememberNavigateGuidanceRuntime
import com.glancemap.glancemapwearos.presentation.features.navigate.rememberNavigateScreenLifecycleState
import com.glancemap.glancemapwearos.presentation.features.recording.rememberRecordingRunState

/**
 * Runs turn-by-turn guidance, its vibration and voice alerts, the adaptive screen-off GPS interval and the
 * phone updates. Composed above the routes and the ambient screen, because a hiker needs the alerts most when
 * the map is not showing. It stops only when the activity is destroyed.
 */
@Composable
internal fun NavigateGuidanceHost(
    host: NavigateGuidanceHostState,
    container: AppContainer,
    screenState: LocationScreenState,
    isDeviceInteractive: Boolean,
) {
    val recordingState = rememberRecordingRunState(container.traceRecordingViewModel.recordingPresentationState)
    val settingsViewModel = container.settingsViewModel
    val settings = collectNavigateSettingsState(settingsViewModel)
    val session by container.gpxViewModel.turnByTurnGuidanceSession.collectAsState()
    val paused by container.gpxViewModel.turnByTurnGuidancePaused.collectAsState()
    val rawCurrentLocation by container.locationViewModel.currentLocation.collectAsState()

    val runtime =
        rememberNavigateGuidanceRuntime(
            context = LocalContext.current,
            gpxViewModel = container.gpxViewModel,
            activeSession = session.takeUnless { paused },
            session = session,
            paused = paused,
            rawCurrentLocation = rawCurrentLocation,
            recenterTarget = host.mapFallbackLocation,
            offlineMode = settings.offlineMode,
            routeStartBehavior = settings.turnByTurnRouteStartBehavior,
            reverseSuggestionMode = settings.turnByTurnReverseSuggestionMode,
            offRouteThresholdMeters = settings.turnByTurnOffRouteThresholdMeters,
            hapticsEnabled = settings.turnByTurnHapticsEnabled,
            voiceGuidanceEnabled = settings.turnByTurnVoiceGuidanceEnabled,
            turnAlertsMode = settings.turnByTurnTurnAlertsMode,
            offRouteAlertsEnabled = settings.turnByTurnOffRouteAlertsEnabled,
            offRouteRepeatSeconds = settings.turnByTurnOffRouteRepeatSeconds,
            guidanceGpsInAmbient = settings.turnByTurnGpsInAmbient,
            brouterGuideBackEnabled = true,
            lastScreenResumeElapsedMs =
                rememberNavigateScreenLifecycleState(isDeviceInteractive).lastScreenResumeElapsedMs,
            isMetric = settings.isMetric,
            activityProfile = settings.activityProfile,
            userWeightKg = settings.userWeightKg,
            backpackWeightKg = settings.backpackWeightKg,
            bikeWeightKg = settings.bikeWeightKg,
            recordingActive = recordingState.active,
            recordingSampleIntervalSeconds = settingsViewModel.recordingSampleIntervalSeconds.collectAsState().value,
            gpxFlatSpeedMps = settings.gpxFlatSpeedMps,
            gpxAdvancedEtaEnabled = settings.gpxAdvancedEtaEnabled,
            gpxStaminaAdjustmentEnabled = settings.gpxStaminaAdjustmentEnabled,
            gpxUphillVerticalMetersPerHour = settings.gpxUphillVerticalMetersPerHour,
            gpxDownhillVerticalMetersPerHour = settings.gpxDownhillVerticalMetersPerHour,
        )
    // Written while composing, before the map below reads it, so the map never shows the previous position's state.
    host.runtime = runtime

    NavigateGuidanceSideEffects(
        locationViewModel = container.locationViewModel,
        traceRecordingViewModel = container.traceRecordingViewModel,
        inputs =
            NavigateGuidanceEffectInputs(
                guidanceState = runtime.state,
                turnByTurnGuidanceSession = session,
                turnByTurnGuidancePaused = paused,
                turnByTurnScreenOffGpsIntervalSeconds =
                    settingsViewModel.turnByTurnScreenOffGpsIntervalSeconds.collectAsState().value,
                screenState = screenState,
                rawCurrentLocation = rawCurrentLocation,
                activityProfile = settings.activityProfile,
            ),
    )
}
