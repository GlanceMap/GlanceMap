package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapResultCard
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
    PhoneMapResultCard(
        title = stringResource(R.string.map_popup_stat_distance),
        onClose = onClear,
        closeLabel = stringResource(R.string.map_popup_clear),
        stats =
            listOf(
                PhoneMapPopupStat(
                    stringResource(R.string.map_popup_stat_distance),
                    formatPhoneMapDistanceMeters(measurement.distanceMeters, isMetric),
                ),
                PhoneMapPopupStat(
                    stringResource(R.string.map_popup_stat_elevation_a),
                    formatPhoneMapElevation(elevations?.first ?: Double.NaN, isMetric),
                ),
                PhoneMapPopupStat(
                    stringResource(R.string.map_popup_stat_elevation_b),
                    formatPhoneMapElevation(elevations?.second ?: Double.NaN, isMetric),
                ),
            ),
    )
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
