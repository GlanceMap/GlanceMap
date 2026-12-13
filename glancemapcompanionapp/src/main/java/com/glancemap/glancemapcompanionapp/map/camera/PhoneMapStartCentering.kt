package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.saveable.listSaver
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.boundsOrNull
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.isPhoneMapLocationFreshForMarker
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.readMbtilesStartBounds
import com.glancemap.glancemapcompanionapp.map.search.isValidSearchPoint
import org.mapsforge.map.reader.MapFile

/**
 * Phone port of the watch startup centering (`NavigateStartupCentering` and `OfflineStartCentering`).
 *
 * - A fix older than the marker freshness window is ignored until this map session accepted one.
 * - GPS-off mode centers per selected map and GPX context and restores its saved viewport.
 * - GPS-on startup may use the same fallback after waiting for a location fix.
 */

internal fun shouldShowPhoneMapStartupLocation(
    location: PhoneMapLocation?,
    hasAcceptedLocation: Boolean,
    nowElapsedRealtimeMillis: Long,
    expectedIntervalMillis: Long,
): Boolean =
    location != null &&
        (
            hasAcceptedLocation ||
                isPhoneMapLocationFreshForMarker(location, nowElapsedRealtimeMillis, expectedIntervalMillis)
        )

/** The watch uses tracks overlapping the selected map, or the map center when none overlap. */
internal fun phoneMapGpxStartCenter(
    overlays: List<PhoneMapGpxOverlay>,
    mapBounds: PhoneMapRouteBounds? = null,
): PhoneMapCoordinate? {
    val relevant =
        if (mapBounds == null || (mapBounds.west == mapBounds.east && mapBounds.south == mapBounds.north)) {
            overlays
        } else {
            overlays.filter { overlay ->
                overlay.segments.any { segment ->
                    segment.points.any { point ->
                        point.latitude in mapBounds.south..mapBounds.north &&
                            point.longitude in mapBounds.west..mapBounds.east
                    }
                }
            }
        }
    val bounds = relevant.flatMap(PhoneMapGpxOverlay::segments).boundsOrNull() ?: mapBounds
    return bounds
        ?.let {
            PhoneMapCoordinate(latitude = (it.south + it.north) * 0.5, longitude = (it.west + it.east) * 0.5)
        }?.takeIf(PhoneMapCoordinate::isValidSearchPoint)
}

/** Match the watch's selected-map and active-GPX context. */
internal fun phoneMapStartCenterContextKey(
    gpxIds: List<String>,
    mapIdentity: String? = null,
): String {
    val gpx = "gpx=" + gpxIds.sorted().joinToString(separator = "|")
    return if (mapIdentity.isNullOrBlank()) gpx else "map=$mapIdentity;$gpx"
}

internal data class PhoneMapStartBounds(
    val mapIdentity: String?,
    val bounds: PhoneMapRouteBounds?,
)

internal fun readPhoneMapStartBounds(map: PhoneOfflineMap): PhoneMapRouteBounds? =
    if (map.isMbtiles) {
        readMbtilesStartBounds(map.file)?.let { PhoneMapRouteBounds(it.west, it.south, it.east, it.north) }
    } else {
        runCatching {
            val reader = MapFile(map.file)
            try {
                val bounds = reader.boundingBox()
                PhoneMapRouteBounds(bounds.minLongitude, bounds.minLatitude, bounds.maxLongitude, bounds.maxLatitude)
            } finally {
                reader.close()
            }
        }.getOrNull()
    }

internal enum class PhoneMapStartupFallback { WAITING, READY, CANCELLED }

internal sealed interface PhoneMapStartCenterAction {
    data object None : PhoneMapStartCenterAction

    data class Center(
        val target: PhoneMapCoordinate,
        val zoom: Double? = null,
    ) : PhoneMapStartCenterAction
}

