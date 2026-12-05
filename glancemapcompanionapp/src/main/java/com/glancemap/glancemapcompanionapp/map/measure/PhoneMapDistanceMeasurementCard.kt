package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapResultCard
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.phoneMapElevationAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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
    LaunchedEffect(measurement, terrainDataVersion, local, online) {
        elevations =
            withContext(Dispatchers.IO) {
                val first = local.elevationAt(measurement.first.latitude, measurement.first.longitude)
                ensureActive()
                val second = local.elevationAt(measurement.second.latitude, measurement.second.longitude)
                first to second
            }
        val localElevations = elevations
        if (localElevations?.first == null && online != null) {
            val first = phoneMapElevationAt(measurement.first, local, online)
            elevations = first to localElevations?.second
        }
        ensureActive()
        if (localElevations?.second == null && online != null) {
            val second = phoneMapElevationAt(measurement.second, local, online)
            elevations = elevations?.first to second
        }
    }
    return elevations
}
