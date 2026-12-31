package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.TrailPlacePick
import com.glancemap.glancemapcompanionapp.map.PhoneMapTrailPlacePickPrompt
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptPosition
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen40
import com.glancemap.glancemapcompanionapp.weather.WeatherMapSelectionCard

internal data class PhoneMapSelectionOverlayState(
    val terrain: Boolean = false,
    val weatherSelection: Boolean = false,
    val searchOpen: Boolean = false,
    val detachedFromLocation: Boolean = false,
    val routePointSelection: Boolean = false,
    val poiCreationActive: Boolean,
    /** Changes with every step of a map move, so it is read on a tap only. */
    val pointer: () -> PhoneMapCoordinate,
)

internal data class PhoneMapSelectionOverlayActions(
    val onSelectPoi: (PhoneMapCoordinate) -> Unit,
    val onCancelPoi: () -> Unit,
    val onSelectWeather: (PhoneMapCoordinate) -> Unit,
    val onCancelWeather: () -> Unit,
    /** Find trails waiting for a tap on the map. */
    val trailPlacePick: TrailPlacePick? = null,
)

@Composable
internal fun BoxScope.PhoneMapSelectionOverlays(
    state: PhoneMapSelectionOverlayState,
    actions: PhoneMapSelectionOverlayActions,
) {
    // The search list covers the middle of the map, where the pointer and the POI prompt would show on top of it.
    if (!state.searchOpen) {
        PhoneMapPointerOverlay(
            showPointer =
                state.detachedFromLocation ||
                    (!state.terrain && (state.weatherSelection || state.routePointSelection)),
            poiCreationActive = state.poiCreationActive,
            pointerCoordinate = state.pointer,
            onSelectPoiAtPointer = actions.onSelectPoi,
            onCancelPoi = actions.onCancelPoi,
        )
    }
    if (!state.terrain && state.weatherSelection && !state.searchOpen) {
        WeatherMapSelectionCard(
            onUseCenter = { actions.onSelectWeather(state.pointer()) },
            onCancel = actions.onCancelWeather,
        )
    }
    actions.trailPlacePick?.let { pick ->
        val interrupted = state.searchOpen || state.weatherSelection || state.poiCreationActive
        PhoneMapTrailPlacePickPrompt(pick, interrupted)
    }
}

@Composable
internal fun BoxScope.PhoneMapPointerOverlay(
    showPointer: Boolean,
    poiCreationActive: Boolean,
    pointerCoordinate: (() -> PhoneMapCoordinate)?,
    onSelectPoiAtPointer: (PhoneMapCoordinate) -> Unit,
    onCancelPoi: () -> Unit,
) {
    if (showPointer || poiCreationActive) {
        PhoneMapCrosshairPointer()
    }
    if (poiCreationActive) {
        PhoneMapPromptCard(
            title = stringResource(R.string.map_poi_add_title),
            hint = stringResource(R.string.map_poi_tap_to_add_compact),
            onCancel = onCancelPoi,
            position = PhoneMapPromptPosition.TOP_FULL_WIDTH,
            primaryAction =
                PhoneMapPopupAction(
                    label = stringResource(R.string.map_poi_use_pointer),
                    onClick = { pointerCoordinate?.let { pointer -> onSelectPoiAtPointer(pointer()) } },
                    enabled = pointerCoordinate != null,
                ),
        )
    }
}

/**
 * A fine cross with an open centre: four thin arms in dark slate over a white casing, and a small green
 * ring at the middle that leaves the exact point visible. The casing keeps it legible on light and dark maps.
 * It marks the centre of the map a half-screen panel leaves, where the map centres.
 */
@Composable
private fun BoxScope.PhoneMapCrosshairPointer() {
    val description = stringResource(R.string.map_pointer_content_description)
    Canvas(
        modifier =
            Modifier
                .align(Alignment.Center)
                .padding(end = LocalMapToolPanelEndInset.current)
                .size(32.dp)
                .semantics { contentDescription = description },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = 13.dp.toPx()
        val inner = 5.5.dp.toPx()
        val arms =
            Path().apply {
                moveTo(center.x, center.y - outer)
                lineTo(center.x, center.y - inner)
                moveTo(center.x + inner, center.y)
                lineTo(center.x + outer, center.y)
                moveTo(center.x, center.y + inner)
                lineTo(center.x, center.y + outer)
                moveTo(center.x - outer, center.y)
                lineTo(center.x - inner, center.y)
            }
        drawPath(arms, Color.White, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
        drawPath(arms, POINTER_ARM_COLOR, style = Stroke(width = 1.5.dp.toPx()))
        val ringRadius = 2.75.dp.toPx()
        drawCircle(Color.White, radius = ringRadius, center = center, style = Stroke(width = 3.dp.toPx()))
        drawCircle(TrailGreen40, radius = ringRadius, center = center, style = Stroke(width = 1.5.dp.toPx()))
    }
}

private val POINTER_ARM_COLOR = Color(0xFF263238)
