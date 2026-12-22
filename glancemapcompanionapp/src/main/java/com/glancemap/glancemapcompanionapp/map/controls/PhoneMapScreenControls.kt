package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterXPx
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapNorthIndicatorRotationDegrees
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneMapPickedStart
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapStartControl
import com.glancemap.glancemapcompanionapp.map.location.liveDistanceControl
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapLiveDistanceMeters
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.overlays.LocalPhoneMapTopOverlays
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneGpsRingState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapLiveMetricChips
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapStartPointPill
import com.glancemap.glancemapcompanionapp.map.recording.elevationLabel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapZoomButtonsMode
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapFullscreenActive
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.glancemapcompanionapp.map.tools.mapToolBarClearance
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl

internal data class PhoneMapControlsState(
    /** Changes with every step of a map move, so it is read while drawing only. */
    val camera: () -> PhoneMapCameraSnapshot,
    /** Changes with every compass sample, so it is read while drawing only. */
    val compassHeadingDegrees: () -> Float?,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val northIndicatorVisible: Boolean,
    /** Null where the map cannot be locked to north, as in 3D. */
    val northLock: PhoneMapNorthLock? = null,
    val showModeControl: Boolean,
    val toolbarVisible: Boolean,
    val tiltControl: PhoneWorldWindTiltControl? = null,
    val zoomHold: PhoneMapZoomHold? = null,
    val gpsRingState: PhoneGpsRingState = PhoneGpsRingState.GOOD,
    /** Full screen's state, for its map button; null where full screen cannot be entered. */
    val fullscreen: PhoneMapFullscreenState? = null,
)

internal data class PhoneMapControlsActions(
    val onOpenMenu: () -> Unit,
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit,
    val onCycleMapMode: () -> Unit,
    val onToggleAutoRecenter: () -> Unit,
    val onFaceNorth: () -> Unit,
)

@Composable
internal fun MapControls(
    state: PhoneMapControlsState,
    actions: PhoneMapControlsActions,
) {
    val mapSettings = state.mapSettings
    val fullscreen = !state.toolbarVisible
    val hints = rememberPhoneMapButtonHints()
    val topCards = LocalPhoneMapTopOverlays.current
    val barClearance = mapToolBarClearance(if (state.toolbarVisible) LocalMapToolbarHeight.current else 0.dp)
    // Beside a half-screen panel, so the end buttons and the centre button stay on the map it leaves.
    Box(modifier = Modifier.fillMaxSize().padding(end = LocalMapToolPanelEndInset.current)) {
        // With the toolbar hidden the centre button clears the navigation bar itself; beside a half-screen bar
        // it sits at the bottom of the start half.
        val bottomCenter =
            Modifier
                .align(Alignment.BottomCenter)
                .then(if (fullscreen) Modifier.navigationBarsPadding() else Modifier)
                .padding(end = barClearance.end, bottom = barClearance.bottom + 8.dp)
        if (mapSettings.showsInFullscreen(PhoneFullscreenControl.MENU, fullscreen)) {
            FilledTonalIconButton(
                onClick = actions.onOpenMenu,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .then(phoneMapGuardedBounds(PhoneMapGuardedControl.MENU)),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.menu_open_content_description),
                )
            }
        }
        PhoneMapTopEndControls(state, actions)

        if (state.showModeControl && mapSettings.showsInFullscreen(PhoneFullscreenControl.MODE, fullscreen)) {
            PhoneMapModeButton(
                mode = state.mapMode,
                onClick = {
                    hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = topCards.lowestBottomPx != null)
                    actions.onCycleMapMode()
                },
                autoRecenterEnabled = mapSettings.autoRecenterEnabled,
                onToggleAutoRecenter = actions.onToggleAutoRecenter,
                gpsRingState = state.gpsRingState,
                modifier =
                    bottomCenter.then(phoneMapGuardedBounds(PhoneMapGuardedControl.MODE)),
            )
        }
        PhoneMapButtonHints(hints, mapSettings.autoRecenterEnabled, state.fullscreen)
    }
}

/**
 * North indicator above the zoom buttons, in the top end corner, and the full-screen button below them. Controls
 * that full screen hides leave their room, so the full-screen button is in the same place in and out of it.
 */