/** Mirrors the watch `MapViewModel` offline start-center bookkeeping. */
internal data class PhoneMapStartCenterMemory(
    val contextKey: String? = null,
    val applied: Boolean = false,
    val forcedContextKey: String? = null,
    val savedViewportContextKey: String? = null,
    val savedViewportCenter: PhoneMapCoordinate? = null,
    val savedViewportZoom: Double? = null,
) {
    fun reset(): PhoneMapStartCenterMemory = copy(contextKey = null, applied = false)

    fun saveViewport(
        contextKey: String,
        center: PhoneMapCoordinate,
        zoom: Double? = null,
    ): PhoneMapStartCenterMemory =
        if (applied && this.contextKey == contextKey && center.isValidSearchPoint()) {
            copy(savedViewportContextKey = contextKey, savedViewportCenter = center, savedViewportZoom = zoom)
        } else {
            this
        }

    fun resolve(
        contextKey: String,
        hasGpx: Boolean,
        gpxCenter: PhoneMapCoordinate?,
    ): Pair<PhoneMapStartCenterMemory, PhoneMapStartCenterAction> {
        val forceStartupCenter = shouldForceStartCenter(contextKey, hasGpx)
        val savedCenter = savedViewportCenter?.takeIf { savedViewportContextKey == contextKey }
        val entered = enterContext(contextKey, hasGpx)
        return when {
            !forceStartupCenter && savedCenter != null ->
                markHandled(contextKey) to PhoneMapStartCenterAction.Center(savedCenter, savedViewportZoom)
            entered.applied -> entered to PhoneMapStartCenterAction.None
            else ->
                entered.finish(contextKey, forceStartupCenter) to
                    (gpxCenter?.let { PhoneMapStartCenterAction.Center(it) } ?: PhoneMapStartCenterAction.None)
        }
    }

    private fun shouldForceStartCenter(
        contextKey: String,
        hasGpx: Boolean,
    ): Boolean =
        when {
            savedViewportContextKey == contextKey -> false
            forcedContextKey == contextKey -> true
            else -> hasGpx && this.contextKey != contextKey
        }

    private fun enterContext(
        contextKey: String,
        hasGpx: Boolean,
    ): PhoneMapStartCenterMemory =
        if (this.contextKey == contextKey) {
            this
        } else {
            copy(
                contextKey = contextKey,
                applied = false,
                forcedContextKey = if (hasGpx) contextKey else forcedContextKey,
            )
        }

    private fun finish(
        contextKey: String,
        forceStartupCenter: Boolean,
    ): PhoneMapStartCenterMemory =
        markHandled(contextKey).let { handled ->
            if (forceStartupCenter && handled.forcedContextKey == contextKey) {
                handled.copy(forcedContextKey = null)
            } else {
                handled
            }
        }

    private fun markHandled(
        contextKey: String,
    ): PhoneMapStartCenterMemory = copy(contextKey = contextKey, applied = true)
}

internal val phoneMapStartCenterMemorySaver =
    listSaver<PhoneMapStartCenterMemory, Any?>(
        save = { memory ->
            listOf(
                memory.contextKey,
                memory.applied,
                memory.forcedContextKey,
                memory.savedViewportContextKey,
                memory.savedViewportCenter?.latitude,
                memory.savedViewportCenter?.longitude,
                memory.savedViewportZoom,
            )
        },
        restore = { values ->
            runCatching {
                val latitude = values[4] as Double?
                val longitude = values[5] as Double?
                PhoneMapStartCenterMemory(
                    contextKey = values[0] as String?,
                    applied = values[1] as Boolean,
                    forcedContextKey = values[2] as String?,
                    savedViewportContextKey = values[3] as String?,
                    savedViewportZoom = values.getOrNull(6) as? Double,
                    savedViewportCenter =
                        if (latitude != null && longitude != null) PhoneMapCoordinate(latitude, longitude) else null,
                )
            }.getOrNull()
        },
    )
