package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeters
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_MAP_LIVE_ELEVATION_RESAMPLE_DISTANCE_METERS
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_FAILURE_RETRY_MS
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.phoneMapElevationAt
import com.glancemap.glancemapcompanionapp.map.terrain.phoneMapElevationTargetIsCurrent
import com.glancemap.glancemapcompanionapp.map.terrain.phoneMapLiveElevation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PHONE_MAP_LIVE_METRICS_REFRESH_MS = 320L

internal data class PhoneMapLiveElevationInputs(
    val mapActive: Boolean,
    val liveElevationEnabled: Boolean,
    val onlineElevationEnabled: Boolean,
    val detachedFromLocation: Boolean,
    val terrainDataVersion: Long,
)

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod") // Keep sampling, cancellation, and stale-result checks together.
internal fun rememberPhoneMapLiveElevation(
    inputs: PhoneMapLiveElevationInputs,
    liveMapPosition: PhoneMapLiveMetricsPosition?,
    mapLocation: PhoneMapLocation?,
    elevationRepository: PhoneElevationRepository,
    onlineElevationRepository: PhoneOnlineElevationRepository,
): Double? {
    var liveMapElevation by remember { mutableStateOf<Double?>(null) }
    val currentLiveMapPosition by rememberUpdatedState(liveMapPosition)
    val currentMapLocation by rememberUpdatedState(mapLocation)
    LaunchedEffect(
        inputs.mapActive,
        inputs.liveElevationEnabled,
        inputs.onlineElevationEnabled,
        inputs.detachedFromLocation,
        inputs.terrainDataVersion,
    ) {
        if (!inputs.mapActive) return@LaunchedEffect
        if (!inputs.liveElevationEnabled || !inputs.detachedFromLocation) {
            liveMapElevation = null
            return@LaunchedEffect
        }

        var lastElevationSampleTarget: PhoneMapCoordinate? = null
        var onlineElevationJob: Job? = null
        var lastDemElevation: Double? = null
        while (isActive) {
            val target = currentLiveMapPosition?.target
            if (target == null) {
                onlineElevationJob?.cancel()
                liveMapElevation = null
                lastElevationSampleTarget = null
                lastDemElevation = null
                delay(PHONE_MAP_LIVE_METRICS_REFRESH_MS)
                continue
            }
            val previousTarget = lastElevationSampleTarget
            val movedMeters =
                if (previousTarget == null) {
                    Double.POSITIVE_INFINITY
                } else {
                    phoneMapDistanceMeters(previousTarget, target)
                }
            val shouldResampleElevation =
                previousTarget == null ||
                    movedMeters >= PHONE_MAP_LIVE_ELEVATION_RESAMPLE_DISTANCE_METERS
            if (shouldResampleElevation) {
                onlineElevationJob?.cancel()
                liveMapElevation = null
                val sampledElevation =
                    phoneMapLiveElevationReading(PhoneMapLiveElevationSource.OFFLINE_DEM) {
                        withContext(Dispatchers.IO) {
                            elevationRepository.elevationAt(target.latitude, target.longitude)
                        }
                    }
                lastDemElevation = sampledElevation
                if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                    liveMapElevation = phoneMapLiveElevation(sampledElevation, target, currentMapLocation)
                }
                lastElevationSampleTarget = target
                if (sampledElevation == null && inputs.onlineElevationEnabled) {
                    onlineElevationJob =
                        launch {
                            val onlineElevation =
                                phoneMapLiveElevationReading(PhoneMapLiveElevationSource.ONLINE_DEM) {
                                    phoneMapElevationAt(target, elevationRepository, onlineElevationRepository)
                                }
                            if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                                lastDemElevation = onlineElevation
                                liveMapElevation = phoneMapLiveElevation(onlineElevation, target, currentMapLocation)
                            }
                            if (onlineElevation == null) {
                                delay(PHONE_ONLINE_DEM_FAILURE_RETRY_MS)
                                if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                                    lastElevationSampleTarget = null
                                }
                            }
                        }
                }
            }
            if (phoneMapElevationTargetIsCurrent(lastElevationSampleTarget ?: target, currentLiveMapPosition?.target)) {
                liveMapElevation = phoneMapLiveElevation(lastDemElevation, target, currentMapLocation)
            }
            delay(PHONE_MAP_LIVE_METRICS_REFRESH_MS)
        }
    }
    return liveMapElevation
}
