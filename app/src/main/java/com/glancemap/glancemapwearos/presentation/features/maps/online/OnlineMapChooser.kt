package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.core.maps.GeoBounds
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import com.glancemap.glancemapwearos.core.maps.listedOnlineMaps
import com.glancemap.glancemapwearos.core.maps.offlineMapPathOf
import com.glancemap.glancemapwearos.core.maps.onlineMapForRow
import com.glancemap.glancemapwearos.data.repository.OnlineMapSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.mapsforge.core.model.LatLong

/** About 200 m of latitude: GPS that wavers at the edge of a map must not switch maps back and forth. */
private const val EDGE_MARGIN_DEGREES = 0.002

/**
 * Decides which map is drawn. The chosen map stays the user's choice; when the setting is on, another map stands in
 * for a chosen map file while the user is outside it: a map file that covers the user, else an online map.
 */
internal class OnlineMapChooser(
    val settings: OnlineMapSettings,
    private val chosenMap: StateFlow<String?>,
    private val areas: () -> Map<String, GeoBounds?>,
    private val scope: CoroutineScope,
) {
    val hiddenMaps: Flow<Set<String>> get() = settings.hiddenOnlineMaps
    val lastUsed: Flow<String?> get() = settings.lastOnlineMap

    private val outside = OutsideMapTracker()
    private val outsideOf = MutableStateFlow<OutsideMap?>(null)

    /** The map to draw. Without the trial it is always the chosen one. */
    val shownMap: StateFlow<String?> =
        if (BuildConfig.WATCH_ONLINE_MAP_TRIAL) {
            combine(
                chosenMap,
                outsideOf,
                settings.onlineOutsideMap,
                settings.hiddenOnlineMaps,
                settings.lastOnlineMap,
            ) { chosen, outside, enabled, hidden, last ->
                val online = onlineMapForRow(listedOnlineMaps(hidden, chosen = null), chosen = null, last)
                val standIn = outside?.takeIf { enabled && it.map == chosen }
                if (standIn == null) chosen else standIn.otherMap ?: online?.selection ?: chosen
            }.stateIn(scope, SharingStarted.WhileSubscribed(5000), chosenMap.value)
        } else {
            chosenMap
        }

    fun onMapUsed(map: OnlineMap) {
        scope.launch { settings.setLastOnlineMap(map.id) }
    }

    /** A map picked by hand is shown even from far away, so that it can be looked at before a trip. */
    fun onMapPicked(path: String?) {
        outside.onMapPicked(path)
        outsideOf.value = null
    }

    fun onUserLocation(location: LatLong) {
        val path = offlineMapPathOf(chosenMap.value)
        val maps = areas()
        outsideOf.value =
            path?.takeIf { outside.isOutside(it, maps[it], location) }?.let {
                OutsideMap(map = it, otherMap = mapCovering(location, maps - it, current = outsideOf.value?.otherMap))
            }
    }
}

/** The chosen map file that the user is outside of, and the other map file that covers them, if any. */
private data class OutsideMap(
    val map: String,
    val otherMap: String?,
)

/**
 * The map file to use at [location]. The [current] one is kept until just past its edge; otherwise the smallest one
 * wins, as a map of a whole continent usually shows less than a map of the region.
 */
internal fun mapCovering(
    location: LatLong,
    maps: Map<String, GeoBounds?>,
    current: String?,
): String? {
    val covering = maps.filterValues { it != null && it.contains(location, margin = 0.0) }
    return current?.takeIf { maps[it]?.contains(location, EDGE_MARGIN_DEGREES) == true }
        ?: covering.minByOrNull { (_, area) -> area?.sizeInDegrees() ?: Double.MAX_VALUE }?.key
}

private fun GeoBounds.sizeInDegrees(): Double = (maxLat - minLat) * (maxLon - minLon)

/** Remembers whether the user is outside a map file. An unknown area never counts as outside. */
internal class OutsideMapTracker {
    private var pickedByHand: String? = null
    private var outsideOf: String? = null

    fun onMapPicked(path: String?) {
        pickedByHand = path
        outsideOf = null
    }

    fun isOutside(
        path: String,
        bounds: GeoBounds?,
        location: LatLong,
    ): Boolean {
        val margin = if (outsideOf == path) 0.0 else EDGE_MARGIN_DEGREES
        val inside = bounds == null || bounds.contains(location, margin)
        if (bounds != null && bounds.contains(location, margin = 0.0) && pickedByHand == path) pickedByHand = null
        outsideOf = path.takeIf { !inside && pickedByHand != path }
        return outsideOf != null
    }
}

private fun GeoBounds.contains(
    location: LatLong,
    margin: Double,
): Boolean =
    location.latitude in (minLat - margin)..(maxLat + margin) &&
        location.longitude in (minLon - margin)..(maxLon + margin)
