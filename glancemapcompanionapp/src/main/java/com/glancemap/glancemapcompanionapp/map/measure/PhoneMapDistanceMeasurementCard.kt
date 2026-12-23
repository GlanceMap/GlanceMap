package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
@Suppress("LongParameterList") // The card keeps its six explicit UI and data inputs.
internal fun BoxScope.phoneMapDistanceMeasurementCard(
    measurement: PhoneMapDistanceMeasurement,
    elevationRepository: PhoneElevationRepository,
    terrainDataVersion: Long,
    isMetric: Boolean,
    onClear: () -> Unit,
    onlineElevationRepository: PhoneOnlineElevationRepository? = null,
) {
    val elevations =
        phoneMapMeasurementElevations(measurement, terrainDataVersion, elevationRepository, onlineElevationRepository)
    val slope = PhoneMapMeasureSlope(measurement.distanceMeters, elevations.first, elevations.second)
    val layers = rememberPhoneLayerPreferences()
    PhoneMapMeasureCard(
        texts = slope.texts(isMetric),
        drawingOpen = layers.state.measureDrawingOpen,
        onToggleDrawing = layers::toggleMeasureDrawing,
        onClear = onClear,
    )
}

/** The low row with every value; a tap on it opens or closes the drawing below. */
@Composable
internal fun BoxScope.PhoneMapMeasureCard(
    texts: PhoneMapMeasureTexts,
    drawingOpen: Boolean,
    onToggleDrawing: () -> Unit,
    onClear: () -> Unit,
) {
    val tapLabel =
        stringResource(if (drawingOpen) R.string.map_measure_hide_drawing else R.string.map_measure_show_drawing)
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("map-result-card"),
        style = PhoneMapCardStyle(verticalSpacing = 0, contentPadding = 0),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = tapLabel, onClick = onToggleDrawing)
                    .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PhoneMapMeasureCardRow(texts, Modifier.weight(1f))
                PhoneMapPopupCloseButton(onClear, stringResource(R.string.map_popup_clear))
            }
            if (drawingOpen) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                PhoneMapMeasureDrawing(texts)
            }
            // Only a sign that there is more: the whole card takes the tap and names it for screen readers.
            Icon(
                imageVector = if (drawingOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A height together with the point it was read at, so a moved end point is known to wait for its own. */
private data class MeasuredHeight(
    val point: PhoneMapCoordinate,
    val meters: Double?,
)

@Composable
private fun phoneMapMeasurementElevations(
    measurement: PhoneMapDistanceMeasurement,
    terrainDataVersion: Long,
    local: PhoneElevationRepository,
    online: PhoneOnlineElevationRepository?,
): Pair<Double?, Double?> {
    // Other DEM data starts again without heights; a moved end point keeps its last one for a moment, see below.
    var first by remember(terrainDataVersion, local, online) { mutableStateOf<MeasuredHeight?>(null) }
    var second by remember(terrainDataVersion, local, online) { mutableStateOf<MeasuredHeight?>(null) }
    // Outlives each reading, so dragging an end point within its tile does not restart that tile's download.
    val loadScope = rememberCoroutineScope()
    val loads = remember(online, loadScope) { online?.let { PhoneMapMeasurementElevationLoads(loadScope, it) } }
    LaunchedEffect(measurement, terrainDataVersion, local, online) {
        val (localFirst, localSecond) =
            withContext(Dispatchers.IO) {
                val first = local.elevationAt(measurement.first.latitude, measurement.first.longitude)
                ensureActive()
                val second = local.elevationAt(measurement.second.latitude, measurement.second.longitude)
                first to second
            }
        // Without an offline height, the online reading decides whether the point has one.
        if (localFirst != null || loads == null) first = MeasuredHeight(measurement.first, localFirst)
        if (localSecond != null || loads == null) second = MeasuredHeight(measurement.second, localSecond)
        if (loads == null) return@LaunchedEffect
        val firstOnline = measurement.first.takeIf { localFirst == null }
        val secondOnline = measurement.second.takeIf { localSecond == null }
        loads.keep(listOfNotNull(firstOnline, secondOnline))
        // Both end points load together; neither waits for the other's download.
        coroutineScope {
            firstOnline?.let { point -> launch { first = MeasuredHeight(point, loads.elevationAt(point)) } }
            secondOnline?.let { point -> launch { second = MeasuredHeight(point, loads.elevationAt(point)) } }
        }
    }
    return steadyHeight(measurement.first, first) to steadyHeight(measurement.second, second)
}

/**
 * The height to show for [point]. While its own is being read, the last one stays for up to [HEIGHT_HOLD_MILLIS], so
 * the card does not blink to a dash on every step of a drag. A slower reading, such as a download, shows the dash.
 */
@Composable
private fun steadyHeight(
    point: PhoneMapCoordinate,
    height: MeasuredHeight?,
): Double? {
    val waiting = height?.point != point
    // Keyed on waiting alone, so the time counts from the start of the wait and not from the last drag step.
    var expired by remember(waiting) { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        if (waiting) {
            delay(HEIGHT_HOLD_MILLIS)
            expired = true
        }
    }
    return height?.meters?.takeUnless { waiting && expired }
}

private const val HEIGHT_HOLD_MILLIS = 600L