@Composable
private fun BoxScope.PhoneMapTopEndControls(
    state: PhoneMapControlsState,
    actions: PhoneMapControlsActions,
) {
    val mapSettings = state.mapSettings
    val fullscreen = !state.toolbarVisible
    val navigationBar = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
    Column(
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .then(if (fullscreen) Modifier.windowInsetsPadding(navigationBar) else Modifier)
                .padding(
                    end = 16.dp,
                    top = 16.dp,
                    bottom = if (fullscreen) 0.dp else LocalMapToolbarHeight.current,
                ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        val keepsRoom = state.fullscreen?.buttonShown == true
        if (state.northIndicatorVisible) {
            // The lock's only way out, so it stays in full screen too.
            val locked = state.mapMode.northLocked
            if (locked || mapSettings.showsInFullscreen(PhoneFullscreenControl.NORTH, fullscreen)) {
                PhoneMapNorthIndicator(
                    state = state,
                    onClick = actions.onFaceNorth,
                    modifier = phoneMapGuardedBounds(PhoneMapGuardedControl.NORTH),
                )
            } else if (keepsRoom) {
                Spacer(Modifier.size(PHONE_MAP_NORTH_INDICATOR_SIZE))
            }
        }
        PhoneMapZoomControls(state, actions, keepsRoom)
        state.fullscreen?.takeIf { it.buttonShown }?.let { fullscreenState ->
            PhoneMapFullscreenButton(
                state = fullscreenState,
                // Its 40 dp disc lines up with the zoom buttons; the 48 dp touch target reaches past them.
                modifier =
                    Modifier
                        .offset(x = PHONE_MAP_FULLSCREEN_TARGET_OVERHANG)
                        .then(phoneMapGuardedBounds(PhoneMapGuardedControl.FULLSCREEN)),
            )
        }
    }
}

/** The zoom pair and the 3D button below it; while full screen hides them, [keepsRoom] leaves their space. */
@Composable
private fun ColumnScope.PhoneMapZoomControls(
    state: PhoneMapControlsState,
    actions: PhoneMapControlsActions,
    keepsRoom: Boolean,
) {
    val mapSettings = state.mapSettings
    val showZoom = mapSettings.showsInFullscreen(PhoneFullscreenControl.ZOOM, !state.toolbarVisible)
    if (!showZoom && !keepsRoom) return
    if (mapSettings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_BOTH) {
        // Measured after the buttons, so it is the gap that gives way on a short map.
        Spacer(Modifier.weight(1f, fill = false).phoneMapZoomGap())
    }
    if (!showZoom) {
        val tiltShown = state.tiltControl?.visible == true
        Spacer(Modifier.height(phoneMapZoomControlsHeight(mapSettings.zoomButtonsMode, tiltShown)))
        return
    }
    // Same spacing as the column around it, so wrapping the buttons for the guard moves nothing.
    Column(
        modifier = phoneMapGuardedBounds(PhoneMapGuardedControl.ZOOM),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        PhoneMapZoomButtons(
            settings = mapSettings,
            onZoomIn = actions.onZoomIn,
            onZoomOut = actions.onZoomOut,
            tilt = state.tiltControl,
            zoomHold = state.zoomHold,
        )
    }
}

/**
 * The height [PhoneMapZoomButtons] takes in the 8 dp spaced column: 40 dp buttons, each after the first behind an
 * 8 dp spacer, so 24 dp apart.
 */
internal fun phoneMapZoomControlsHeight(
    mode: PhoneMapZoomButtonsMode,
    tiltShown: Boolean,
): Dp {
    val zoomButtons =
        when (mode) {
            PhoneMapZoomButtonsMode.BOTH -> 2
            PhoneMapZoomButtonsMode.HIDE_PLUS, PhoneMapZoomButtonsMode.HIDE_MINUS -> 1
            PhoneMapZoomButtonsMode.HIDE_BOTH -> 0
        }
    val buttons = zoomButtons + if (tiltShown) 1 else 0
    if (buttons == 0) return 0.dp
    return PHONE_MAP_ROUND_BUTTON_SIZE * buttons + PHONE_MAP_ROUND_BUTTON_GAP * (buttons - 1)
}

private val PHONE_MAP_NORTH_INDICATOR_SIZE = 48.dp
private val PHONE_MAP_ROUND_BUTTON_SIZE = 40.dp
private val PHONE_MAP_ROUND_BUTTON_GAP = 24.dp
private val PHONE_MAP_FULLSCREEN_TARGET_OVERHANG = 4.dp

/** Lowers the zoom pair so + sits just below where − used to be, or as far as a short map has room for. */
private fun Modifier.phoneMapZoomGap(): Modifier =
    layout { measurable, constraints ->
        val gap =
            phoneMapZoomGapHeight(
                room = constraints.maxHeight,
                wanted = 120.dp.roundToPx(),
                bottomRow = 64.dp.roundToPx(),
            )
        val spacer = measurable.measure(Constraints.fixed(0, gap))
        layout(spacer.width, spacer.height) { spacer.place(0, 0) }
    }

/** The gap above the zoom buttons, given the [room] they leave; the map's [bottomRow] of buttons stays clear first. */
internal fun phoneMapZoomGapHeight(
    room: Int,
    wanted: Int,
    bottomRow: Int,
): Int = (room - bottomRow).coerceIn(0, wanted)

@Composable
private fun PhoneMapNorthIndicator(
    state: PhoneMapControlsState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapMode = state.mapMode
    val onToggleLock: (() -> Unit)? = state.northLock?.let { lock -> lock::toggle }
    val locked = mapMode.northLocked
    val northBearing = {
        if (locked) {
            // The locked compass stands still with the map instead of following the phone's heading.
            0f
        } else if (mapMode.orientation == PhoneMapOrientation.NORTH_UP && mapMode.manualBearingDegrees == null) {
            state.compassHeadingDegrees() ?: state.camera().bearingDegrees
        } else {
            state.camera().bearingDegrees
        }
    }
    val lockedState = stringResource(R.string.map_north_lock_state)
    Box(modifier = modifier) {
        Image(
            painter = painterResource(R.drawable.map_north_indicator),
            contentDescription = stringResource(R.string.map_north_indicator_content_description),
            modifier =
                Modifier
                    .size(PHONE_MAP_NORTH_INDICATOR_SIZE)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClickLabel = stringResource(R.string.map_north_indicator_click_label).takeUnless { locked },
                        role = Role.Button,
                        onClick = { if (!locked) onClick() },
                        onLongClick = onToggleLock,
                        onLongClickLabel =
                            stringResource(
                                if (locked) R.string.map_north_lock_turn_off else R.string.map_north_lock_turn_on,
                            ).takeIf { onToggleLock != null },
                    ).semantics { if (locked) stateDescription = lockedState }
                    .graphicsLayer { rotationZ = phoneMapNorthIndicatorRotationDegrees(northBearing()) },
        )
        // Outside the button's circular clip, on its rim.
        if (locked) PhoneMapNorthLockBadge(Modifier.align(Alignment.BottomEnd))
    }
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
    // A start picked on the map replaces the GPS origin until the user changes it.
    val pickedStart = LocalPhoneMapPickedStart.current
    val metricsPosition = pickedStart?.liveMetricsPosition(position) ?: position
    val liveDistance =
        if (mapSettings.liveDistanceEnabled) {
            phoneMapLiveDistanceMeters(
                position = metricsPosition,
                fallbackOrigin = location?.let { user -> PhoneMapCoordinate(user.latitude, user.longitude) },
            )
        } else {
            null
        }
    val liveElevationEnabled = mapSettings.liveElevationEnabled
    val liveDistanceEnabled = mapSettings.liveDistanceEnabled
    if (!liveElevationEnabled && !liveDistanceEnabled) return

    if (liveDistanceEnabled) PhoneMapLiveDistanceGuide(metricsPosition)
    val startControl = pickedStart.liveDistanceControl(liveDistanceEnabled, gpsAvailable = liveDistance != null)
    PhoneMapLiveMetricChips(
        elevation = formatPhoneMapElevation(elevationMeters ?: Double.NaN, isMetric).takeIf { liveElevationEnabled },
        distance =
            formatPhoneMapMeasuredDistance(liveDistance ?: Double.NaN, isMetric)
                .takeIf { liveDistance != null || startControl != PhoneMapStartControl.NONE },
        elevationLabel = stringResource(R.string.map_popup_stat_elevation),
        distanceLabel = stringResource(R.string.map_popup_stat_distance),
        below = pickedStart?.let { { PhoneMapStartPointPill(it, startControl) } },
    )
}

@Composable
private fun BoxScope.PhoneMapLiveDistanceGuide(position: PhoneMapLiveMetricsPosition) {
    val density = LocalDensity.current
    val reticleStroke = with(density) { 2.dp.toPx() }
    val visibleArea = LocalPhoneMapVisibleArea.current
    Canvas(modifier = Modifier.fillMaxSize()) {
        // The crosshair: the middle of the map a half-screen panel leaves.
        val center = Offset(phoneMapVisibleCenterXPx(size.width.toInt(), visibleArea.sideInsets), size.height / 2f)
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
