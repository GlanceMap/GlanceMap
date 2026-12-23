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
    val slope = PhoneMapMeasureSlope(measurement.distanceMeters, elevations?.first, elevations?.second)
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

@Composable
private fun phoneMapMeasurementElevations(
    measurement: PhoneMapDistanceMeasurement,
    terrainDataVersion: Long,
    local: PhoneElevationRepository,
    online: PhoneOnlineElevationRepository?,
): Pair<Double?, Double?>? {
    // New coordinates or DEM data must never display the previous endpoints' elevations.
    var elevations by remember(measurement, terrainDataVersion, local, online) {
        mutableStateOf<Pair<Double?, Double?>?>(null)
    }
    // Outlives each reading, so dragging an end point within its tile does not restart that tile's download.
    val loadScope = rememberCoroutineScope()
    val loads = remember(online, loadScope) { online?.let { PhoneMapMeasurementElevationLoads(loadScope, it) } }
    LaunchedEffect(measurement, terrainDataVersion, local, online) {
        val localElevations =
            withContext(Dispatchers.IO) {
                val first = local.elevationAt(measurement.first.latitude, measurement.first.longitude)
                ensureActive()
                val second = local.elevationAt(measurement.second.latitude, measurement.second.longitude)
                first to second
            }
        elevations = localElevations
        val onlineLoads = loads ?: return@LaunchedEffect
        val firstOnline = measurement.first.takeIf { localElevations.first == null }
        val secondOnline = measurement.second.takeIf { localElevations.second == null }
        onlineLoads.keep(listOfNotNull(firstOnline, secondOnline))
        // Both end points load together; neither waits for the other's download.
        coroutineScope {
            firstOnline?.let { point ->
                launch { onlineLoads.elevationAt(point).let { elevations = it to elevations?.second } }
            }
            secondOnline?.let { point ->
                launch { onlineLoads.elevationAt(point).let { elevations = elevations?.first to it } }
            }
        }
    }
    return elevations
}
