package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpoint
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

/** A POI tapped together with a checkpoint's flag, shown inside that checkpoint's callout. */
internal data class PhoneMapCheckpointPoi(
    val checkpointId: String,
    val poi: PhoneMapPoi,
)

/**
 * The open checkpoint callout ([id]) and the POI folded into it. The POI belongs to one checkpoint, so it
 * drops out on its own when another flag opens or the callout closes.
 */
@Stable
internal class PhoneMapCheckpointSelection(
    val id: MutableState<String?>,
) {
    val poi = mutableStateOf<PhoneMapCheckpointPoi?>(null)

    val currentPoi: PhoneMapPoi?
        get() = poi.value?.takeIf { it.checkpointId == id.value }?.poi
}

/**
 * Whether [poi] is this checkpoint's own place (it was picked from that POI) or lies within reach of it,
 * so a tap on both shows one popup instead of two.
 */
internal fun PhoneHikeCheckpoint.holds(poi: PhoneMapPoi): Boolean =
    placeId == "poi/${poi.sourceId}/${poi.id}" ||
        haversineDistanceMeters(GeoPoint(latitude, longitude), poi.location) <= CHECKPOINT_POI_REACH_METERS

private const val CHECKPOINT_POI_REACH_METERS = 30.0
