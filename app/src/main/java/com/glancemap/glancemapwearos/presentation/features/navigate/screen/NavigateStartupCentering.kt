package com.glancemap.glancemapwearos.presentation.features.navigate

import android.location.Location
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.MapHotPathDiagnostics
import com.glancemap.glancemapwearos.core.service.location.model.GpsSignalSnapshot
import com.glancemap.glancemapwearos.core.service.location.model.deliveredSourceModeOrNull
import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import com.glancemap.glancemapwearos.presentation.features.gpx.GpxTrackDetails
import com.glancemap.glancemapwearos.presentation.features.maps.MapViewModel
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.WakeAnchorSeed
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.resolveWakeAnchorSeedOrNull
import com.glancemap.glancemapwearos.presentation.features.offline.OfflineStartCenteringEffect
import com.glancemap.glancemapwearos.presentation.features.poi.PoiNavigateTarget
import kotlinx.coroutines.delay
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.view.MapView

internal data class NavigateStartupCenteringState(
    val recenterTarget: LatLong?,
    val locationWaitMessage: StartupLocationWaitUiState,
)

@Composable
@Suppress("FunctionNaming", "LongParameterList")
internal fun NavigateStartupCenteringEffects(
    offlineMode: Boolean,
    shouldTrackLocation: Boolean,
    shouldFollowPosition: Boolean,
    isScreenInteractive: Boolean,
    startupLocation: Location?,
    gpsSignalSnapshot: GpsSignalSnapshot,
    locationMarkerLatLong: LatLong?,
    lastKnownLocation: LatLong?,
    retainedLocationAnchor: RetainedLocationAnchor?,
    startupMapFallbackState: StartupMapFallbackState,
    onStartupMapFallbackEvent: (StartupMapFallbackEvent) -> Unit,
    navigateTarget: PoiNavigateTarget?,
    pendingPoiFocusTarget: PoiNavigateTarget?,
    mapView: MapView,
    mapViewModel: MapViewModel,
    selectedMapPath: String?,
    activeGpxDetails: List<GpxTrackDetails>,
): NavigateStartupCenteringState {
    val startupInput =
        OnlineStartupMapFallbackInput(
            offlineMode = offlineMode,
            shouldTrackLocation = shouldTrackLocation,
            locationMarkerLatLong = locationMarkerLatLong,
            retainedLocationAnchor = retainedLocationAnchor,
            lastKnownLocation = lastKnownLocation,
            startupMapFallbackState = startupMapFallbackState,
            navigateTarget = navigateTarget,
            pendingPoiFocusTarget = pendingPoiFocusTarget,
            shouldFollowPosition = shouldFollowPosition,
        )
    val startupCameraSeededFromSavedCenter =
        navigateStartupMapPreviewEffect(
            startupInput = startupInput,
            location = startupLocation,
            gpsSignal = gpsSignalSnapshot,
            mapView = mapView,
            onPreviewApplied = {
                onStartupMapFallbackEvent(StartupMapFallbackEvent.CANCELLED)
                mapViewModel.recordStartupMapPreview()
            },
        )
    navigateStartupMapFallbackTimer(startupInput, onStartupMapFallbackEvent)
    // Once the camera shows the saved last position, the grace-period fallback must not move it to the
    // map or track centre; the "waiting for GPS" hint still follows the normal startup states.
    val gpsStartupMapCenteringActive =
        shouldStartOnlineStartupMapCentering(startupInput) && !startupCameraSeededFromSavedCenter

    OfflineStartCenteringEffect(
        isOfflineMode = offlineMode,
        mapView = mapView,
        mapViewModel = mapViewModel,
        selectedMapPath = selectedMapPath,
        activeGpxDetails = activeGpxDetails,
        skipInitialCentering = navigateTarget != null || pendingPoiFocusTarget != null,
        enabled = offlineMode || gpsStartupMapCenteringActive,
        onInitialCenteringApplied =
            if (!offlineMode && gpsStartupMapCenteringActive) {
                { onStartupMapFallbackEvent(StartupMapFallbackEvent.CENTERING_APPLIED) }
            } else {
                null
            },
        deferWhenNoCenter = !offlineMode && gpsStartupMapCenteringActive,
    )

    val locationWaitMessage =
        rememberStartupLocationWaitingMessage(
            input = startupInput,
            isScreenInteractive = isScreenInteractive,
            hasRestoredViewport = mapViewModel.restoreOfflineViewport(selectedMapPath, activeGpxDetails) != null,
            environmentWarning = gpsSignalSnapshot.environmentWarning,
            message = mapViewModel.startupLocationWaitMessage,
        )
    return NavigateStartupCenteringState(
        recenterTarget =
            if (offlineMode) null else locationMarkerLatLong ?: retainedLocationAnchor?.latLong ?: lastKnownLocation,
        locationWaitMessage = locationWaitMessage,
    )
}

