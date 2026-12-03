package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

internal data class PhoneMapControlsState(
    val camera: PhoneMapCameraSnapshot,
    val compassHeadingDegrees: Float?,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val northIndicatorVisible: Boolean,
    val showModeControl: Boolean,
    val toolbarVisible: Boolean,
    val tiltControl: PhoneWorldWindTiltControl? = null,
    val zoomHold: PhoneMapZoomHold? = null,
    val gpsRingState: PhoneGpsRingState = PhoneGpsRingState.GOOD,
)

internal data class PhoneMapControlsActions(
    val onOpenMenu: () -> Unit,
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit,
    val onCycleMapMode: () -> Unit,
    val onToggleAutoRecenter: () -> Unit,
    val onModeButtonBounds: (Rect?) -> Unit,
)

@Composable
@Suppress("LongMethod") // Controls are one compact UI cluster.
internal fun mapControls(
    state: PhoneMapControlsState,
    actions: PhoneMapControlsActions,
) {
    val camera = state.camera
    val compassHeadingDegrees = state.compassHeadingDegrees
    val mapMode = state.mapMode
    val mapSettings = state.mapSettings
    val northIndicatorVisible = state.northIndicatorVisible
    val showModeControl = state.showModeControl
    val toolbarVisible = state.toolbarVisible
    val tiltControl = state.tiltControl
    val zoomHold = state.zoomHold
    val gpsRingState = state.gpsRingState
    val onOpenMenu = actions.onOpenMenu
    val onZoomIn = actions.onZoomIn
    val onZoomOut = actions.onZoomOut
    val onCycleMapMode = actions.onCycleMapMode
    val onToggleAutoRecenter = actions.onToggleAutoRecenter
    val onModeButtonBounds = actions.onModeButtonBounds
    val toolbarHeight = if (toolbarVisible) LocalMapToolbarHeight.current else 0.dp
    Box(modifier = Modifier.fillMaxSize()) {
        if (mapSettings.showTimeOnMap && mapSettings.showsInFullscreen(PhoneFullscreenControl.TIME, !toolbarVisible)) {
            phoneMapClock(
                use24Hour = mapSettings.mapTime24Hour,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = toolbarHeight + 12.dp),
            )
        }
        if (mapSettings.showsInFullscreen(PhoneFullscreenControl.MENU, !toolbarVisible)) {
            FilledTonalIconButton(
                onClick = onOpenMenu,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.menu_open_content_description),
                )
            }
        }
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(
                        end = 16.dp,
                        top = 16.dp,
                    ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (northIndicatorVisible && mapSettings.showsInFullscreen(PhoneFullscreenControl.NORTH, !toolbarVisible)) {
                phoneMapNorthIndicator(
                    mapBearingDegrees = camera.bearingDegrees,
                    compassHeadingDegrees = compassHeadingDegrees,
                    mapMode = mapMode,
                )
            }
            val showZoom = mapSettings.showsInFullscreen(PhoneFullscreenControl.ZOOM, !toolbarVisible)
            if (showZoom && mapSettings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_BOTH) {
                // Lowers the zoom pair so + sits just below where − used to be (80dp further down).
                Spacer(Modifier.height(120.dp))
            }
            if (showZoom) {
                phoneMapZoomButtons(
                    settings = mapSettings,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                    tilt = tiltControl,
                    zoomHold = zoomHold,
                )
            }
        }

        if (showModeControl && mapSettings.showsInFullscreen(PhoneFullscreenControl.MODE, !toolbarVisible)) {
            DisposableEffect(Unit) { onDispose { onModeButtonBounds(null) } }
            PhoneMapModeButton(
                mode = mapMode,
                onClick = onCycleMapMode,
                autoRecenterEnabled = mapSettings.autoRecenterEnabled,
                onToggleAutoRecenter = onToggleAutoRecenter,
                gpsRingState = gpsRingState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = toolbarHeight + 8.dp)
                        .onGloballyPositioned { coordinates -> onModeButtonBounds(coordinates.boundsInRoot()) },
            )
        }
    }
}

@Composable
private fun phoneMapNorthIndicator(
    mapBearingDegrees: Float,
    compassHeadingDegrees: Float?,
    mapMode: PhoneMapMode,
) {
    val northBearing =
        if (mapMode.orientation == PhoneMapOrientation.NORTH_UP && mapMode.manualBearingDegrees == null) {
            compassHeadingDegrees ?: mapBearingDegrees
        } else {
            mapBearingDegrees
        }
    Image(
        painter = painterResource(R.drawable.map_north_indicator),
        contentDescription = stringResource(R.string.map_north_indicator_content_description),
        modifier =
            Modifier
                .size(48.dp)
                .rotate(phoneMapNorthIndicatorRotationDegrees(northBearing)),
    )
}

@Composable
@Suppress("LongParameterList") // This small HUD helper receives the already-resolved map inputs explicitly.
internal fun BoxScope.phoneMapLiveMetrics(
    location: PhoneMapLocation?,
    elevationMeters: Double?,
    position: PhoneMapLiveMetricsPosition?,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    isMetric: Boolean,
) {
    val hiddenByFullscreen =
        !mapSettings.showsInFullscreen(PhoneFullscreenControl.METRICS, LocalMapFullscreenActive.current)
    if (hiddenByFullscreen || !mapMode.isDetachedFromLocation || position == null) return
    val liveDistance =
        if (mapSettings.liveDistanceEnabled) {
            phoneMapLiveDistanceMeters(
                position = position,
                fallbackOrigin = location?.let { user -> PhoneMapCoordinate(user.latitude, user.longitude) },
            )
        } else {
            null
        }
    val liveElevationEnabled = mapSettings.liveElevationEnabled
    val liveDistanceEnabled = mapSettings.liveDistanceEnabled
    if (!liveElevationEnabled && !liveDistanceEnabled) return

    if (liveDistanceEnabled) phoneMapLiveDistanceGuide(position)
    PhoneMapLiveMetricChips(
        elevation = formatPhoneMapElevation(elevationMeters ?: Double.NaN, isMetric).takeIf { liveElevationEnabled },
        distance = liveDistance?.let { formatPhoneMapMeasuredDistance(it, isMetric) },
        elevationLabel = stringResource(R.string.map_popup_stat_elevation),
        distanceLabel = stringResource(R.string.map_popup_stat_distance),
    )
}

@Composable
private fun BoxScope.phoneMapLiveDistanceGuide(position: PhoneMapLiveMetricsPosition) {
    val density = LocalDensity.current
    val reticleStroke = with(density) { 2.dp.toPx() }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        position.userScreenPoint?.let { userPoint ->
            drawLine(
                color = Color(0xFF8B5CF6).copy(alpha = 0.9f),
                start = Offset(userPoint.x, userPoint.y),
                end = center,
                strokeWidth = reticleStroke,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
            )
        }
    }
}
