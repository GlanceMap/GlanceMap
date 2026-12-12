package com.glancemap.glancemapcompanionapp.map.gestures

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.trailcore.geo.GeoPoint

internal data class PhoneMapPoiTapActions(
    val guarded: () -> Boolean,
    val weatherSelection: () -> Boolean,
    val checkpointPicking: () -> Boolean,
    val discoveryPicking: () -> Boolean,
    val poiCreation: () -> Boolean,
    val selectWeather: (PhoneMapCoordinate, String?) -> Unit,
    val selectCheckpoint: (GeoPoint, String, String) -> Unit,
    val selectDiscovery: (PhoneMapCoordinate) -> Unit,
    val selectPoiPoint: (PhoneMapCoordinate) -> Unit,
    val showPoi: (PhoneMapPoi) -> Unit,
)

internal fun handlePhoneMapPoiTap(
    poi: PhoneMapPoi,
    actions: PhoneMapPoiTapActions,
) {
    if (actions.guarded()) return
    when {
        actions.weatherSelection() -> {
            actions.selectWeather(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude), poi.label)
        }
        actions.checkpointPicking() -> {
            actions.selectCheckpoint(poi.location, poi.label.orEmpty(), "poi/${poi.sourceId}/${poi.id}")
        }
        actions.discoveryPicking() -> {
            actions.selectDiscovery(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude))
        }
        actions.poiCreation() -> {
            actions.selectPoiPoint(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude))
        }
        else -> actions.showPoi(poi)
    }
}

internal data class PhoneMapTapActions(
    val guarded: () -> Boolean,
    val storageMoveActive: () -> Boolean,
    /** Takes the tap as the picked live start point when picking one; true when it did. */
    val pickStartPoint: (PhoneMapCoordinate) -> Boolean,
    /** Closes an open address popup and reports whether there was one. */
    val dismissAddressPopup: () -> Boolean,
    val clearSelection: () -> Unit,
    val checkpointAt: (PhoneMapCoordinate) -> String?,
    val weatherSelection: () -> Boolean,
    val checkpointPicking: () -> Boolean,
    val discoveryPicking: () -> Boolean,
    val measurementActive: () -> Boolean,
    val poiCreation: () -> Boolean,
    val routeToolsOpen: () -> Boolean,
    val selectWeather: (PhoneMapCoordinate) -> Unit,
    val selectCheckpointPoint: (PhoneMapCoordinate) -> Unit,
    val selectDiscoveryPoint: (PhoneMapCoordinate) -> Unit,
    val selectPoiPoint: (PhoneMapCoordinate) -> Unit,
    val selectRoutePoint: (PhoneMapCoordinate) -> Unit,
    val selectCheckpoint: (String) -> Unit,
    val idleTap: (PhoneMapCoordinate) -> Unit,
)

/** True when the tap is ignored or only picks the live start or closes the address popup, in that order. */
private fun phoneMapTapTakenBeforeTools(
    point: PhoneMapCoordinate,
    actions: PhoneMapTapActions,
): Boolean =
    when {
        actions.guarded() || actions.storageMoveActive() -> true
        actions.pickStartPoint(point) -> true
        // An open address popup takes the next tap: it only closes, so every second tap opens one.
        else -> actions.dismissAddressPopup()
    }

internal fun handlePhoneMapTap(
    point: PhoneMapCoordinate,
    actions: PhoneMapTapActions,
) {
    if (phoneMapTapTakenBeforeTools(point, actions)) return
    actions.clearSelection()
    val checkpoint = actions.checkpointAt(point)
    when {
        actions.weatherSelection() -> actions.selectWeather(point)
        actions.checkpointPicking() -> actions.selectCheckpointPoint(point)
        actions.discoveryPicking() -> actions.selectDiscoveryPoint(point)
        actions.measurementActive() -> Unit
        actions.poiCreation() -> actions.selectPoiPoint(point)
        actions.routeToolsOpen() -> actions.selectRoutePoint(point)
        checkpoint != null -> actions.selectCheckpoint(checkpoint)
        else -> actions.idleTap(point)
    }
}

internal data class PhoneMapLongPressActions(
    val weatherSelection: () -> Boolean,
    val checkpointPicking: () -> Boolean,
    val discoveryPicking: () -> Boolean,
    val tripTakesPress: (PhoneMapCoordinate) -> Boolean,
    val routeAnalysisAvailable: () -> Boolean,
    val selectWeather: (PhoneMapCoordinate) -> Unit,
    val selectCheckpointPoint: (PhoneMapCoordinate) -> Unit,
    val selectDiscoveryPoint: (PhoneMapCoordinate) -> Unit,
    val analyzeRoute: (PhoneMapCoordinate) -> Unit,
)

internal fun handlePhoneMapTripLongPress(
    point: PhoneMapCoordinate,
    camera: PhoneMapCameraSnapshot,
    tolerancePx: Float,
    tripAvailable: Boolean,
    onTripLongPress: (PhoneMapCoordinate, Double) -> Boolean,
): Boolean {
    val reachMeters =
        camera.groundResolutionMetersPerPixel
            ?.takeIf { it > 0.0 && it.isFinite() }
            ?.let { it * tolerancePx }
    return tripAvailable && reachMeters != null && onTripLongPress(point, reachMeters)
}

internal fun handlePhoneMapLongPress(
    point: PhoneMapCoordinate,
    actions: PhoneMapLongPressActions,
) {
    if (actions.weatherSelection()) {
        actions.selectWeather(point)
        return
    }
    if (actions.checkpointPicking() || actions.discoveryPicking() || actions.tripTakesPress(point)) {
        if (actions.checkpointPicking()) {
            actions.selectCheckpointPoint(point)
        } else if (actions.discoveryPicking()) {
            actions.selectDiscoveryPoint(point)
        }
        return
    }
    if (actions.routeAnalysisAvailable()) actions.analyzeRoute(point)
}