@Composable
private fun navigateStartupMapFallbackTimer(
    input: OnlineStartupMapFallbackInput,
    onEvent: (StartupMapFallbackEvent) -> Unit,
) {
    val pending = shouldWaitForOnlineStartupMapFallback(input)
    LaunchedEffect(pending) {
        if (!pending) return@LaunchedEffect
        delay(NORMAL_STARTUP_MAP_FALLBACK_GRACE_MS)
        onEvent(StartupMapFallbackEvent.TIMER_EXPIRED)
    }
    LaunchedEffect(input.navigateTarget, input.pendingPoiFocusTarget) {
        if (input.navigateTarget != null || input.pendingPoiFocusTarget != null) {
            onEvent(StartupMapFallbackEvent.CANCELLED)
        }
    }
}

/** Applies camera-only startup previews; returns whether the camera was seeded from the saved position. */
@Composable
private fun navigateStartupMapPreviewEffect(
    startupInput: OnlineStartupMapFallbackInput,
    location: Location?,
    gpsSignal: GpsSignalSnapshot,
    mapView: MapView,
    onPreviewApplied: () -> Unit,
): Boolean {
    val savedCenterStore = StartupSavedCenterStore.getInstance(LocalContext.current)
    LaunchedEffect(startupInput, mapView) {
        val savedCenter =
            resolveStartupSavedCenterSeed(
                startupInput = startupInput,
                savedCenter = savedCenterStore.startupCameraSeedOrNull(),
            ) ?: return@LaunchedEffect
        // Camera only: the saved position is not a fix, so it never feeds the marker, anchors or guidance.
        // A fresh live fix or a real location update recentres the map as usual.
        mapView.setCenter(savedCenter)
        savedCenterStore.markStartupCameraSeeded()
        if (DebugTelemetry.isFullDiagnosticsCaptureEnabled()) {
            MapHotPathDiagnostics.recordEvent(
                stage = "navigate.startupMapPreview",
                status = "saved_center",
                detail = "zoom=${mapView.model.mapViewPosition.zoomLevel}",
            )
        }
    }
    LaunchedEffect(startupInput, location, gpsSignal, mapView) {
        if (!startupInput.shouldFollowPosition || !shouldWaitForOnlineStartupMapFallback(startupInput)) {
            return@LaunchedEffect
        }
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val fix =
            resolveWakeAnchorSeedOrNull(
                location = location,
                receivedAtElapsedMs = nowElapsedMs,
                nowWallClockMs = System.currentTimeMillis(),
                maxAgeMs = gpsSignal.lastFixFreshMaxAgeMs,
                maxAccuracyM = Float.MAX_VALUE,
            ) ?: return@LaunchedEffect
        val sourceMode = location?.deliveredSourceModeOrNull()
        val center =
            resolveOnlineStartupMapPreview(
                startupInput = startupInput,
                fix = fix,
                sourceMode = sourceMode,
                gpsSignal = gpsSignal,
                nowElapsedMs = nowElapsedMs,
            ) ?: return@LaunchedEffect
        // Preview only the camera; this fix must not become a trusted marker or guidance anchor.
        mapView.setCenter(center)
        onPreviewApplied()
        if (DebugTelemetry.isFullDiagnosticsCaptureEnabled()) {
            MapHotPathDiagnostics.recordEvent(
                stage = "navigate.startupMapPreview",
                status = "centered",
                detail =
                    "fixAgeMs=${nowElapsedMs - fix.fixElapsedMs} " +
                        "accuracyM=${fix.accuracyM} source=${sourceMode?.telemetryValue} " +
                        "zoom=${mapView.model.mapViewPosition.zoomLevel}",
            )
        }
    }
    return savedCenterStore.startupCameraSeeded
}

