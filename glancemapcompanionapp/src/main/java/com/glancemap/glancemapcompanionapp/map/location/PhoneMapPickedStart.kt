package com.glancemap.glancemapcompanionapp.map.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/**
 * A start point the user picked on the map while GPS is unavailable. Live routing and live distance use it
 * instead of the GPS fix. It never switches back to GPS by itself, even when a fix returns: only picking
 * again or [useGps] changes it. GPS acquisition itself is untouched.
 */
@Stable
internal class PhoneMapPickedStartState(
    initialPoint: PhoneMapCoordinate? = null,
) {
    var point by mutableStateOf(initialPoint)
        private set
    var picking by mutableStateOf(false)
        private set

    /** Where a map point is drawn on screen; the map screen keeps it current with its camera. */
    var screenPointOf: (PhoneMapCoordinate) -> PhoneMapScreenPoint? = { null }

    fun startPicking() {
        picking = true
    }

    fun cancelPicking() {
        picking = false
    }

    /** Takes a map tap while picking. Returns true when the tap became the start point. */
    fun pickAt(tap: PhoneMapCoordinate): Boolean {
        if (!picking) return false
        point = tap
        picking = false
        return true
    }

    fun useGps() {
        point = null
        picking = false
    }

    /** The location live routing starts from: the picked point when there is one, else the GPS fix. */
    fun liveRouteLocation(gps: PhoneMapLocation?): PhoneMapLocation? =
        point?.let { PhoneMapLocation(it.latitude, it.longitude, accuracyMeters = null, fixElapsedRealtimeMillis = 0L) }
            ?: gps

    /** The live-distance position measured from the picked point, with the guide line starting there. */
    fun liveMetricsPosition(position: PhoneMapLiveMetricsPosition): PhoneMapLiveMetricsPosition {
        val start = point ?: return position
        val screenPoint = if (position.drawnOnTerrain) null else screenPointOf(start)
        return position.copy(origin = start, userScreenPoint = screenPoint)
    }

    /** The start-point controls to show, given whether GPS currently provides the origin. */
    fun control(gpsAvailable: Boolean) = phoneMapStartControl(point != null, picking, gpsAvailable)
}

/** Live distance shows start-point controls only while it is on. */
internal fun PhoneMapPickedStartState?.liveDistanceControl(
    liveDistanceEnabled: Boolean,
    gpsAvailable: Boolean,
): PhoneMapStartControl = this?.takeIf { liveDistanceEnabled }?.control(gpsAvailable) ?: PhoneMapStartControl.NONE

/** What the start-point controls offer next to a "Waiting GPS" message or a picked start. */
internal enum class PhoneMapStartControl {
    NONE,
    PICK,
    PICKING,
    PICKED,
}

/** A picked start always shows its controls; otherwise they show only while GPS is missing. */
internal fun phoneMapStartControl(
    picked: Boolean,
    picking: Boolean,
    gpsAvailable: Boolean,
): PhoneMapStartControl =
    when {
        picking -> PhoneMapStartControl.PICKING
        picked -> PhoneMapStartControl.PICKED
        gpsAvailable -> PhoneMapStartControl.NONE
        else -> PhoneMapStartControl.PICK
    }

@Composable
internal fun rememberPhoneMapPickedStartState(): PhoneMapPickedStartState =
    rememberSaveable(
        saver =
            listSaver(
                save = { state -> state.point?.let { listOf(it.latitude, it.longitude) }.orEmpty() },
                restore = { saved ->
                    PhoneMapPickedStartState(saved.takeIf { it.size == 2 }?.let { PhoneMapCoordinate(it[0], it[1]) })
                },
            ),
    ) { PhoneMapPickedStartState() }

/** An S pin on the picked start while live distance or live routing starts from it, so the tap can be checked. */
internal fun PhoneMapPickedStartState.markers(settings: PhoneMapSettings): List<PhoneMapPointSelectionMarker> {
    val inUse = settings.liveDistanceEnabled || settings.liveRoutingEnabled
    return listOfNotNull(phoneMapPickedStartMarker(point, inUse))
}

internal fun phoneMapPickedStartMarker(
    point: PhoneMapCoordinate?,
    inUse: Boolean,
): PhoneMapPointSelectionMarker? {
    val start = point?.takeIf { inUse } ?: return null
    return PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.TRACK_START, start)
}

/** The map screen's picked start, for the live-distance chips and the 3D guide line; null outside the map. */
internal val LocalPhoneMapPickedStart = staticCompositionLocalOf<PhoneMapPickedStartState?> { null }
