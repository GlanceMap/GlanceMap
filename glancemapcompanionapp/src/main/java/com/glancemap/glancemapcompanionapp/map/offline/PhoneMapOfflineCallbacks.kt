package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureQuery
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeCallbacks
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport

internal data class PhoneMapOfflineCallbackOwnership(
    val comparisonActive: Boolean,
    val comparisonOwnsFollow: Boolean,
    val comparisonOwnsOverlays: Boolean,
)

internal data class PhoneMapOfflineCallbackActions(
    val onBaseCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onComparisonCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onBaseCameraInput: () -> Unit,
    val onComparisonCameraInput: () -> Unit,
    val onLivePositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
    val onViewportChanged: (PhoneMapViewport) -> Unit,
    val onPoiSelected: (PhoneMapPoi) -> Unit,
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    val onMapFeatureTap: (PhoneOfflineMapFeatureQuery) -> Unit,
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit,
    val onMeasurementDragChanged: (Int?) -> Unit,
    val onUserPan: (Float) -> Unit,
    val onUserRotation: (Float) -> Unit,
    val onCameraCommandHandled: (Long) -> Unit,
    val onBaseMapError: (PhoneOfflineMapError) -> Unit,
    val onComparisonMapError: (PhoneOfflineMapError) -> Unit,
    val onBaseFollowUnavailable: () -> Unit,
    val onComparisonFollowUnavailable: () -> Unit,
)

internal fun phoneMapOfflineBaseCallbacks(
    ownership: PhoneMapOfflineCallbackOwnership,
    actions: PhoneMapOfflineCallbackActions,
): PhoneOfflineMapsforgeCallbacks =
    PhoneOfflineMapsforgeCallbacks(
        onCameraChanged = { if (!ownership.comparisonOwnsFollow) actions.onBaseCameraChanged(it) },
        onUserCameraInput = { if (!ownership.comparisonOwnsFollow) actions.onBaseCameraInput() },
        onLiveMapPositionChanged = { if (!ownership.comparisonOwnsFollow) actions.onLivePositionChanged(it) },
        onViewportChanged = { if (!ownership.comparisonOwnsFollow) actions.onViewportChanged(it) },
        onPoiSelected = { if (!ownership.comparisonOwnsFollow) actions.onPoiSelected(it) },
        onMapTap = { if (!ownership.comparisonOwnsFollow) actions.onMapTap(it) },
        onMapFeatureTap = { if (!ownership.comparisonOwnsFollow) actions.onMapFeatureTap(it) },
        onMapLongPress = { if (!ownership.comparisonOwnsFollow) actions.onMapLongPress(it) },
        onUserPan = { if (!ownership.comparisonOwnsFollow) actions.onUserPan(it) },
        onUserRotation = { if (!ownership.comparisonOwnsFollow) actions.onUserRotation(it) },
        onCameraCommandHandled = { if (!ownership.comparisonOwnsFollow) actions.onCameraCommandHandled(it) },
        onTwoFingerTap = { first, second -> forwardBaseMeasurement(ownership, actions, first, second) },
        onMeasurementPointMoved = { index, point ->
            if (!ownership.comparisonOwnsOverlays) actions.onMeasurementPointMoved(index, point)
        },
        onMeasurementDragChanged = { index -> forwardBaseMeasurementDrag(ownership, actions, index) },
        onMapError = actions.onBaseMapError,
        onLocationFollowUnavailable = actions.onBaseFollowUnavailable,
    )

private fun forwardBaseMeasurement(
    ownership: PhoneMapOfflineCallbackOwnership,
    actions: PhoneMapOfflineCallbackActions,
    first: PhoneMapCoordinate,
    second: PhoneMapCoordinate,
) {
    if (!ownership.comparisonOwnsOverlays) actions.onTwoFingerTap(first, second)
}

private fun forwardBaseMeasurementDrag(
    ownership: PhoneMapOfflineCallbackOwnership,
    actions: PhoneMapOfflineCallbackActions,
    index: Int?,
) {
    if (index == null || !ownership.comparisonOwnsOverlays) actions.onMeasurementDragChanged(index)
}

internal fun phoneMapOfflineComparisonCallbacks(
    ownership: PhoneMapOfflineCallbackOwnership,
    actions: PhoneMapOfflineCallbackActions,
): PhoneOfflineMapsforgeCallbacks =
    PhoneOfflineMapsforgeCallbacks(
        onCameraChanged = { if (ownership.comparisonActive) actions.onComparisonCameraChanged(it) },
        onUserCameraInput = { if (ownership.comparisonActive) actions.onComparisonCameraInput() },
        onLiveMapPositionChanged = { if (ownership.comparisonActive) actions.onLivePositionChanged(it) },
        onViewportChanged = { if (ownership.comparisonActive) actions.onViewportChanged(it) },
        onPoiSelected = { if (ownership.comparisonActive) actions.onPoiSelected(it) },
        onMapTap = actions.onMapTap,
        onMapFeatureTap = { if (ownership.comparisonActive) actions.onMapFeatureTap(it) },
        onMapLongPress = actions.onMapLongPress,
        onTwoFingerTap = actions.onTwoFingerTap,
        onMeasurementPointMoved = actions.onMeasurementPointMoved,
        onMeasurementDragChanged = actions.onMeasurementDragChanged,
        onUserPan = actions.onUserPan,
        onUserRotation = actions.onUserRotation,
        onCameraCommandHandled = { if (ownership.comparisonOwnsFollow) actions.onCameraCommandHandled(it) },
        onMapError = actions.onComparisonMapError,
        onLocationFollowUnavailable = {
            if (ownership.comparisonOwnsFollow) actions.onComparisonFollowUnavailable()
        },
    )