/** The saved last position seeds the camera only while the normal startup flow is still waiting for a fix. */
internal fun resolveStartupSavedCenterSeed(
    startupInput: OnlineStartupMapFallbackInput,
    savedCenter: LatLong?,
): LatLong? =
    savedCenter?.takeIf {
        startupInput.shouldFollowPosition && shouldWaitForOnlineStartupMapFallback(startupInput)
    }

internal fun resolveOnlineStartupMapPreview(
    startupInput: OnlineStartupMapFallbackInput,
    fix: WakeAnchorSeed?,
    sourceMode: LocationSourceMode?,
    gpsSignal: GpsSignalSnapshot,
    nowElapsedMs: Long,
): LatLong? {
    val sourceReady =
        !gpsSignal.requiresFreshLiveFixAfterSourceChange &&
            !hasHardLocationEnvironmentRestriction(gpsSignal.environmentWarning) &&
            sourceMode != null &&
            sourceMode.telemetryValue == gpsSignal.activeSourceModeValue
    val canPreview =
        startupInput.shouldFollowPosition &&
            shouldWaitForOnlineStartupMapFallback(startupInput) &&
            gpsSignal.lastFixFresh &&
            sourceReady
    if (!canPreview || fix == null) return null
    val validTimestamp = fix.fixElapsedMs > 0L && fix.fixElapsedMs <= nowElapsedMs
    val ageMs = nowElapsedMs - fix.fixElapsedMs
    val fresh = gpsSignal.lastFixFreshMaxAgeMs > 0L && ageMs in 0L..gpsSignal.lastFixFreshMaxAgeMs
    val validAccuracy = fix.accuracyM.isFinite() && fix.accuracyM >= 0f
    return fix.latLong.takeIf { validTimestamp && fresh && validAccuracy }
}

private const val NORMAL_STARTUP_MAP_FALLBACK_GRACE_MS = 15_000L

internal data class OnlineStartupMapFallbackInput(
    val offlineMode: Boolean,
    val shouldTrackLocation: Boolean,
    val locationMarkerLatLong: LatLong?,
    val retainedLocationAnchor: RetainedLocationAnchor?,
    val lastKnownLocation: LatLong?,
    val startupMapFallbackState: StartupMapFallbackState,
    val navigateTarget: PoiNavigateTarget?,
    val pendingPoiFocusTarget: PoiNavigateTarget?,
    val shouldFollowPosition: Boolean = true,
)

internal fun shouldWaitForOnlineStartupMapFallback(
    input: OnlineStartupMapFallbackInput,
): Boolean =
    !input.offlineMode &&
        input.shouldTrackLocation &&
        input.startupMapFallbackState == StartupMapFallbackState.WAITING &&
        input.locationMarkerLatLong == null &&
        input.retainedLocationAnchor == null &&
        input.lastKnownLocation == null &&
        input.navigateTarget == null &&
        input.pendingPoiFocusTarget == null

internal fun shouldStartOnlineStartupMapCentering(
    input: OnlineStartupMapFallbackInput,
): Boolean =
    !input.offlineMode &&
        input.shouldTrackLocation &&
        input.startupMapFallbackState == StartupMapFallbackState.READY &&
        input.locationMarkerLatLong == null &&
        input.retainedLocationAnchor == null &&
        input.lastKnownLocation == null &&
        input.navigateTarget == null &&
        input.pendingPoiFocusTarget == null
